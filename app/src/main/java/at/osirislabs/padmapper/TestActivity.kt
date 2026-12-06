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
            add(label("Tipp-Test", 18f, bold = true), 28)
            add(label(
                "PadMapper probiert gleich mehrere Arten zu tippen aus (ca. 8 s). Zum Schluss wischt es von oben nach unten – geht dabei die Benachrichtigungsleiste auf, bitte merken. Nicht berühren, nur zuschauen.",
                13f, Ui.SUB,
            ), 4)
            tapResult = label("", 14f)
            add(btn("Tipp-Test starten", primary = true) { startTapTest() }, 10)
            target = TargetView()
            add(target, 10)
            add(tapResult, 10)
            add(btn("Schließen") { finish() }, 24)
        }
    }

    private lateinit var tapResult: TextView
    private lateinit var target: TargetView
    private val log = StringBuilder()

    private fun startTapTest() {
        val svc = MapperService.instance
        if (svc == null) {
            tapResult.text = "Bedienungshilfe ist nicht aktiv."
            return
        }
        log.clear()
        tapResult.text = "Gleich geht's los – nicht berühren …"
        val myDisplay = if (android.os.Build.VERSION.SDK_INT >= 30) display?.displayId ?: 0 else 0
        val dm = resources.displayMetrics
        log.append("Diese App läuft auf Display $myDisplay (${dm.widthPixels}×${dm.heightPixels})\n")
            .append(svc.displayInfo()).append("\n\n")
        val names = listOf(
            "1) Kurzer Tipp (Standard)",
            "2) Kurzer Tipp auf Display $myDisplay",
            "3) Fortlaufend (PadMapper)",
            "4) Wischen von oben (Benachrichtigungen sollten aufgehen)",
        )
        fun run(i: Int) {
            if (i >= names.size) {
                tapResult.text = log
                return
            }
            target.reset()
            val loc = IntArray(2)
            target.getLocationOnScreen(loc)
            val cx = loc[0] + target.width / 2f
            val cy = loc[1] + target.height / 2f
            var androidMsg = "–"
            when (i) {
                0 -> svc.testSimple(cx, cy, 60) { androidMsg = it }
                1 -> svc.testGesture(cx, cy, cx, cy, 60, myDisplay) { androidMsg = it }
                2 -> svc.testTap(cx, cy, 600)
                else -> svc.testGesture(cx, 5f, cx, dm.heightPixels * 0.6f, 300, myDisplay) { androidMsg = it }
            }
            target.postDelayed({
                log.append(names[i]).append(": ")
                if (i < 3) log.append(target.summary()) else log.append("hat sich die Leiste geöffnet?")
                log.append("  [").append(androidMsg).append("]  Ziel ${cx.toInt()},${cy.toInt()}\n\n")
                tapResult.text = log
                run(i + 1)
            }, 1800)
        }
        target.postDelayed({ run(0) }, 800)
    }

    @android.annotation.SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    private inner class TargetView : android.view.View(this@TestActivity) {
        private var downAt = 0L
        private var events = mutableListOf<String>()
        private var moves = 0
        private var dur = 0L

        init {
            background = rounded(Ui.ACC, dp(16).toFloat())
            minimumHeight = dp(160)
        }

        fun reset() {
            events.clear(); moves = 0; dur = 0
            background = rounded(Ui.ACC, dp(16).toFloat())
        }

        fun summary(): String =
            if (events.isEmpty()) "❌ nichts angekommen"
            else "Angekommen: ${events.joinToString(" → ")}" + (if (moves > 0) " ($moves× Bewegung)" else "") +
                "\nGehalten: $dur ms" +
                (if (events.lastOrNull() == "ABGEBROCHEN") "\n⚠️ Wurde abgebrochen statt losgelassen" else "")

        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downAt = e.eventTime
                    events.add("DRAUF bei ${e.rawX.toInt()}, ${e.rawY.toInt()}")
                    background = rounded(Ui.OK, dp(16).toFloat())
                }
                MotionEvent.ACTION_MOVE -> moves++
                MotionEvent.ACTION_UP -> {
                    dur = e.eventTime - downAt
                    events.add("LOS")
                    background = rounded(Ui.ACC, dp(16).toFloat())
                }
                MotionEvent.ACTION_CANCEL -> {
                    dur = e.eventTime - downAt
                    events.add("ABGEBROCHEN")
                    background = rounded(Ui.WARN, dp(16).toFloat())
                }
            }
            return true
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
