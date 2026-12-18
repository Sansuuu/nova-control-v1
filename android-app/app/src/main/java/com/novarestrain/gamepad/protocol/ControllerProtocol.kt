package com.novarestrain.gamepad.protocol

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Shared 16-byte little-endian binary UDP protocol matching pc-server/protocol.py.
 *
 * Offset  Size  Type    Field
 * 0       1     uint8   mode     (0 = Xbox 360, 1 = PlayStation)
 * 1       4     uint32  buttons  (bitmask)
 * 5       2     int16   lx       (-32768..32767)
 * 7       2     int16   ly       (-32768..32767)
 * 9       2     int16   rx       (-32768..32767)
 * 11      2     int16   ry       (-32768..32767)
 * 13      1     uint8   lt       (0..255)
 * 14      1     uint8   rt       (0..255)
 * 15      1     uint8   seq      (0..255)
 */
object ControllerProtocol {
    const val DEFAULT_PORT = 5555
    const val PACKET_SIZE = 16

    fun floatToInt16(value: Float): Short {
        val clamped = value.coerceIn(-1.0f, 1.0f)
        val scaled = if (clamped >= 0.0f) {
            (clamped * 32767f).roundToInt()
        } else {
            (clamped * 32768f).roundToInt()
        }
        return scaled.coerceIn(-32768, 32767).toShort()
    }

    fun floatToUint8(value: Float): Int {
        return (value.coerceIn(0.0f, 1.0f) * 255f).roundToInt().coerceIn(0, 255)
    }

    fun packInto(snapshot: ControllerSnapshot, seq: Int, buffer: ByteBuffer): ByteArray {
        buffer.clear()
        buffer.order(ByteOrder.LITTLE_ENDIAN)
        buffer.put((snapshot.mode.id and 0xFF).toByte())
        buffer.putInt(snapshot.buttons)
        buffer.putShort(snapshot.lx)
        buffer.putShort(snapshot.ly)
        buffer.putShort(snapshot.rx)
        buffer.putShort(snapshot.ry)
        buffer.put((snapshot.lt and 0xFF).toByte())
        buffer.put((snapshot.rt and 0xFF).toByte())
        buffer.put((seq and 0xFF).toByte())
        return buffer.array()
    }
}

enum class ControllerMode(val id: Int, val label: String) {
    XBOX_360(0, "Xbox 360"),
    PLAYSTATION(1, "PS5 DualSense");

    companion object {
        fun fromId(id: Int): ControllerMode =
            entries.firstOrNull { it.id == id } ?: XBOX_360
    }
}

object GamepadButtonBit {
    const val A = 1 shl 0           // Cross
    const val B = 1 shl 1           // Circle
    const val X = 1 shl 2           // Square
    const val Y = 1 shl 3           // Triangle
    const val LB = 1 shl 4          // L1
    const val RB = 1 shl 5          // R1
    const val L3 = 1 shl 6
    const val R3 = 1 shl 7
    const val START = 1 shl 8       // Menu / Options
    const val BACK = 1 shl 9        // View / Share / Create
    const val GUIDE = 1 shl 10      // Xbox / PS
    const val DPAD_UP = 1 shl 11
    const val DPAD_DOWN = 1 shl 12
    const val DPAD_LEFT = 1 shl 13
    const val DPAD_RIGHT = 1 shl 14

    const val DPAD_MASK = DPAD_UP or DPAD_DOWN or DPAD_LEFT or DPAD_RIGHT
}

data class ControllerSnapshot(
    val mode: ControllerMode = ControllerMode.XBOX_360,
    val buttons: Int = 0,
    val lx: Short = 0,
    val ly: Short = 0,
    val rx: Short = 0,
    val ry: Short = 0,
    val lt: Int = 0,
    val rt: Int = 0,
)

/**
 * Thread-safe controller state holder updated from multi-touch UI pointers
 * and sampled at 60Hz by the UDP network loop.
 */
class ControllerState(initialMode: ControllerMode = ControllerMode.XBOX_360) {
    private val lock = Any()
    private var mode: ControllerMode = initialMode
    private var buttons: Int = 0
    private var lx: Short = 0
    private var ly: Short = 0
    private var rx: Short = 0
    private var ry: Short = 0
    private var lt: Int = 0
    private var rt: Int = 0

    fun setMode(newMode: ControllerMode) {
        synchronized(lock) {
            mode = newMode
        }
    }

    fun getMode(): ControllerMode = synchronized(lock) { mode }

    fun setButton(bitMask: Int, pressed: Boolean) {
        synchronized(lock) {
            buttons = if (pressed) {
                buttons or bitMask
            } else {
                buttons and bitMask.inv()
            }
        }
    }

    fun setDpadMask(dpadMask: Int) {
        synchronized(lock) {
            buttons = (buttons and GamepadButtonBit.DPAD_MASK.inv()) or
                (dpadMask and GamepadButtonBit.DPAD_MASK)
        }
    }

    fun setLeftStick(x: Float, y: Float) {
        synchronized(lock) {
            lx = ControllerProtocol.floatToInt16(x)
            ly = ControllerProtocol.floatToInt16(y)
        }
    }

    fun setRightStick(x: Float, y: Float) {
        synchronized(lock) {
            rx = ControllerProtocol.floatToInt16(x)
            ry = ControllerProtocol.floatToInt16(y)
        }
    }

    fun setLeftTrigger(value: Float) {
        synchronized(lock) {
            lt = ControllerProtocol.floatToUint8(value)
        }
    }

    fun setRightTrigger(value: Float) {
        synchronized(lock) {
            rt = ControllerProtocol.floatToUint8(value)
        }
    }

    fun resetInputs() {
        synchronized(lock) {
            buttons = 0
            lx = 0
            ly = 0
            rx = 0
            ry = 0
            lt = 0
            rt = 0
        }
    }

    fun snapshot(): ControllerSnapshot = synchronized(lock) {
        ControllerSnapshot(
            mode = mode,
            buttons = buttons,
            lx = lx,
            ly = ly,
            rx = rx,
            ry = ry,
            lt = lt,
            rt = rt,
        )
    }
}
