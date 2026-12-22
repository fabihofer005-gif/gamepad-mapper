package io.github.sds100.keymapper.base.padmapper

import android.view.KeyEvent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Kurze Führung durch die echte App: PadDeck wechselt selbst zum passenden Bereich, hebt die Stelle hervor
 * und erklärt sie in ein, zwei Sätzen. Startet nach der Einrichtung und über Einstellungen → Einrichtung.
 */
object Guide {
    const val GAMES = "games"
    const val HINTS = "hints"
    const val STATUS = "status"
    const val SUB = "sub"
    fun tabKey(tab: Int) = "tab$tab"

    /** tab: Bereich, der dafür geöffnet wird; spots: hervorgehobene Stellen, die erste bestimmt den Platz der Karte */
    class Stop(val tab: Int, val spots: List<String>, val title: () -> String, val text: () -> String)

    val STOPS = listOf(
        Stop(TAB_GAMES, listOf(GAMES), { tr("Deine Spiele", "Your games") }, {
            tr("Hier startest du alles. Mit der + Kachel fügst du Spiele hinzu.", "Start everything from here. Add games with the + tile.")
        }),
        Stop(TAB_GAMES, listOf(HINTS), { tr("Steuerung laden", "Load controls") }, {
            if (InputMode.touch) {
                tr("Spiel auswählen und auf „Optionen“ tippen: Dort lädst du eine fertige Tastenbelegung.", "Select a game and tap \"Options\" to load a ready-made button mapping.")
            } else {
                trk("Spiel auswählen und X drücken: Dort lädst du eine fertige Tastenbelegung.", "Select a game and press X to load a ready-made button mapping.")
            }
        }),
        Stop(TAB_STORE, listOf(tabKey(TAB_STORE)), { "Store" }, {
            tr("Neue und beliebte Spiele mit Trailer, installiert wird über den Play Store.", "New and popular games with trailers, installed through the Play Store.")
        }),
        Stop(TAB_MEDIA, listOf(SUB, tabKey(TAB_MEDIA)), { tr("Medien", "Media") }, {
            tr("Deine Screenshots und deine Musik. Playlists speicherst du in Spotify über „Teilen“ → PadDeck.", "Your screenshots and your music. Save playlists in Spotify with \"Share\" → PadDeck.")
        }),
        Stop(TAB_NEWS, listOf(SUB, tabKey(TAB_NEWS)), { "Social" }, {
            tr("Gaming-News und Twitch: Streams schauen, auch klein über dem Spiel.", "Gaming news and Twitch: watch streams, even in a small window over your game.")
        }),
        Stop(TAB_CONTROLLER, listOf(tabKey(TAB_CONTROLLER)), { "Controller" }, {
            tr("Fühlen sich die Sticks komisch an? Hier stellst du Deadzone, Kurve und Empfindlichkeit ein.", "Sticks feel off? Adjust dead zone, curve and sensitivity here.")
        }),
        Stop(TAB_GAMES, listOf(STATUS), { tr("Kontrollzentrum", "Control center") }, {
            if (InputMode.touch) {
                tr("Hier tippen für Lautstärke, Helligkeit, Musik und mehr.", "Tap here for volume, brightness, music and more.")
            } else {
                tr("Die Home-Taste am Controller öffnet Lautstärke, Helligkeit, Musik und mehr.", "The Home button on your controller opens volume, brightness, music and more.")
            }
        }),
        Stop(TAB_GAMES, emptyList(), { tr("🎮  Im Spiel", "🎮  In game") }, {
            tr(
                "Tippe auf den 🎮-Knopf oder drück die Home-Taste. Dort passt du die Tasten an, wechselst Musik, machst Screenshots oder gehst live. Viel Spaß!",
                "Tap the 🎮 button or press Home. That's where you adjust the buttons, change music, take screenshots or go live. Have fun!",
            )
        }),
    )

    /** -1 = aus */
    var step by mutableIntStateOf(-1)
        private set
    val active get() = step >= 0
    val stop get() = STOPS.getOrNull(step)

    internal val rects = mutableStateMapOf<String, Rect>()

    fun start() {
        rects.clear()
        step = 0
    }

    fun end() {
        step = -1
        rects.clear()
    }

    fun next() {
        SoundFx.confirm()
        if (step < STOPS.size - 1) step++ else end()
    }

    fun back() {
        if (step <= 0) return
        SoundFx.back()
        step--
    }
}

/** Merkt sich während der Führung, wo diese Stelle auf dem Bildschirm liegt */
fun Modifier.guideSpot(key: String): Modifier = composed {
    if (!Guide.active) this else onGloballyPositioned { Guide.rects[key] = it.boundsInRoot() }
}

@Composable
fun GuideOverlay(accent: Color) {
    val stop = Guide.stop ?: return
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try {
            focus.requestFocus()
        } catch (_: Exception) {
        }
    }
    val found = stop.spots.mapNotNull { Guide.rects[it] }.filter { it.width > 1f && it.height > 1f }
    val main = found.firstOrNull()
    val anim by animateRectAsState(main ?: Rect.Zero, tween(350), label = "guideSpot")
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            // Während der Führung nichts darunter antippen
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.nativeKeyEvent.repeatCount == 0) {
                    when (ev.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_RIGHT -> Guide.next()
                        KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_DPAD_LEFT -> Guide.back()
                        KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BACK -> Guide.end()
                    }
                }
                true
            },
    ) {
        val heightPx = with(LocalDensity.current) { maxHeight.toPx() }
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            drawRect(Color.Black.copy(alpha = 0.62f))
            if (main != null) {
                val r = CornerRadius(22.dp.toPx())
                (listOf(anim) + found.drop(1)).forEach { s ->
                    val b = s.inflate(6.dp.toPx())
                    drawRoundRect(Color.Black, b.topLeft, b.size, r, blendMode = BlendMode.Clear)
                    drawRoundRect(Color.White, b.topLeft, b.size, r, style = Stroke(2.5.dp.toPx()))
                }
            }
        }
        // Karte dort, wo sie die Stelle nicht verdeckt
        val place = when {
            main == null -> Alignment.Center
            main.center.y > heightPx * 0.6f -> Alignment.Center
            else -> Alignment.BottomCenter
        }
        Column(
            Modifier
                .align(place)
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xFF1A1C22))
                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(26.dp))
                .padding(horizontal = 22.dp, vertical = 18.dp),
        ) {
            AnimatedContent(
                targetState = Guide.step.coerceAtLeast(0),
                transitionSpec = { fadeIn(tween(220, delayMillis = 60)) togetherWith fadeOut(tween(100)) },
                label = "guideText",
            ) { n ->
                val s = Guide.STOPS[n]
                Column(Modifier.fillMaxWidth()) {
                    Text(s.title(), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    Text(s.text(), color = Color.White.copy(alpha = 0.78f), fontSize = 15.sp, lineHeight = 21.sp)
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Guide.STOPS.indices.forEach { i ->
                        Box(
                            Modifier
                                .size(width = if (i == Guide.step) 18.dp else 6.dp, height = 6.dp)
                                .clip(CircleShape)
                                .background(if (i <= Guide.step) accent else Color.White.copy(alpha = 0.22f)),
                        )
                    }
                }
                val last = Guide.step == Guide.STOPS.size - 1
                if (!last) {
                    Text(
                        if (InputMode.touch) tr("Beenden", "Skip") else tr("Start  Beenden", "Start  Skip"),
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 14.sp,
                        modifier = Modifier.clip(CircleShape).clickable { Guide.end() }.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
                Text(
                    if (last) trk("A  Los geht's", "A  Let's go") else trk("A  Weiter", "A  Next"),
                    color = inkOn(accent),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .clip(CircleShape)
                        .background(accent)
                        .clickable { Guide.next() }
                        .padding(horizontal = 22.dp, vertical = 10.dp),
                )
            }
        }
    }
}
