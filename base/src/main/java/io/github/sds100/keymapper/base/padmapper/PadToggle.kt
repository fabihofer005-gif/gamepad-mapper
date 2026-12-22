package io.github.sds100.keymapper.base.padmapper

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Spacer

/** Schiebeschalter, überall gleich. Nur Anzeige – umgeschaltet wird mit der ganzen Zeile. */
@Composable
fun PadToggle(on: Boolean, accent: Color, modifier: Modifier = Modifier) {
    val k by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 700f), label = "toggle")
    val track by animateColorAsState(if (on) accent else Color.White.copy(alpha = 0.2f), tween(180), label = "toggleTrack")
    // Auf heller Akzentfarbe ein dunkler Knopf, sonst wäre er kaum zu sehen
    val knob by animateColorAsState(if (on) inkOn(accent) else Color.White.copy(alpha = 0.85f), tween(180), label = "toggleKnob")
    Spacer(
        modifier
            .size(width = 46.dp, height = 26.dp)
            .drawBehind {
                val r = size.height / 2
                drawRoundRect(track, cornerRadius = CornerRadius(r, r))
                drawCircle(knob, radius = r - 3.5.dp.toPx(), center = Offset(r + (size.width - 2 * r) * k, r))
            },
    )
}

/** Derselbe Schalter für die Einblendungen im Spiel (dort ohne Compose) */
@SuppressLint("ViewConstructor")
class PadToggleView(ctx: Context, private val on: Boolean, private val accent: Int) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val d = resources.displayMetrics.density

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension((44 * d).toInt(), (25 * d).toInt())

    override fun onDraw(c: Canvas) {
        val r = height / 2f
        p.color = if (on) accent else 0x33FFFFFF
        c.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, p)
        val light = (accent shr 16 and 255) * 0.299 + (accent shr 8 and 255) * 0.587 + (accent and 255) * 0.114 > 150
        p.color = if (on && light) 0xFF111111.toInt() else 0xFFFFFFFF.toInt()
        c.drawCircle(if (on) width - r else r, r, r - 3.5f * d, p)
    }
}
