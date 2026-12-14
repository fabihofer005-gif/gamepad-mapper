package io.github.sds100.keymapper.base.padmapper

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
                tr("Drück Tasten und bewege die Sticks. Beenden: B 1 Sekunde halten.", "Press buttons and move the sticks. Exit: hold B for 1 second."),
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(22.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TriggerBar("L2", lt, accent)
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
                            r.forEach { (name, code) -> PadKey(name, code in p, accent) }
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
                    TriggerBar("R2", rt, accent)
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

    class Opt(val text: String, val active: Boolean, val run: () -> Unit)

    val opts = buildList {
        add(
            Opt(if (fav) tr("★ Favorit (an)", "★ Favourite (on)") else tr("☆ Als Favorit markieren", "☆ Mark as favourite"), fav) {
                GameLibrary.setFav(ctx, pkg, !fav)
                ver++
                onChanged()
            },
        )
        add(
            Opt(tr("Sammlung: keine", "Collection: none"), current == null) {
                GameLibrary.setCollection(ctx, pkg, null)
                ver++
                onChanged()
            },
        )
        cols.forEach { c ->
            add(
                Opt(tr("Sammlung: ", "Collection: ") + c, current == c) {
                    GameLibrary.setCollection(ctx, pkg, c)
                    ver++
                    onChanged()
                },
            )
        }
        add(Opt(tr("+ Neue Sammlung …", "+ New collection …"), false) { onNewCollection() })
        add(Opt(tr("Aus der Liste entfernen", "Remove from list"), false) { onRemove() })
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
                        SoundFx.move()
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        sel = (sel + 1) % opts.size
                        SoundFx.move()
                        true
                    }
                    KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        SoundFx.confirm()
                        opts.getOrNull(sel)?.run?.invoke()
                        true
                    }
                    KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X -> {
                        SoundFx.back()
                        onClose()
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
            Spacer(Modifier.height(14.dp))
            opts.forEachIndexed { i, o ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (i == sel) accent.copy(alpha = 0.3f) else Color.Transparent)
                        .clickable {
                            sel = i
                            SoundFx.confirm()
                            o.run()
                        }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(o.text, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    if (o.active) Text("✓", color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// =====================================================================
//  Wochenrückblick
// =====================================================================

@Composable
fun WeekReview(accent: Color, name: String, onEditProfile: () -> Unit, onClose: () -> Unit) {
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
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.15f))
                        .clickable(onClick = onEditProfile)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(tr("X  Profil bearbeiten", "X  Edit profile"), color = Color.White, fontSize = 13.sp)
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
            Text(tr("A / B zum Schließen", "A / B to close"), color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp)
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
    LaunchedEffect(Unit) {
        anim.animateTo(1f, androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    val t = anim.value
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = (t * 1.4f).coerceAtMost(1f))),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val maxR = hypot(size.width, size.height) / 2f
            // Lichtring, der sich ausbreitet
            drawCircle(tint.copy(alpha = (0.55f * (1f - t)).coerceAtLeast(0f)), maxR * t, c, style = Stroke(18f * (1f - t) + 2f))
            drawCircle(tint.copy(alpha = 0.18f * t), maxR * 0.35f * (0.6f + 0.4f * t), c)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val s = 0.7f + 0.5f * t
            Image(
                icon,
                contentDescription = null,
                modifier = Modifier
                    .size((120 * s).dp)
                    .clip(RoundedCornerShape((28 * s).dp)),
            )
            Spacer(Modifier.height(18.dp))
            Text(
                label,
                color = Color.White.copy(alpha = ((t - 0.3f) * 2f).coerceIn(0f, 1f)),
                fontSize = 26.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

// =====================================================================
//  Intro "Sunset": Sonnenuntergang am Meer mit Palmen und Neon-Schrift
//  (eigener Look im Stil eines Sommer-Abends in Florida – keine fremden Logos oder Grafiken)
// =====================================================================

private val SunsetSky = listOf(
    Color(0xFF140A2E),
    Color(0xFF3A1452),
    Color(0xFF8A2468),
    Color(0xFFE2487A),
    Color(0xFFFF8A4C),
    Color(0xFFFFC56E),
)

/** t: 0..1 Fortschritt (Einblenden, Sonne steigt), sway: Palmen wiegen (-1..1), shimmer: 0..1 fortlaufend */
@Composable
fun SunsetBackdrop(t: Float, sway: Float, shimmer: Float) {
    val grain = remember { List(260) { Triple(Math.random().toFloat(), Math.random().toFloat(), Math.random().toFloat()) } }
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val horizon = h * 0.64f
        // Himmel
        drawRect(
            androidx.compose.ui.graphics.Brush.verticalGradient(SunsetSky, startY = 0f, endY = horizon),
            size = androidx.compose.ui.geometry.Size(w, horizon),
        )
        // Sonne mit Glühen, steigt leicht auf
        val sunR = minOf(w, h) * 0.2f
        val sunY = horizon + sunR * 0.55f - sunR * 0.5f * t
        val sun = Offset(w * 0.5f, sunY)
        drawCircle(
            androidx.compose.ui.graphics.Brush.radialGradient(
                listOf(Color(0xFFFFD27A).copy(alpha = 0.55f), Color(0xFFFF6B6B).copy(alpha = 0.25f), Color.Transparent),
                center = sun,
                radius = sunR * 3.2f,
            ),
            radius = sunR * 3.2f,
            center = sun,
        )
        drawCircle(
            androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(Color(0xFFFFF1B0), Color(0xFFFFB25C), Color(0xFFFF5F7E)),
                startY = sunY - sunR,
                endY = sunY + sunR,
            ),
            radius = sunR,
            center = sun,
        )
        // Meer
        drawRect(
            androidx.compose.ui.graphics.Brush.verticalGradient(
                listOf(Color(0xFF5A1E5E), Color(0xFF26103F), Color(0xFF0B0718)),
                startY = horizon,
                endY = h,
            ),
            topLeft = Offset(0f, horizon),
            size = androidx.compose.ui.geometry.Size(w, h - horizon),
        )
        // Spiegelung der Sonne: flimmernde Streifen
        for (i in 0 until 14) {
            val k = i / 14f
            val y = horizon + (h - horizon) * (0.04f + k * 0.9f)
            val half = sunR * (1.1f - k * 0.7f) * (0.75f + 0.25f * kotlin.math.sin((shimmer * 6.283f) + i * 1.7f))
            drawLine(
                Color(0xFFFFB46B).copy(alpha = (0.55f - k * 0.45f) * t),
                Offset(w * 0.5f - half, y),
                Offset(w * 0.5f + half, y),
                strokeWidth = 4f - k * 2f,
            )
        }
        // Palmen links und rechts
        palm(Offset(w * 0.08f, h * 1.02f), h * 0.78f, -1f, sway)
        palm(Offset(w * 0.19f, h * 1.05f), h * 0.58f, -1f, sway * 0.8f)
        palm(Offset(w * 0.92f, h * 1.02f), h * 0.72f, 1f, -sway)
        // Filmkorn
        grain.forEach { (gx, gy, ga) ->
            val jitter = (shimmer * 997f + gx * 313f) % 1f
            drawCircle(Color.White.copy(alpha = 0.04f + 0.05f * ga), 1.4f, Offset(((gx + jitter * 0.01f) % 1f) * w, gy * h))
        }
        // Abdunkeln am Rand (Vignette)
        drawRect(
            androidx.compose.ui.graphics.Brush.radialGradient(
                listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)),
                center = Offset(w / 2f, h * 0.45f),
                radius = maxOf(w, h) * 0.75f,
            ),
        )
        // Einblenden aus Schwarz
        drawRect(Color.Black.copy(alpha = (1f - t * 1.6f).coerceIn(0f, 1f)))
    }
}

/** Palmen-Silhouette: gebogener Stamm, Wedel an der Krone */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.palm(base: Offset, height: Float, lean: Float, sway: Float) {
    val dark = Color(0xFF120717)
    val top = Offset(base.x + lean * height * 0.22f + sway * height * 0.02f, base.y - height)
    val trunk = androidx.compose.ui.graphics.Path().apply {
        moveTo(base.x - height * 0.025f, base.y)
        quadraticBezierTo(base.x + lean * height * 0.02f, base.y - height * 0.55f, top.x - height * 0.01f, top.y)
        lineTo(top.x + height * 0.012f, top.y)
        quadraticBezierTo(base.x + lean * height * 0.06f, base.y - height * 0.5f, base.x + height * 0.03f, base.y)
        close()
    }
    drawPath(trunk, dark)
    // Wedel
    val fronds = listOf(-160f, -125f, -95f, -60f, -25f, 10f, 35f)
    fronds.forEachIndexed { i, deg ->
        val a = Math.toRadians((deg + sway * 6f + lean * 4f).toDouble())
        val len = height * (0.28f + 0.06f * ((i % 3) / 2f))
        val tip = Offset(top.x + (kotlin.math.cos(a) * len).toFloat(), top.y + (kotlin.math.sin(a) * len).toFloat() + len * 0.35f)
        val mid = Offset((top.x + tip.x) / 2f, minOf(top.y, tip.y) - len * 0.12f)
        val leaf = androidx.compose.ui.graphics.Path().apply {
            moveTo(top.x, top.y)
            quadraticBezierTo(mid.x, mid.y - len * 0.06f, tip.x, tip.y)
            quadraticBezierTo(mid.x, mid.y + len * 0.08f, top.x, top.y + len * 0.03f)
            close()
        }
        drawPath(leaf, dark)
    }
}
