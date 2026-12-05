package at.osirislabs.padmapper

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.hypot

class StickActivity : Activity() {

    private lateinit var s: StickSettings
    private var right = false
    private lateinit var curveView: CurveView
    private lateinit var chips: LinearLayout
    private lateinit var expoBox: LinearLayout
    private lateinit var customHint: TextView
    private lateinit var aimBtn: TextView
    private lateinit var liveText: TextView
    private var learningAim = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ProfileStore.init(this)
        val p = ProfileStore.profiles.getOrNull(intent.getIntExtra("idx", -1))
        if (p == null) {
            finish()
            return
        }
        right = intent.getStringExtra("side") == "R"
        s = if (right) p.right else p.left
        build(p)
    }

    private fun build(p: Profile) = setPage(if (right) "Rechter Stick" else "Linker Stick") {
        add(label(p.name, 13f, Ui.SUB), 2)

        add(label("Kurve", 18f, bold = true), 20)
        chips = row()
        add(chips, 8)
        curveView = CurveView(this@StickActivity, s)
        add(curveView, 10)
        liveText = label("Bewege den Stick, um die Kurve live zu sehen.", 13f, Ui.SUB)
        add(liveText, 6)
        customHint = label("Ziehe die drei Punkte nach oben oder unten.", 13f, Ui.SUB)
        add(customHint, 4)
        expoBox = column()
        expoBox.add(slider("Kurvenstärke", 1f, 4f, s.expo, ::fmtX) { s.expo = it; curveView.invalidate() })
        add(expoBox)
        refreshCurve()

        add(label("Empfindlichkeit", 18f, bold = true), 24)
        add(slider("Sensi waagrecht (X)", 0.1f, 3f, s.sensX, ::fmtX) { s.sensX = it })
        add(slider("Sensi senkrecht (Y)", 0.1f, 3f, s.sensY, ::fmtX) { s.sensY = it })
        add(slider("Kamera-Tempo", 0.2f, 3f, s.speed, ::fmtX) { s.speed = it })
        add(label("Kamera-Tempo gilt nur, wenn der Stick einen Kamera-Bereich steuert.", 12f, Ui.SUB), 2)
        add(slider("Deadzone innen", 0f, 0.4f, s.dzIn, ::fmtPct) { s.dzIn = it; curveView.invalidate() })
        add(slider("Deadzone außen", 0.6f, 1f, s.dzOut, ::fmtPct) { s.dzOut = it; curveView.invalidate() })
        add(toggle("X-Achse umkehren", s.invX) { s.invX = it }, 8)
        add(toggle("Y-Achse umkehren", s.invY) { s.invY = it })

        add(label("Beschleunigung", 18f, bold = true), 24)
        add(label("Hältst du den Stick am Rand, wird die Drehung mit der Zeit schneller.", 13f, Ui.SUB), 4)
        add(toggle("Beschleunigung an", s.accel) { s.accel = it }, 4)
        add(slider("Endtempo", 1f, 4f, s.accelMax, ::fmtX) { s.accelMax = it })
        add(slider("Zeit bis Endtempo", 0.1f, 2f, s.accelTime, ::fmtSec) { s.accelTime = it })

        add(label("Zielen", 18f, bold = true), 24)
        add(label("Solange die Zielen-Taste gehalten wird, gilt eine eigene (meist langsamere) Sensi.", 13f, Ui.SUB), 4)
        aimBtn = btn(aimText()) {
            learningAim = true
            aimBtn.text = "Drücke jetzt die Taste am Controller …"
        }
        add(aimBtn, 8)
        add(btn("Zielen-Taste entfernen") {
            s.aimKey = 0
            learningAim = false
            aimBtn.text = aimText()
            ProfileStore.save()
        }, 8)
        add(slider("Zielen-Sensi", 0.1f, 1f, s.aimSens, ::fmtPct) { s.aimSens = it })
    }

    private fun aimText() = "Zielen-Taste: " + (if (s.aimKey == 0) "keine" else Keys.name(s.aimKey)) + " – ändern"

    private fun refreshCurve() {
        chips.removeAllViews()
        val opts = listOf(
            CurveType.LINEAR to "Linear",
            CurveType.EXPO to "Exponentiell",
            CurveType.SCURVE to "S-Kurve",
            CurveType.CUSTOM to "Eigene",
        )
        for ((type, name) in opts) {
            chips.addInline(chip(name, active = s.curve == type) {
                s.curve = type
                ProfileStore.save()
                refreshCurve()
            }, 6)
        }
        expoBox.visibility = if (s.curve == CurveType.EXPO || s.curve == CurveType.SCURVE) View.VISIBLE else View.GONE
        customHint.visibility = if (s.curve == CurveType.CUSTOM) View.VISIBLE else View.GONE
        curveView.invalidate()
    }

    private fun learnAim(code: Int) {
        s.aimKey = code
        learningAim = false
        aimBtn.text = aimText()
        ProfileStore.save()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (learningAim && Keys.isGamepad(event)) {
            if (event.action == KeyEvent.ACTION_DOWN) learnAim(event.keyCode)
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (ev.isFromSource(InputDevice.SOURCE_JOYSTICK) && ::curveView.isInitialized) {
            if (learningAim) {
                val lt = maxOf(ev.getAxisValue(MotionEvent.AXIS_LTRIGGER), ev.getAxisValue(MotionEvent.AXIS_BRAKE))
                val rt = maxOf(ev.getAxisValue(MotionEvent.AXIS_RTRIGGER), ev.getAxisValue(MotionEvent.AXIS_GAS))
                if (lt > 0.6f) learnAim(KeyEvent.KEYCODE_BUTTON_L2) else if (rt > 0.6f) learnAim(KeyEvent.KEYCODE_BUTTON_R2)
            }
            val x: Float
            val y: Float
            if (right) {
                val useZ = ev.device == null || ev.device.getMotionRange(MotionEvent.AXIS_Z, ev.source) != null
                x = ev.getAxisValue(if (useZ) MotionEvent.AXIS_Z else MotionEvent.AXIS_RX)
                y = ev.getAxisValue(if (useZ) MotionEvent.AXIS_RZ else MotionEvent.AXIS_RY)
            } else {
                x = ev.getAxisValue(MotionEvent.AXIS_X)
                y = ev.getAxisValue(MotionEvent.AXIS_Y)
            }
            val m = hypot(x, y).coerceAtMost(1f)
            curveView.live = m
            liveText.text = "Stick: ${fmtPct(m)}  →  Ausgabe: ${fmtPct(s.outMag(m))}"
            curveView.invalidate()
            return true
        }
        return super.dispatchGenericMotionEvent(ev)
    }
}

/** Zeichnet die Stick-Kurve. Bei "Eigene" lassen sich drei Punkte ziehen. */
@SuppressLint("ViewConstructor")
class CurveView(ctx: Context, private val s: StickSettings) : View(ctx) {
    var live = -1f
    private val dens = resources.displayMetrics.density
    private val pad = 14 * dens
    private var dragIdx = -1

    private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.CARD }
    private val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF2A2E37.toInt(); strokeWidth = 1 * dens; style = Paint.Style.STROKE
    }
    private val diag = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF4A505C.toInt(); strokeWidth = 1.5f * dens; style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(8 * dens, 6 * dens), 0f)
    }
    private val dead = Paint().apply { color = 0x22FFB020 }
    private val curve = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ui.ACC; strokeWidth = 3.5f * dens; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val handle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.ACC }
    private val path = Path()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, (w * 0.62f).toInt())
    }

    private fun px(n: Float) = pad + n * (width - 2 * pad)
    private fun py(v: Float) = height - pad - v * (height - 2 * pad)
    private fun handleX(k: Int) = s.dzIn + (s.dzOut - s.dzIn) * (k + 1) / 4f

    override fun onDraw(c: Canvas) {
        c.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), 14 * dens, 14 * dens, bg)
        for (i in 1..3) {
            val f = i / 4f
            c.drawLine(px(f), py(0f), px(f), py(1f), grid)
            c.drawLine(px(0f), py(f), px(1f), py(f), grid)
        }
        c.drawRect(px(0f), py(1f), px(s.dzIn), py(0f), dead)
        c.drawRect(px(s.dzOut), py(1f), px(1f), py(0f), dead)
        c.drawLine(px(0f), py(0f), px(1f), py(1f), diag)

        path.reset()
        for (i in 0..120) {
            val m = i / 120f
            val x = px(m)
            val y = py(s.outMag(m))
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        c.drawPath(path, curve)

        if (s.curve == CurveType.CUSTOM) {
            for (k in 0..2) c.drawCircle(px(handleX(k)), py(s.custom[k]), 9 * dens, handle)
        }
        if (live >= 0f) c.drawCircle(px(live), py(s.outMag(live)), 7 * dens, dot)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (s.curve != CurveType.CUSTOM) return false
        parent?.requestDisallowInterceptTouchEvent(true)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragIdx = (0..2).minByOrNull { abs(px(handleX(it)) - e.x) } ?: -1
            }
            MotionEvent.ACTION_MOVE -> if (dragIdx >= 0) {
                val v = ((height - pad - e.y) / (height - 2 * pad)).coerceIn(0f, 1f)
                s.custom[dragIdx] = v
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragIdx = -1
                ProfileStore.save()
            }
        }
        return true
    }
}
