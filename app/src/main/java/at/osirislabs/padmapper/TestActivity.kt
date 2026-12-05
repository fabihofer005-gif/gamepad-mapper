package at.osirislabs.padmapper

import android.app.Activity
import android.graphics.Typeface
import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.widget.TextView

/** Zeigt, was Android von deinem Controller sieht – z. B. ob die Paddles eigene Tasten senden. */
class TestActivity : Activity() {

    private lateinit var keyText: TextView
    private lateinit var devText: TextView
    private lateinit var axisText: TextView
    private val history = ArrayDeque<String>()

    private val axes = listOf(
        "L-Stick X" to MotionEvent.AXIS_X,
        "L-Stick Y" to MotionEvent.AXIS_Y,
        "Z" to MotionEvent.AXIS_Z,
        "RZ" to MotionEvent.AXIS_RZ,
        "RX" to MotionEvent.AXIS_RX,
        "RY" to MotionEvent.AXIS_RY,
        "LT" to MotionEvent.AXIS_LTRIGGER,
        "RT" to MotionEvent.AXIS_RTRIGGER,
        "Bremse" to MotionEvent.AXIS_BRAKE,
        "Gas" to MotionEvent.AXIS_GAS,
        "Kreuz X" to MotionEvent.AXIS_HAT_X,
        "Kreuz Y" to MotionEvent.AXIS_HAT_Y,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setPage("Tastentest") {
            add(label(
                "Drücke Tasten oder bewege die Sticks. Hier siehst du, wie Android deinen Controller erkennt. " +
                    "Zeigt ein Paddle hier einen eigenen Namen, kannst du es direkt belegen.",
                14f, Ui.SUB,
            ), 4)
            keyText = label("–", 30f, bold = true)
            add(keyText, 20)
            devText = label("", 13f, Ui.SUB)
            add(devText, 4)
            axisText = label("", 14f)
            axisText.typeface = Typeface.MONOSPACE
            add(axisText, 16)
            add(btn("Schließen") { finish() }, 24)
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (Keys.isGamepad(event)) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                history.addFirst("${Keys.name(event.keyCode)} (${event.keyCode})")
                while (history.size > 6) history.removeLast()
                keyText.text = history.first()
                devText.text = (event.device?.name ?: "") + "\nZuletzt: " + history.joinToString("  ·  ")
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (ev.isFromSource(InputDevice.SOURCE_JOYSTICK)) {
            axisText.text = axes.joinToString("\n") { (n, a) -> "%-10s %+.2f".format(n, ev.getAxisValue(a)) }
            return true
        }
        return super.dispatchGenericMotionEvent(ev)
    }
}
