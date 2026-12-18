package com.novarestrain.gamepad

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.novarestrain.gamepad.data.ConnectionSettings
import com.novarestrain.gamepad.data.SettingsRepository
import com.novarestrain.gamepad.network.ConnectionStatus
import com.novarestrain.gamepad.network.ConnectionTransport
import com.novarestrain.gamepad.network.DiscoveredServer
import com.novarestrain.gamepad.network.UdpControllerClient
import com.novarestrain.gamepad.protocol.ControllerMode
import com.novarestrain.gamepad.ui.screens.ConnectionScreen
import com.novarestrain.gamepad.ui.screens.ControllerScreen
import com.novarestrain.gamepad.ui.theme.NovaRestrainTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val controllerClient = UdpControllerClient()
    private lateinit var settingsRepository: SettingsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settingsRepository = SettingsRepository(applicationContext)
        enableEdgeToEdge()
        configureImmersiveLandscape()

        setContent {
            NovaRestrainTheme {
                NovaRestrainApp(
                    settingsRepository = settingsRepository,
                    controllerClient = controllerClient,
                )
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
        }
    }

    override fun onDestroy() {
        controllerClient.disconnectSync()
        super.onDestroy()
    }

    private fun configureImmersiveLandscape() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        hideSystemBars()
    }

    private fun hideSystemBars() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}

@Composable
private fun NovaRestrainApp(
    settingsRepository: SettingsRepository,
    controllerClient: UdpControllerClient,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val savedSettings by settingsRepository.settingsFlow.collectAsState(initial = ConnectionSettings())
    val status by controllerClient.status.collectAsState()

    var selectedMode by remember { mutableStateOf(savedSettings.mode) }
    var selectedTransport by remember { mutableStateOf(savedSettings.transport) }
    var initializedFromStore by remember { mutableStateOf(false) }

    var discoveredServers by remember { mutableStateOf<List<DiscoveredServer>>(emptyList()) }
    var isScanning by remember { mutableStateOf(false) }
    var isUsbTetheringActive by remember { mutableStateOf(false) }
    var scanNonce by remember { mutableStateOf(0) }

    LaunchedEffect(savedSettings) {
        if (!initializedFromStore) {
            selectedMode = savedSettings.mode
            selectedTransport = savedSettings.transport
            controllerClient.state.setMode(savedSettings.mode)
            initializedFromStore = true
        }
    }

    val isControllerActive = status is ConnectionStatus.Connected ||
        status is ConnectionStatus.WaitingForServer ||
        status is ConnectionStatus.Connecting

    LaunchedEffect(isControllerActive, selectedTransport, scanNonce, initializedFromStore) {
        if (!isControllerActive && initializedFromStore) {
            isScanning = true
            isUsbTetheringActive = controllerClient.isUsbTetheringActive()
            discoveredServers = controllerClient.discoverServers(context, selectedTransport)
            isScanning = false
        }
    }

    if (isControllerActive) {
        ControllerScreen(
            mode = selectedMode,
            controllerState = controllerClient.state,
            connectionStatus = status,
            onSwitchMode = { newMode: ControllerMode ->
                selectedMode = newMode
                controllerClient.state.setMode(newMode)
                scope.launch { settingsRepository.saveMode(newMode) }
            },
            onDisconnect = {
                scope.launch { controllerClient.disconnect() }
            },
        )
    } else {
        ConnectionScreen(
            selectedTransport = selectedTransport,
            selectedMode = selectedMode,
            discoveredServers = discoveredServers,
            isUsbTetheringActive = isUsbTetheringActive,
            isScanning = isScanning,
            connectionStatus = status,
            onTransportSelect = { newTransport ->
                selectedTransport = newTransport
                discoveredServers = emptyList()
                scope.launch { settingsRepository.saveTransport(newTransport) }
            },
            onModeSelect = { newMode ->
                selectedMode = newMode
                controllerClient.state.setMode(newMode)
                scope.launch { settingsRepository.saveMode(newMode) }
            },
            onRefreshScanClick = {
                scanNonce++
            },
            onConnectServerClick = { server ->
                controllerClient.state.setMode(selectedMode)
                controllerClient.connectToServer(server)
            },
        )
    }
}
