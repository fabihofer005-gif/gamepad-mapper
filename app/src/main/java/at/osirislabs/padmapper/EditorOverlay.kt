package at.osirislabs.padmapper

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.hypot

/** Bearbeitungsmodus über dem Spiel: Kreise platzieren, Tasten anlernen. */
class EditorOverlay(
    private val svc: MapperService,
    private val profile: Profile,
    private val onDone: () -> Unit,
) {
    var learning = false
        private set
    private var selected: Element? = null

    private val root = FrameLayout(svc)
    private val board = Board()
    private val panel = svc.column()
    private val title = svc.label("", 14f)
    private val actions = svc.row()

    init {
        root.setBackgroundColor(0x55000000)
        root.addView(board, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        val bar = svc.row().apply {
            background = rounded(0xEE1C1F26.toInt(), svc.dp(18).toFloat())
            setPadding(svc.dp(8), svc.dp(6), svc.dp(8), svc.dp(6))
        }
        bar.addInline(svc.chip("+ Taste") { addElement(ElemType.BUTTON) }, 6)
        bar.addInline(svc.chip("+ Joystick") { addElement(ElemType.JOYSTICK) }, 6)
        bar.addInline(svc.chip("+ Kamera") { addElement(ElemType.CAMERA) }, 6)
        bar.addInline(svc.chip("Fertig", active = true) { onDone() }, 0)
        root.addView(
            bar,
            FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
                .apply { topMargin = svc.dp(10) },
        )

        panel.background = rounded(0xEE1C1F26.toInt(), svc.dp(18).toFloat())
        panel.setPadding(svc.dp(14), svc.dp(10), svc.dp(14), svc.dp(10))
        panel.add(title)
        val hs = HorizontalScrollView(svc)
        hs.isHorizontalScrollBarEnabled = false
        hs.addView(actions)
        panel.add(hs, 8)
        root.addView(
            panel,
            FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
                .apply { bottomMargin = svc.dp(12) },
        )
        rebuildPanel()
    }

    fun show(wm: WindowManager) {
        val lp = WindowManager.LayoutParams(
            MATCH_PARENT, MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        )
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        wm.addView(root, lp)
    }

    fun dismiss(wm: WindowManager) {
        try {
            wm.removeView(root)
        } catch (_: Exception) {
        }
    }

    fun refresh() = board.invalidate()

    fun onLearn(code: Int) {
        selected?.key = code
        learning = false
        rebuildPanel()
        board.invalidate()
    }

    private fun addElement(type: ElemType) {
        val e = when (type) {
            ElemType.BUTTON -> Element(type = type, x = 0.5f, y = 0.5f, size = 0.10f)
            ElemType.JOYSTICK -> Element(type = type, x = 0.2f, y = 0.65f, size = 0.15f, src = StickSrc.LEFT)
            ElemType.CAMERA -> Element(type = type, x = 0.7f, y = 0.45f, w = 0.45f, h = 0.6f, src = StickSrc.RIGHT)
        }
        profile.elements.add(e)
        select(e)
        if (type == ElemType.BUTTON) startLearn()
    }

    private fun select(e: Element?) {
        selected = e
        learning = false
        rebuildPanel()
        board.invalidate()
    }

    private fun startLearn() {
        learning = true
        rebuildPanel()
    }

    private fun act(label: String, onClick: () -> Unit) {
        actions.addInline(svc.chip(label) { onClick() }, 6)
    }

    private fun rebuildPanel() {
        actions.removeAllViews()
        val e = selected
        if (e == null) {
            title.text = "Kreis antippen = bearbeiten · ziehen = verschieben"
            return
        }
        if (learning) {
            title.text = "Drücke jetzt die Taste am Controller …\n(auch LT/RT, Paddles oder eine Stick-Richtung)"
            act("Abbrechen") {
                learning = false
                rebuildPanel()
            }
            return
        }
        when (e.type) {
            ElemType.BUTTON -> {
                title.text = "Taste: ${Keys.name(e.key)}  ·  ${modeName(e.mode)}"
                act("Taste anlernen") { startLearn() }
                act("Modus wechseln") {
                    e.mode = BtnMode.values()[(e.mode.ordinal + 1) % BtnMode.values().size]
                    rebuildPanel()
                }
                if (e.mode == BtnMode.TURBO) act("Tempo: ${e.turboHz.toInt()}/s") {
                    e.turboHz = if (e.turboHz >= 20f) 5f else e.turboHz + 5f
                    rebuildPanel()
                }
                act("Kleiner") { e.size = (e.size / 1.15f).coerceAtLeast(0.04f); board.invalidate() }
                act("Größer") { e.size = (e.size * 1.15f).coerceAtMost(0.3f); board.invalidate() }
            }
            ElemType.JOYSTICK -> {
                title.text = "Joystick  ·  ${srcName(e.src)}"
                act("Quelle wechseln") {
                    e.src = StickSrc.values()[(e.src.ordinal + 1) % StickSrc.values().size]
                    rebuildPanel(); board.invalidate()
                }
                act("Kleiner") { e.size = (e.size / 1.15f).coerceAtLeast(0.05f); board.invalidate() }
                act("Größer") { e.size = (e.size * 1.15f).coerceAtMost(0.4f); board.invalidate() }
            }
            ElemType.CAMERA -> {
                title.text = "Kamera-Bereich  ·  ${srcName(e.src)}"
                act("Quelle wechseln") {
                    e.src = if (e.src == StickSrc.RIGHT) StickSrc.LEFT else StickSrc.RIGHT
                    rebuildPanel(); board.invalidate()
                }
                act("Breiter") { e.w = (e.w + 0.05f).coerceAtMost(1f); board.invalidate() }
                act("Schmaler") { e.w = (e.w - 0.05f).coerceAtLeast(0.1f); board.invalidate() }
                act("Höher") { e.h = (e.h + 0.05f).coerceAtMost(1f); board.invalidate() }
                act("Niedriger") { e.h = (e.h - 0.05f).coerceAtLeast(0.1f); board.invalidate() }
            }
        }
        act("Löschen") {
            profile.elements.remove(e)
            select(null)
        }
    }

    private fun order(t: ElemType) = when (t) {
        ElemType.CAMERA -> 0
        ElemType.JOYSTICK -> 1
        ElemType.BUTTON -> 2
    }

    @SuppressLint("ViewConstructor")
    private inner class Board : View(svc) {
        private val dens = svc.resources.displayMetrics.density
        private val fillBtn = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xAA4F8CFF.toInt() }
        private val fillArea = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x334F8CFF }
        private val dashed = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2 * dens
            color = 0xFF4F8CFF.toInt()
            pathEffect = DashPathEffect(floatArrayOf(14 * dens, 8 * dens), 0f)
        }
        private val selPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3 * dens
            color = Color.WHITE
        }
        private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = 14 * dens
            typeface = Typeface.DEFAULT_BOLD
        }
        private val loc = IntArray(2)
        private var drag: Element? = null
        private var downX = 0f
        private var downY = 0f
        private var offX = 0f
        private var offY = 0f
        private var moved = false

        private fun text(c: Canvas, s: String, x: Float, y: Float) =
            c.drawText(s, x, y - (txt.descent() + txt.ascent()) / 2f, txt)

        override fun onDraw(c: Canvas) {
            getLocationOnScreen(loc)
            c.save()
            c.translate(-loc[0].toFloat(), -loc[1].toFloat())
            val w = svc.screenW.toFloat()
            val h = svc.screenH.toFloat()
            val m = minOf(w, h)
            for (e in profile.elements.sortedBy { order(it.type) }) {
                val x = e.x * w
                val y = e.y * h
                when (e.type) {
                    ElemType.CAMERA -> {
                        val hw = e.w * w / 2f
                        val hh = e.h * h / 2f
                        c.drawRect(x - hw, y - hh, x + hw, y + hh, fillArea)
                        c.drawRect(x - hw, y - hh, x + hw, y + hh, dashed)
                        text(c, "Kamera · ${srcName(e.src)}", x, y)
                        if (e === selected) c.drawRect(x - hw, y - hh, x + hw, y + hh, selPaint)
                    }
                    ElemType.JOYSTICK -> {
                        val r = e.size * m
                        c.drawCircle(x, y, r, fillArea)
                        c.drawCircle(x, y, r, dashed)
                        text(c, srcName(e.src), x, y)
                        if (e === selected) c.drawCircle(x, y, r, selPaint)
                    }
                    ElemType.BUTTON -> {
                        val r = e.size * m / 2f
                        c.drawCircle(x, y, r, fillBtn)
                        text(c, Keys.name(e.key), x, y)
                        if (e === selected) c.drawCircle(x, y, r, selPaint)
                    }
                }
            }
            c.restore()
        }

        private fun hit(rx: Float, ry: Float): Element? {
            val w = svc.screenW.toFloat()
            val h = svc.screenH.toFloat()
            val m = minOf(w, h)
            for (e in profile.elements.sortedByDescending { order(it.type) }) {
                val x = e.x * w
                val y = e.y * h
                val inside = when (e.type) {
                    ElemType.BUTTON -> hypot(rx - x, ry - y) <= e.size * m / 2f + 10 * dens
                    ElemType.JOYSTICK -> hypot(rx - x, ry - y) <= e.size * m
                    ElemType.CAMERA -> abs(rx - x) <= e.w * w / 2f && abs(ry - y) <= e.h * h / 2f
                }
                if (inside) return e
            }
            return null
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(ev: MotionEvent): Boolean {
            val w = svc.screenW.toFloat()
            val h = svc.screenH.toFloat()
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX
                    downY = ev.rawY
                    moved = false
                    val d = hit(ev.rawX, ev.rawY)
                    drag = d
                    if (d != null) {
                        offX = d.x * w - ev.rawX
                        offY = d.y * h - ev.rawY
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    val d = drag ?: return true
                    if (!moved && abs(ev.rawX - downX) + abs(ev.rawY - downY) > 12 * dens) moved = true
                    if (moved) {
                        d.x = ((ev.rawX + offX) / w).coerceIn(0f, 1f)
                        d.y = ((ev.rawY + offY) / h).coerceIn(0f, 1f)
                        if (selected !== d) select(d) else invalidate()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) select(drag)
                    drag = null
                }
            }
            return true
        }
    }
}
