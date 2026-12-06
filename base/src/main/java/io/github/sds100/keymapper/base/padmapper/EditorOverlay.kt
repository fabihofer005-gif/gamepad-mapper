package io.github.sds100.keymapper.base.padmapper

import android.annotation.SuppressLint
import android.content.Context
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
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Einfacher Editor über dem Spiel:
 * - "+ Taste": Taste am Controller drücken -> Kreis erscheint -> hinschieben
 * - "+ L-Stick" (Joystick) / "+ R-Stick" (Kamera): erscheint -> hinschieben
 * - Element antippen -> "Löschen"
 * Keine weiteren Einstellungen.
 */
class EditorOverlay(
    private val gm: GamepadMode,
    private val profile: Profile,
    private val onDone: () -> Unit,
) {
    private val svc: Context = gm.ctx

    /** true = wartet auf eine Controller-Taste für "+ Taste" */
    var learning = false
        private set
    private var selected: Element? = null

    private val root = FrameLayout(svc)
    private val board = Board()
    private val hint = svc.label("", 14f)
    private val actions = svc.row()
    private val panel = svc.column()

    init {
        root.setBackgroundColor(0x55000000)
        root.addView(board, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        val bar = svc.row().apply {
            background = rounded(0xEE1C1F26.toInt(), svc.dp(18).toFloat())
            setPadding(svc.dp(8), svc.dp(6), svc.dp(8), svc.dp(6))
        }
        bar.addInline(svc.chip("+ Taste") { startLearn() }, 6)
        bar.addInline(svc.chip("+ L-Stick") { addStick(StickSrc.LEFT) }, 6)
        bar.addInline(svc.chip("+ R-Stick") { addStick(StickSrc.RIGHT) }, 6)
        bar.addInline(svc.chip("Fertig", active = true) { onDone() }, 0)
        root.addView(
            bar,
            FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
                .apply { topMargin = svc.dp(10) },
        )

        panel.background = rounded(0xEE1C1F26.toInt(), svc.dp(18).toFloat())
        panel.setPadding(svc.dp(14), svc.dp(10), svc.dp(14), svc.dp(10))
        panel.add(hint)
        panel.add(actions, 8)
        root.addView(
            panel,
            FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
                .apply { bottomMargin = svc.dp(12) },
        )
        refreshPanel()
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

    fun refresh() {
        board.invalidate()
    }

    /** Stick-Bewegung kam an (zur Kontrolle, ob die Tastatur-Leitung funktioniert). */
    fun onStickSignal() {
        if (!learning && selected == null) refreshPanel()
    }

    /** Controller-Taste gedrückt, während auf "+ Taste" gewartet wird. */
    fun onLearn(code: Int) {
        if (!learning) return
        learning = false
        val e = Element(type = ElemType.BUTTON, x = 0.5f, y = 0.5f, size = 0.10f, key = code)
        profile.elements.add(e)
        selected = null
        refreshPanel()
        board.invalidate()
    }

    private fun startLearn() {
        learning = true
        selected = null
        refreshPanel()
        board.invalidate()
    }

    private fun addStick(src: StickSrc) {
        learning = false
        val e = if (src == StickSrc.LEFT) {
            Element(type = ElemType.JOYSTICK, x = 0.2f, y = 0.7f, size = 0.12f, src = src)
        } else {
            Element(type = ElemType.CAMERA, x = 0.7f, y = 0.45f, w = 0.45f, h = 0.6f, src = src)
        }
        profile.elements.add(e)
        selected = null
        refreshPanel()
        board.invalidate()
    }

    private fun refreshPanel() {
        actions.removeAllViews()
        val e = selected
        when {
            learning -> {
                hint.text = "Drücke jetzt die Taste am Controller …"
                actions.addInline(
                    svc.chip("Abbrechen") {
                        learning = false
                        refreshPanel()
                    },
                    0,
                )
            }
            e != null -> {
                hint.text = when (e.type) {
                    ElemType.BUTTON -> "Taste ${Keys.name(e.key)}"
                    ElemType.JOYSTICK -> "L-Stick"
                    ElemType.CAMERA -> "R-Stick (Kamera)"
                }
                actions.addInline(
                    svc.chip("Löschen") {
                        profile.elements.remove(e)
                        selected = null
                        refreshPanel()
                        board.invalidate()
                    },
                    6,
                )
                actions.addInline(
                    svc.chip("OK") {
                        selected = null
                        refreshPanel()
                        board.invalidate()
                    },
                    0,
                )
            }
            else -> hint.text = "Ziehen = verschieben · antippen = löschen\nStick-Signale empfangen: ${Diag.imeMotions}"
        }
        actions.visibility = if (actions.childCount > 0) View.VISIBLE else View.GONE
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

        private fun text(c: Canvas, s: String, x: Float, y: Float) {
            c.drawText(s, x, y - (txt.descent() + txt.ascent()) / 2f, txt)
        }

        override fun onDraw(c: Canvas) {
            getLocationOnScreen(loc)
            c.save()
            c.translate(-loc[0].toFloat(), -loc[1].toFloat())
            val w = gm.screenW.toFloat()
            val h = gm.screenH.toFloat()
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
                        text(c, "R-Stick (Kamera)", x, y)
                        if (e === selected) c.drawRect(x - hw, y - hh, x + hw, y + hh, selPaint)
                    }
                    ElemType.JOYSTICK -> {
                        val r = e.size * m
                        c.drawCircle(x, y, r, fillArea)
                        c.drawCircle(x, y, r, dashed)
                        text(c, "L-Stick", x, y)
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
            val w = gm.screenW.toFloat()
            val h = gm.screenH.toFloat()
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
            val w = gm.screenW.toFloat()
            val h = gm.screenH.toFloat()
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
                        invalidate()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        selected = drag
                        learning = false
                        refreshPanel()
                        invalidate()
                    }
                    drag = null
                }
            }
            return true
        }
    }
}
