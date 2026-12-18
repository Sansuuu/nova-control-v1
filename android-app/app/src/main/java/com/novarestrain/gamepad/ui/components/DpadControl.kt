package com.novarestrain.gamepad.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.novarestrain.gamepad.protocol.GamepadButtonBit
import com.novarestrain.gamepad.ui.haptics.rememberHapticController
import com.novarestrain.gamepad.ui.theme.NovaColors
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Multi-touch 8-way D-Pad supporting cardinal and diagonal presses.
 * Emits bitwise OR of GamepadButtonBit.DPAD_* flags.
 */
@Composable
fun DpadControl(
    accentColor: Color,
    onDirectionChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 142.dp,
) {
    val currentCallback by rememberUpdatedState(onDirectionChange)
    val haptic = rememberHapticController()
    var activeMask by remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        onDispose {
            if (activeMask != 0) {
                currentCallback(0)
            }
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var activePointerId: PointerId? = null
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val cx = this.size.width / 2f
                        val cy = this.size.height / 2f
                        val deadzone = minOf(cx, cy) * 0.16f

                        fun updateFromPosition(pos: Offset) {
                            val nextMask = computeDpadMask(pos.x - cx, pos.y - cy, deadzone)
                            if (nextMask != activeMask) {
                                activeMask = nextMask
                                if (nextMask != 0) {
                                    haptic.tick()
                                }
                                currentCallback(nextMask)
                            }
                        }

                        if (activePointerId == null) {
                            val down = event.changes.firstOrNull { !it.isConsumed && it.changedToDown() }
                            if (down != null) {
                                activePointerId = down.id
                                down.consume()
                                updateFromPosition(down.position)
                            }
                        } else {
                            val change = event.changes.firstOrNull { it.id == activePointerId }
                            if (change == null || !change.pressed || change.changedToUpIgnoreConsumed()) {
                                change?.consume()
                                activePointerId = null
                                if (activeMask != 0) {
                                    activeMask = 0
                                    currentCallback(0)
                                }
                            } else {
                                change.consume()
                                updateFromPosition(change.position)
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val w = this.size.width
            val h = this.size.height
            val armThickness = w * 0.34f
            val armHalf = armThickness / 2f
            val pad = 4.dp.toPx()
            val radius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
            val cx = w / 2f
            val cy = h / 2f

            // Background disc
            drawCircle(
                color = Color(0xFF0E131D),
                radius = (minOf(w, h) / 2f) - 2.dp.toPx(),
                center = Offset(cx, cy),
            )
            drawCircle(
                color = NovaColors.Border.copy(alpha = 0.7f),
                radius = (minOf(w, h) / 2f) - 2.dp.toPx(),
                center = Offset(cx, cy),
                style = Stroke(width = 1.2.dp.toPx()),
            )

            // Cross base arms
            drawRoundRect(
                color = NovaColors.SurfaceElevated,
                topLeft = Offset(cx - armHalf, pad),
                size = Size(armThickness, h - pad * 2),
                cornerRadius = radius,
            )
            drawRoundRect(
                color = NovaColors.SurfaceElevated,
                topLeft = Offset(pad, cy - armHalf),
                size = Size(w - pad * 2, armThickness),
                cornerRadius = radius,
            )

            // Directional active highlights
            val up = (activeMask and GamepadButtonBit.DPAD_UP) != 0
            val down = (activeMask and GamepadButtonBit.DPAD_DOWN) != 0
            val left = (activeMask and GamepadButtonBit.DPAD_LEFT) != 0
            val right = (activeMask and GamepadButtonBit.DPAD_RIGHT) != 0

            val armLen = (h / 2f) - armHalf - pad
            if (up) {
                drawRoundRect(
                    color = accentColor.copy(alpha = 0.38f),
                    topLeft = Offset(cx - armHalf, pad),
                    size = Size(armThickness, armLen),
                    cornerRadius = radius,
                )
            }
            if (down) {
                drawRoundRect(
                    color = accentColor.copy(alpha = 0.38f),
                    topLeft = Offset(cx - armHalf, cy + armHalf),
                    size = Size(armThickness, armLen),
                    cornerRadius = radius,
                )
            }
            if (left) {
                drawRoundRect(
                    color = accentColor.copy(alpha = 0.38f),
                    topLeft = Offset(pad, cy - armHalf),
                    size = Size(armLen, armThickness),
                    cornerRadius = radius,
                )
            }
            if (right) {
                drawRoundRect(
                    color = accentColor.copy(alpha = 0.38f),
                    topLeft = Offset(cx + armHalf, cy - armHalf),
                    size = Size(armLen, armThickness),
                    cornerRadius = radius,
                )
            }

            // Direction chevrons
            val arrowSize = 6.dp.toPx()
            drawArrow(Offset(cx, pad + 14.dp.toPx()), 0f, arrowSize, if (up) accentColor else NovaColors.TextSecondary)
            drawArrow(Offset(cx, h - pad - 14.dp.toPx()), 180f, arrowSize, if (down) accentColor else NovaColors.TextSecondary)
            drawArrow(Offset(pad + 14.dp.toPx(), cy), -90f, arrowSize, if (left) accentColor else NovaColors.TextSecondary)
            drawArrow(Offset(w - pad - 14.dp.toPx(), cy), 90f, arrowSize, if (right) accentColor else NovaColors.TextSecondary)

            // Center pivot dimple
            drawCircle(
                color = Color(0xFF101520),
                radius = armThickness * 0.28f,
                center = Offset(cx, cy),
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawArrow(
    tip: Offset,
    rotationDeg: Float,
    size: Float,
    color: Color,
) {
    val path = Path().apply {
        when (rotationDeg) {
            0f -> {
                moveTo(tip.x, tip.y - size * 0.6f)
                lineTo(tip.x + size * 0.8f, tip.y + size * 0.6f)
                lineTo(tip.x - size * 0.8f, tip.y + size * 0.6f)
            }
            180f -> {
                moveTo(tip.x, tip.y + size * 0.6f)
                lineTo(tip.x + size * 0.8f, tip.y - size * 0.6f)
                lineTo(tip.x - size * 0.8f, tip.y - size * 0.6f)
            }
            -90f -> {
                moveTo(tip.x - size * 0.6f, tip.y)
                lineTo(tip.x + size * 0.6f, tip.y - size * 0.8f)
                lineTo(tip.x + size * 0.6f, tip.y + size * 0.8f)
            }
            else -> {
                moveTo(tip.x + size * 0.6f, tip.y)
                lineTo(tip.x - size * 0.6f, tip.y - size * 0.8f)
                lineTo(tip.x - size * 0.6f, tip.y + size * 0.8f)
            }
        }
        close()
    }
    drawPath(path = path, color = color)
}

internal fun computeDpadMask(dx: Float, dy: Float, deadzone: Float): Int {
    if (hypot(dx, dy) < deadzone) return 0
    val angle = Math.toDegrees(atan2(-dy.toDouble(), dx.toDouble()))
    return when {
        angle >= -22.5 && angle < 22.5 -> GamepadButtonBit.DPAD_RIGHT
        angle >= 22.5 && angle < 67.5 -> GamepadButtonBit.DPAD_UP or GamepadButtonBit.DPAD_RIGHT
        angle >= 67.5 && angle < 112.5 -> GamepadButtonBit.DPAD_UP
        angle >= 112.5 && angle < 157.5 -> GamepadButtonBit.DPAD_UP or GamepadButtonBit.DPAD_LEFT
        angle >= 157.5 || angle < -157.5 -> GamepadButtonBit.DPAD_LEFT
        angle >= -157.5 && angle < -112.5 -> GamepadButtonBit.DPAD_DOWN or GamepadButtonBit.DPAD_LEFT
        angle >= -112.5 && angle < -67.5 -> GamepadButtonBit.DPAD_DOWN
        else -> GamepadButtonBit.DPAD_DOWN or GamepadButtonBit.DPAD_RIGHT
    }
}
