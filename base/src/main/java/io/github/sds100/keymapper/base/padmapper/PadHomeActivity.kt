package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.provider.Settings
import android.view.InputDevice
import android.view.KeyEvent
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/**
 * Startbildschirm von PadMapper im Konsolen-Stil (eigenes Design).
 * Bedienbar per Touch und per Controller (Steuerkreuz/Stick, A, B, X, Y, L1/R1).
 */
class PadHomeActivity : ComponentActivity() {

    private var resumeTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        ProfileStore.init(this)
        val boot = savedInstanceState == null
        setContent {
            PadHome(
                tick = resumeTick,
                startWithBoot = boot,
                actions = HomeActions(
                    play = { pkg -> launchGame(pkg) },
                    editControls = { pkg ->
                        GameLibrary.requestEditor(this, pkg)
                        launchGame(pkg)
                    },
                    openAccessibility = { openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS) },
                    openKeyboards = { openSettings(Settings.ACTION_INPUT_METHOD_SETTINGS) },
                    openAdvanced = {
                        try {
                            startActivity(Intent().setClassName(packageName, "io.github.sds100.keymapper.MainActivity"))
                        } catch (_: Exception) {
                        }
                    },
                ),
            )
        }
    }

    override fun onResume() {
        super.onResume()
        ProfileStore.init(this)
        resumeTick++
    }

    private fun launchGame(pkg: String) {
        val i = packageManager.getLaunchIntentForPackage(pkg) ?: return
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(i)
        } catch (_: Exception) {
        }
    }

    private fun openSettings(action: String) {
        try {
            startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }
}

class HomeActions(
    val play: (String) -> Unit,
    val editControls: (String) -> Unit,
    val openAccessibility: () -> Unit,
    val openKeyboards: () -> Unit,
    val openAdvanced: () -> Unit,
)

private class GameEntry(
    val pkg: String,
    val label: String,
    val icon: ImageBitmap,
    val color: Color,
)

private class CheckItem(
    val icon: ImageVector,
    val label: String,
    val detail: String,
    val ok: Boolean,
)

private val BootBlue = Color(0xFF0B1530)

// ======================= Zustand des Systems =======================

private fun accessibilityOn(ctx: Context): Boolean {
    val list = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    return list.split(':').any { it.startsWith(ctx.packageName + "/") }
}

private fun imeEnabled(ctx: Context): Boolean = try {
    val imm = ctx.getSystemService(InputMethodManager::class.java)
    imm.enabledInputMethodList.any { it.packageName == ctx.packageName }
} catch (_: Exception) {
    false
}

private fun controllerName(): String? = try {
    InputDevice.getDeviceIds().asSequence()
        .mapNotNull { InputDevice.getDevice(it) }
        .firstOrNull { d ->
            !d.isVirtual && (
                (d.sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                    (d.sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                )
        }?.name
} catch (_: Exception) {
    null
}

private fun systemChecks(ctx: Context): List<CheckItem> {
    val acc = accessibilityOn(ctx)
    val ime = imeEnabled(ctx)
    val pad = controllerName()
    return listOf(
        CheckItem(Icons.Rounded.Accessibility, "Bedienungshilfe", if (acc) "aktiv" else "ausgeschaltet", acc),
        CheckItem(Icons.Rounded.Keyboard, "PadMapper-Tastatur", if (ime) "bereit" else "nicht aktiviert", ime),
        CheckItem(Icons.Rounded.SportsEsports, "Controller", pad ?: "nicht verbunden", pad != null),
    )
}

// ======================= Spiele laden =======================

private fun dominantColor(b: Bitmap): Color {
    val s = Bitmap.createScaledBitmap(b, 16, 16, true)
    var r = 0.0
    var g = 0.0
    var bl = 0.0
    var w = 0.0
    for (x in 0 until 16) {
        for (y in 0 until 16) {
            val c = s.getPixel(x, y)
            val a = (c ushr 24 and 0xFF) / 255.0
            if (a < 0.5) continue
            val cr = (c shr 16 and 0xFF) / 255.0
            val cg = (c shr 8 and 0xFF) / 255.0
            val cb = (c and 0xFF) / 255.0
            val mx = maxOf(cr, cg, cb)
            val mn = minOf(cr, cg, cb)
            // Kräftige Farben zählen mehr als Grau/Weiß/Schwarz
            val weight = 0.15 + (mx - mn) * 2.0
            r += cr * weight
            g += cg * weight
            bl += cb * weight
            w += weight
        }
    }
    if (w <= 0.0) return BootBlue
    val base = Color((r / w).toFloat(), (g / w).toFloat(), (bl / w).toFloat())
    // Dunkel und satt für den Hintergrund
    return lerp(base, Color.Black, 0.55f)
}

private fun loadGames(ctx: Context): List<GameEntry> {
    val pm = ctx.packageManager
    return GameLibrary.games(ctx).mapNotNull { pkg ->
        try {
            val ai = pm.getApplicationInfo(pkg, 0)
            val label = pm.getApplicationLabel(ai).toString()
            val bmp = pm.getApplicationIcon(pkg).toBitmap(192, 192)
            GameEntry(pkg, label, bmp.asImageBitmap(), dominantColor(bmp))
        } catch (_: Exception) {
            null
        }
    }.sortedBy { it.label.lowercase() }
}

private fun loadAddable(ctx: Context, exclude: Set<String>): List<GameEntry> {
    val pm = ctx.packageManager
    return GameLibrary.launchablePackages(ctx).filter { it !in exclude }.mapNotNull { pkg ->
        try {
            val ai = pm.getApplicationInfo(pkg, 0)
            val label = pm.getApplicationLabel(ai).toString()
            val bmp = pm.getApplicationIcon(pkg).toBitmap(128, 128)
            GameEntry(pkg, label, bmp.asImageBitmap(), Color.Black)
        } catch (_: Exception) {
            null
        }
    }.sortedBy { it.label.lowercase() }
}

private fun profileInfo(pkg: String): String {
    val p = ProfileStore.forPackage(pkg) ?: return "Noch keine Steuerung – mit X einrichten"
    if (p.elements.isEmpty()) return "Noch keine Steuerung – mit X einrichten"
    val buttons = p.elements.count { it.type == ElemType.BUTTON }
    val parts = mutableListOf<String>()
    if (buttons > 0) parts.add(if (buttons == 1) "1 Taste" else "$buttons Tasten")
    if (p.elements.any { it.type == ElemType.JOYSTICK }) parts.add("L-Stick")
    if (p.elements.any { it.type == ElemType.CAMERA }) parts.add("R-Stick")
    return "Steuerung: " + parts.joinToString(" · ")
}

// ======================= Oberfläche =======================

private const val TAB_GAMES = 0
private const val TAB_SETTINGS = 1
private const val SETTINGS_COUNT = 4

@Composable
private fun PadHome(tick: Int, startWithBoot: Boolean, actions: HomeActions) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var booting by remember { mutableStateOf(startWithBoot) }
    var checks by remember { mutableStateOf(systemChecks(ctx)) }
    var games by remember { mutableStateOf<List<GameEntry>>(emptyList()) }
    var selected by remember { mutableIntStateOf(0) }
    var tab by remember { mutableIntStateOf(TAB_GAMES) }
    var settingSel by remember { mutableIntStateOf(0) }
    var diagOn by remember { mutableStateOf(GameLibrary.diagEnabled(ctx)) }
    var picker by remember { mutableStateOf(false) }
    var removeAsk by remember { mutableStateOf<GameEntry?>(null) }
    var refresh by remember { mutableIntStateOf(0) }

    LaunchedEffect(tick, refresh) {
        checks = systemChecks(ctx)
        val loaded = withContext(Dispatchers.Default) { loadGames(ctx) }
        val prevPkg = games.getOrNull(selected)?.pkg
        games = loaded
        val idx = loaded.indexOfFirst { it.pkg == prevPkg }
        selected = if (idx >= 0) idx else selected.coerceIn(0, loaded.size)
    }
    // Controller an-/abstecken bemerken
    LaunchedEffect(Unit) {
        while (true) {
            delay(3000)
            checks = systemChecks(ctx)
        }
    }

    val addIndex = games.size // letzte Kachel = "Spiel hinzufügen"
    val current = games.getOrNull(selected)
    val bgColor = if (booting) BootBlue else current?.color ?: Color(0xFF1A1A19)

    val focus = remember { FocusRequester() }
    LaunchedEffect(booting, picker, removeAsk) {
        try {
            focus.requestFocus()
        } catch (_: Exception) {
        }
    }

    fun primary() {
        if (tab == TAB_GAMES) {
            if (selected == addIndex) picker = true else current?.let { actions.play(it.pkg) }
        } else {
            when (settingSel) {
                0 -> actions.openAccessibility()
                1 -> actions.openKeyboards()
                2 -> {
                    diagOn = !diagOn
                    GameLibrary.setDiag(ctx, diagOn)
                }
                3 -> actions.openAdvanced()
            }
        }
    }

    BackHandler(enabled = picker || removeAsk != null || tab != TAB_GAMES) {
        when {
            removeAsk != null -> removeAsk = null
            picker -> picker = false
            else -> tab = TAB_GAMES
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (booting || picker || removeAsk != null) return@onPreviewKeyEvent false
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (ev.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (tab == TAB_GAMES) selected = max(0, selected - 1)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (tab == TAB_GAMES) selected = (selected + 1).coerceAtMost(addIndex)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        if (tab == TAB_SETTINGS) settingSel = max(0, settingSel - 1)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (tab == TAB_SETTINGS) settingSel = (settingSel + 1).coerceAtMost(SETTINGS_COUNT - 1)
                        true
                    }
                    KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        primary()
                        true
                    }
                    KeyEvent.KEYCODE_BUTTON_X -> {
                        if (tab == TAB_GAMES && current != null) actions.editControls(current.pkg)
                        true
                    }
                    KeyEvent.KEYCODE_BUTTON_Y -> {
                        if (tab == TAB_GAMES && current != null) removeAsk = current
                        true
                    }
                    KeyEvent.KEYCODE_BUTTON_L1 -> {
                        tab = TAB_GAMES
                        true
                    }
                    KeyEvent.KEYCODE_BUTTON_R1 -> {
                        tab = TAB_SETTINGS
                        true
                    }
                    KeyEvent.KEYCODE_BUTTON_B -> {
                        if (tab != TAB_GAMES) {
                            tab = TAB_GAMES
                            true
                        } else {
                            false
                        }
                    }
                    else -> false
                }
            },
    ) {
        LivingBackground(bgColor)

        AnimatedVisibility(
            visible = booting,
            enter = fadeIn(),
            exit = fadeOut(tween(700)),
        ) {
            BootScreen(checks) { booting = false }
        }

        AnimatedVisibility(
            visible = !booting,
            enter = fadeIn(tween(900, delayMillis = 200)) + scaleIn(tween(900, delayMillis = 200), initialScale = 1.04f),
            exit = fadeOut(),
        ) {
            HomeScreen(
                games = games,
                selected = selected,
                tab = tab,
                checks = checks,
                settingSel = settingSel,
                diagOn = diagOn,
                onSelect = { i ->
                    if (i == selected) {
                        if (i == addIndex) picker = true else games.getOrNull(i)?.let { actions.play(it.pkg) }
                    } else {
                        selected = i
                    }
                },
                onLongPress = { i -> games.getOrNull(i)?.let { removeAsk = it } },
                onTab = { tab = it },
                onPlay = { current?.let { actions.play(it.pkg) } },
                onEdit = { current?.let { actions.editControls(it.pkg) } },
                onAdd = { picker = true },
                onSetting = { i ->
                    settingSel = i
                    primary()
                },
            )
        }

        if (picker) {
            AppPicker(
                exclude = games.map { it.pkg }.toSet(),
                onPick = { pkg ->
                    GameLibrary.add(ctx, pkg)
                    picker = false
                    scope.launch {
                        val loaded = withContext(Dispatchers.Default) { loadGames(ctx) }
                        games = loaded
                        selected = loaded.indexOfFirst { it.pkg == pkg }.coerceAtLeast(0)
                    }
                },
                onClose = { picker = false },
            )
        }

        removeAsk?.let { g ->
            ConfirmRemove(
                game = g,
                onYes = {
                    GameLibrary.remove(ctx, g.pkg)
                    removeAsk = null
                    refresh++
                },
                onNo = { removeAsk = null },
            )
        }
    }
}

// ----------------------- Bewegter Hintergrund -----------------------

@Composable
private fun LivingBackground(target: Color) {
    val color by animateColorAsState(target, tween(1100), label = "bg")
    val t = rememberInfiniteTransition(label = "bgAnim")
    val phase by t.animateFloat(
        0f,
        (2 * PI).toFloat(),
        infiniteRepeatable(tween(16000, easing = LinearEasing)),
        label = "phase",
    )
    val drift by t.animateFloat(
        0f,
        1f,
        infiniteRepeatable(tween(26000, easing = LinearEasing)),
        label = "drift",
    )
    val pulse by t.animateFloat(
        0.75f,
        1f,
        infiniteRepeatable(tween(5000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        // Grundverlauf
        drawRect(
            Brush.verticalGradient(
                listOf(lerp(color, Color.White, 0.06f), color, lerp(color, Color.Black, 0.7f)),
            ),
        )
        // Zwei weiche Lichtflecken, die langsam wandern
        val c1 = Offset(w * (0.22f + 0.08f * sin(phase)), h * (0.18f + 0.05f * sin(phase * 2f)))
        drawCircle(
            Brush.radialGradient(
                listOf(lerp(color, Color.White, 0.45f).copy(alpha = 0.32f * pulse), Color.Transparent),
                center = c1,
                radius = size.minDimension * 0.75f,
            ),
            radius = size.minDimension * 0.75f,
            center = c1,
        )
        val c2 = Offset(w * (0.85f - 0.06f * sin(phase + 1f)), h * (0.75f + 0.04f * sin(phase * 3f)))
        drawCircle(
            Brush.radialGradient(
                listOf(lerp(color, Color.White, 0.25f).copy(alpha = 0.22f), Color.Transparent),
                center = c2,
                radius = size.minDimension * 0.6f,
            ),
            radius = size.minDimension * 0.6f,
            center = c2,
        )
        // Fließende Lichtbänder
        for (i in 0 until 4) {
            val amp = h * (0.03f + i * 0.012f)
            val yBase = h * (0.58f + i * 0.085f)
            val k = (2f * PI.toFloat() / w) * (0.9f + i * 0.35f)
            val speed = 1f + i * 0.45f
            val path = Path()
            path.moveTo(0f, h)
            var x = 0f
            while (x <= w + 16f) {
                path.lineTo(x, yBase + amp * sin(k * x + phase * speed + i * 1.3f))
                x += 16f
            }
            path.lineTo(w, h)
            path.close()
            drawPath(
                path,
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.07f), Color.Transparent),
                    startY = yBase - amp,
                    endY = h,
                ),
            )
        }
        // Aufsteigende Lichtpunkte
        val n = 46
        for (j in 0 until n) {
            val rx = frac(sin(j * 12.9898f) * 43758.547f)
            val ry = frac(sin(j * 78.233f) * 12345.679f)
            val rs = frac(sin(j * 39.425f) * 24634.633f)
            val y = frac(ry - drift * (0.4f + rs * 0.9f)) * h
            val x = rx * w + 24f * sin(phase * (1f + rs) + j)
            val edge = (y / h).coerceIn(0f, 1f)
            drawCircle(
                Color.White.copy(alpha = (0.06f + 0.28f * rs) * (0.3f + 0.7f * edge)),
                radius = 1.5f + 4f * rs,
                center = Offset(x, y),
            )
        }
    }
}

private fun frac(v: Float): Float {
    val f = v - kotlin.math.floor(v)
    return if (f < 0f) f + 1f else f
}

// ----------------------- Startvorgang -----------------------

@Composable
private fun BootScreen(checks: List<CheckItem>, onDone: () -> Unit) {
    val logoAlpha = remember { Animatable(0f) }
    val spacing = remember { Animatable(28f) }
    val line = remember { Animatable(0f) }
    var shown by remember { mutableIntStateOf(0) }
    var resolved by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        launch { logoAlpha.animateTo(1f, tween(1000)) }
        launch { spacing.animateTo(8f, tween(1500, easing = FastOutSlowInEasing)) }
        delay(500)
        line.animateTo(1f, tween(800, easing = FastOutSlowInEasing))
        for (i in checks.indices) {
            shown = i + 1
            delay(420)
            resolved = i + 1
            delay(200)
        }
        delay(1000)
        onDone()
    }

    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Rounded.SportsEsports,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier
                .size(64.dp)
                .alpha(logoAlpha.value),
        )
        Spacer(Modifier.height(14.dp))
        Text(
            "PADMAPPER",
            color = Color.White,
            fontSize = 34.sp,
            fontWeight = FontWeight.Light,
            letterSpacing = spacing.value.sp,
            modifier = Modifier.alpha(logoAlpha.value),
        )
        Spacer(Modifier.height(18.dp))
        Box(
            Modifier
                .width(260.dp * line.value)
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.8f), Color.Transparent),
                    ),
                ),
        )
        Spacer(Modifier.height(30.dp))
        Column(Modifier.widthIn(max = 360.dp)) {
            checks.forEachIndexed { i, c ->
                AnimatedVisibility(
                    visible = i < shown,
                    enter = fadeIn(tween(450)) + slideInVertically(tween(450)) { it / 2 },
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                            if (i < resolved) {
                                Icon(
                                    if (c.ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (c.ok) Color(0xFF7CE0B0) else Color(0xFFFFC46B),
                                    modifier = Modifier.size(22.dp),
                                )
                            } else {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(c.label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        Text(
                            if (i < resolved) c.detail else "",
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

// ----------------------- Startbildschirm -----------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeScreen(
    games: List<GameEntry>,
    selected: Int,
    tab: Int,
    checks: List<CheckItem>,
    settingSel: Int,
    diagOn: Boolean,
    onSelect: (Int) -> Unit,
    onLongPress: (Int) -> Unit,
    onTab: (Int) -> Unit,
    onPlay: () -> Unit,
    onEdit: () -> Unit,
    onAdd: () -> Unit,
    onSetting: (Int) -> Unit,
) {
    var clock by remember { mutableStateOf(nowClock()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000)
            clock = nowClock()
        }
    }
    val pad = checks.getOrNull(2)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val side = if (maxWidth > 700.dp) 48.dp else 24.dp
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = side, vertical = 26.dp),
        ) {
            // Kopfzeile
            Row(verticalAlignment = Alignment.CenterVertically) {
                TabLabel("Spiele", tab == TAB_GAMES) { onTab(TAB_GAMES) }
                Spacer(Modifier.width(28.dp))
                TabLabel("Einstellungen", tab == TAB_SETTINGS) { onTab(TAB_SETTINGS) }
                Spacer(Modifier.weight(1f))
                Icon(
                    Icons.Rounded.SportsEsports,
                    contentDescription = null,
                    tint = if (pad?.ok == true) Color.White else Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (pad?.ok == true) pad.detail else "Kein Controller",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 180.dp),
                )
                Spacer(Modifier.width(18.dp))
                Text(clock, color = Color.White, fontSize = 15.sp)
            }

            Spacer(Modifier.height(26.dp))

            AnimatedContent(
                targetState = tab,
                transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(250)) },
                label = "tab",
                modifier = Modifier.weight(1f),
            ) { t ->
                if (t == TAB_GAMES) {
                    GamesTab(games, selected, checks, onSelect, onLongPress, onPlay, onEdit, onAdd) { onTab(TAB_SETTINGS) }
                } else {
                    SettingsTab(checks, settingSel, diagOn, onSetting)
                }
            }

            // Tastenhilfe
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                val hint = if (tab == TAB_GAMES) {
                    "A Spielen   X Steuerung   Y Entfernen   R1 Einstellungen"
                } else {
                    "A Auswählen   B Zurück   L1 Spiele"
                }
                Text(hint, color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp)
            }
        }
    }
}

private fun nowClock(): String = SimpleDateFormat("HH:mm", Locale.GERMAN).format(Date())

@Composable
private fun TabLabel(text: String, active: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text,
            color = if (active) Color.White else Color.White.copy(alpha = 0.55f),
            fontSize = 18.sp,
            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
        )
        Spacer(Modifier.height(5.dp))
        val w by animateDpAsState(if (active) 26.dp else 0.dp, tween(300), label = "tabLine")
        Box(
            Modifier
                .width(w)
                .height(3.dp)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GamesTab(
    games: List<GameEntry>,
    selected: Int,
    checks: List<CheckItem>,
    onSelect: (Int) -> Unit,
    onLongPress: (Int) -> Unit,
    onPlay: () -> Unit,
    onEdit: () -> Unit,
    onAdd: () -> Unit,
    onFixSetup: () -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(selected) {
        try {
            listState.animateScrollToItem(max(0, selected - 1))
        } catch (_: Exception) {
        }
    }
    val addIndex = games.size

    Column(Modifier.fillMaxSize()) {
        LazyRow(
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            contentPadding = PaddingValues(end = 40.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp),
        ) {
            itemsIndexed(games, key = { _, g -> g.pkg }) { i, g ->
                val sel = i == selected
                val s by animateDpAsState(if (sel) 112.dp else 80.dp, tween(250), label = "tile")
                Box(
                    Modifier
                        .size(s)
                        .clip(RoundedCornerShape(22.dp))
                        .border(if (sel) 3.dp else 0.dp, Color.White, RoundedCornerShape(22.dp))
                        .combinedClickable(
                            onClick = { onSelect(i) },
                            onLongClick = { onLongPress(i) },
                        ),
                ) {
                    Image(
                        g.icon,
                        contentDescription = g.label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            item(key = "add") {
                val sel = selected == addIndex
                val s by animateDpAsState(if (sel) 112.dp else 80.dp, tween(250), label = "tileAdd")
                Box(
                    Modifier
                        .size(s)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color.White.copy(alpha = if (sel) 0.22f else 0.12f))
                        .border(if (sel) 3.dp else 0.dp, Color.White, RoundedCornerShape(22.dp))
                        .clickable { onSelect(addIndex) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Spiel hinzufügen", tint = Color.White, modifier = Modifier.size(36.dp))
                }
            }
        }

        Spacer(Modifier.weight(1f))

        if (checks.take(2).any { !it.ok }) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.3f))
                    .clickable(onClick = onFixSetup)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = Color(0xFFFFC46B), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text("Einrichtung unvollständig – in den Einstellungen beheben", color = Color.White, fontSize = 14.sp)
            }
            Spacer(Modifier.height(18.dp))
        }

        val current = games.getOrNull(selected)
        AnimatedContent(
            targetState = current?.pkg ?: "__add__",
            transitionSpec = {
                (fadeIn(tween(400)) + slideInHorizontally(tween(400)) { it / 12 }) togetherWith fadeOut(tween(200))
            },
            label = "hero",
        ) { key ->
            val g = games.firstOrNull { it.pkg == key }
            Column {
                Text(
                    g?.label ?: "Spiel hinzufügen",
                    color = Color.White,
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (g != null) profileInfo(g.pkg) else "Wähle eine installierte App aus, die PadMapper steuern soll",
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 16.sp,
                )
                Spacer(Modifier.height(22.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (g != null) {
                        PillButton("Spielen", Icons.Rounded.PlayArrow, primary = true, onClick = onPlay)
                        PillButton("Steuerung", Icons.Rounded.Tune, primary = false, onClick = onEdit)
                    } else {
                        PillButton("App auswählen", Icons.Rounded.Add, primary = true, onClick = onAdd)
                    }
                }
            }
        }
    }
}

@Composable
private fun PillButton(text: String, icon: ImageVector, primary: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(if (primary) Color.White else Color.White.copy(alpha = 0.18f))
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fg = if (primary) Color(0xFF111111) else Color.White
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = fg, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SettingsTab(checks: List<CheckItem>, sel: Int, diagOn: Boolean, onSetting: (Int) -> Unit) {
    val acc = checks[0]
    val ime = checks[1]
    Column(
        Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SettingRow(
            icon = Icons.Rounded.Accessibility,
            title = "Bedienungshilfe",
            status = if (acc.ok) "Aktiv" else "Aus – zum Einschalten öffnen",
            ok = acc.ok,
            selected = sel == 0,
            onClick = { onSetting(0) },
        )
        SettingRow(
            icon = Icons.Rounded.Keyboard,
            title = "PadMapper-Tastatur",
            status = if (ime.ok) "Aktiviert – schaltet im Spiel automatisch um" else "Nicht aktiviert – zum Aktivieren öffnen",
            ok = ime.ok,
            selected = sel == 1,
            onClick = { onSetting(1) },
        )
        SettingRow(
            icon = Icons.Rounded.BugReport,
            title = "Diagnose im Spiel anzeigen",
            status = if (diagOn) "An" else "Aus",
            ok = null,
            selected = sel == 2,
            onClick = { onSetting(2) },
            trailing = {
                Switch(
                    checked = diagOn,
                    onCheckedChange = { onSetting(2) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color.White.copy(alpha = 0.4f),
                    ),
                )
            },
        )
        SettingRow(
            icon = Icons.Rounded.Settings,
            title = "Erweiterte Einstellungen",
            status = "Key-Mapper-Oberfläche öffnen",
            ok = null,
            selected = sel == 3,
            onClick = { onSetting(3) },
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Info, contentDescription = null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                "PadMapper basiert auf Key Mapper von sds100 (GPL-3.0).",
                color = Color.White.copy(alpha = 0.5f),
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    status: String,
    ok: Boolean?,
    selected: Boolean,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = if (selected) 0.2f else 0.08f))
            .border(if (selected) 2.dp else 0.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            Text(status, color = Color.White.copy(alpha = 0.65f), fontSize = 13.sp)
        }
        when {
            trailing != null -> trailing()
            ok == true -> Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF7CE0B0))
            ok == false -> Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = Color(0xFFFFC46B))
            else -> Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color.White.copy(alpha = 0.6f))
        }
    }
}

// ----------------------- App hinzufügen -----------------------

@Composable
private fun AppPicker(exclude: Set<String>, onPick: (String) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var apps by remember { mutableStateOf<List<GameEntry>?>(null) }
    var sel by remember { mutableIntStateOf(0) }
    val cols = 5
    val gridState = rememberLazyGridState()
    val focus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.Default) { loadAddable(ctx, exclude) }
        try {
            focus.requestFocus()
        } catch (_: Exception) {
        }
    }
    LaunchedEffect(sel) {
        try {
            gridState.animateScrollToItem(sel)
        } catch (_: Exception) {
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.75f))
            .clickable(onClick = onClose)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val n = apps?.size ?: 0
                when (ev.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        sel = max(0, sel - 1)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        sel = (sel + 1).coerceAtMost(max(0, n - 1))
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        sel = max(0, sel - cols)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        sel = (sel + cols).coerceAtMost(max(0, n - 1))
                        true
                    }
                    KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        apps?.getOrNull(sel)?.let { onPick(it.pkg) }
                        true
                    }
                    KeyEvent.KEYCODE_BUTTON_B -> {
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
                .fillMaxWidth(0.85f)
                .fillMaxSize(0.85f)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF15171C))
                .clickable(enabled = false) {}
                .padding(24.dp),
        ) {
            Text("Spiel hinzufügen", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Medium)
            Text("Wähle eine App aus, die in deiner Spielereihe erscheinen soll", color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp)
            Spacer(Modifier.height(18.dp))
            val list = apps
            if (list == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(cols),
                    state = gridState,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(list, key = { _, a -> a.pkg }) { i, a ->
                        val s = i == sel
                        Column(
                            Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = if (s) 0.16f else 0f))
                                .border(if (s) 2.dp else 0.dp, Color.White, RoundedCornerShape(16.dp))
                                .clickable { onPick(a.pkg) }
                                .padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Image(
                                a.icon,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(14.dp)),
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                a.label,
                                color = Color.White,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ----------------------- Entfernen bestätigen -----------------------

@Composable
private fun ConfirmRemove(game: GameEntry, onYes: () -> Unit, onNo: () -> Unit) {
    val focus = remember { FocusRequester() }
    var yes by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        try {
            focus.requestFocus()
        } catch (_: Exception) {
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.7f))
            .clickable(onClick = onNo)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (ev.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        yes = !yes
                        true
                    }
                    KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        if (yes) onYes() else onNo()
                        true
                    }
                    KeyEvent.KEYCODE_BUTTON_B -> {
                        onNo()
                        true
                    }
                    else -> false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xFF15171C))
                .clickable(enabled = false) {}
                .padding(26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                game.icon,
                contentDescription = null,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(18.dp)),
            )
            Spacer(Modifier.height(14.dp))
            Text("${game.label} aus der Liste entfernen?", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Text("Das Spiel bleibt installiert. Die Belegung ist dann aus.", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ChoiceButton("Behalten", active = !yes, onClick = onNo)
                ChoiceButton("Entfernen", active = yes, onClick = onYes)
            }
        }
    }
}

@Composable
private fun ChoiceButton(text: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(if (active) Color.White else Color.White.copy(alpha = 0.15f))
            .clickable(onClick = onClick)
            .padding(horizontal = 26.dp, vertical = 11.dp),
    ) {
        Text(text, color = if (active) Color(0xFF111111) else Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}
