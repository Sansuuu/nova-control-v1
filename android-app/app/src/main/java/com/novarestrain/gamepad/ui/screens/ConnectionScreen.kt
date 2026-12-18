package com.novarestrain.gamepad.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novarestrain.gamepad.network.ConnectionStatus
import com.novarestrain.gamepad.network.ConnectionTransport
import com.novarestrain.gamepad.network.DiscoveredServer
import com.novarestrain.gamepad.protocol.ControllerMode
import com.novarestrain.gamepad.ui.theme.NovaColors

@Composable
fun ConnectionScreen(
    selectedTransport: ConnectionTransport,
    selectedMode: ControllerMode,
    discoveredServers: List<DiscoveredServer>,
    isUsbTetheringActive: Boolean,
    isScanning: Boolean,
    connectionStatus: ConnectionStatus,
    onTransportSelect: (ConnectionTransport) -> Unit,
    onModeSelect: (ControllerMode) -> Unit,
    onRefreshScanClick: () -> Unit,
    onConnectServerClick: (DiscoveredServer) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val accent = if (selectedMode == ControllerMode.XBOX_360) {
        NovaColors.XboxAccent
    } else {
        NovaColors.PsAccent
    }
    val errorMessage = (connectionStatus as? ConnectionStatus.Error)?.message

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF151E30), NovaColors.Background),
                )
            )
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left pane: branding + transport selector + controller layout selector
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SportsEsports,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(25.dp),
                        )
                    }
                    Column {
                        Text(
                            text = "NovaRestrain",
                            color = NovaColors.TextPrimary,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "60Hz Low-Latency PC Gamepad",
                            color = NovaColors.TextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                }

                Text(
                    text = "1. Connection Method",
                    color = NovaColors.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TransportSelectorCard(
                        title = "Wi-Fi",
                        subtitle = "Same Wi-Fi as PC",
                        icon = Icons.Rounded.Wifi,
                        accentColor = accent,
                        selected = selectedTransport == ConnectionTransport.WIFI,
                        onClick = { onTransportSelect(ConnectionTransport.WIFI) },
                        modifier = Modifier.weight(1f),
                    )
                    TransportSelectorCard(
                        title = "USB Cable",
                        subtitle = "Zero-jitter wired link",
                        icon = Icons.Rounded.Usb,
                        accentColor = accent,
                        selected = selectedTransport == ConnectionTransport.USB,
                        onClick = { onTransportSelect(ConnectionTransport.USB) },
                        modifier = Modifier.weight(1f),
                    )
                }

                Text(
                    text = "2. Controller Layout",
                    color = NovaColors.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ModeSelectorCard(
                        title = "Xbox 360",
                        subtitle = "Asymmetric • A/B/X/Y",
                        accentColor = NovaColors.XboxAccent,
                        selected = selectedMode == ControllerMode.XBOX_360,
                        onClick = { onModeSelect(ControllerMode.XBOX_360) },
                        modifier = Modifier.weight(1f),
                    )
                    ModeSelectorCard(
                        title = "PS5 DualSense",
                        subtitle = "Symmetric • ✕ ○ □ △",
                        accentColor = NovaColors.PsAccent,
                        selected = selectedMode == ControllerMode.PLAYSTATION,
                        onClick = { onModeSelect(ControllerMode.PLAYSTATION) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Right pane: Automatic PC Discovery (no IP or port fields)
            Surface(
                modifier = Modifier.weight(1.05f),
                shape = RoundedCornerShape(18.dp),
                color = NovaColors.Surface,
                border = BorderStroke(1.dp, NovaColors.Border),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = if (selectedTransport == ConnectionTransport.WIFI) {
                                    Icons.Rounded.Wifi
                                } else {
                                    Icons.Rounded.Usb
                                },
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = if (selectedTransport == ConnectionTransport.WIFI) {
                                    "Nearby PCs on Wi-Fi"
                                } else {
                                    "PC Connected via USB"
                                },
                                color = NovaColors.TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        IconButton(
                            onClick = onRefreshScanClick,
                            enabled = !isScanning,
                            modifier = Modifier.size(32.dp),
                        ) {
                            if (isScanning) {
                                CircularProgressIndicator(
                                    color = accent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Scan for PC",
                                    tint = accent,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }

                    if (discoveredServers.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            discoveredServers.forEach { server ->
                                DiscoveredServerCard(
                                    server = server,
                                    accentColor = accent,
                                    onClick = { onConnectServerClick(server) },
                                )
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = NovaColors.SurfaceElevated,
                            border = BorderStroke(1.dp, NovaColors.Border),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = when {
                                        isScanning -> "Searching for NovaRestrain PC server…"
                                        selectedTransport == ConnectionTransport.USB && !isUsbTetheringActive ->
                                            "Plug in your USB cable, enable USB Tethering, then tap Scan Again."
                                        selectedTransport == ConnectionTransport.USB ->
                                            "USB link detected. Start NovaRestrain Server on your PC and tap Scan Again."
                                        else ->
                                            "No PC found on this Wi-Fi yet. Ensure your PC and phone are on the same Wi-Fi with NovaRestrain Server running."
                                    },
                                    color = NovaColors.TextSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = onRefreshScanClick,
                                        enabled = !isScanning,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
                                        modifier = Modifier.height(38.dp),
                                    ) {
                                        Text(
                                            text = if (isScanning) "Scanning…" else "Scan Again",
                                            color = NovaColors.TextPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }

                                    if (selectedTransport == ConnectionTransport.USB && !isUsbTetheringActive) {
                                        OutlinedButton(
                                            onClick = { openUsbTetheringSettings(context) },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, NovaColors.Border),
                                            modifier = Modifier.height(38.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Settings,
                                                contentDescription = null,
                                                tint = NovaColors.TextSecondary,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "USB Tethering Settings",
                                                color = NovaColors.TextPrimary,
                                                fontSize = 12.sp,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (errorMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF3A161B),
                            border = BorderStroke(1.dp, Color(0xFFE74C3C)),
                        ) {
                            Text(
                                text = errorMessage,
                                color = Color(0xFFFFB4AB),
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoveredServerCard(
    server: DiscoveredServer,
    accentColor: Color,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = accentColor.copy(alpha = 0.14f),
        border = BorderStroke(1.5.dp, accentColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Computer,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp),
                )
                Column {
                    Text(
                        text = server.pcName,
                        color = NovaColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${server.osName} • ${server.transport.label}",
                        color = NovaColors.TextSecondary,
                        fontSize = 11.sp,
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = accentColor,
            ) {
                Text(
                    text = "Connect",
                    color = Color(0xFF071018),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun TransportSelectorCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accentColor.copy(alpha = 0.14f) else NovaColors.Surface,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) accentColor else NovaColors.Border,
        ),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) accentColor else NovaColors.TextSecondary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = title,
                    color = NovaColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = subtitle,
                color = NovaColors.TextSecondary,
                fontSize = 10.sp,
            )
        }
    }
}

@Composable
private fun ModeSelectorCard(
    title: String,
    subtitle: String,
    accentColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accentColor.copy(alpha = 0.14f) else NovaColors.Surface,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) accentColor else NovaColors.Border,
        ),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (selected) accentColor else NovaColors.Border),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = title,
                    color = NovaColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Text(
                text = subtitle,
                color = NovaColors.TextSecondary,
                fontSize = 10.sp,
            )
        }
    }
}

private fun openUsbTetheringSettings(context: android.content.Context) {
    val tetherIntent = Intent().apply {
        setClassName("com.android.settings", "com.android.settings.TetherSettings")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val fallbackIntent = Intent(Settings.ACTION_WIRELESS_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(tetherIntent) }
        .onFailure { runCatching { context.startActivity(fallbackIntent) } }
}
