package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.KeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Monatsrückblick als Bild zum Teilen. Alles wird auf dem Handy aus der eigenen Spielzeit gerechnet. */
object Recap {
    const val LINK = "paddeck:recap"

    class Data(val title: String, val totalMs: Long, val days: Int, val games: List<Pair<String, Long>>, val longestMs: Long, val longestPkg: String?, val trophies: Int, val shots: Int)

    private fun month(back: Int): Calendar = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1)
        add(Calendar.MONTH, -back)
    }

    private fun name(c: Calendar) = SimpleDateFormat("LLLL yyyy", if (Lang.en) Locale.ENGLISH else Locale.GERMAN).format(c.time)

    /** [back] 0 = dieser Monat, 1 = letzter Monat (weiter zurück reichen die Tageswerte nicht) */
    fun data(ctx: Context, back: Int): Data {
        val c = month(back)
        val ym = SimpleDateFormat("yyyyMM", Locale.US)
        val key = ym.format(c.time)
        fun inMonth(t: Long) = t > 0 && ym.format(Date(t)) == key
        val perGame = PlayTime.monthTotals(ctx, key)
        val longest = PlayTime.sessions(ctx).filter { inMonth(it.start) }.maxByOrNull { it.ms }
        return Data(
            title = tr("Dein ${name(c)}", "Your ${name(c)}"),
            totalMs = perGame.values.sum(),
            days = PlayTime.daysPlayed(ctx).count { it.startsWith(key) },
            games = perGame.entries.sortedByDescending { it.value }.map { it.key to it.value },
            longestMs = longest?.ms ?: 0L,
            longestPkg = longest?.pkg,
            trophies = Trophies.unlocked(ctx).values.count { inMonth(it) },
            shots = Media.list(ctx).count { inMonth(it.time) },
        )
    }

    /** In der ersten Woche eines Monats ein Eintrag in der Glocke, wenn es etwas zu erzählen gibt */
    fun bell(ctx: Context): NewsItem? {
        val now = Calendar.getInstance()
        if (now.get(Calendar.DAY_OF_MONTH) > 7) return null
        val d = data(ctx, 1)
        if (d.totalMs < 3_600_000L) return null
        val day = SimpleDateFormat("yyyy-MM", Locale.US).format(now.time) + "-01"
        return NewsItem(
            "recap-" + day, day,
            d.title + " ist fertig", PlayTime.fmt(d.totalMs) + " gespielt – ansehen und teilen.",
            d.title + " is ready", PlayTime.fmt(d.totalMs) + " played – view and share it.",
            link = LINK,
        )
    }

    private const val W = 1080
    private const val H = 1350

    fun draw(ctx: Context, d: Data, accent: Int, player: String): Bitmap {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val pm = ctx.packageManager
        fun label(pkg: String) = try {
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (_: Exception) {
            pkg.substringAfterLast('.')
        }
        fun icon(pkg: String) = CustomArt.load(ctx, pkg, false) ?: try {
            pm.getApplicationIcon(pkg).toBitmap(192, 192)
        } catch (_: Exception) {
            null
        }
        fun mix(a: Int, b: Int, k: Float): Int {
            fun ch(s: Int) = (((a shr s) and 255) * (1 - k) + ((b shr s) and 255) * k).toInt()
            return (255 shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }
        p.shader = LinearGradient(0f, 0f, W.toFloat(), H.toFloat(), mix(0xFF14161C.toInt(), accent, 0.30f), 0xFF0A0B0F.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p)
        p.shader = null
        val light = Typeface.create("sans-serif-light", Typeface.NORMAL)
        val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        fun text(s: String, x: Float, y: Float, size: Float, color: Int, face: Typeface = medium, max: Float = W - 2 * 80f, right: Boolean = false) {
            p.typeface = face
            p.textSize = size
            p.color = color
            var t = s
            while (t.length > 2 && p.measureText(t) > max) t = t.dropLast(2) + "…"
            p.textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
            c.drawText(t, x, y, p)
        }
        val white = 0xFFFFFFFF.toInt()
        val dim = 0xA6FFFFFF.toInt()
        if (player.isNotBlank()) text(player, 80f, 110f, 34f, dim)
        text(d.title, 80f, 178f, 62f, white, light)
        text(PlayTime.fmt(d.totalMs), 80f, 330f, 120f, accent, medium)
        text(tr("gespielt", "played"), 80f, 382f, 36f, dim)

        val stats = listOf(
            "${d.days}" to tr("Spieltage", "days played"),
            PlayTime.fmt(d.longestMs) to tr("längste Runde", "longest session"),
            "${d.trophies}" to tr("Trophäen", "trophies"),
        )
        stats.forEachIndexed { i, (big, small) ->
            val x = 80f + i * 312f
            p.color = 0x1FFFFFFF
            c.drawRoundRect(RectF(x, 430f, x + 296f, 570f), 28f, 28f, p)
            text(big, x + 26f, 496f, 42f, white, max = 250f)
            text(small, x + 26f, 542f, 27f, dim, max = 250f)
        }

        text(tr("Meistgespielt", "Most played"), 80f, 654f, 36f, dim)
        val top = d.games.take(5)
        val most = top.firstOrNull()?.second?.coerceAtLeast(1L) ?: 1L
        top.forEachIndexed { i, (pkg, ms) ->
            val y = 690f + i * 112f
            icon(pkg)?.let { b ->
                val r = RectF(80f, y, 168f, y + 88f)
                c.save()
                c.clipPath(Path().apply { addRoundRect(r, 22f, 22f, Path.Direction.CW) })
                c.drawBitmap(b, null, r, Paint(Paint.FILTER_BITMAP_FLAG))
                c.restore()
            }
            text(label(pkg), 194f, y + 40f, 36f, white, max = 520f)
            text(PlayTime.fmt(ms), W - 80f, y + 40f, 32f, white, max = 260f, right = true)
            p.color = 0x24FFFFFF
            c.drawRoundRect(RectF(194f, y + 60f, W - 80f, y + 74f), 7f, 7f, p)
            p.color = accent
            c.drawRoundRect(RectF(194f, y + 60f, 194f + (W - 274f) * (ms.toFloat() / most).coerceIn(0.02f, 1f), y + 74f), 7f, 7f, p)
        }
        text("PadDeck", 80f, H - 52f, 36f, white)
        text("github.com/fabihofer005-gif/gamepad-mapper", W - 80f, H - 52f, 25f, dim, max = 640f, right = true)
        return bmp
    }
}

class RecapPanel(private val ctx: Context, private val player: String) : Panel() {
    private var back by mutableIntStateOf(if (Recap.data(ctx, 0).totalMs < 3_600_000L && Recap.data(ctx, 1).totalMs > 0) 1 else 0)
    private var bmp: Bitmap? = null
    private var busy by mutableStateOf(false)

    private fun share() {
        val b = bmp ?: return
        if (busy) return
        busy = true
        SoundFx.confirm()
        Thread {
            val uri = Media.savePicture(ctx, b, "PadDeck Recap")
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                busy = false
                if (uri == null) return@post
                try {
                    val i = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    ctx.startActivity(Intent.createChooser(i, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {
                }
            }
        }.start()
    }

    private fun go(b: Int) {
        if (b != back) {
            back = b
            SoundFx.move()
        }
    }

    override fun key(code: Int, repeat: Int): Boolean {
        when (code) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_BUTTON_L1 -> go(1)
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_BUTTON_R1 -> go(0)
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_DPAD_CENTER -> if (repeat == 0) share()
            else -> return false
        }
        return true
    }

    @Composable
    override fun Content(accent: Color) {
        val img by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, back) {
            value = null
            val b = withContext(Dispatchers.Default) { Recap.draw(ctx, Recap.data(ctx, back), accent.toArgb(), player) }
            bmp = b
            value = b.asImageBitmap()
        }
        val h = min(LocalConfiguration.current.screenHeightDp.dp * 0.62f, 620.dp)
        PanelCard("", trk("A Teilen   ◀▶ Monat   B Schließen", "A Share   ◀▶ Month   B Close"), maxWidth = 640.dp) {
            Box(Modifier.fillMaxWidth().height(h), contentAlignment = Alignment.Center) {
                val b = img
                if (b != null) {
                    Image(b, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.height(h).clip(RoundedCornerShape(18.dp)))
                } else {
                    Text("…", color = Color.White, fontSize = 20.sp)
                }
            }
            PanelButtons {
                PanelButton(if (back == 0) tr("◀ Letzter Monat", "◀ Last month") else tr("Dieser Monat ▶", "This month ▶"), false) { go(1 - back) }
                PanelButton(if (busy) "…" else tr("Teilen", "Share"), true) { share() }
            }
        }
    }
}
