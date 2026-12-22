package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import kotlin.math.floor
import kotlin.math.sin

/** Komplette Looks: Akzent, Hintergrund, Grundfarbe, Töne und Menümusik in einem Rutsch */
object Themes {
    /** Klangwelten für Klicks und Menümusik */
    const val TONE_CLASSIC = 0
    const val TONE_RETRO = 1
    const val TONE_NEON = 2
    const val TONE_SOFT = 3

    class Theme(val de: String, val en: String, val accent: Int, val bg: Int, val tint: Color?, val tone: Int)

    val ALL = listOf(
        Theme("Standard", "Standard", 0, 0, null, TONE_CLASSIC),
        Theme("Neon", "Neon", 5, 4, Color(0xFF26083F), TONE_NEON),
        Theme("Retro", "Retro", 2, 5, Color(0xFF0B1F14), TONE_RETRO),
        Theme("Minimal", "Minimal", 0, 3, Color(0xFF0C0D10), TONE_SOFT),
        Theme("Wald", "Forest", 2, 0, Color(0xFF0D2E25), TONE_SOFT),
        Theme("Sonnenuntergang", "Sunset", 4, 1, Color(0xFF4A1A1E), TONE_CLASSIC),
    )

    fun of(u: UiPrefs) = ALL[u.theme.coerceIn(0, ALL.size - 1)]

    fun apply(ctx: Context, u: UiPrefs, i: Int): UiPrefs {
        val t = ALL[i.coerceIn(0, ALL.size - 1)]
        SoundFx.setTone(ctx, t.tone)
        Ambient.setTone(ctx, t.tone)
        return u.copy(theme = i, accent = t.accent, bgStyle = t.bg)
    }

    /** Hintergrundfarbe eines Reiters im Ton des Themes */
    fun tint(u: UiPrefs, c: Color): Color = of(u).tint?.let { lerp(c, it, 0.72f) } ?: c

    fun boot(u: UiPrefs, c: Color): Color = of(u).tint ?: c
}

/** Neon: Sonne über einem Gitter, das auf einen zuläuft. [drift] läuft von 0 bis 1. */
fun DrawScope.neonGrid(drift: Float, sun: Boolean = true) {
    val w = size.width
    val h = size.height
    val hy = h * 0.6f
    val r = size.minDimension * 0.24f
    val c = Offset(w * 0.5f, hy - r * 0.35f)
    // Über einem Spielbild bleibt nur das Gitter darunter
    if (sun) drawCircle(
        Brush.verticalGradient(listOf(Color(0xFFFFC45C), Color(0xFFFF4F9A)), startY = c.y - r, endY = c.y + r),
        radius = r, center = c, alpha = 0.42f,
    )
    // Streifen in der Sonne
    if (sun) for (i in 0 until 5) {
        val y = c.y + r * (0.05f + i * 0.2f)
        drawRect(Color(0xFF1C0630).copy(alpha = 0.55f), Offset(c.x - r, y), Size(2 * r, r * (0.03f + i * 0.018f)))
    }
    drawRect(Brush.verticalGradient(listOf(Color(0xFF14041F), Color(0xFF2B0846)), startY = hy, endY = h), Offset(0f, hy), Size(w, h - hy))
    val line = Color(0xFFFF5FB4)
    for (i in -14..14) {
        drawLine(line.copy(alpha = 0.30f), Offset(w / 2 + i * w * 0.035f, hy), Offset(w / 2 + i * w * 0.24f, h), strokeWidth = 1.6f)
    }
    val step = (drift * 26f) % 1f
    for (i in 0 until 12) {
        val k = (i + step) / 12f
        val y = hy + (h - hy) * k * k
        drawLine(line.copy(alpha = 0.08f + 0.34f * k), Offset(0f, y), Offset(w, y), strokeWidth = 1f + 1.6f * k)
    }
    drawLine(line.copy(alpha = 0.7f), Offset(0f, hy), Offset(w, hy), strokeWidth = 2f)
}

/** Retro: grobe Sterne, die in Stufen ziehen, und feine Bildröhren-Zeilen */
fun DrawScope.pixelStars(drift: Float) {
    val w = size.width
    val h = size.height
    val px = (size.minDimension / 150f).coerceAtLeast(3f)
    for (j in 0 until 90) {
        val a = sin(j * 12.9898f) * 43758.547f
        val b = sin(j * 78.233f) * 12345.679f
        val s = (j % 3) + 1
        val x = floor(((a - floor(a)) - drift * (if (s == 3) 2f else 1f) + 2f) % 1f * w / px) * px
        val y = floor((b - floor(b)) * h / px) * px
        drawRect(Color(0xFFB9FFCF).copy(alpha = 0.10f + 0.13f * s), Offset(x, y), Size(px * (if (s == 3) 1.6f else 1f), px))
    }
    var y = 0f
    while (y < h) {
        drawRect(Color.Black.copy(alpha = 0.10f), Offset(0f, y), Size(w, 2f))
        y += 6f
    }
}
