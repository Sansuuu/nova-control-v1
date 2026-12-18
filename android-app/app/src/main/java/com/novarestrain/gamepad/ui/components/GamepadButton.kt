package com.novarestrain.gamepad.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novarestrain.gamepad.ui.haptics.rememberHapticController
import com.novarestrain.gamepad.ui.theme.NovaColors

/**
 * Multi-touch gamepad button tracking active pointer IDs independently
 * so simultaneous face buttons, shoulders, triggers, and thumbsticks work seamlessly.
 */
@Composable
fun GamepadButton(
    onPressedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    accentColor: Color = NovaColors.PsAccent,
    idleFillColor: Color = NovaColors.SurfaceElevated,
    content: @Composable BoxScope.(isPressed: Boolean) -> Unit,
) {
    val currentCallback by rememberUpdatedState(onPressedChange)
    val haptic = rememberHapticController()
    var isPressed by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            if (isPressed) {
                currentCallback(false)
            }
        }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                color = if (isPressed) accentColor.copy(alpha = 0.34f) else idleFillColor,
                shape = shape,
            )
            .border(
                width = if (isPressed) 2.dp else 1.5.dp,
                color = if (isPressed) accentColor else NovaColors.Border,
                shape = shape,
            )
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    val activePointers = mutableSetOf<PointerId>()
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        for (change in event.changes) {
                            if (!change.isConsumed && change.changedToDown()) {
                                activePointers.add(change.id)
                                change.consume()
                            } else if (change.id in activePointers) {
                                if (!change.pressed || change.changedToUpIgnoreConsumed()) {
                                    activePointers.remove(change.id)
                                }
                                change.consume()
                            }
                        }
                        val nextPressed = activePointers.isNotEmpty()
                        if (nextPressed != isPressed) {
                            isPressed = nextPressed
                            if (nextPressed) {
                                haptic.click()
                            }
                            currentCallback(nextPressed)
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        content(isPressed)
    }
}

@Composable
fun LabeledGamepadButton(
    label: String,
    accentColor: Color,
    onPressedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    fontSize: TextUnit = 16.sp,
) {
    GamepadButton(
        onPressedChange = onPressedChange,
        modifier = modifier,
        shape = shape,
        accentColor = accentColor,
    ) { pressed ->
        Text(
            text = label,
            color = if (pressed) Color.White else accentColor,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
        )
    }
}

enum class PsFaceShape {
    CROSS, CIRCLE, SQUARE, TRIANGLE
}

@Composable
fun PlayStationFaceSymbol(
    faceShape: PsFaceShape,
    color: Color,
    modifier: Modifier = Modifier,
    symbolSize: Dp = 22.dp,
) {
    Canvas(modifier = modifier.size(symbolSize)) {
        val stroke = 2.6.dp.toPx()
        val pad = stroke * 0.8f
        val left = pad
        val top = pad
        val right = size.width - pad
        val bottom = size.height - pad

        when (faceShape) {
            PsFaceShape.CROSS -> {
                drawLine(
                    color = color,
                    start = Offset(left, top),
                    end = Offset(right, bottom),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = color,
                    start = Offset(right, top),
                    end = Offset(left, bottom),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
            PsFaceShape.CIRCLE -> {
                drawCircle(
                    color = color,
                    radius = (right - left) / 2f,
                    center = Offset(size.width / 2f, size.height / 2f),
                    style = Stroke(width = stroke),
                )
            }
            PsFaceShape.SQUARE -> {
                drawRect(
                    color = color,
                    topLeft = Offset(left, top),
                    size = Size(right - left, bottom - top),
                    style = Stroke(width = stroke, join = StrokeJoin.Round),
                )
            }
            PsFaceShape.TRIANGLE -> {
                val path = Path().apply {
                    moveTo(size.width / 2f, top)
                    lineTo(right, bottom)
                    lineTo(left, bottom)
                    close()
                }
                drawPath(
                    path = path,
                    color = color,
                    style = Stroke(width = stroke, join = StrokeJoin.Round),
                )
            }
        }
    }
}
