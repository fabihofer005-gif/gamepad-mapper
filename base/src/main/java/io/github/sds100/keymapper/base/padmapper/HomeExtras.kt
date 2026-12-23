package io.github.sds100.keymapper.base.padmapper

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

// =====================================================================
//  Rohe Controller-Eingaben für den Tester
// =====================================================================

object PadInput {
    @Volatile
    var active = false
    val axes = mutableStateMapOf<Int, Float>()
    val pressed = mutableStateListOf<Int>()

    private val AXES = intArrayOf(
        MotionEvent.AXIS_X, MotionEvent.AXIS_Y, MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ,
        MotionEvent.AXIS_RX, MotionEvent.AXIS_RY,
        MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_RTRIGGER, MotionEvent.AXIS_BRAKE, MotionEvent.AXIS_GAS,
        MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_HAT_Y,
    )

    /** aus Activity.dispatchGenericMotionEvent; true = verbraucht */
    fun onMotion(e: MotionEvent): Boolean {
        if (!active) return false
        if ((e.source and InputDevice.SOURCE_JOYSTICK) != InputDevice.SOURCE_JOYSTICK) return false
        for (a in AXES) axes[a] = e.getAxisValue(a)
        return true
    }

    fun onKey(e: KeyEvent) {
        val c = e.keyCode
        if (e.action == KeyEvent.ACTION_DOWN) {
            if (c !in pressed) pressed.add(c)
        } else if (e.action == KeyEvent.ACTION_UP) {
            pressed.remove(c)
        }
    }

    fun open() {
        axes.clear()
        pressed.clear()
        active = true
    }

    fun close() {
        active = false
        pressed.clear()
    }

    fun axis(a: Int) = axes[a] ?: 0f
}

// =====================================================================
//  Controller-Tester
// =====================================================================

@Composable
fun ControllerTester(accent: Color, onClose: () -> Unit) {
    val lx = PadInput.axis(MotionEvent.AXIS_X)
    val ly = PadInput.axis(MotionEvent.AXIS_Y)
    // rechter Stick: meist Z/RZ, bei manchen Controllern RX/RY
    val useRx = abs(PadInput.axis(MotionEvent.AXIS_RX)) + abs(PadInput.axis(MotionEvent.AXIS_RY)) >
        abs(PadInput.axis(MotionEvent.AXIS_Z)) + abs(PadInput.axis(MotionEvent.AXIS_RZ))
    val rx = if (useRx) PadInput.axis(MotionEvent.AXIS_RX) else PadInput.axis(MotionEvent.AXIS_Z)
    val ry = if (useRx) PadInput.axis(MotionEvent.AXIS_RY) else PadInput.axis(MotionEvent.AXIS_RZ)
    val lt = max(PadInput.axis(MotionEvent.AXIS_LTRIGGER), PadInput.axis(MotionEvent.AXIS_BRAKE))
    val rt = max(PadInput.axis(MotionEvent.AXIS_RTRIGGER), PadInput.axis(MotionEvent.AXIS_GAS))
    val hx = PadInput.axis(MotionEvent.AXIS_HAT_X)
    val hy = PadInput.axis(MotionEvent.AXIS_HAT_Y)
    val p = PadInput.pressed

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xF00B0C10)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(tr("Controller testen", "Controller test"), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Medium)
            Text(
                trk("Drück Tasten und bewege die Sticks. Beenden: B 1 Sekunde halten.", "Press buttons and move the sticks. Exit: hold B for 1 second."),
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(22.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TriggerBar(PadStyle.text("L2"), lt, accent)
                    Spacer(Modifier.height(14.dp))
                    StickView(lx, ly, CtrlSettings.left.dzIn, accent, KeyEvent.KEYCODE_BUTTON_THUMBL in p)
                    Text(tr("Links", "Left") + "  ${fmt(lx)} / ${fmt(ly)}", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                }
                Spacer(Modifier.width(36.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val rows = listOf(
                        listOf("L1" to KeyEvent.KEYCODE_BUTTON_L1, "R1" to KeyEvent.KEYCODE_BUTTON_R1),
                        listOf("Select" to KeyEvent.KEYCODE_BUTTON_SELECT, "Start" to KeyEvent.KEYCODE_BUTTON_START),
                        listOf("Y" to KeyEvent.KEYCODE_BUTTON_Y, "X" to KeyEvent.KEYCODE_BUTTON_X),
                        listOf("B" to KeyEvent.KEYCODE_BUTTON_B, "A" to KeyEvent.KEYCODE_BUTTON_A),
                        listOf("L3" to KeyEvent.KEYCODE_BUTTON_THUMBL, "R3" to KeyEvent.KEYCODE_BUTTON_THUMBR),
                    )
                    rows.forEach { r ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            r.forEach { (name, code) -> PadKey(PadStyle.text(name), code in p, accent) }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PadKey("◀", KeyEvent.KEYCODE_DPAD_LEFT in p || hx < -0.5f, accent)
                        PadKey("▲", KeyEvent.KEYCODE_DPAD_UP in p || hy < -0.5f, accent)
                        PadKey("▼", KeyEvent.KEYCODE_DPAD_DOWN in p || hy > 0.5f, accent)
                        PadKey("▶", KeyEvent.KEYCODE_DPAD_RIGHT in p || hx > 0.5f, accent)
                    }
                }
                Spacer(Modifier.width(36.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TriggerBar(PadStyle.text("R2"), rt, accent)
                    Spacer(Modifier.height(14.dp))
                    StickView(rx, ry, CtrlSettings.right.dzIn, accent, KeyEvent.KEYCODE_BUTTON_THUMBR in p)
                    Text(tr("Rechts", "Right") + "  ${fmt(rx)} / ${fmt(ry)}", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(
                tr("Innerer Ring = deine Deadzone. Zittert der Punkt ohne Berührung außerhalb, hat der Stick Drift.", "Inner ring = your deadzone. If the dot jitters outside it untouched, the stick drifts."),
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.15f))
                    .clickable(onClick = onClose)
                    .padding(horizontal = 22.dp, vertical = 10.dp),
            ) {
                Text(tr("Schließen", "Close"), color = Color.White, fontSize = 15.sp)
            }
        }
    }
}

private fun fmt(v: Float) = ((v * 100).roundToInt() / 100f).toString()

@Composable
private fun StickView(x: Float, y: Float, dz: Float, accent: Color, pressed: Boolean) {
    val outside = hypot(x, y) > dz
    Canvas(Modifier.size(170.dp)) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        drawCircle(if (pressed) accent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.06f), r, c)
        drawCircle(Color.White.copy(alpha = 0.35f), r - 1f, c, style = Stroke(2f))
        if (dz > 0f) drawCircle(Color.White.copy(alpha = 0.25f), r * dz, c, style = Stroke(2f))
        drawLine(Color.White.copy(alpha = 0.12f), Offset(c.x - r, c.y), Offset(c.x + r, c.y), 1f)
        drawLine(Color.White.copy(alpha = 0.12f), Offset(c.x, c.y - r), Offset(c.x, c.y + r), 1f)
        val p = Offset(c.x + x.coerceIn(-1f, 1f) * r, c.y + y.coerceIn(-1f, 1f) * r)
        drawCircle(if (outside) accent else Color.White.copy(alpha = 0.6f), 12f, p)
    }
}

@Composable
private fun TriggerBar(name: String, v: Float, accent: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, color = Color.White, fontSize = 13.sp, modifier = Modifier.width(28.dp))
        Box(
            Modifier
                .width(130.dp)
                .height(10.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(v.coerceIn(0f, 1f))
                    .height(10.dp)
                    .background(accent),
            )
        }
        Text(" ${(v * 100).roundToInt()} %", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.width(48.dp))
    }
}

@Composable
private fun PadKey(name: String, on: Boolean, accent: Color) {
    Box(
        Modifier
            .size(width = 64.dp, height = 40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (on) accent else Color.White.copy(alpha = 0.1f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(name, color = if (on) Color.Black else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

// =====================================================================
//  Spiel-Optionen: Favorit, Sammlung, Entfernen (X auf einem Spiel)
// =====================================================================

@Composable
fun GameOptions(
    pkg: String,
    label: String,
    icon: ImageBitmap,
    accent: Color,
    onNewCollection: () -> Unit,
    onPickArt: (Boolean) -> Unit,
    onRemove: () -> Unit,
    onChanged: () -> Unit,
    onClose: () -> Unit,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val focus = remember { FocusRequester() }
    var sel by remember { mutableIntStateOf(0) }
    var ver by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        try {
            focus.requestFocus()
        } catch (_: Exception) {
        }
    }
    @Suppress("UNUSED_EXPRESSION")
    ver
    val fav = GameLibrary.isFav(ctx, pkg)
    val current = GameLibrary.collectionOf(ctx, pkg)
    val cols = GameLibrary.collections(ctx)
    // Vorlagen-Liste: false = Hauptliste, true = Vorlagen
    var presetMode by remember { mutableStateOf(false) }
    var confirmId by remember { mutableStateOf<String?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { Presets.refresh(ctx) }
    val hasMapping = ProfileStore.forPackage(pkg)?.elements?.isNotEmpty() == true

    /** [sw] = Schiebeschalter, null = einfache Aktion */
    class Opt(val text: String, val sw: Boolean?, val note: String = "", val run: () -> Unit)

    val opts = if (presetMode) {
        Presets.all(ctx, pkg).map { pr ->
            val ask = confirmId == pr.id
            Opt(
                if (ask) trk("Nochmal A: ersetzt deine Belegung", "Press A again: replaces your mapping") else pr.name + if (pr.pkg.isNotEmpty()) "  ★" else "",
                null,
                if (pr.author.isNotEmpty() && pr.pkg.isNotEmpty()) pr.note + "  · " + pr.author else pr.note,
            ) {
                if (hasMapping && confirmId != pr.id) {
                    confirmId = pr.id
                } else {
                    Presets.apply(ctx, pkg, label, pr)
                    confirmId = null
                    presetMode = false
                    msg = tr(
                        "Vorlage geladen – im Spiel mit der Home-Taste → Belegung an dein Spiel anpassen.",
                        "Template loaded – in game, press Home → Mapping to fit it to your game.",
                    )
                    ver++
                }
            }
        }
    } else buildList {
        add(
            Opt(tr("Vorlage für die Belegung laden …", "Load a mapping template …"), null) {
                presetMode = true
                confirmId = null
                msg = null
            },
        )
        if (hasMapping) {
            add(
                Opt(tr("Belegung als Vorlage teilen", "Share mapping as template"), null) {
                    msg = if (Presets.share(ctx, pkg, label)) {
                        tr("Belegung kopiert – im Formular einfügen und absenden.", "Mapping copied – paste it into the form and submit.")
                    } else {
                        tr("Teilen hat nicht geklappt.", "Sharing didn't work.")
                    }
                },
            )
        }
        add(
            Opt(tr("Favorit", "Favourite"), fav) {
                GameLibrary.setFav(ctx, pkg, !fav)
                ver++
                onChanged()
            },
        )
        val off = GameLibrary.mapperOff(ctx, pkg)
        add(
            Opt(
                "Mapper",
                !off,
                tr(
                    "Aus = der Controller geht direkt ans Spiel. Für Spiele mit eigener Controller-Steuerung.",
                    "Off = the controller goes straight to the game. For games with their own controller support.",
                ),
            ) {
                GameLibrary.setMapperOff(ctx, pkg, !off)
                ver++
                onChanged()
            },
        )
        if (DualTouch.supported && !Edition.play(ctx)) {
            val dual = GameLibrary.dualTouch(ctx, pkg)
            add(
                Opt(
                    tr("Touch und Controller gleichzeitig (experimentell)", "Touch and controller together (experimental)"),
                    dual,
                    tr(
                        "Braucht eine Belegung. Android fragt einmal nach dem Entsperren, ob PadDeck den Bildschirm sehen darf. Gespeichert wird nichts.",
                        "Needs a mapping. After unlocking your phone, Android asks once whether PadDeck may see the screen. Nothing is saved.",
                    ),
                ) {
                    DualTouch.set(ctx, pkg, !dual)
                    ver++
                    onChanged()
                },
            )
        }
        cols.forEach { c ->
            add(
                Opt(tr("Sammlung: ", "Collection: ") + c, current == c) {
                    // Ein Spiel steckt höchstens in einer Sammlung; ausschalten nimmt es wieder heraus
                    GameLibrary.setCollection(ctx, pkg, if (current == c) null else c)
                    ver++
                    onChanged()
                },
            )
        }
        add(Opt(tr("Eigenes Symbol wählen …", "Choose your own icon …"), null) { onPickArt(false) })
        add(Opt(tr("Eigenen Hintergrund wählen …", "Choose your own background …"), null) { onPickArt(true) })
        if (CustomArt.has(ctx, pkg)) {
            add(
                Opt(tr("Eigene Bilder entfernen", "Remove your own images"), null) {
                    CustomArt.reset(ctx, pkg)
                    sel = 0
                    ver++
                    onChanged()
                },
            )
        }
        add(Opt(tr("+ Neue Sammlung …", "+ New collection …"), null) { onNewCollection() })
        add(Opt(tr("Aus der Liste entfernen", "Remove from list"), null) { onRemove() })
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.7f))
            .clickable(onClick = onClose)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (ev.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        sel = (sel - 1 + opts.size) % opts.size
                        confirmId = null
                        SoundFx.move()
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        sel = (sel + 1) % opts.size
                        confirmId = null
                        SoundFx.move()
                        true
                    }
                    KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        SoundFx.confirm()
                        val wasPreset = presetMode
                        opts.getOrNull(sel)?.run?.invoke()
                        if (wasPreset != presetMode) sel = 0
                        true
                    }
                    KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X -> {
                        SoundFx.back()
                        if (presetMode) {
                            presetMode = false
                            confirmId = null
                            sel = 0
                        } else {
                            onClose()
                        }
                        true
                    }
                    else -> false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(min = 320.dp, max = 440.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xFF15171C))
                .clickable(enabled = false) {}
                .padding(22.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(icon, contentDescription = null, modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)))
                Spacer(Modifier.width(14.dp))
                Text(label, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Medium)
            }
            if (presetMode) {
                Spacer(Modifier.height(8.dp))
                Text(
                    tr(
                        "Vorlagen sind ein Startpunkt – danach im Spiel die Positionen anpassen. ★ = für dieses Spiel.",
                        "Templates are a starting point – adjust the positions in game afterwards. ★ = for this game.",
                    ),
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 12.sp,
                )
            }
            Spacer(Modifier.height(14.dp))
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                opts.forEachIndexed { i, o ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (i == sel) accent.copy(alpha = 0.3f) else Color.Transparent)
                            .clickable {
                                sel = i
                                SoundFx.confirm()
                                val wasPreset = presetMode
                                o.run()
                                if (wasPreset != presetMode) sel = 0
                            }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(o.text, color = Color.White, fontSize = 15.sp)
                            if (o.note.isNotEmpty() && (i == sel || !presetMode)) {
                                Text(o.note, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                            }
                        }
                        if (o.sw != null) PadToggle(o.sw, accent, Modifier.padding(start = 12.dp))
                    }
                }
            }
            msg?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, color = accent, fontSize = 13.sp)
            }
        }
    }
}

// =====================================================================
//  Wochenrückblick
// =====================================================================

@Composable
fun WeekReview(accent: Color, name: String, onEditProfile: () -> Unit, onRecap: () -> Unit, onClose: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val week = remember { PlayTime.week(ctx) }
    val labels = remember {
        val pm = ctx.packageManager
        (week.games.map { it.first } + listOfNotNull(week.longestPkg)).distinct().associateWith { pkg ->
            try {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (_: Exception) {
                pkg
            }
        }
    }
    val maxDay = (week.days.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(1L)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xF00B0C10))
            .clickable(onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 760.dp)
                .padding(24.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (name.isNotBlank()) name else tr("Dein Profil", "Your profile"),
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 16.sp,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier
                        .padding(end = 8.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.15f))
                        .clickable(onClick = onRecap)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(trk("Y  Monatsrückblick", "Y  Monthly recap"), color = Color.White, fontSize = 13.sp)
                }
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.15f))
                        .clickable(onClick = onEditProfile)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(trk("X  Profil bearbeiten", "X  Edit profile"), color = Color.White, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(tr("Deine Woche", "Your week"), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Medium)
            Text(tr("Die letzten 7 Tage", "The last 7 days"), color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp)
            Spacer(Modifier.height(20.dp))
            if (week.totalMs < 60_000L) {
                Text(
                    tr("Noch keine Spielzeit diese Woche. Ab jetzt wird mitgezählt – schau später wieder rein!", "No play time this week yet. It's being counted from now on – check back later!"),
                    color = Color.White,
                    fontSize = 16.sp,
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    val diff = week.totalMs - week.prevTotalMs
                    StatCard(
                        tr("Gesamt", "Total"),
                        PlayTime.fmt(week.totalMs),
                        if (week.prevTotalMs > 0) (if (diff >= 0) "+" else "−") + PlayTime.fmt(abs(diff)) + tr(" zur Vorwoche", " vs. last week") else "",
                        accent,
                    )
                    week.games.firstOrNull()?.let { (pkg, ms) ->
                        StatCard(tr("Meistgespielt", "Most played"), labels[pkg] ?: pkg, PlayTime.fmt(ms), accent)
                    }
                    if (week.longestPkg != null && week.longestMs > 0) {
                        StatCard(tr("Längste Session", "Longest session"), PlayTime.fmt(week.longestMs), labels[week.longestPkg] ?: "", accent)
                    }
                }
                Spacer(Modifier.height(24.dp))
                // Balken pro Tag
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(150.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    week.days.forEachIndexed { i, (day, ms) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            if (ms >= 60_000L) Text(PlayTime.fmt(ms).replace(" Min", "m").replace(" Std", "h"), color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                            Spacer(Modifier.height(4.dp))
                            Box(
                                Modifier
                                    .width(28.dp)
                                    .height((100f * ms / maxDay).coerceAtLeast(3f).dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (i == week.days.size - 1) accent else accent.copy(alpha = 0.55f)),
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(day, color = Color.White.copy(alpha = if (i == week.days.size - 1) 1f else 0.6f), fontSize = 12.sp)
                        }
                    }
                }
                if (week.games.size > 1) {
                    Spacer(Modifier.height(20.dp))
                    week.games.take(4).forEach { (pkg, ms) ->
                        Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(labels[pkg] ?: pkg, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            Text(PlayTime.fmt(ms), color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            KeyHints(if (InputMode.touch) tr("B Schließen", "B Close") else trk("A / B zum Schließen", "A / B to close"))
        }
    }
}

@Composable
private fun StatCard(title: String, big: String, small: String, accent: Color) {
    Column(
        Modifier
            .widthIn(min = 150.dp, max = 240.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .padding(16.dp),
    ) {
        Text(title, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(4.dp))
        Text(big, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        if (small.isNotEmpty()) Text(small, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, maxLines = 1)
    }
}

// =====================================================================
//  Startanimation beim Spielstart
// =====================================================================

@Composable
fun LaunchOverlay(icon: ImageBitmap, label: String, tint: Color) {
    val anim = remember { androidx.compose.animation.core.Animatable(0f) }
    val from = remember { LastTile.rect }
    LaunchedEffect(Unit) {
        Haptics.launch()
        anim.animateTo(1f, androidx.compose.animation.core.tween(1150, easing = androidx.compose.animation.core.LinearEasing))
    }
    val t = anim.value
    // Phase 1: Kachel wächst über den ganzen Bildschirm, Phase 2: Lichtring und Name
    val e = androidx.compose.animation.core.FastOutSlowInEasing.transform((t / 0.45f).coerceIn(0f, 1f))
    val t2 = ((t - 0.35f) / 0.65f).coerceIn(0f, 1f)
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val W = with(density) { maxWidth.toPx() }
        val H = with(density) { maxHeight.toPx() }
        val f = from ?: androidx.compose.ui.geometry.Rect(W / 2 - 60f, H / 2 - 60f, W / 2 + 60f, H / 2 + 60f)
        fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k
        val x = lerp(f.left, 0f, e)
        val y = lerp(f.top, 0f, e)
        val w = lerp(f.width, W, e)
        val h = lerp(f.height, H, e)
        val r = with(density) { lerp(22f, 0f, e).dp }
        Box(
            Modifier
                .offset { androidx.compose.ui.unit.IntOffset(x.roundToInt(), y.roundToInt()) }
                .size(with(density) { w.toDp() }, with(density) { h.toDp() })
                .clip(RoundedCornerShape(r))
                .background(
                    androidx.compose.ui.graphics.Brush.radialGradient(
                        listOf(tint.copy(alpha = 1f).compositeOver(Color.Black, 0.55f), Color.Black),
                        radius = maxOf(w, h) * 0.75f,
                    ),
                ),
        )
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val maxR = hypot(size.width, size.height) / 2f
            if (t2 > 0f) {
                drawCircle(tint.copy(alpha = (0.55f * (1f - t2)).coerceAtLeast(0f)), maxR * t2, c, style = Stroke(18f * (1f - t2) + 2f))
                drawCircle(tint.copy(alpha = 0.18f * t2), maxR * 0.35f * (0.6f + 0.4f * t2), c)
            }
        }
        // Icon fliegt von der Kachel in die Mitte und wächst
        val startSize = with(density) { f.width.toDp() }
        val iconSize = lerp(startSize.value, 150f, e).dp
        val iconPx = with(density) { iconSize.toPx() }
        val ix = lerp(f.left, (W - iconPx) / 2f, e)
        val iy = lerp(f.top, (H - iconPx) / 2f - with(density) { 24.dp.toPx() } * e, e)
        Image(
            icon,
            contentDescription = null,
            modifier = Modifier
                .offset { androidx.compose.ui.unit.IntOffset(ix.roundToInt(), iy.roundToInt()) }
                .size(iconSize)
                .clip(RoundedCornerShape(28.dp)),
        )
        Text(
            label,
            color = Color.White.copy(alpha = t2),
            fontSize = 26.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = 80.dp + 12.dp * (1f - t2)),
        )
    }
}

/** Position der zuletzt ausgewählten Spielkachel (für den Start-Übergang). */
object LastTile {
    var rect: androidx.compose.ui.geometry.Rect? = null
}

private fun Color.compositeOver(bg: Color, amount: Float): Color =
    Color(
        red * (1 - amount) + bg.red * amount,
        green * (1 - amount) + bg.green * amount,
        blue * (1 - amount) + bg.blue * amount,
        1f,
    )

// =====================================================================
//  Trailer-Vorschau im Store: Kachel wächst fließend zum Video-Fenster,
//  der Trailer läuft dabei schon. Nichts liegt über dem Video (YouTube-Regeln).
// =====================================================================

@Composable
fun GameCard(
    yt: String?,
    game: CatalogGame,
    icon: ImageBitmap?,
    installed: Boolean,
    info: GameUpdates.Info?,
    from: androidx.compose.ui.geometry.Rect?,
    sound: Boolean,
    volume: Int,
    accent: Color,
    host: TrailerHost,
    onClose: () -> Unit,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val p = remember(game.pkg) { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(game.pkg) {
        p.animateTo(1f, androidx.compose.animation.core.tween(600, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    val bot = GameUpdates.botInfo(game.pkg)
    val shots = bot?.shots.orEmpty().map { if (it.contains('=')) it else "$it=w480" }
    LaunchedEffect(game.pkg) {
        HeroArt.load(ctx, game.pkg)
        if (shots.isNotEmpty()) NewsHub.loadImages(ctx, shots)
    }
    val hero = HeroArt.images[game.pkg]
    val t = p.value
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f * t))
            .clickable(onClick = onClose),
    ) {
        val W = with(density) { maxWidth.toPx() }
        val H = with(density) { maxHeight.toPx() }
        val pad = with(density) { 18.dp.toPx() }
        val gap = with(density) { 10.dp.toPx() }
        val tall = H > W * 0.75f
        // Karte: links Trailer (16:9) mit Screenshot-Leiste darunter, rechts Infos
        val cw = minOf(W * (if (tall) 0.94f else 0.8f), with(density) { 1200.dp.toPx() })
        val vw = cw * 0.58f
        var vh = vw * 9f / 16f
        var sh = if (shots.isEmpty()) 0f else ((vw - gap * 3) / 4f) * 9f / 16f
        var ch = pad * 2 + vh + (if (sh > 0) gap + sh else 0f)
        // zu hoch für den Bildschirm → etwas kleiner
        if (ch > H * 0.9f) {
            val k = (H * 0.9f - pad * 2) / (ch - pad * 2)
            vh *= k
            sh *= k
            ch = H * 0.9f
        }
        val vwFit = vh * 16f / 9f
        val cx = (W - cw) / 2f
        val cy = (H - ch) / 2f
        val f = from ?: androidx.compose.ui.geometry.Rect(cx + cw * 0.4f, cy + ch * 0.4f, cx + cw * 0.6f, cy + ch * 0.6f)
        fun lerp(a: Float, b: Float) = a + (b - a) * t
        val x = lerp(f.left, cx)
        val y = lerp(f.top, cy)
        val w = lerp(f.width, cw).coerceAtLeast(1f)
        val h = lerp(f.height, ch).coerceAtLeast(1f)
        val vx = lerp(f.left, cx + pad)
        val vy = lerp(f.top, cy + pad)
        val vW = lerp(f.width, vwFit).coerceAtLeast(1f)
        val vH = lerp(f.height, vh).coerceAtLeast(1f)
        val radius = with(density) { (26f - 6f * t).dp }

        // Kartenhintergrund
        Box(
            Modifier
                .offset { androidx.compose.ui.unit.IntOffset(x.roundToInt(), y.roundToInt()) }
                .size(with(density) { w.toDp() }, with(density) { h.toDp() })
                .clip(RoundedCornerShape(radius))
                .background(Color(0xF2161920))
                .border(2.dp, accent.copy(alpha = 0.7f * t), RoundedCornerShape(radius))
                .clickable(enabled = false) {},
        )

        if (yt != null) {
            // Das Video ist ein normales Android-View über der Oberfläche (siehe TrailerHost); nichts liegt darüber
            androidx.compose.runtime.SideEffect {
                host.place(yt, vx.roundToInt(), vy.roundToInt(), vW.roundToInt(), vH.roundToInt(), sound, volume)
            }
            androidx.compose.runtime.DisposableEffect(yt) {
                onDispose { host.hide() }
            }
        } else {
            // Kein Trailer im Play Store: großes Titelbild des Spiels, sonst Icon
            Box(
                Modifier
                    .offset { androidx.compose.ui.unit.IntOffset(vx.roundToInt(), vy.roundToInt()) }
                    .size(with(density) { vW.toDp() }, with(density) { vH.toDp() })
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.06f)),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    hero != null -> Image(hero, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    icon != null -> Image(
                        icon,
                        contentDescription = null,
                        modifier = Modifier
                            .size(with(density) { (minOf(vW, vH) * 0.7f).toDp() })
                            .clip(RoundedCornerShape(28.dp)),
                    )
                }
                if (hero != null) {
                    Text(
                        tr("Kein Trailer verfügbar", "No trailer available"),
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 11.sp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }

        val ia = ((t - 0.45f) / 0.55f).coerceIn(0f, 1f)
        // Screenshots unter dem Trailer
        if (sh > 0f) {
            Row(
                Modifier
                    .offset { androidx.compose.ui.unit.IntOffset((cx + pad).roundToInt(), (cy + pad + vh + gap).roundToInt()) }
                    .size(with(density) { vwFit.toDp() }, with(density) { sh.toDp() })
                    .graphicsLayer { alpha = ia },
                horizontalArrangement = Arrangement.spacedBy(with(density) { gap.toDp() }),
            ) {
                shots.take(4).forEach { u ->
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.06f)),
                    ) {
                        NewsHub.images[u]?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                    }
                }
            }
        }

        // Infos rechts
        Column(
            Modifier
                .offset { androidx.compose.ui.unit.IntOffset((cx + pad * 2 + vwFit).roundToInt(), (cy + pad).roundToInt()) }
                .size(with(density) { (cw - vwFit - pad * 3).toDp() }, with(density) { (ch - pad * 2).toDp() })
                .graphicsLayer {
                    alpha = ia
                    translationX = (1f - ia) * 24.dp.toPx()
                },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Image(icon, contentDescription = null, modifier = Modifier.size(52.dp).clip(RoundedCornerShape(13.dp)))
                    Spacer(Modifier.width(12.dp))
                }
                Column {
                    Text(
                        game.name,
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        lineHeight = 22.sp,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    if (bot?.developer?.isNotBlank() == true) {
                        Text(bot.developer, color = accent, fontSize = 13.sp, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            // Kennzahlen in einer Zeile
            val facts = listOfNotNull(
                if (game.score > 0) "★ " + String.format(java.util.Locale.GERMAN, "%.1f", game.score) else null,
                game.genre.takeIf { it.isNotEmpty() },
                bot?.installs?.takeIf { it.isNotBlank() }?.let { it + tr(" Downloads", " downloads") },
                bot?.age?.takeIf { it.isNotBlank() },
            )
            Text(facts.joinToString("   ·   "), color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp, maxLines = 2)
            Spacer(Modifier.height(4.dp))
            Text(
                (if (installed) tr("● Installiert", "● Installed") else tr("Nicht installiert", "Not installed")) +
                    (bot?.released?.takeIf { it.isNotBlank() }?.let { "   ·   " + tr("seit ", "since ") + it } ?: ""),
                color = if (installed) Color(0xFF6FE3A1) else Color.White.copy(alpha = 0.5f),
                fontSize = 12.sp,
                maxLines = 1,
            )
            val sum = bot?.summary.orEmpty()
            if (sum.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(sum, color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp, lineHeight = 19.sp, maxLines = 4, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            val news = info?.text?.trim().orEmpty()
            if (news.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    tr("Neu im Spiel", "What's new") + info?.date.orEmpty().let { if (it.isNotBlank()) "  ·  $it" else "" },
                    color = accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    news,
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            Spacer(Modifier.weight(1f))
            KeyHints(
                if (installed) trk("A Spielen   Y Merken   B Schließen", "A Play   Y Wishlist   B Close")
                else trk("A Im Play Store   Y Merken   B Schließen", "A Play Store   Y Wishlist   B Close"),
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 13.sp,
            )
        }
    }
}

/**
 * Offizieller YouTube-Player (IFrame-API) in einer WebView – als normales Android-View direkt über der
 * Compose-Oberfläche. In Compose eingebettet bleibt das Videobild schwarz (nur Ton).
 */
class TrailerHost(private val act: android.app.Activity, private val onOpenLink: (String) -> Unit) {
    private var web: android.webkit.WebView? = null
    private var cur: String? = null

    private fun root(): android.widget.FrameLayout? = act.findViewById(android.R.id.content)

    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    fun place(yt: String, x: Int, y: Int, w: Int, h: Int, sound: Boolean, volume: Int) {
        Ambient.duck(sound)
        val r = root() ?: return
        var v = web
        if (v == null || cur != yt) {
            hide()
            val origin = "https://" + act.packageName
            val html = """
                <!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
                <style>html,body,#p{margin:0;width:100%;height:100%;background:#000;overflow:hidden}</style></head>
                <body><div id="p"></div>
                <script src="https://www.youtube.com/iframe_api"></script>
                <script>
                var player;
                function onYouTubeIframeAPIReady(){
                  player=new YT.Player('p',{width:'100%',height:'100%',videoId:'$yt',
                    playerVars:{autoplay:1,playsinline:1,rel:0,mute:${if (sound) 0 else 1},origin:'$origin'},
                    events:{onReady:function(e){
                      ${if (sound) "e.target.unMute();e.target.setVolume($volume);" else "e.target.mute();"}
                      e.target.playVideo();
                    }}});
                }
                </script></body></html>
            """.trimIndent()
            v = android.webkit.WebView(act).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                settings.javaScriptEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                webChromeClient = android.webkit.WebChromeClient()
                // Links aus dem Player (z. B. YouTube-Logo) im Browser/YouTube öffnen, nicht hier drin
                webViewClient = object : android.webkit.WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: android.webkit.WebView, request: android.webkit.WebResourceRequest): Boolean {
                        if (!request.isForMainFrame) return false
                        val u = request.url.toString()
                        if (NetGuard.isLinkOk(u)) onOpenLink(u)
                        return true
                    }
                }
                loadDataWithBaseURL("$origin/", html, "text/html", "utf-8", null)
            }
            r.addView(v, android.widget.FrameLayout.LayoutParams(w, h).apply {
                leftMargin = x
                topMargin = y
            })
            web = v
            cur = yt
            return
        }
        val lp = v.layoutParams as android.widget.FrameLayout.LayoutParams
        if (lp.width != w || lp.height != h || lp.leftMargin != x || lp.topMargin != y) {
            lp.width = w
            lp.height = h
            lp.leftMargin = x
            lp.topMargin = y
            v.layoutParams = lp
        }
    }

    fun hide() {
        Ambient.duck(false)
        val v = web ?: return
        web = null
        cur = null
        try {
            root()?.removeView(v)
            v.loadUrl("about:blank")
            v.destroy()
        } catch (_: Exception) {
        }
    }
}
