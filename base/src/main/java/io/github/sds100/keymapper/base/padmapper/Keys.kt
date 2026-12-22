package io.github.sds100.keymapper.base.padmapper

import android.view.InputDevice
import android.view.KeyEvent

object Keys {
    // Virtuelle Tasten für Stick-Richtungen (frei belegbar wie normale Tasten)
    const val LS_UP = 0x10001
    const val LS_DOWN = 0x10002
    const val LS_LEFT = 0x10003
    const val LS_RIGHT = 0x10004
    const val RS_UP = 0x10005
    const val RS_DOWN = 0x10006
    const val RS_LEFT = 0x10007
    const val RS_RIGHT = 0x10008

    val DPADS = setOf(
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
    )

    fun name(code: Int): String = when (code) {
        0 -> "?"
        KeyEvent.KEYCODE_BUTTON_A -> PadStyle.text("A")
        KeyEvent.KEYCODE_BUTTON_B -> PadStyle.text("B")
        KeyEvent.KEYCODE_BUTTON_X -> PadStyle.text("X")
        KeyEvent.KEYCODE_BUTTON_Y -> PadStyle.text("Y")
        KeyEvent.KEYCODE_BUTTON_L1 -> PadStyle.text("L1")
        KeyEvent.KEYCODE_BUTTON_R1 -> PadStyle.text("R1")
        KeyEvent.KEYCODE_BUTTON_L2 -> PadStyle.text("L2")
        KeyEvent.KEYCODE_BUTTON_R2 -> PadStyle.text("R2")
        KeyEvent.KEYCODE_BUTTON_THUMBL -> "L3"
        KeyEvent.KEYCODE_BUTTON_THUMBR -> "R3"
        KeyEvent.KEYCODE_BUTTON_START -> "Start"
        KeyEvent.KEYCODE_BUTTON_SELECT -> "Select"
        KeyEvent.KEYCODE_BUTTON_MODE -> "Home"
        KeyEvent.KEYCODE_DPAD_UP -> "↑"
        KeyEvent.KEYCODE_DPAD_DOWN -> "↓"
        KeyEvent.KEYCODE_DPAD_LEFT -> "←"
        KeyEvent.KEYCODE_DPAD_RIGHT -> "→"
        LS_UP -> "LS↑"
        LS_DOWN -> "LS↓"
        LS_LEFT -> "LS←"
        LS_RIGHT -> "LS→"
        RS_UP -> "RS↑"
        RS_DOWN -> "RS↓"
        RS_LEFT -> "RS←"
        RS_RIGHT -> "RS→"
        else -> KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_").removePrefix("BUTTON_")
    }

    /** Eigene Screenshot-/Teilen-Taste des Controllers (KEYCODE_SCREENSHOT = 318, ab Android 15) */
    fun isShot(e: KeyEvent): Boolean {
        if (e.keyCode != KeyEvent.KEYCODE_SYSRQ && e.keyCode != 318 && e.keyCode != KeyEvent.KEYCODE_MEDIA_RECORD) return false
        val dev = e.device ?: return false
        if (dev.isVirtual) return false
        if (dev.keyboardType != InputDevice.KEYBOARD_TYPE_ALPHABETIC) return true
        // Manche Controller melden diese Taste über ein eigenes "Tastatur"-Gerät desselben Herstellers.
        // Echte Tastaturen (Druck-Taste) behalten ihr normales Verhalten.
        return dev.vendorId != 0 && InputDevice.getDeviceIds().any { id ->
            val d = InputDevice.getDevice(id)
            d != null && d.vendorId == dev.vendorId && has(d.sources, InputDevice.SOURCE_GAMEPAD)
        }
    }

    private fun has(src: Int, flag: Int) = (src and flag) == flag

    /** Kommt die Taste von einem Controller (und nicht z. B. von der Lautstärke-Taste)? */
    fun isGamepad(e: KeyEvent): Boolean {
        if (KeyEvent.isGamepadButton(e.keyCode)) return true
        val src = e.source
        if (has(src, InputDevice.SOURCE_GAMEPAD) || has(src, InputDevice.SOURCE_JOYSTICK)) return true
        if (e.keyCode in DPADS) {
            val dev = e.device ?: return false
            return has(dev.sources, InputDevice.SOURCE_GAMEPAD) || has(dev.sources, InputDevice.SOURCE_JOYSTICK)
        }
        return false
    }
}
