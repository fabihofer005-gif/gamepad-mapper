package io.github.sds100.keymapper.base.padmapper

import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import kotlin.math.roundToInt

/**
 * Schnellmenü im Spiel (Home-Taste kurz), wie der "…"-Knopf am Steam Deck.
 * Steuerung: ▲▼ wählen, ◀▶ ändern, A auswählen, B oder Home schließen. Antippen geht auch.
 */
class QuickMenu(private val gm: GamepadMode, private val onClose: () -> Unit) {
    private val ctx = gm.ctx
    private var root: FrameLayout? = null
    private var list: LinearLayout? = null
    private var info: TextView? = null
    private var sel = 0
    private val accent = UiPrefs.load(ctx).accentColor().toArgb()
    private val audio = ctx.getSystemService(AudioManager::class.java)

    private enum class Item { MAPPING, PROFILE, VOLUME, HUD, HOME }

    private val items = Item.values()

    fun show(wm: WindowManager) {
        val dim = FrameLayout(ctx).apply {
            setBackgroundColor(0x88000000.toInt())
            setOnClickListener { onClose() }
        }
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ctx.dp(20), ctx.dp(18), ctx.dp(20), ctx.dp(14))
            background = GradientDrawable().apply {
                cornerRadius = ctx.dp(24).toFloat()
                setColor(0xF01A1C22.toInt())
                setStroke(ctx.dp(1), 0x33FFFFFF)
            }
            isClickable = true // Tippen auf die Karte schließt nicht
        }
        card.addView(
            TextView(ctx).apply {
                text = "PadMapper"
                textSize = 20f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
            },
        )
        val inf = TextView(ctx).apply {
            textSize = 13f
            setTextColor(0xFFB8BEC9.toInt())
            setPadding(0, ctx.dp(4), 0, ctx.dp(12))
        }
        card.addView(inf)
        info = inf
        val l = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        card.addView(l)
        list = l
        card.addView(
            TextView(ctx).apply {
                text = tr("▲▼ wählen   ◀▶ ändern   A ok   B schließen", "▲▼ select   ◀▶ change   A ok   B close")
                textSize = 11f
                setTextColor(0xFF7E8594.toInt())
                setPadding(0, ctx.dp(10), 0, 0)
            },
        )
        dim.addView(card, FrameLayout.LayoutParams(ctx.dp(380), WRAP_CONTENT, Gravity.CENTER_VERTICAL or Gravity.START).apply {
            leftMargin = ctx.dp(32)
        })
        val lp = WindowManager.LayoutParams(
            MATCH_PARENT,
            MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        )
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        wm.addView(dim, lp)
        root = dim
        refresh()
    }

    fun dismiss(wm: WindowManager) {
        root?.let {
            try {
                wm.removeView(it)
            } catch (_: Exception) {
            }
        }
        root = null
    }

    /** Taste im Menü. true = verbraucht. */
    fun onKey(code: Int, down: Boolean, repeat: Int): Boolean {
        if (!down) return true
        when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                sel = (sel - 1 + items.size) % items.size
                SoundFx.move()
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                sel = (sel + 1) % items.size
                SoundFx.move()
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> change(items[sel], -1)
            KeyEvent.KEYCODE_DPAD_RIGHT -> change(items[sel], +1)
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> if (repeat == 0) activate(items[sel])
            KeyEvent.KEYCODE_BUTTON_B -> if (repeat == 0) onClose()
        }
        refresh()
        return true
    }

    private fun change(item: Item, d: Int) {
        when (item) {
            Item.PROFILE -> {
                val n = (gm.activeSlot() + d + ProfileStore.MAX_SLOTS) % ProfileStore.MAX_SLOTS
                gm.setSlot(n)
                SoundFx.move()
            }
            Item.VOLUME -> {
                val a = audio ?: return
                val max = a.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                val v = (a.getStreamVolume(AudioManager.STREAM_MUSIC) + d).coerceIn(0, max)
                try {
                    a.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
                } catch (_: Exception) {
                }
            }
            Item.HUD -> activate(item)
            else -> {}
        }
    }

    private fun activate(item: Item) {
        SoundFx.confirm()
        when (item) {
            Item.MAPPING -> {
                onClose()
                gm.openMappingEditor()
            }
            Item.PROFILE -> change(item, +1)
            Item.VOLUME -> change(item, +1)
            Item.HUD -> gm.setHud(!gm.hudOn())
            Item.HOME -> {
                onClose()
                gm.goHome()
            }
        }
    }

    fun refresh() {
        val l = list ?: return
        info?.text = infoLine()
        l.removeAllViews()
        items.forEachIndexed { i, item ->
            val (title, value) = when (item) {
                Item.MAPPING -> tr("Mapping bearbeiten", "Edit mapping") to ""
                Item.PROFILE -> tr("Profil", "Profile") to "◀  P${gm.activeSlot() + 1}  ▶"
                Item.VOLUME -> {
                    val a = audio
                    val pct = if (a == null) 0 else {
                        (a.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / a.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)).roundToInt()
                    }
                    tr("Lautstärke", "Volume") to "◀  $pct %  ▶"
                }
                Item.HUD -> tr("Leistungs-Overlay", "Performance overlay") to if (gm.hudOn()) tr("An", "On") else tr("Aus", "Off")
                Item.HOME -> tr("Zurück zu PadMapper", "Back to PadMapper") to ""
            }
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(ctx.dp(14), ctx.dp(11), ctx.dp(14), ctx.dp(11))
                background = GradientDrawable().apply {
                    cornerRadius = ctx.dp(14).toFloat()
                    setColor(if (i == sel) (accent and 0x00FFFFFF) or 0x55000000 else 0x00000000)
                }
                setOnClickListener {
                    sel = i
                    activate(item)
                    refresh()
                }
            }
            row.addView(
                TextView(ctx).apply {
                    text = title
                    textSize = 16f
                    setTextColor(Color.WHITE)
                },
                LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f),
            )
            if (value.isNotEmpty()) {
                row.addView(
                    TextView(ctx).apply {
                        text = value
                        textSize = 15f
                        setTextColor(if (i == sel) Color.WHITE else 0xFFB8BEC9.toInt())
                    },
                )
            }
            l.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = ctx.dp(2) })
        }
    }

    private fun infoLine(): String {
        val parts = mutableListOf<String>()
        DeviceStatus.battery(ctx)?.let { b ->
            parts += "🔋 ${b.percent} %" + (if (b.charging) " ⚡" else "") + "  ·  ${b.tempC.roundToInt()} °C"
        }
        parts += "🌡 " + DeviceStatus.thermalText(DeviceStatus.thermal(ctx))
        gm.sessionMs()?.let { parts += "⏱ " + DeviceStatus.duration(it) }
        return parts.joinToString("   ")
    }
}
