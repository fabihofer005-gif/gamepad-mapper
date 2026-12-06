package io.github.sds100.keymapper.base.padmapper

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import kotlin.math.roundToInt

object Ui {
    const val BG = 0xFF111317.toInt()
    const val CARD = 0xFF1C1F26.toInt()
    const val BTN = 0xFF2A2E37.toInt()
    const val TXT = 0xFFE8EAF0.toInt()
    const val SUB = 0xFF9BA2B0.toInt()
    const val ACC = 0xFF4F8CFF.toInt()
    const val OK = 0xFF3DD68C.toInt()
    const val WARN = 0xFFFFB020.toInt()
}

fun Context.dp(v: Number): Int = (v.toFloat() * resources.displayMetrics.density).roundToInt()

fun rounded(color: Int, radius: Float): GradientDrawable =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius
    }

fun Context.label(s: CharSequence, size: Float = 15f, color: Int = Ui.TXT, bold: Boolean = false): TextView =
    TextView(this).apply {
        text = s
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        setLineSpacing(0f, 1.15f)
    }

fun Context.btn(s: String, primary: Boolean = false, onClick: () -> Unit): TextView =
    TextView(this).apply {
        text = s
        textSize = 15f
        gravity = Gravity.CENTER
        setTextColor(if (primary) Color.WHITE else Ui.TXT)
        typeface = Typeface.DEFAULT_BOLD
        background = rounded(if (primary) Ui.ACC else Ui.BTN, dp(12).toFloat())
        setPadding(dp(14), dp(12), dp(14), dp(12))
        setOnClickListener { onClick() }
    }

fun Context.chip(s: String, active: Boolean = false, onClick: () -> Unit): TextView =
    TextView(this).apply {
        text = s
        textSize = 13f
        gravity = Gravity.CENTER
        setTextColor(if (active) Color.WHITE else Ui.TXT)
        background = rounded(if (active) Ui.ACC else Ui.BTN, dp(18).toFloat())
        setPadding(dp(12), dp(8), dp(12), dp(8))
        setOnClickListener { onClick() }
    }

fun Context.column(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

fun Context.row(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
}

fun Context.card(): LinearLayout = column().apply {
    background = rounded(Ui.CARD, dp(16).toFloat())
    setPadding(dp(16), dp(8), dp(16), dp(8))
}

fun LinearLayout.add(v: View, top: Int = 0): View {
    val lp = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
    lp.topMargin = context.dp(top)
    addView(v, lp)
    return v
}

fun LinearLayout.addInline(v: View, right: Int = 8): View {
    val lp = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)
    lp.rightMargin = context.dp(right)
    addView(v, lp)
    return v
}

fun Context.statusRow(title: String, state: String, color: Int, onClick: (() -> Unit)?): LinearLayout =
    row().apply {
        setPadding(0, dp(12), 0, dp(12))
        addView(label(title), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        addView(label(state, 14f, color, true))
        if (onClick != null) setOnClickListener { onClick() }
    }

fun Context.slider(
    title: String,
    lo: Float,
    hi: Float,
    value: Float,
    fmt: (Float) -> String,
    onChange: (Float) -> Unit,
): LinearLayout {
    val steps = 100
    val col = column()
    val t = label("$title: ${fmt(value)}", 14f)
    val sb = SeekBar(this)
    sb.max = steps
    sb.progress = (((value - lo) / (hi - lo)) * steps).roundToInt().coerceIn(0, steps)
    sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(bar: SeekBar, p: Int, fromUser: Boolean) {
            val v = lo + (hi - lo) * p / steps
            t.text = "$title: ${fmt(v)}"
            if (fromUser) onChange(v)
        }

        override fun onStartTrackingTouch(bar: SeekBar) {}
        override fun onStopTrackingTouch(bar: SeekBar) {
            ProfileStore.save()
        }
    })
    col.add(t, 10)
    col.add(sb, 2)
    return col
}

@Suppress("UseSwitchCompatOrMaterialCode")
fun Context.toggle(title: String, value: Boolean, onChange: (Boolean) -> Unit): Switch =
    Switch(this).apply {
        text = title
        textSize = 15f
        setTextColor(Ui.TXT)
        isChecked = value
        setPadding(0, dp(10), 0, dp(10))
        setOnCheckedChangeListener { _, c ->
            onChange(c)
            ProfileStore.save()
        }
    }

/** Baut eine Seite: dunkler Hintergrund, Titel, scrollbarer Inhalt. */
fun Activity.setPage(title: String, build: LinearLayout.() -> Unit) {
    val col = column().apply { setPadding(dp(18), dp(20), dp(18), dp(32)) }
    col.add(label(title, 24f, bold = true))
    col.build()
    val sv = ScrollView(this).apply {
        setBackgroundColor(Ui.BG)
        isFillViewport = true
        fitsSystemWindows = true
        addView(col)
    }
    window.decorView.setBackgroundColor(Ui.BG)
    setContentView(sv)
}

fun fmtPct(v: Float) = "${(v * 100).roundToInt()} %"
fun fmtX(v: Float) = "%.2f×".format(v)
fun fmtSec(v: Float) = "%.1f s".format(v)

fun srcName(s: StickSrc) = when (s) {
    StickSrc.LEFT -> "Linker Stick"
    StickSrc.RIGHT -> "Rechter Stick"
    StickSrc.DPAD -> "Steuerkreuz"
}

fun modeName(m: BtnMode) = when (m) {
    BtnMode.TAP -> "Tippen"
    BtnMode.HOLD -> "Halten"
    BtnMode.TURBO -> "Dauerfeuer"
    BtnMode.MOBA -> "MOBA-Zielen"
}

fun pressName(p: PressType) = when (p) {
    PressType.ANY -> "immer"
    PressType.SHORT -> "nur kurz drücken"
    PressType.LONG -> "nur lang halten"
}

/** Beschriftung im Editor, z. B. "B2 lang" */
fun shortLabel(e: Element): String {
    val base = Keys.name(e.key) + (if (e.seq > 0) e.seq.toString() else "")
    return when (e.press) {
        PressType.ANY -> base
        PressType.SHORT -> "$base kurz"
        PressType.LONG -> "$base lang"
    }
}

fun describe(e: Element) = when (e.type) {
    ElemType.BUTTON -> "Taste ${shortLabel(e)} · ${modeName(e.mode)}" +
        (if (e.press == PressType.LONG) " · ab %.1f s".format(e.longMs / 1000f) else "")
    ElemType.JOYSTICK -> "${srcName(e.src)} · Joystick"
    ElemType.CAMERA -> "${srcName(e.src)} · Kamera"
}
