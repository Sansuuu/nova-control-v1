package com.novarestrain.gamepad.protocol

import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ControllerProtocolTest {
    @Test
    fun packMatchesPythonLittleEndianSpec() {
        val state = ControllerState(ControllerMode.PLAYSTATION)
        state.setButton(GamepadButtonBit.A, true)
        state.setButton(GamepadButtonBit.RB, true)
        state.setButton(GamepadButtonBit.GUIDE, true)
        state.setDpadMask(GamepadButtonBit.DPAD_UP or GamepadButtonBit.DPAD_RIGHT)
        state.setLeftStick(-1.0f, 1.0f)
        state.setRightStick(0.5f, -0.5f)
        state.setLeftTrigger(0.78431374f) // ~200
        state.setRightTrigger(1.0f)

        val buf = ByteBuffer.allocate(ControllerProtocol.PACKET_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        val bytes = ControllerProtocol.packInto(state.snapshot(), seq = 42, buffer = buf)

        assertEquals(16, bytes.size)

        val reader = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(1, reader.get().toInt() and 0xFF) // mode
        val expectedButtons =
            GamepadButtonBit.A or GamepadButtonBit.RB or GamepadButtonBit.GUIDE or
                GamepadButtonBit.DPAD_UP or GamepadButtonBit.DPAD_RIGHT
        assertEquals(expectedButtons, reader.getInt())
        assertEquals((-32768).toShort(), reader.getShort()) // lx
        assertEquals(32767.toShort(), reader.getShort())    // ly
        assertEquals(16384.toShort(), reader.getShort())    // rx
        assertEquals((-16384).toShort(), reader.getShort()) // ry
        assertEquals(200, reader.get().toInt() and 0xFF)    // lt
        assertEquals(255, reader.get().toInt() and 0xFF)    // rt
        assertEquals(42, reader.get().toInt() and 0xFF)     // seq
    }

    @Test
    fun dpadMaskUpdateDoesNotClobberFaceButtons() {
        val state = ControllerState()
        state.setButton(GamepadButtonBit.A or GamepadButtonBit.LB, true)
        state.setDpadMask(GamepadButtonBit.DPAD_DOWN or GamepadButtonBit.DPAD_LEFT)

        val snap1 = state.snapshot()
        assertEquals(
            GamepadButtonBit.A or GamepadButtonBit.LB or
                GamepadButtonBit.DPAD_DOWN or GamepadButtonBit.DPAD_LEFT,
            snap1.buttons,
        )

        state.setDpadMask(0)
        val snap2 = state.snapshot()
        assertEquals(GamepadButtonBit.A or GamepadButtonBit.LB, snap2.buttons)
    }
}
