package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Eigene Taste (oder Kombi aus bis zu drei Tasten) für das Menü – eine Einstellung für beides:
 * das Kontrollzentrum in der App und das Schnellmenü im Spiel. Die Home-Taste geht immer zusätzlich.
 */
object MenuKey {
    /** Leer = nur Home */
    var keys by mutableStateOf<Set<Int>>(emptySet())
        private set

    private const val MAX = 3

    /** Diese Tasten braucht man zum Bedienen – allein würden sie App und Spiel lahmlegen */
    private val NEED_PARTNER = Keys.DPADS + setOf(
        KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
        KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2,
    )
    private val NEVER = setOf(
        KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_POWER,
        KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE,
    )

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("library", Context.MODE_PRIVATE)

    fun init(ctx: Context) {
        keys = prefs(ctx).getString("menu_key", "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }.filter { it !in NEVER }.take(MAX).toSet()
    }

    fun set(ctx: Context, k: Set<Int>) {
        keys = k
        prefs(ctx).edit().putString("menu_key", k.joinToString(",")).apply()
    }

    fun label(k: Collection<Int> = keys): String = if (k.isEmpty()) "Home" else k.joinToString(" + ") { Keys.name(it) }

    fun problem(k: Set<Int>): String? = when {
        k.size > MAX -> tr("Höchstens drei Tasten", "Three buttons at most")
        k.size == 1 && k.first() in NEED_PARTNER -> tr(
            "${label(k)} brauchst du allein zum Spielen und Bedienen. Halte noch eine zweite Taste dazu.",
            "You need ${label(k)} on its own to play and navigate. Hold a second button with it.",
        )
        KeyEvent.KEYCODE_BUTTON_THUMBL in k && KeyEvent.KEYCODE_BUTTON_THUMBR in k ->
            tr("L3 + R3 schaltet schon die Maus ein", "L3 + R3 already turns on the mouse")
        else -> null
    }

    /** Auch Sondertasten, die Android nicht als Controller-Taste kennt (z. B. eine eigene Einstellungs-Taste) */
    fun wants(e: KeyEvent): Boolean {
        if (e.keyCode in NEVER || (!learning && e.keyCode !in keys)) return false
        val d = e.device ?: return false
        return !d.isVirtual && d.sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD
    }

    // ---- Neue Taste lernen ----

    var learning by mutableStateOf(false)
        private set

    /** Bisher in diesem Versuch gedrückt */
    val seen = mutableStateListOf<Int>()
    private val held = HashSet<Int>()
    private var done: (Set<Int>) -> Unit = {}

    fun learn(onDone: (Set<Int>) -> Unit) {
        seen.clear()
        held.clear()
        done = onDone
        learning = true
    }

    fun stop() {
        learning = false
        seen.clear()
        held.clear()
    }

    fun onLearn(code: Int, down: Boolean, repeat: Int) {
        if (!learning || code in NEVER) return
        if (down) {
            if (repeat > 0) return
            held += code
            if (code !in seen) seen += code
            return
        }
        // Fertig, sobald alle Tasten wieder los sind
        if (held.remove(code) && held.isEmpty()) {
            val k = seen.toSet()
            seen.clear()
            done(k)
        }
    }
}

class MenuKeyPanel : Panel() {
    private var ctx: Context? = null
    private var error by mutableStateOf<String?>(null)
    private var saved by mutableStateOf(false)
    private var round by mutableIntStateOf(0)

    private fun start() {
        error = null
        saved = false
        if (GamepadMode.instance == null) {
            error = tr("Dafür muss die Bedienungshilfe von PadDeck eingeschaltet sein (Einstellungen → Einrichtung).", "This needs PadDeck's accessibility service to be on (Settings → Setup).")
            return
        }
        SoundFx.confirm()
        round++
        MenuKey.learn { k ->
            val home = k == setOf(KeyEvent.KEYCODE_BUTTON_MODE)
            val p = if (home) null else MenuKey.problem(k)
            if (p != null) {
                error = p
                SoundFx.back()
                round++
            } else {
                ctx?.let { MenuKey.set(it, if (home) emptySet() else k) }
                MenuKey.stop()
                saved = true
                SoundFx.confirm()
            }
        }
    }

    private fun reset() {
        ctx?.let { MenuKey.set(it, emptySet()) }
        error = null
        saved = true
        SoundFx.confirm()
    }

    override fun key(code: Int, repeat: Int): Boolean {
        // Beim Lernen kommen die Tasten über die Bedienungshilfe
        if (MenuKey.learning) return true
        if (repeat > 0) return true
        when (code) {
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> start()
            KeyEvent.KEYCODE_BUTTON_X -> reset()
            else -> return false
        }
        return true
    }

    /** L2/R2 melden viele Controller nur als Achse */
    override fun motion(e: MotionEvent): Boolean {
        if (!MenuKey.learning) return false
        for ((code, v) in listOf(
            KeyEvent.KEYCODE_BUTTON_L2 to maxOf(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE)),
            KeyEvent.KEYCODE_BUTTON_R2 to maxOf(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS)),
        )) {
            if (v > 0.6f) MenuKey.onLearn(code, true, 0) else if (v < 0.3f) MenuKey.onLearn(code, false, 0)
        }
        return false
    }

    override fun closed() = MenuKey.stop()

    @Composable
    override fun Content(accent: Color) {
        ctx = LocalContext.current
        DisposableEffect(Unit) { onDispose { MenuKey.stop() } }
        // Kein Druck innerhalb von 12 Sekunden: aufhören, damit der Controller nicht blockiert bleibt
        LaunchedEffect(round, MenuKey.learning) {
            if (MenuKey.learning) {
                delay(12_000)
                MenuKey.stop()
            }
        }
        val learning = MenuKey.learning
        PanelCard(tr("Menü-Taste", "Menu button"), if (learning) "" else trk("A Neu festlegen   X Nur Home   B Schließen", "A Set new   X Home only   B Close")) {
            Text(
                if (learning) {
                    if (MenuKey.seen.isEmpty()) tr("Drück jetzt die Taste …", "Press the button now …") else MenuKey.label(MenuKey.seen)
                } else {
                    if (MenuKey.keys.isEmpty()) "Home" else "Home  " + tr("oder", "or") + "  " + MenuKey.label()
                },
                color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Medium,
            )
            Text(
                when {
                    learning -> tr("Für eine Kombi alle Tasten zusammen halten und dann loslassen, z. B. Select + X.", "For a combo hold all buttons together, then let go, e.g. Select + X.")
                    saved -> tr("Gespeichert. Probier sie gleich aus!", "Saved. Try it right away!")
                    else -> tr(
                        "Öffnet das Menü in der App und im Spiel. Die Home-Taste geht immer. Am besten eine Kombi, die du im Spiel nicht brauchst: Die erste Taste löst dort sonst auch ihre normale Aktion aus.",
                        "Opens the menu in the app and in games. The Home button always works. Best pick a combo you don't use in games: there, the first button also triggers its normal action.",
                    )
                },
                color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 10.dp),
            )
            error?.let { Text(it, color = Color(0xFFFFC078), fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp)) }
            PanelButtons {
                if (learning) {
                    PanelButton(tr("Abbrechen", "Cancel"), false) { MenuKey.stop() }
                } else {
                    PanelButton(tr("Neu festlegen", "Set new"), true) { start() }
                    PanelButton(tr("Nur Home", "Home only"), false) { reset() }
                }
            }
        }
    }
}
