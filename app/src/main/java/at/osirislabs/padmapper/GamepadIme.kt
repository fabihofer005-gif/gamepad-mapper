package at.osirislabs.padmapper

import android.inputmethodservice.InputMethodService
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View

/**
 * Unsichtbare "Gamepad-Tastatur". Android leitet Stick-Bewegungen des Controllers
 * zuerst an die aktive Tastatur weiter – so kommen wir ohne USB-Debugging an die Sticks.
 */
class GamepadIme : InputMethodService() {

    override fun onCreateInputView(): View = View(this)

    override fun onEvaluateInputViewShown(): Boolean = false

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        val svc = MapperService.instance
        if (svc != null &&
            event.isFromSource(InputDevice.SOURCE_JOYSTICK) &&
            event.actionMasked == MotionEvent.ACTION_MOVE &&
            svc.onMotion(event)
        ) return true
        return super.onGenericMotionEvent(event)
    }
}
