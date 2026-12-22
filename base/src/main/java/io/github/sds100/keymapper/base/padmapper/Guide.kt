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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.input.pointer.pointerInput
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

    const val MENU_KEY = "menuKey"

    /** Kleine Zeichnung auf der Karte */
    enum class Art { NONE, MENU, MAPPING }

    /**
     * tab: Bereich, der dafür geöffnet wird; spots: hervorgehobene Stellen, die erste bestimmt den Platz der Karte;
     * tryMenu: Hier soll man das Menü selbst einmal öffnen.
     */
    class Stop(
        val tab: Int,
        val spots: List<String>,
        val title: () -> String,
        val art: Art = Art.NONE,
        val tryMenu: Boolean = false,
        val text: () -> String,
    )

    /** Der Name der eingestellten Menü-Taste, z. B. „Home“ oder „Select + X“ */
    private fun menu() = MenuKey.label()

    val STOPS = listOf(
        Stop(TAB_GAMES, listOf(GAMES), { tr("Deine Spiele", "Your games") }) {
            tr("Hier startest du alles. Mit der + Kachel fügst du Spiele hinzu.", "Start everything from here. Add games with the + tile.")
        },
        Stop(TAB_GAMES, listOf(HINTS), { tr("Fertige Tastenbelegung laden", "Load a ready-made mapping") }) {
            if (InputMode.touch) {
                tr("Spiel auswählen → „Optionen“ → „Vorlage laden“. So musst du nicht bei null anfangen.", "Select a game → \"Options\" → \"Load a mapping template\". So you don't have to start from scratch.")
            } else {
                trk("Spiel auswählen, dann X drücken → „Vorlage laden“. So musst du nicht bei null anfangen.", "Select a game, then press X → \"Load a mapping template\". So you don't have to start from scratch.")
            }
        },
        Stop(TAB_GAMES, emptyList(), { tr("Das Menü im Spiel", "The in-game menu") }, Art.MENU) {
            tr("Im Spiel auf den 🎮-Knopf am Rand tippen oder ${menu()} am Controller drücken.", "In a game, tap the 🎮 button at the edge or press ${menu()} on your controller.")
        },
        Stop(TAB_GAMES, emptyList(), { tr("Tasten selbst belegen", "Map your own buttons") }, Art.MAPPING) {
            tr("Das geht direkt über dem Spiel und wird für jedes Spiel gespeichert.", "You do this right on top of the game, and it's saved for each game.")
        },
        Stop(TAB_GAMES, listOf(STATUS), { tr("Das Menü in der App", "The app menu") }, tryMenu = true) {
            when {
                tried -> tr("Genau so! Lautstärke, Helligkeit, Musik und mehr sind immer nur einen Druck entfernt.", "That's it! Volume, brightness, music and more are always one press away.")
                InputMode.touch -> tr("Probier es aus: Tippe oben rechts auf Akku und Uhr.", "Try it: tap the battery and clock at the top right.")
                else -> tr("Probier es aus: Drück jetzt ${menu()} am Controller.", "Try it: press ${menu()} on your controller now.")
            }
        },
        Stop(TAB_CONTROLLER, listOf(MENU_KEY), { tr("Andere Taste fürs Menü", "A different menu button") }) {
            tr("Dein Controller hat keine Home-Taste oder du willst eine andere? Hier legst du eine Taste oder Kombi fest, z. B. Select + X. Sie gilt in der App und im Spiel.", "No Home button on your controller, or want a different one? Set a button or combo here, e.g. Select + X. It works in the app and in games.")
        },
        Stop(TAB_CONTROLLER, listOf(tabKey(TAB_CONTROLLER)), { tr("Sticks einstellen", "Tune your sticks") }) {
            tr("Fühlt sich das Zielen komisch an? In diesem Bereich stellst du Deadzone und Kurve ein. Die Empfindlichkeit pro Spiel findest du im Spiel beim Stick unter ⚙.", "Aiming feels off? Adjust dead zone and curve in this section. Sensitivity per game is in the game itself, on the stick under ⚙.")
        },
        Stop(TAB_MEDIA, listOf(tabKey(TAB_MEDIA), tabKey(TAB_STORE), tabKey(TAB_NEWS)), { tr("Und noch mehr", "And there's more") }) {
            tr(
                "Store: neue Spiele mit Trailer. Medien: Screenshots und Musik. Social: News und Twitch.\n\nDieses Tutorial findest du wieder unter Einstellungen → Einrichtung. Viel Spaß!",
                "Store: new games with trailers. Media: screenshots and music. Social: news and Twitch.\n\nFind this tutorial again under Settings → Setup. Have fun!",
            )
        },
    )

    /** Menü während der Führung schon einmal geöffnet */
    var tried by mutableStateOf(false)

    /** -1 = aus */
    var step by mutableIntStateOf(-1)
        private set
    val active get() = step >= 0
    val stop get() = STOPS.getOrNull(step)

    internal val rects = mutableStateMapOf<String, Rect>()

    fun start() {
        rects.clear()
        tried = false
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
fun GuideOverlay(accent: Color, menuOpen: Boolean, onMenu: () -> Unit) {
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
    // Beim Ausprobieren ist das Menü offen: Karte ausblenden und Tippen durchlassen
    val hidden = menuOpen && stop.tryMenu
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            // Während der Führung nichts darunter antippen – außer der Stelle zum Ausprobieren
            .then(
                if (hidden) {
                    Modifier
                } else {
                    Modifier.pointerInput(stop) {
                        detectTapGestures { p -> if (stop.tryMenu && Guide.rects[Guide.STATUS]?.inflate(16f)?.contains(p) == true) onMenu() }
                    }
                },
            )
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (hidden) return@onPreviewKeyEvent false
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
        if (hidden) return@BoxWithConstraints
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
                .verticalScroll(rememberScrollState())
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
                    when (s.art) {
                        Guide.Art.MENU -> MenuArt()
                        Guide.Art.MAPPING -> MappingArt(accent)
                        Guide.Art.NONE -> {}
                    }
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

/** So sieht das Schnellmenü im Spiel aus */
@Composable
private fun MenuArt() {
    Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(46.dp).clip(CircleShape).background(Color(0xFF4F8CFF)).border(2.dp, Color.White.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text("🎮", fontSize = 20.sp) }
        Text("→", color = Color.White.copy(alpha = 0.6f), fontSize = 20.sp, modifier = Modifier.padding(horizontal = 12.dp))
        Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.08f)).padding(horizontal = 14.dp, vertical = 8.dp)) {
            listOf(
                tr("Mapping bearbeiten", "Edit mapping"),
                tr("Mapper an / aus", "Mapper on / off"),
                tr("♪  Musik, Lautstärke, Helligkeit", "♪  Music, volume, brightness"),
                tr("Screenshot, Twitch, Discord", "Screenshot, Twitch, Discord"),
            ).forEach { Text(it, color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(vertical = 4.dp)) }
        }
    }
}

/** Die vier Schritte im Belegungs-Editor */
@Composable
private fun MappingArt(accent: Color) = Steps(
    accent,
    listOf(
        tr("Im Spiel das Menü öffnen → „Mapping bearbeiten“", "Open the menu in the game → \"Edit mapping\""),
        tr("„+ Taste“ antippen und die Taste am Controller drücken", "Tap \"+ Button\" and press the button on your controller"),
        tr("Den neuen Kreis auf den Knopf im Spiel ziehen", "Drag the new circle onto the button in the game"),
        tr("„+ L-Stick“ zum Laufen, „+ R-Stick“ zum Umsehen, dann „Fertig“", "\"+ L-Stick\" to move, \"+ R-Stick\" to look around, then \"Done\""),
    ),
)

/** Nummerierte Schritte */
@Composable
fun Steps(accent: Color, list: List<String>) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        list.forEachIndexed { i, t ->
            Row {
                Box(Modifier.size(24.dp).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", color = inkOn(accent), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Text(t, color = Color.White, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(start = 12.dp, top = 1.dp).weight(1f))
            }
        }
    }
}

/** So schaltet man die Bedienungshilfe ein; button = Beschriftung des Knopfs darunter */
@Composable
fun AccessibilitySteps(button: String) = Steps(
    Color.White,
    listOf(
        tr("Unten auf „$button“ tippen", "Tap \"$button\" below"),
        tr("Kommt eine Liste: „Installierte Apps“ → „PadDeck“ öffnen", "If you see a list: open \"Installed apps\" → \"PadDeck\""),
        tr("Schalter oben einschalten und mit „Zulassen“ bestätigen", "Turn on the switch at the top and confirm with \"Allow\""),
        tr("Zurück zu PadDeck – es geht von selbst weiter", "Come back to PadDeck – it continues by itself"),
    ),
)
