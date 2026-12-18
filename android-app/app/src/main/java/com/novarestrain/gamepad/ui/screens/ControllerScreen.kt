package com.novarestrain.gamepad.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novarestrain.gamepad.network.ConnectionStatus
import com.novarestrain.gamepad.protocol.ControllerMode
import com.novarestrain.gamepad.protocol.ControllerState
import com.novarestrain.gamepad.protocol.GamepadButtonBit
import com.novarestrain.gamepad.ui.components.DpadControl
import com.novarestrain.gamepad.ui.components.GamepadButton
import com.novarestrain.gamepad.ui.components.LabeledGamepadButton
import com.novarestrain.gamepad.ui.components.PlayStationFaceSymbol
import com.novarestrain.gamepad.ui.components.PsFaceShape
import com.novarestrain.gamepad.ui.components.VirtualJoystick
import com.novarestrain.gamepad.ui.theme.NovaColors

@Composable
fun ControllerScreen(
    mode: ControllerMode,
    controllerState: ControllerState,
    connectionStatus: ConnectionStatus,
    onSwitchMode: (ControllerMode) -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = if (mode == ControllerMode.XBOX_360) NovaColors.XboxAccent else NovaColors.PsAccent

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF101521), NovaColors.Background),
                )
            )
            .displayCutoutPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        val compact = maxHeight < 370.dp
        val stickSize = if (compact) 128.dp else 148.dp
        val dpadSize = if (compact) 120.dp else 138.dp
        val faceSize = if (compact) 50.dp else 58.dp
        val shoulderWidth = if (compact) 84.dp else 98.dp
        val shoulderHeight = if (compact) 36.dp else 42.dp

        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar: Left triggers | Top-center HUD overlay | Right triggers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LabeledGamepadButton(
                        label = if (mode == ControllerMode.XBOX_360) "LT" else "L2",
                        accentColor = accent,
                        onPressedChange = { pressed ->
                            controllerState.setLeftTrigger(if (pressed) 1.0f else 0.0f)
                        },
                        shape = RoundedCornerShape(10.dp),
                        fontSize = 14.sp,
                        modifier = Modifier.size(width = shoulderWidth, height = shoulderHeight),
                    )
                    LabeledGamepadButton(
                        label = if (mode == ControllerMode.XBOX_360) "LB" else "L1",
                        accentColor = accent,
                        onPressedChange = { pressed ->
                            controllerState.setButton(GamepadButtonBit.LB, pressed)
                        },
                        shape = RoundedCornerShape(10.dp),
                        fontSize = 14.sp,
                        modifier = Modifier.size(width = shoulderWidth, height = shoulderHeight),
                    )
                }

                TopOverlayPill(
                    mode = mode,
                    connectionStatus = connectionStatus,
                    accentColor = accent,
                    onToggleMode = {
                        val next = if (mode == ControllerMode.XBOX_360) {
                            ControllerMode.PLAYSTATION
                        } else {
                            ControllerMode.XBOX_360
                        }
                        onSwitchMode(next)
                    },
                    onDisconnect = onDisconnect,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LabeledGamepadButton(
                        label = if (mode == ControllerMode.XBOX_360) "RB" else "R1",
                        accentColor = accent,
                        onPressedChange = { pressed ->
                            controllerState.setButton(GamepadButtonBit.RB, pressed)
                        },
                        shape = RoundedCornerShape(10.dp),
                        fontSize = 14.sp,
                        modifier = Modifier.size(width = shoulderWidth, height = shoulderHeight),
                    )
                    LabeledGamepadButton(
                        label = if (mode == ControllerMode.XBOX_360) "RT" else "R2",
                        accentColor = accent,
                        onPressedChange = { pressed ->
                            controllerState.setRightTrigger(if (pressed) 1.0f else 0.0f)
                        },
                        shape = RoundedCornerShape(10.dp),
                        fontSize = 14.sp,
                        modifier = Modifier.size(width = shoulderWidth, height = shoulderHeight),
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Main body: Left controls | Center system buttons | Right controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (mode == ControllerMode.XBOX_360) {
                    XboxLeftCluster(
                        controllerState = controllerState,
                        accent = accent,
                        stickSize = stickSize,
                        dpadSize = dpadSize,
                        modifier = Modifier
                            .weight(1.25f)
                            .fillMaxHeight(),
                    )
                } else {
                    Ps5LeftCluster(
                        controllerState = controllerState,
                        accent = accent,
                        stickSize = stickSize,
                        dpadSize = dpadSize,
                        modifier = Modifier
                            .weight(1.25f)
                            .fillMaxHeight(),
                    )
                }

                CenterMenuCluster(
                    mode = mode,
                    accent = accent,
                    controllerState = controllerState,
                    modifier = Modifier
                        .weight(0.65f)
                        .fillMaxHeight(),
                )

                RightCluster(
                    mode = mode,
                    controllerState = controllerState,
                    accent = accent,
                    stickSize = stickSize,
                    faceSize = faceSize,
                    modifier = Modifier
                        .weight(1.25f)
                        .fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun TopOverlayPill(
    mode: ControllerMode,
    connectionStatus: ConnectionStatus,
    accentColor: Color,
    onToggleMode: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val targetText = when (connectionStatus) {
        is ConnectionStatus.Connected -> connectionStatus.serverName
        is ConnectionStatus.WaitingForServer -> "Waiting for ${connectionStatus.serverName}…"
        is ConnectionStatus.Connecting -> "Connecting…"
        is ConnectionStatus.Error -> "Error"
        ConnectionStatus.Disconnected -> "Offline"
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color(0xCC131823),
        border = BorderStroke(1.dp, NovaColors.Border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        if (connectionStatus is ConnectionStatus.Connected) {
                            Color(0xFF2ECC71)
                        } else {
                            Color(0xFFF39C12)
                        }
                    ),
            )
            Text(
                text = targetText,
                color = NovaColors.TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )

            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onToggleMode),
                shape = RoundedCornerShape(999.dp),
                color = accentColor.copy(alpha = 0.2f),
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.6f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = "Switch Layout",
                        tint = accentColor,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = if (mode == ControllerMode.XBOX_360) "Xbox" else "PS5",
                        color = NovaColors.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onDisconnect),
                shape = CircleShape,
                color = Color(0xFF2B1820),
                border = BorderStroke(1.dp, Color(0xFFE74C3C).copy(alpha = 0.6f)),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Disconnect",
                    tint = Color(0xFFFF7B72),
                    modifier = Modifier
                        .padding(4.dp)
                        .size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun XboxLeftCluster(
    controllerState: ControllerState,
    accent: Color,
    stickSize: Dp,
    dpadSize: Dp,
    modifier: Modifier = Modifier,
) {
    // Asymmetric Xbox layout: Left Stick upper-left, D-Pad lower-right of left half
    Box(modifier = modifier) {
        Row(
            modifier = Modifier.align(Alignment.TopStart),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            VirtualJoystick(
                label = "LS",
                accentColor = accent,
                size = stickSize,
                onMove = { x, y -> controllerState.setLeftStick(x, y) },
            )
            LabeledGamepadButton(
                label = "L3",
                accentColor = accent,
                onPressedChange = { controllerState.setButton(GamepadButtonBit.L3, it) },
                shape = RoundedCornerShape(12.dp),
                fontSize = 11.sp,
                modifier = Modifier.size(width = 38.dp, height = 30.dp),
            )
        }

        DpadControl(
            accentColor = accent,
            size = dpadSize,
            onDirectionChange = { mask -> controllerState.setDpadMask(mask) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 8.dp),
        )
    }
}

@Composable
private fun Ps5LeftCluster(
    controllerState: ControllerState,
    accent: Color,
    stickSize: Dp,
    dpadSize: Dp,
    modifier: Modifier = Modifier,
) {
    // Symmetric DualSense layout: D-Pad upper-left, Left Stick lower-right of left half
    Box(modifier = modifier) {
        DpadControl(
            accentColor = accent,
            size = dpadSize,
            onDirectionChange = { mask -> controllerState.setDpadMask(mask) },
            modifier = Modifier.align(Alignment.TopStart),
        )

        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 8.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LabeledGamepadButton(
                label = "L3",
                accentColor = accent,
                onPressedChange = { controllerState.setButton(GamepadButtonBit.L3, it) },
                shape = RoundedCornerShape(12.dp),
                fontSize = 11.sp,
                modifier = Modifier.size(width = 38.dp, height = 30.dp),
            )
            VirtualJoystick(
                label = "L",
                accentColor = accent,
                size = stickSize,
                onMove = { x, y -> controllerState.setLeftStick(x, y) },
            )
        }
    }
}

@Composable
private fun CenterMenuCluster(
    mode: ControllerMode,
    accent: Color,
    controllerState: ControllerState,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LabeledGamepadButton(
                label = if (mode == ControllerMode.XBOX_360) "VIEW" else "CREATE",
                accentColor = NovaColors.TextSecondary,
                onPressedChange = { controllerState.setButton(GamepadButtonBit.BACK, it) },
                shape = RoundedCornerShape(12.dp),
                fontSize = 10.sp,
                modifier = Modifier.size(width = 58.dp, height = 32.dp),
            )
            LabeledGamepadButton(
                label = if (mode == ControllerMode.XBOX_360) "MENU" else "OPT",
                accentColor = NovaColors.TextSecondary,
                onPressedChange = { controllerState.setButton(GamepadButtonBit.START, it) },
                shape = RoundedCornerShape(12.dp),
                fontSize = 10.sp,
                modifier = Modifier.size(width = 58.dp, height = 32.dp),
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        LabeledGamepadButton(
            label = if (mode == ControllerMode.XBOX_360) "XBOX" else "PS",
            accentColor = accent,
            onPressedChange = { controllerState.setButton(GamepadButtonBit.GUIDE, it) },
            shape = CircleShape,
            fontSize = 12.sp,
            modifier = Modifier.size(54.dp),
        )
    }
}

@Composable
private fun RightCluster(
    mode: ControllerMode,
    controllerState: ControllerState,
    accent: Color,
    stickSize: Dp,
    faceSize: Dp,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        // Face diamond upper-right
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(faceSize * 2.7f),
        ) {
            if (mode == ControllerMode.XBOX_360) {
                LabeledGamepadButton(
                    label = "Y",
                    accentColor = NovaColors.FaceYellow,
                    onPressedChange = { controllerState.setButton(GamepadButtonBit.Y, it) },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .size(faceSize),
                )
                LabeledGamepadButton(
                    label = "X",
                    accentColor = NovaColors.FaceBlue,
                    onPressedChange = { controllerState.setButton(GamepadButtonBit.X, it) },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(faceSize),
                )
                LabeledGamepadButton(
                    label = "B",
                    accentColor = NovaColors.FaceRed,
                    onPressedChange = { controllerState.setButton(GamepadButtonBit.B, it) },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(faceSize),
                )
                LabeledGamepadButton(
                    label = "A",
                    accentColor = NovaColors.FaceGreen,
                    onPressedChange = { controllerState.setButton(GamepadButtonBit.A, it) },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .size(faceSize),
                )
            } else {
                GamepadButton(
                    accentColor = NovaColors.PsTriangle,
                    onPressedChange = { controllerState.setButton(GamepadButtonBit.Y, it) },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .size(faceSize),
                ) { pressed ->
                    PlayStationFaceSymbol(
                        faceShape = PsFaceShape.TRIANGLE,
                        color = if (pressed) Color.White else NovaColors.PsTriangle,
                    )
                }
                GamepadButton(
                    accentColor = NovaColors.PsSquare,
                    onPressedChange = { controllerState.setButton(GamepadButtonBit.X, it) },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(faceSize),
                ) { pressed ->
                    PlayStationFaceSymbol(
                        faceShape = PsFaceShape.SQUARE,
                        color = if (pressed) Color.White else NovaColors.PsSquare,
                    )
                }
                GamepadButton(
                    accentColor = NovaColors.PsCircle,
                    onPressedChange = { controllerState.setButton(GamepadButtonBit.B, it) },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(faceSize),
                ) { pressed ->
                    PlayStationFaceSymbol(
                        faceShape = PsFaceShape.CIRCLE,
                        color = if (pressed) Color.White else NovaColors.PsCircle,
                    )
                }
                GamepadButton(
                    accentColor = NovaColors.PsCross,
                    onPressedChange = { controllerState.setButton(GamepadButtonBit.A, it) },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .size(faceSize),
                ) { pressed ->
                    PlayStationFaceSymbol(
                        faceShape = PsFaceShape.CROSS,
                        color = if (pressed) Color.White else NovaColors.PsCross,
                    )
                }
            }
        }

        // Right Stick lower-left of right half (matches both Xbox and PS5 physical ergonomics)
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 8.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            VirtualJoystick(
                label = if (mode == ControllerMode.XBOX_360) "RS" else "R",
                accentColor = accent,
                size = stickSize,
                onMove = { x, y -> controllerState.setRightStick(x, y) },
            )
            LabeledGamepadButton(
                label = "R3",
                accentColor = accent,
                onPressedChange = { controllerState.setButton(GamepadButtonBit.R3, it) },
                shape = RoundedCornerShape(12.dp),
                fontSize = 11.sp,
                modifier = Modifier.size(width = 38.dp, height = 30.dp),
            )
        }
    }
}
