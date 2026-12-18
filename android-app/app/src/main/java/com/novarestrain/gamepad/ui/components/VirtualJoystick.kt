package com.novarestrain.gamepad.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.novarestrain.gamepad.ui.haptics.rememberHapticController
import com.novarestrain.gamepad.ui.theme.NovaColors
import kotlin.math.hypot

/**
 * Low-latency multi-touch thumbstick that tracks an independent pointer ID,
 * outputs normalized X/Y in [-1.0f, 1.0f] (+Y = Up, +X = Right),
 * and snaps cleanly back to (0f, 0f) on release.
 */
@Composable
fun VirtualJoystick(
    label: String,
    accentColor: Color,
    onMove: (x: Float, y: Float) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 152.dp,
) {
    val currentOnMove by rememberUpdatedState(onMove)
    val haptic = rememberHapticController()

    var normalizedOffset by remember { mutableStateOf(Offset.Zero) }
    var isActive by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            currentOnMove(0f, 0f)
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
                        val center = Offset(this.size.width / 2f, this.size.height / 2f)
                        val maxRadius = (minOf(this.size.width, this.size.height) / 2f) * 0.64f

                        if (activePointerId == null) {
                            val down = event.changes.firstOrNull { !it.isConsumed && it.changedToDown() }
                            if (down != null) {
                                activePointerId = down.id
                                down.consume()
                                isActive = true
                                haptic.tick()

                                val clamped = clampToCircle(down.position - center, maxRadius)
                                val normX = (clamped.x / maxRadius).coerceIn(-1f, 1f)
                                val normY = (-clamped.y / maxRadius).coerceIn(-1f, 1f)
                                normalizedOffset = Offset(normX, -normY)
                                currentOnMove(normX, normY)
                            }
                        } else {
                            val change = event.changes.firstOrNull { it.id == activePointerId }
                            if (change == null || !change.pressed || change.changedToUpIgnoreConsumed()) {
                                change?.consume()
                                activePointerId = null
                                isActive = false
                                normalizedOffset = Offset.Zero
                                currentOnMove(0f, 0f)
                            } else {
                                change.consume()
                                val clamped = clampToCircle(change.position - center, maxRadius)
                                val normX = (clamped.x / maxRadius).coerceIn(-1f, 1f)
                                val normY = (-clamped.y / maxRadius).coerceIn(-1f, 1f)
                                normalizedOffset = Offset(normX, -normY)
                                currentOnMove(normX, normY)
                            }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val outerRadius = (minOf(this.size.width, this.size.height) / 2f) - 4.dp.toPx()
            val travelRadius = outerRadius * 0.62f
            val knobRadius = outerRadius * 0.42f

            // Outer housing
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF1A2233), Color(0xFF0E131D)),
                    center = center,
                    radius = outerRadius,
                ),
                radius = outerRadius,
                center = center,
            )
            drawCircle(
                color = if (isActive) accentColor.copy(alpha = 0.85f) else NovaColors.Border,
                radius = outerRadius,
                center = center,
                style = Stroke(width = if (isActive) 2.5.dp.toPx() else 1.5.dp.toPx()),
            )

            // Subtle axis guides
            drawLine(
                color = NovaColors.Border.copy(alpha = 0.45f),
                start = Offset(center.x - outerRadius * 0.55f, center.y),
                end = Offset(center.x + outerRadius * 0.55f, center.y),
                strokeWidth = 1.dp.toPx(),
            )
            drawLine(
                color = NovaColors.Border.copy(alpha = 0.45f),
                start = Offset(center.x, center.y - outerRadius * 0.55f),
                end = Offset(center.x, center.y + outerRadius * 0.55f),
                strokeWidth = 1.dp.toPx(),
            )

            // Thumb cap position (screen Y is downward)
            val knobCenter = Offset(
                x = center.x + normalizedOffset.x * travelRadius,
                y = center.y + normalizedOffset.y * travelRadius,
            )

            if (isActive) {
                drawCircle(
                    color = accentColor.copy(alpha = 0.22f),
                    radius = knobRadius * 1.25f,
                    center = knobCenter,
                )
            }

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        if (isActive) Color(0xFF34415A) else Color(0xFF283246),
                        Color(0xFF161D2B),
                    ),
                    center = knobCenter - Offset(knobRadius * 0.2f, knobRadius * 0.2f),
                    radius = knobRadius * 1.2f,
                ),
                radius = knobRadius,
                center = knobCenter,
            )
            drawCircle(
                color = if (isActive) accentColor else Color(0xFF475572),
                radius = knobRadius,
                center = knobCenter,
                style = Stroke(width = 2.dp.toPx()),
            )

            // Inner grip ring
            drawCircle(
                color = Color(0xFF0E131D).copy(alpha = 0.65f),
                radius = knobRadius * 0.52f,
                center = knobCenter,
                style = Stroke(width = 1.5.dp.toPx()),
            )
        }
    }
}

private fun clampToCircle(delta: Offset, maxRadius: Float): Offset {
    if (maxRadius <= 0f) return Offset.Zero
    val dist = hypot(delta.x, delta.y)
    return if (dist <= maxRadius) {
        delta
    } else {
        val scale = maxRadius / dist
        Offset(delta.x * scale, delta.y * scale)
    }
}
