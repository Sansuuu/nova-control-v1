package com.novarestrain.gamepad.network

import android.content.Context
import android.net.wifi.WifiManager
import com.novarestrain.gamepad.protocol.ControllerProtocol
import com.novarestrain.gamepad.protocol.ControllerSnapshot
import com.novarestrain.gamepad.protocol.ControllerState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InterfaceAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

enum class ConnectionTransport(val id: Int, val label: String) {
    WIFI(0, "Wi-Fi"),
    USB(1, "USB");

    companion object {
        fun fromId(id: Int): ConnectionTransport =
            entries.firstOrNull { it.id == id } ?: WIFI
    }
}

data class DiscoveredServer(
    val id: String,
    val pcName: String,
    val osName: String,
    val transport: ConnectionTransport,
)

private data class ResolvedEndpoint(
    val address: InetAddress,
    val pcName: String,
)

sealed interface ConnectionStatus {
    data object Disconnected : ConnectionStatus
    data class Connecting(val serverName: String) : ConnectionStatus
    data class WaitingForServer(val serverName: String) : ConnectionStatus
    data class Connected(val serverName: String, val packetsSent: Long) : ConnectionStatus
    data class Error(val message: String) : ConnectionStatus
}

/**
 * Zero-config 60Hz UDP controller streamer supporting automatic discovery
 * over Wi-Fi and USB Tethering without exposing network addresses.
 */
class UdpControllerClient(
    val state: ControllerState = ControllerState(),
    private val sendRateHz: Int = 60,
    private val servicePort: Int = ControllerProtocol.DEFAULT_PORT,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val resolvedEndpoints = ConcurrentHashMap<String, ResolvedEndpoint>()
    private var streamJob: Job? = null
    private var ackJob: Job? = null
    private var activeUdpSocket: DatagramSocket? = null

    private val _status = MutableStateFlow<ConnectionStatus>(ConnectionStatus.Disconnected)
    val status: StateFlow<ConnectionStatus> = _status.asStateFlow()

    fun isUsbTetheringActive(): Boolean {
        return runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().any { iface ->
                iface.isUp && !iface.isLoopback && isUsbInterfaceName(iface.name) &&
                    iface.interfaceAddresses.any { it.address is Inet4Address }
            }
        }.getOrDefault(false)
    }

    suspend fun discoverServers(
        context: Context,
        transport: ConnectionTransport,
    ): List<DiscoveredServer> = withContext(Dispatchers.IO) {
        val discovered = linkedMapOf<String, DiscoveredServer>()

        val wifiManager =
            context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val multicastLock = if (transport == ConnectionTransport.WIFI) {
            runCatching {
                wifiManager?.createMulticastLock("NovaRestrainDiscover")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }.getOrNull()
        } else {
            null
        }

        try {
            val ifaces = runCatching {
                NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            }.getOrDefault(emptyList())

            val matchingAddrs = ifaces.flatMap { iface ->
                if (!iface.isUp || iface.isLoopback) return@flatMap emptyList()
                val isUsb = isUsbInterfaceName(iface.name)
                if ((transport == ConnectionTransport.USB) != isUsb) return@flatMap emptyList()
                iface.interfaceAddresses.filter { it.address is Inet4Address }
            }

            // Try fast broadcast discovery first
            probeBroadcast(matchingAddrs, transport, discovered)

            // Fall back to /24 unicast sweep when routers or adapters drop broadcasts
            if (discovered.isEmpty() && matchingAddrs.isNotEmpty()) {
                probeSubnetUnicast(matchingAddrs, transport, discovered)
            }
        } finally {
            runCatching {
                if (multicastLock?.isHeld == true) {
                    multicastLock.release()
                }
            }
        }

        discovered.values.toList()
    }

    private fun probeBroadcast(
        matchingAddrs: List<InterfaceAddress>,
        transport: ConnectionTransport,
        discovered: MutableMap<String, DiscoveredServer>,
    ) {
        val probe = DISCOVER_PROBE.toByteArray(Charsets.US_ASCII)
        val globalBroadcast = InetAddress.getByAddress(byteArrayOf(-1, -1, -1, -1))
        val socketsToProbe = mutableListOf<Pair<DatagramSocket, List<InetAddress>>>()

        for (ifAddr in matchingAddrs) {
            runCatching {
                val sock = DatagramSocket(0, ifAddr.address).apply {
                    broadcast = true
                    soTimeout = 300
                }
                val targets = buildList {
                    ifAddr.broadcast?.let { add(it) }
                    add(globalBroadcast)
                }.distinct()
                socketsToProbe.add(sock to targets)
            }
        }

        if (transport == ConnectionTransport.WIFI) {
            runCatching {
                val fallback = DatagramSocket().apply {
                    broadcast = true
                    soTimeout = 300
                }
                socketsToProbe.add(fallback to listOf(globalBroadcast))
            }
        }

        try {
            for ((sock, targets) in socketsToProbe) {
                for (target in targets) {
                    runCatching {
                        sock.send(DatagramPacket(probe, probe.size, target, servicePort))
                    }
                }
            }
            collectReplies(socketsToProbe.map { it.first }, transport, 450L, discovered)
        } finally {
            socketsToProbe.forEach { (sock, _) -> runCatching { sock.close() } }
        }
    }

    private fun probeSubnetUnicast(
        matchingAddrs: List<InterfaceAddress>,
        transport: ConnectionTransport,
        discovered: MutableMap<String, DiscoveredServer>,
    ) {
        val probe = DISCOVER_PROBE.toByteArray(Charsets.US_ASCII)
        val sockets = mutableListOf<DatagramSocket>()
        try {
            for (ifAddr in matchingAddrs) {
                val localBytes = ifAddr.address.address
                if (localBytes.size != 4) continue
                val sock = runCatching {
                    DatagramSocket(0, ifAddr.address).apply { soTimeout = 350 }
                }.getOrNull() ?: continue
                sockets.add(sock)

                val selfHost = localBytes[3].toInt() and 0xFF
                for (host in 1..254) {
                    if (host == selfHost) continue
                    val targetBytes = byteArrayOf(localBytes[0], localBytes[1], localBytes[2], host.toByte())
                    runCatching {
                        val target = InetAddress.getByAddress(targetBytes)
                        sock.send(DatagramPacket(probe, probe.size, target, servicePort))
                    }
                }
            }
            collectReplies(sockets, transport, 550L, discovered)
        } finally {
            sockets.forEach { runCatching { it.close() } }
        }
    }

    private fun collectReplies(
        sockets: List<DatagramSocket>,
        transport: ConnectionTransport,
        perSocketWindowMs: Long,
        discovered: MutableMap<String, DiscoveredServer>,
    ) {
        val recvBuf = ByteArray(128)
        val recvPkt = DatagramPacket(recvBuf, recvBuf.size)
        for (sock in sockets) {
            val deadline = System.currentTimeMillis() + perSocketWindowMs
            while (System.currentTimeMillis() < deadline) {
                try {
                    sock.receive(recvPkt)
                    val senderAddr = recvPkt.address ?: continue
                    val msg = String(recvPkt.data, 0, recvPkt.length, Charsets.US_ASCII)
                    val serverId = "udp:${transport.name}:${senderAddr.address.joinToString(".") { (it.toInt() and 0xFF).toString() }}"
                    parseDiscoverReply(
                        msg = msg,
                        serverId = serverId,
                        transport = transport,
                    )?.let { server ->
                        resolvedEndpoints[server.id] = ResolvedEndpoint(senderAddr, server.pcName)
                        discovered.putIfAbsent(server.id, server)
                    }
                } catch (_: SocketTimeoutException) {
                    break
                }
            }
        }
    }

    fun connectToServer(server: DiscoveredServer) {
        val endpoint = resolvedEndpoints[server.id]
        if (endpoint == null) {
            _status.value = ConnectionStatus.Error("PC is no longer available. Scan again.")
            return
        }

        disconnectSync()
        _status.value = ConnectionStatus.Connecting(endpoint.pcName)

        streamJob = scope.launch {
            streamUdp(endpoint.address, servicePort, endpoint.pcName)
        }
    }

    private suspend fun kotlinx.coroutines.CoroutineScope.streamUdp(
        targetAddress: InetAddress,
        port: Int,
        serverName: String,
    ) {
        var socket: DatagramSocket? = null
        var seq = 0
        var packetsSent = 0L
        val lastAckMs = AtomicLong(0L)
        val byteBuffer = ByteBuffer.allocate(ControllerProtocol.PACKET_SIZE)
            .order(ByteOrder.LITTLE_ENDIAN)

        try {
            socket = DatagramSocket().apply {
                trafficClass = 0x10 // IPTOS_LOWDELAY hint
                soTimeout = 500
            }
            activeUdpSocket = socket

            ackJob = launch {
                val ackBuf = ByteArray(16)
                val ackPkt = DatagramPacket(ackBuf, ackBuf.size)
                while (isActive && !socket.isClosed) {
                    try {
                        socket.receive(ackPkt)
                        val msg = String(ackPkt.data, 0, ackPkt.length, Charsets.US_ASCII)
                        if (msg == ACK_REPLY) {
                            lastAckMs.set(System.currentTimeMillis())
                        }
                    } catch (_: SocketTimeoutException) {
                        // Keep waiting
                    } catch (_: Throwable) {
                        break
                    }
                }
            }

            val packet = DatagramPacket(
                byteBuffer.array(),
                ControllerProtocol.PACKET_SIZE,
                targetAddress,
                port,
            )
            val frameIntervalNs = 1_000_000_000L / sendRateHz.coerceIn(1, 240)
            var nextFrameNs = System.nanoTime()

            _status.value = ConnectionStatus.WaitingForServer(serverName)

            while (isActive) {
                val snap = state.snapshot()
                ControllerProtocol.packInto(snap, seq, byteBuffer)
                packet.setData(byteBuffer.array(), 0, ControllerProtocol.PACKET_SIZE)
                socket.send(packet)

                seq = (seq + 1) and 0xFF
                packetsSent++
                if (packetsSent % 15L == 0L) {
                    val ackTs = lastAckMs.get()
                    val ackFresh = ackTs > 0L && (System.currentTimeMillis() - ackTs) < 2500L
                    _status.value = if (ackFresh) {
                        ConnectionStatus.Connected(serverName, packetsSent)
                    } else {
                        ConnectionStatus.WaitingForServer(serverName)
                    }
                }

                nextFrameNs += frameIntervalNs
                val remainingNs = nextFrameNs - System.nanoTime()
                if (remainingNs > 1_000_000L) {
                    delay(remainingNs / 1_000_000L)
                } else if (remainingNs < -frameIntervalNs * 4) {
                    nextFrameNs = System.nanoTime()
                }
            }
        } catch (_: CancellationException) {
            // Normal disconnect
        } catch (_: Throwable) {
            _status.value = ConnectionStatus.Error("Connection to $serverName lost. Check Wi-Fi or USB.")
        } finally {
            ackJob?.cancel()
            ackJob = null
            if (socket != null && !socket.isClosed) {
                runCatching {
                    state.resetInputs()
                    val neutral = ControllerSnapshot(mode = state.getMode())
                    ControllerProtocol.packInto(neutral, seq, byteBuffer)
                    val resetPacket = DatagramPacket(
                        byteBuffer.array(),
                        ControllerProtocol.PACKET_SIZE,
                        targetAddress,
                        port,
                    )
                    socket.send(resetPacket)
                }
            }
            runCatching { socket?.close() }
            if (activeUdpSocket === socket) {
                activeUdpSocket = null
            }
            if (_status.value !is ConnectionStatus.Error) {
                _status.value = ConnectionStatus.Disconnected
            }
        }
    }

    suspend fun disconnect() {
        withContext(Dispatchers.IO) {
            disconnectSync()
        }
    }

    fun disconnectSync() {
        val ack = ackJob
        ackJob = null
        ack?.cancel()
        val job = streamJob
        streamJob = null
        job?.cancel()
        runCatching { activeUdpSocket?.close() }
        activeUdpSocket = null
        state.resetInputs()
        _status.value = ConnectionStatus.Disconnected
    }

    companion object {
        private const val DISCOVER_PROBE = "NOVARESTRAIN_DISCOVER"
        private const val DISCOVER_PREFIX = "NOVARESTRAIN_HERE"
        private const val ACK_REPLY = "NRK1"

        internal fun isUsbInterfaceName(name: String): Boolean {
            val lower = name.lowercase()
            return lower.startsWith("rndis") ||
                lower.startsWith("usb") ||
                lower.startsWith("ncm") ||
                lower.startsWith("eth")
        }

        internal fun parseDiscoverReply(
            msg: String,
            serverId: String,
            transport: ConnectionTransport,
        ): DiscoveredServer? {
            if (!msg.startsWith(DISCOVER_PREFIX)) return null
            val parts = msg.split("|")
            val pcName = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: "PC"
            val osName = parts.getOrNull(2)?.takeIf { it.isNotBlank() } ?: "Desktop"
            return DiscoveredServer(
                id = serverId,
                pcName = pcName,
                osName = osName,
                transport = transport,
            )
        }
    }
}
