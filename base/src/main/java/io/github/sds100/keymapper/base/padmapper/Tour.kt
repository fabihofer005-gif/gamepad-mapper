package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.view.KeyEvent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Einrichtungs-Tour beim ersten Start (in den Einstellungen erneut aufrufbar) */
object Tour {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE)
    fun done(ctx: Context) = prefs(ctx).getBoolean("tour_done", false)
    fun setDone(ctx: Context) = prefs(ctx).edit().putBoolean("tour_done", true).apply()
}

private val TOUR_KEYS = mapOf(
    KeyEvent.KEYCODE_BUTTON_A to "A", KeyEvent.KEYCODE_BUTTON_B to "B",
    KeyEvent.KEYCODE_BUTTON_X to "X", KeyEvent.KEYCODE_BUTTON_Y to "Y",
    KeyEvent.KEYCODE_BUTTON_L1 to "L1", KeyEvent.KEYCODE_BUTTON_R1 to "R1",
    KeyEvent.KEYCODE_BUTTON_L2 to "L2", KeyEvent.KEYCODE_BUTTON_R2 to "R2",
    KeyEvent.KEYCODE_BUTTON_THUMBL to "L3", KeyEvent.KEYCODE_BUTTON_THUMBR to "R3",
    KeyEvent.KEYCODE_DPAD_UP to "↑", KeyEvent.KEYCODE_DPAD_DOWN to "↓",
    KeyEvent.KEYCODE_DPAD_LEFT to "←", KeyEvent.KEYCODE_DPAD_RIGHT to "→",
    KeyEvent.KEYCODE_BUTTON_START to "Start", KeyEvent.KEYCODE_BUTTON_SELECT to "Select",
)

private const val STEPS = 3

@Composable
fun SetupTour(
    accOk: Boolean,
    imeNeeded: Boolean,
    imeOk: Boolean,
    padName: String?,
    accent: Color,
    restricted: Boolean,
    onUnlock: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenKeyboards: () -> Unit,
    onSkip: () -> Unit,
    onDone: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    var step by remember { mutableIntStateOf(0) }
    val pressed = remember { mutableStateListOf<String>() }
    LaunchedEffect(Unit) {
        try {
            focus.requestFocus()
        } catch (_: Exception) {
        }
    }

    // Eben eingeschaltet: kurz den Haken zeigen, dann von selbst weiter
    val wasReady = remember { accOk && (!imeNeeded || imeOk) }
    LaunchedEffect(accOk, imeOk, step) {
        if (step == 1 && !wasReady && accOk && (!imeNeeded || imeOk)) {
            kotlinx.coroutines.delay(1100)
            if (step == 1) {
                step = 2
                SoundFx.confirm()
            }
        }
    }

    fun next() {
        if (step < STEPS - 1) {
            step++
            SoundFx.confirm()
        } else {
            SoundFx.confirm()
            onDone()
        }
    }

    fun primary() {
        when (step) {
            1 -> when {
                !accOk -> onOpenAccessibility()
                imeNeeded && !imeOk -> onOpenKeyboards()
                else -> next()
            }
            else -> next()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xF20A0D14))
            // Tipps auf den Hintergrund nicht an das Menü darunter weitergeben
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent true
                val code = ev.nativeKeyEvent.keyCode
                if (step == 2) TOUR_KEYS[code]?.let { if (it !in pressed) pressed += it }
                when (code) {
                    KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> primary()
                    KeyEvent.KEYCODE_BUTTON_B -> if (step > 0) {
                        step--
                        SoundFx.back()
                    }
                    KeyEvent.KEYCODE_BUTTON_START -> if (step != 2) onSkip()
                    KeyEvent.KEYCODE_BACK -> onSkip()
                }
                true
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 620.dp)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Fortschritt
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in 0 until STEPS) {
                    Box(
                        Modifier
                            .size(width = if (i == step) 26.dp else 8.dp, height = 8.dp)
                            .clip(CircleShape)
                            .background(if (i <= step) accent else Color.White.copy(alpha = 0.2f)),
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (fadeIn(tween(260, delayMillis = 40)) + slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { dir * it / 8 }) togetherWith
                        fadeOut(tween(150))
                },
                label = "tour",
            ) { s ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    when (s) {
                        0 -> TourPage(
                            Icons.Rounded.WavingHand, accent,
                            tr("Willkommen bei PadDeck", "Welcome to PadDeck"),
                            tr(
                                "Spiel jedes Handyspiel mit Controller – auch Spiele ohne Controller-Unterstützung. Erst kurz einrichten, dann zeigt dir PadDeck in einer Minute alles.",
                                "Play any mobile game with a controller – even games without controller support. Quick setup first, then PadDeck shows you around in a minute.",
                            ),
                        )
                        1 -> {
                            TourPage(
                                Icons.Rounded.Accessibility, accent,
                                tr("Bedienungshilfe einschalten", "Turn on the accessibility service"),
                                tr(
                                    "Damit PadDeck deine Tasten in Tipps auf dem Bildschirm umwandeln kann. PadDeck liest dabei keine Inhalte und sammelt keine Daten.",
                                    "So PadDeck can turn your buttons into taps on the screen. PadDeck doesn't read content or collect any data.",
                                ),
                            )
                            if (!accOk) {
                                Spacer(Modifier.height(6.dp))
                                AccessibilitySteps(tr("Einstellungen öffnen", "Open settings"))
                                if (restricted) {
                                    Spacer(Modifier.height(14.dp))
                                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(WarnAmber.copy(alpha = 0.14f)).padding(14.dp)) {
                                        Text(tr("Schalter grau oder „Eingeschränkte Einstellung“?", "Switch greyed out or \"Restricted setting\"?"), color = WarnAmber, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                        Steps(
                                            WarnAmber,
                                            listOf(
                                                tr("Den grauen Schalter einmal antippen und die Meldung schließen", "Tap the greyed-out switch once and close the message"),
                                                tr("Zurück zu PadDeck, hier auf „Freischalten“ tippen", "Come back to PadDeck and tap \"Unlock\" here"),
                                                tr("Oben rechts ⋮ → „Eingeschränkte Einstellungen zulassen“", "Top right ⋮ → \"Allow restricted settings\""),
                                                tr("Danach den Schalter nochmal einschalten", "Then turn on the switch again"),
                                            ),
                                        )
                                        PanelButtons { PanelButton(tr("Freischalten", "Unlock"), false) { onUnlock() } }
                                    }
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            TourStatus(tr("Bedienungshilfe", "Accessibility service"), accOk)
                            if (imeNeeded) TourStatus(tr("PadDeck-Tastatur", "PadDeck keyboard"), imeOk)
                        }
                        else -> {
                            TourPage(
                                Icons.Rounded.SportsEsports, accent,
                                tr("Controller testen", "Test your controller"),
                                if (padName != null) {
                                    tr("Verbunden: $padName. Drück ein paar Tasten.", "Connected: $padName. Press a few buttons.")
                                } else {
                                    tr(
                                        "Noch kein Controller gefunden. Stecke ihn ein oder verbinde ihn per Bluetooth.",
                                        "No controller found yet. Plug it in or connect it via Bluetooth.",
                                    )
                                },
                            )
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TOUR_KEYS.values.take(10).forEach { k ->
                                    val on = k in pressed
                                    Box(
                                        Modifier
                                            .size(width = 38.dp, height = 30.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (on) accent else Color.White.copy(alpha = 0.1f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(PadStyle.text(k), color = if (on) Color.Black else Color.White.copy(alpha = 0.6f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            if (pressed.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                Text(tr("Funktioniert!", "Works!"), color = OkGreenTour, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(26.dp))
            val btn = when {
                step == 1 && !accOk -> trk("A  Einstellungen öffnen", "A  Open settings")
                step == 1 && imeNeeded && !imeOk -> trk("A  Tastatur aktivieren", "A  Enable keyboard")
                step == STEPS - 1 -> trk("A  App zeigen", "A  Show me around")
                else -> trk("A  Weiter", "A  Next")
            }
            Text(
                btn,
                color = inkOn(accent),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(accent.copy(alpha = 0.9f))
                    .clickable { primary() }
                    .padding(horizontal = 26.dp, vertical = 11.dp),
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                if (step > 0) {
                    Text(
                        trk("B  Zurück", "B  Back"),
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 13.sp,
                        modifier = Modifier.clickable {
                            step--
                            SoundFx.back()
                        },
                    )
                }
                if (step == 1 && (!accOk || (imeNeeded && !imeOk))) {
                    Text(
                        tr("Später", "Later"),
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 13.sp,
                        modifier = Modifier.clickable { next() },
                    )
                }
                Text(
                    if (InputMode.touch) tr("Überspringen", "Skip") else tr("Start  Überspringen", "Start  Skip"),
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 13.sp,
                    modifier = Modifier.clickable { onSkip() },
                )
            }
        }
    }
}

private val OkGreenTour = Color(0xFF7CE0B0)

@Composable
private fun TourPage(icon: ImageVector, accent: Color, title: String, text: String) {
    Box(
        Modifier
            .size(72.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(accent.copy(alpha = 0.25f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(38.dp))
    }
    Spacer(Modifier.height(16.dp))
    Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Light, textAlign = TextAlign.Center)
    Spacer(Modifier.height(10.dp))
    Text(text, color = Color.White.copy(alpha = 0.72f), fontSize = 15.sp, lineHeight = 22.sp, textAlign = TextAlign.Center)
}

@Composable
private fun TourStatus(label: String, ok: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
        if (ok) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = OkGreenTour, modifier = Modifier.size(20.dp))
        } else {
            Box(Modifier.size(20.dp).clip(CircleShape).background(WarnAmber.copy(alpha = 0.9f)))
        }
        Spacer(Modifier.width(10.dp))
        Text(
            label + "  ·  " + if (ok) tr("aktiv", "on") else tr("aus", "off"),
            color = if (ok) Color.White else WarnAmber,
            fontSize = 15.sp,
        )
    }
}
