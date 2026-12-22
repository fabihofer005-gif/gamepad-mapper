package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

/** Bedienung der Oberfläche: mit Tastenhinweisen für den Controller oder mit Knöpfen zum Antippen */
object InputMode {
    const val AUTO = 0
    const val CONTROLLER = 1
    const val TOUCH = 2

    var choice by mutableIntStateOf(AUTO)
        private set

    /** Automatisch: womit wurde zuletzt bedient? */
    private var lastTouch by mutableStateOf(false)

    val touch: Boolean
        get() = when (choice) {
            CONTROLLER -> false
            TOUCH -> true
            else -> lastTouch
        }

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("library", Context.MODE_PRIVATE)

    fun init(ctx: Context) {
        choice = prefs(ctx).getInt("inputMode", AUTO).coerceIn(AUTO, TOUCH)
        lastTouch = !KeyboardSwitch.padConnected()
    }

    fun set(ctx: Context, c: Int) {
        choice = c
        prefs(ctx).edit().putInt("inputMode", c).apply()
    }

    fun used(byTouch: Boolean) {
        if (lastTouch != byTouch) lastTouch = byTouch
    }

    /** Knöpfe zum Antippen lösen dieselbe Aktion aus wie die Controller-Taste (von der Startseite gesetzt) */
    var send: ((Int) -> Unit)? = null

    fun press(code: Int) {
        send?.invoke(code)
    }

    private val CODES = mapOf(
        "A" to KeyEvent.KEYCODE_BUTTON_A, "✕" to KeyEvent.KEYCODE_BUTTON_A,
        "B" to KeyEvent.KEYCODE_BUTTON_B, "○" to KeyEvent.KEYCODE_BUTTON_B,
        "X" to KeyEvent.KEYCODE_BUTTON_X, "□" to KeyEvent.KEYCODE_BUTTON_X,
        "Y" to KeyEvent.KEYCODE_BUTTON_Y, "△" to KeyEvent.KEYCODE_BUTTON_Y,
        "☰" to KeyEvent.KEYCODE_BUTTON_START, "Start" to KeyEvent.KEYCODE_BUTTON_START,
        "L3" to KeyEvent.KEYCODE_BUTTON_THUMBL, "R3" to KeyEvent.KEYCODE_BUTTON_THUMBR,
    )

    /** "X Teilen   B Zurück" → Knöpfe; reine Bewegungen (▲▼, L1/R1 …) fallen weg, die gehen mit dem Finger */
    fun parse(hint: String): List<Pair<Int, String>> = hint.split(Regex("\\s{2,}| · ")).mapNotNull { part ->
        val key = part.trim().substringBefore(' ')
        val label = part.trim().substringAfter(' ', "").trim()
        CODES[key]?.takeIf { label.isNotEmpty() }?.let { it to label.replaceFirstChar { c -> c.uppercaseChar() } }
    }

    /** Texte, die eine Taste nennen, für die Bedienung mit dem Finger umschreiben */
    fun clean(s: String): String = s
        .replace(Regex("^[ABXY] {2}(?=\\S)"), "")
        .replace("Nochmal A", "Nochmal tippen").replace("Press A again", "Tap again")
        .replace("Drücke A", "Tippen").replace("Press A", "Tap")
        .replace(Regex("(^|– )A öffnet"), "$1Antippen öffnet").replace(Regex("(^|– )A opens"), "$1Tapping opens")
        .replace("Mit X auf dem Spiel", "Mit langem Druck auf das Spiel").replace("Press X on the game", "Long-press the game")
}

/** Dunkle Schrift auf heller Akzentfarbe, sonst weiß */
fun inkOn(c: Color): Color = if (c.luminance() > 0.55f) Color(0xFF111111) else Color.White

/**
 * Tastenhinweis: beim Controller eine Textzeile, bei Touch echte Knöpfe.
 * [skip] = Tasten, für die es an der Stelle schon einen Knopf gibt.
 */
@Composable
fun KeyHints(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.White.copy(alpha = 0.45f),
    fontSize: TextUnit = 12.sp,
    skip: Set<Int> = emptySet(),
    before: List<Pair<Int, String>> = emptyList(),
) {
    if (!InputMode.touch) {
        Text(PadStyle.hint(text), color = color, fontSize = fontSize, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
        return
    }
    TouchButtons(before + InputMode.parse(text).filter { it.first !in skip }, modifier)
}

@Composable
fun TouchButtons(list: List<Pair<Int, String>>, modifier: Modifier = Modifier) {
    if (list.isEmpty()) return
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        list.forEach { (code, label) ->
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(Color(0xFF3A3D45).copy(alpha = 0.92f))
                    .clickable { InputMode.press(code) }
                    .heightIn(min = 44.dp)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

/** Kachelreihe links und rechts breiter machen, damit die vergrößerte, markierte Kachel am Rand nicht abgeschnitten wird */
fun Modifier.bleedX(by: Dp): Modifier = layout { m, c ->
    val px = by.roundToPx()
    val wide = if (c.hasBoundedWidth) c.copy(minWidth = 0, maxWidth = c.maxWidth + 2 * px) else c
    val p = m.measure(wide)
    layout((p.width - 2 * px).coerceIn(c.minWidth, c.maxWidth), p.height) { p.place(-px, 0) }
}

/** Waagrecht wischen: +1 = nach links gewischt (weiter), -1 = nach rechts (zurück). Nur bei Touch-Bedienung. */
fun Modifier.swipeX(onSwipe: (Int) -> Unit): Modifier = composed {
    val act by rememberUpdatedState(onSwipe)
    if (!InputMode.touch) return@composed this
    pointerInput(Unit) {
        var sum = 0f
        detectHorizontalDragGestures(
            onDragStart = { sum = 0f },
            onDragEnd = { if (abs(sum) > 70.dp.toPx()) act(if (sum < 0) 1 else -1) },
        ) { _, d -> sum += d }
    }
}
