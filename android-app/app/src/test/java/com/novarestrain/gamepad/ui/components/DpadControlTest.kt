package com.novarestrain.gamepad.ui.components

import com.novarestrain.gamepad.protocol.GamepadButtonBit
import org.junit.Assert.assertEquals
import org.junit.Test

class DpadControlTest {
    @Test
    fun deadzoneReturnsZero() {
        assertEquals(0, computeDpadMask(2f, -3f, deadzone = 10f))
    }

    @Test
    fun cardinalAndDiagonalDirectionsMatchMask() {
        assertEquals(GamepadButtonBit.DPAD_RIGHT, computeDpadMask(50f, 0f, 5f))
        assertEquals(GamepadButtonBit.DPAD_UP, computeDpadMask(0f, -50f, 5f))
        assertEquals(GamepadButtonBit.DPAD_LEFT, computeDpadMask(-50f, 0f, 5f))
        assertEquals(GamepadButtonBit.DPAD_DOWN, computeDpadMask(0f, 50f, 5f))

        assertEquals(
            GamepadButtonBit.DPAD_UP or GamepadButtonBit.DPAD_RIGHT,
            computeDpadMask(50f, -50f, 5f),
        )
        assertEquals(
            GamepadButtonBit.DPAD_DOWN or GamepadButtonBit.DPAD_LEFT,
            computeDpadMask(-50f, 50f, 5f),
        )
    }
}
