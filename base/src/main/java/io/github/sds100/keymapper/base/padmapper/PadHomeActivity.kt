package io.github.sds100.keymapper.base.padmapper

import android.app.Activity
import android.content.ComponentName
import android.os.Build
import android.content.pm.PackageInstaller
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.MotionEvent
import android.widget.Toast
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.PhoneAndroid
import io.github.sds100.keymapper.base.R
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Feedback
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SignalWifiOff
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Battery4Bar
import androidx.compose.material.icons.rounded.Battery2Bar
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mouse
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.blur
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.lifecycle.lifecycleScope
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
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Startbildschirm von PadDeck im Konsolen-Stil (eigenes Design).
 * Bedienbar per Touch und per Controller (Steuerkreuz/Stick, A, B, Y, L1/R1, Select).
 */
class PadHomeActivity : ComponentActivity() {

    private var resumeTick by mutableIntStateOf(0)

    /** ROM-Ordner wählen (Android fragt nur nach diesem einen Ordner) */
    private val romFolder = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            EmuLibrary.setFolder(this, uri)
            lifecycleScope.launch { EmuLibrary.scan(this@PadHomeActivity) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(Notify.EXTRA_BELL, false)) PadHomeBus.bell.value = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        if (savedInstanceState == null && intent.getBooleanExtra(Notify.EXTRA_BELL, false)) PadHomeBus.bell.value = true
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        requestedOrientation = UiPrefs.load(this).orientationFlag()
        ProfileStore.init(this)
        CtrlSettings.init(this)
        Lang.init(this)
        SoundFx.init(this)
        Haptics.init(this)
        Ambient.init(this)
        InputMode.init(this)
        MenuKey.init(this)
        Discord.init(this)
        InputMode.send = { sendKey(it) }
        EmuLibrary.init(this)
        EmuLibrary.picker = {
            try {
                romFolder.launch(null)
            } catch (_: Exception) {
            }
        }
        val boot = savedInstanceState == null
        bootAnim = boot
        setContent {
            AdaptiveSize {
            PadHome(
                tick = resumeTick,
                startWithBoot = boot,
                actions = HomeActions(
                    trailer = trailerHost,
                    twitch = twitchHost,
                    play = { pkg -> launchGame(pkg) },
                    openAccessibility = { openAccessibilityDirect() },
                    openAppInfo = { openAppInfo() },
                    openKeyboards = { openSettings(Settings.ACTION_INPUT_METHOD_SETTINGS) },
                    openStore = { url -> openStore(url) },
                    openStorage = { openSettings(Settings.ACTION_INTERNAL_STORAGE_SETTINGS) },
                    openSystem = { openSettings(it) },
                    openUrl = { url -> openUrl(url) },
                ),
            )
            }
        }
    }

    // L2/R2 senden je nach Controller nur Achsen – dann als Tastendruck weitergeben
    private var trigL = false
    private var trigR = false
    private var realTriggerKeyAt = 0L

    /** Antippen eines Knopfes wirkt wie die Controller-Taste, zählt aber nicht als Bedienung mit dem Controller */
    private var synthetic = false

    private fun sendKey(code: Int) {
        val t = SystemClock.uptimeMillis()
        // Nach einem Stream (WebView) hat manchmal niemand den Fokus – dann käme die Taste nirgends an
        if (currentFocus == null) findViewById<View>(android.R.id.content)?.requestFocus()
        synthetic = true
        try {
            dispatchKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0))
            dispatchKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0))
        } finally {
            synthetic = false
        }
    }

    override fun onDestroy() {
        if (isFinishing) InputMode.send = null
        super.onDestroy()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        Standby.touch()
        val r = super.dispatchTouchEvent(ev)
        // Erst nach dem Loslassen umstellen, sonst verschiebt sich die Seite unter dem Finger
        if (ev.actionMasked == MotionEvent.ACTION_UP) InputMode.used(true)
        return r
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        Standby.touch()
        if (!synthetic && Keys.isGamepad(event)) InputMode.used(false)
        if (twitchHost.onKey(event)) return true
        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_L2 || event.keyCode == KeyEvent.KEYCODE_BUTTON_R2) {
            if (event.source and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD) realTriggerKeyAt = SystemClock.uptimeMillis()
        }
        return super.dispatchKeyEvent(event)
    }

    private fun triggerAxis(ev: MotionEvent, left: Boolean): Float =
        if (left) maxOf(ev.getAxisValue(MotionEvent.AXIS_LTRIGGER), ev.getAxisValue(MotionEvent.AXIS_BRAKE))
        else maxOf(ev.getAxisValue(MotionEvent.AXIS_RTRIGGER), ev.getAxisValue(MotionEvent.AXIS_GAS))

    /** L2/R2 als Achse können Teil der Menü-Kombi sein */
    private fun menuTrigger(code: Int, down: Boolean): Boolean {
        if (code !in MenuKey.keys || SystemClock.uptimeMillis() - realTriggerKeyAt < 400) return false
        return GamepadMode.instance?.menuKey(code, down, 0) == true
    }

    private fun fakeTrigger(code: Int) {
        // Kam der Druck schon als echte Taste, nichts doppelt senden
        if (SystemClock.uptimeMillis() - realTriggerKeyAt < 400) return
        val t = SystemClock.uptimeMillis()
        super.dispatchKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0))
        super.dispatchKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0))
    }

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        // nur deutliche Stickbewegung zählt als Eingabe
        if (kotlin.math.abs(ev.getAxisValue(MotionEvent.AXIS_X)) > 0.4f || kotlin.math.abs(ev.getAxisValue(MotionEvent.AXIS_Y)) > 0.4f ||
            kotlin.math.abs(ev.getAxisValue(MotionEvent.AXIS_HAT_X)) > 0.5f || kotlin.math.abs(ev.getAxisValue(MotionEvent.AXIS_HAT_Y)) > 0.5f
        ) {
            Standby.touch()
            InputMode.used(false)
        }
        if (PadInput.onMotion(ev)) return true
        if (Panels.top?.motion(ev) == true) return true
        if (ev.source and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK && ev.action == MotionEvent.ACTION_MOVE) {
            val l = triggerAxis(ev, true)
            val r = triggerAxis(ev, false)
            if (!trigL && l > 0.6f) {
                trigL = true
                if (!menuTrigger(KeyEvent.KEYCODE_BUTTON_L2, true)) fakeTrigger(KeyEvent.KEYCODE_BUTTON_L2)
            } else if (trigL && l < 0.3f) {
                trigL = false
                menuTrigger(KeyEvent.KEYCODE_BUTTON_L2, false)
            }
            if (!trigR && r > 0.6f) {
                trigR = true
                if (!menuTrigger(KeyEvent.KEYCODE_BUTTON_R2, true)) fakeTrigger(KeyEvent.KEYCODE_BUTTON_R2)
            } else if (trigR && r < 0.3f) {
                trigR = false
                menuTrigger(KeyEvent.KEYCODE_BUTTON_R2, false)
            }
        }
        return super.dispatchGenericMotionEvent(ev)
    }

    override fun onResume() {
        super.onResume()
        ProfileStore.init(this)
        DualTouch.init(this)
        resumeTick++
        PadStyle.refresh(this)
        Updater.onResume(this)
        Music.init(this)
        Panels.top?.resumed()
        EmuLibrary.refreshInstalled(this)
        lifecycleScope.launch { UpdateCheck.check(this@PadHomeActivity) }
        lifecycleScope.launch { NewsFeed.refresh(this@PadHomeActivity) }
        lifecycleScope.launch { GameUpdates.refresh(this@PadHomeActivity) }
    }

    private fun launchGame(pkg: String) {
        val i = packageManager.getLaunchIntentForPackage(pkg) ?: return
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(i)
            GamepadMode.instance?.expectGame(pkg)
        } catch (_: Exception) {
        }
    }

    private var firstStart = true
    private var bootAnim = false

    override fun onStart() {
        super.onStart()
        PadHomeVisible.now = true
        // Menümusik: beim ersten Start übernimmt der Startklang das Einblenden (nahtlos), sonst weich einblenden
        if (!(firstStart && bootAnim)) Ambient.start(250L)
        firstStart = false
    }

    /** Trailer-Video über der Oberfläche (Store) */
    private val trailerHost by lazy { TrailerHost(this) { url -> openUrl(url) } }

    /** Twitch-Stream im Vollbild (Social) */
    private val twitchHost by lazy { TwitchHost(this) { url -> openUrl(url) } }

    override fun onStop() {
        twitchHost.close(false)
        Ambient.stop()
        trailerHost.hide()
        PadHomeVisible.now = false
        super.onStop()
    }

    /** Play Store öffnen ("PLAY") oder eine Play-Store-Adresse direkt in der Play-Store-App. */
    private fun openStore(url: String) {
        // Nur Play-Store-Adressen über https
        if (url != "PLAY" && !(NetGuard.isLinkOk(url) && url.startsWith("https://play.google.com/"))) return
        val intent = if (url == "PLAY") {
            packageManager.getLaunchIntentForPackage("com.android.vending")
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage("com.android.vending")
        }
        try {
            if (intent == null) throw IllegalStateException()
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            try {
                val web = if (url == "PLAY") "https://play.google.com/store/games" else url
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(web)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
            }
        }
    }

    /** Video oder Artikel öffnen (YouTube-App bzw. Browser). */
    private fun openUrl(url: String) {
        // Nur https-Links zu bekannten Seiten (YouTube, Play Store, News-Seiten)
        if (!NetGuard.isLinkOk(url)) return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }

    /** Ab Android 13 direkt die Seite mit dem PadDeck-Schalter öffnen, sonst die Liste */
    private fun openAccessibilityDirect() {
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                val cn = ComponentName(packageName, "io.github.sds100.keymapper.system.accessibility.MyAccessibilityService")
                startActivity(
                    Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
                        .putExtra(Intent.EXTRA_COMPONENT_NAME, cn.flattenToString())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                return
            } catch (_: Exception) {
            }
        }
        openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS)
    }

    private fun openAppInfo() {
        try {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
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
    val trailer: TrailerHost,
    val twitch: TwitchHost,
    val play: (String) -> Unit,
    val openAccessibility: () -> Unit,
    val openAppInfo: () -> Unit,
    val openKeyboards: () -> Unit,
    val openStore: (String) -> Unit,
    val openStorage: () -> Unit,
    /** Seite der Android-Einstellungen */
    val openSystem: (String) -> Unit,
    val openUrl: (String) -> Unit,
)

private const val FILTER_FAV = "\u2605"

private class GameEntry(
    val pkg: String,
    val label: String,
    val icon: ImageBitmap,
    val color: Color,
    val fav: Boolean = false,
)

private class CheckItem(
    val icon: ImageVector,
    val label: String,
    val detail: String,
    val ok: Boolean,
)

private val BootBlue = Color(0xFF0B1530)
private val OkGreen = Color(0xFF7CE0B0)
internal val WarnAmber = Color(0xFFFFC46B)

// ======================= Zustand des Systems =======================

private fun accessibilityOn(ctx: Context): Boolean {
    val list = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    return list.split(':').any { it.startsWith(ctx.packageName + "/") }
}

private fun imeEnabled(ctx: Context): Boolean = try {
    val imm = ctx.getSystemService(InputMethodManager::class.java)
    imm.enabledInputMethodList.any { it.packageName == ctx.packageName && it.id.endsWith("KeyMapperImeService") }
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

/** Ab Android 14 bekommt die Bedienungshilfe die Sticks selbst – die Tastatur ist dann nicht nötig. */
private val keyboardNeeded get() = Build.VERSION.SDK_INT < 34

/**
 * Android 13+: bei Apps, die nicht aus einem Store kommen, ist die Bedienungshilfe zuerst gesperrt
 * ("Eingeschränkte Einstellung"). true = wahrscheinlich gesperrt.
 */
private fun restrictedSettings(ctx: Context): Boolean {
    if (Build.VERSION.SDK_INT < 33) return false
    return try {
        val src = ctx.packageManager.getInstallSourceInfo(ctx.packageName).packageSource
        val sideloaded = src == PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE ||
            src == PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE ||
            src == PackageInstaller.PACKAGE_SOURCE_UNSPECIFIED
        if (!sideloaded) return false
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        val mode = try {
            ops.unsafeCheckOpNoThrow("android:access_restricted_settings", ctx.applicationInfo.uid, ctx.packageName)
        } catch (_: Exception) {
            AppOpsManager.MODE_ERRORED
        }
        mode != AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) {
        false
    }
}

private fun systemChecks(ctx: Context): List<CheckItem> {
    val acc = accessibilityOn(ctx)
    val ime = !keyboardNeeded || imeEnabled(ctx)
    val pad = controllerName()
    return listOf(
        CheckItem(Icons.Rounded.Accessibility, tr("Bedienungshilfe", "Accessibility service"), if (acc) tr("aktiv", "on") else tr("ausgeschaltet", "off"), acc),
        CheckItem(
            Icons.Rounded.Keyboard,
            tr("PadDeck-Tastatur", "PadDeck keyboard"),
            when {
                !keyboardNeeded -> tr("nicht nötig (Android 14+)", "not needed (Android 14+)")
                ime -> tr("bereit", "ready")
                else -> tr("nicht aktiviert", "not enabled")
            },
            ime,
        ),
        CheckItem(Icons.Rounded.SportsEsports, "Controller", pad ?: tr("nicht verbunden", "not connected"), pad != null),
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
            val weight = 0.15 + (mx - mn) * 2.0
            r += cr * weight
            g += cg * weight
            bl += cb * weight
            w += weight
        }
    }
    if (w <= 0.0) return BootBlue
    val base = Color((r / w).toFloat(), (g / w).toFloat(), (bl / w).toFloat())
    return lerp(base, Color.Black, 0.55f)
}

/** Filter für die Spieleliste: Alle, Favoriten (falls vorhanden), dann die Sammlungen */
private fun gameFilters(ctx: Context): List<String> =
    listOf("") + (if (GameLibrary.hasFavs(ctx)) listOf(FILTER_FAV) else emptyList()) + GameLibrary.collections(ctx)

/** filter: "" = alle, FILTER_FAV = Favoriten, sonst Name einer Sammlung */
private fun loadGames(ctx: Context, filter: String = ""): List<GameEntry> {
    val pm = ctx.packageManager
    return GameLibrary.games(ctx).filter { pkg ->
        when (filter) {
            "" -> true
            FILTER_FAV -> GameLibrary.isFav(ctx, pkg)
            else -> GameLibrary.collectionOf(ctx, pkg) == filter
        }
    }.mapNotNull { pkg ->
        try {
            val ai = pm.getApplicationInfo(pkg, 0)
            val label = pm.getApplicationLabel(ai).toString()
            val bmp = CustomArt.load(ctx, pkg, false) ?: pm.getApplicationIcon(pkg).toBitmap(192, 192)
            GameEntry(pkg, label, bmp.asImageBitmap(), dominantColor(bmp), GameLibrary.isFav(ctx, pkg))
        } catch (_: Exception) {
            null
        }
    }.sortedWith(
        compareByDescending<GameEntry> { PlayTime.lastPlayed(ctx, it.pkg) }.thenBy { it.label.lowercase() },
    )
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

/** Symbole der bereits installierten Store-Spiele (echte App-Symbole). */
private fun loadInstalledIcons(ctx: Context, pkgs: Collection<String>): Map<String, ImageBitmap> {
    val pm = ctx.packageManager
    val out = HashMap<String, ImageBitmap>()
    for (pkg in pkgs) {
        try {
            out[pkg] = pm.getApplicationIcon(pkg).toBitmap(192, 192).asImageBitmap()
        } catch (_: Exception) {
        }
    }
    return out
}

private fun loadAvatar(ctx: Context): ImageBitmap? = try {
    val f = UiPrefs.avatarFile(ctx)
    if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap() else null
} catch (_: Exception) {
    null
}

private fun profileInfo(pkg: String): String {
    val p = ProfileStore.forPackage(pkg)
    val count = ProfileStore.forGame(pkg).count { it.elements.isNotEmpty() }
    if (count > 1 || (p != null && p.slot > 0)) {
        val prefix = tr("Profil", "Profile") + " ${ProfileStore.activeSlot(pkg) + 1}/${ProfileStore.MAX_SLOTS}  ·  "
        if (p == null || p.elements.isEmpty()) return prefix + tr("leer – im Spiel: 🎮 → Mapping bearbeiten", "empty – in game: 🎮 → Edit mapping")
        return prefix + controlsText(p)
    }
    if (p == null || p.elements.isEmpty()) {
        return tr("Noch keine Steuerung – im Spiel: 🎮 → Mapping bearbeiten", "No controls yet – in game: 🎮 → Edit mapping")
    }
    return controlsText(p)
}

private fun controlsText(p: Profile): String {
    val buttons = p.elements.count { it.type == ElemType.BUTTON }
    val parts = mutableListOf<String>()
    if (buttons > 0) parts.add(if (buttons == 1) tr("1 Taste", "1 button") else tr("$buttons Tasten", "$buttons buttons"))
    if (p.elements.any { it.type == ElemType.JOYSTICK }) parts.add(tr("L-Stick", "L stick"))
    if (p.elements.any { it.type == ElemType.CAMERA }) parts.add(tr("R-Stick", "R stick"))
    return tr("Steuerung: ", "Controls: ") + parts.joinToString(" · ")
}

// ======================= Store =======================

private class StoreLink(val de: String, val en: String, val subDe: String, val subEn: String, val icon: ImageVector, val url: String)

private val storeLinks = listOf(
    StoreLink("Play Store", "Play Store", "Öffnen", "Open", Icons.Rounded.Storefront, "PLAY"),
    StoreLink(
        "Controller-Spiele",
        "Controller games",
        "Mit Gamepad spielbar",
        "Play with a gamepad",
        Icons.Rounded.SportsEsports,
        "https://play.google.com/store/search?q=controller%20support%20games&c=apps",
    ),
    StoreLink("Action", "Action", "Shooter und mehr", "Shooters and more", Icons.Rounded.GpsFixed, "https://play.google.com/store/apps/category/GAME_ACTION"),
    StoreLink("Rennspiele", "Racing", "Gas geben", "Floor it", Icons.Rounded.DirectionsCar, "https://play.google.com/store/apps/category/GAME_RACING"),
    StoreLink("Sport", "Sports", "Fußball und Co.", "Football and more", Icons.Rounded.SportsSoccer, "https://play.google.com/store/apps/category/GAME_SPORTS"),
    StoreLink("Rollenspiele", "Role-playing", "Abenteuer", "Adventures", Icons.Rounded.AutoAwesome, "https://play.google.com/store/apps/category/GAME_ROLE_PLAYING"),
)

private fun storeUrl(pkg: String) =
    if (NetGuard.validPackage(pkg)) "https://play.google.com/store/apps/details?id=$pkg" else "PLAY"

// ======================= Einstellungs-Zeilen (Einstellungen & Controller) =======================

private enum class RowKind { HEADER, INFO, ACTION, SWITCH, SLIDER, CHOICE, SLIDER_INFO }

private class SRow(
    val kind: RowKind,
    val title: String,
    val icon: ImageVector? = null,
    val subtitle: String = "",
    val ok: Boolean? = null,
    val checked: Boolean = false,
    /** Bei ACTION: Zustand als Schiebeschalter zeigen (umgestellt wird in Android) */
    val sw: Boolean? = null,
    val value: Float = 0f,
    val valueText: String = "",
    val choices: List<String> = emptyList(),
    val choiceColors: List<Color>? = null,
    val choice: Int = 0,
    val onA: () -> Unit = {},
    val onStep: (Int) -> Unit = {},
    val onSlide: (Float) -> Unit = {},
    val onChoose: (Int) -> Unit = {},
    val preview: (@Composable () -> Unit)? = null,
    /** Name für die Führung ([Guide]) */
    val spot: String = "",
) {
    val selectable get() = kind != RowKind.HEADER && kind != RowKind.INFO
}

/**
 * Passt die ganze Oberfläche an jeden Bildschirm an (jede Marke, jede Größe):
 * Gebaut ist sie für große Bildschirme (Fold aufgeklappt, Tablet). Auf kleineren oder
 * flachen Bildschirmen (normales Handy, Außendisplay) wird alles gleichmäßig verkleinert,
 * damit nichts abgeschnitten wird – Raster passen ihre Spaltenzahl zusätzlich selbst an.
 */
@Composable
fun AdaptiveSize(content: @Composable () -> Unit) {
    val conf = androidx.compose.ui.platform.LocalConfiguration.current
    val d = androidx.compose.ui.platform.LocalDensity.current
    val w = conf.screenWidthDp.toFloat()
    val h = conf.screenHeightDp.toFloat()
    val landscape = w >= h
    val refW = if (landscape) 840f else 560f
    val refH = if (landscape) 600f else 860f
    val f = minOf(1f, w / refW, h / refH).coerceIn(0.72f, 1f)
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density * f, d.fontScale),
    ) { content() }
}

private fun pct(v: Float) = "${(v * 100).roundToInt()} %"

// ======================= Oberfläche =======================

internal const val TAB_GAMES = 0
internal const val TAB_STORE = 1
internal const val TAB_MEDIA = 2
internal const val TAB_NEWS = 3
internal const val TAB_CONTROLLER = 4
internal const val TAB_SETTINGS = 5
private const val TOP_BELL = 6
private const val TOP_PROFILE = 7

@Composable
private fun PadHome(tick: Int, startWithBoot: Boolean, actions: HomeActions) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var booting by remember { mutableStateOf(startWithBoot) }
    var bootAwaitA by remember { mutableStateOf(false) }
    // PS5-Extras: Kontrollzentrum, Medien, Trophäen, Spiel-Hub
    var ccOpen by remember { mutableStateOf(false) }
    val ccNav = remember { CcNav() }
    var mediaOpen by remember { mutableStateOf(false) }
    val mediaNav = remember { MediaNav() }
    var shots by remember { mutableStateOf<List<Media.Shot>>(emptyList()) }
    var trophiesOpen by remember { mutableStateOf(false) }
    val trophyNav = remember { ScrollNav() }
    var hubFor by remember { mutableStateOf<GameEntry?>(null) }
    var standby by remember { mutableStateOf(false) }
    var standbyOn by remember { mutableStateOf(Standby.enabled(ctx)) }
    var standbyMin by remember { mutableIntStateOf(Standby.minutes(ctx)) }
    val hubNav = remember { ScrollNav() }
    var padSkipped by remember { mutableStateOf(false) }
    var checks by remember { mutableStateOf(systemChecks(ctx)) }
    var games by remember { mutableStateOf<List<GameEntry>>(emptyList()) }
    var installedIcons by remember { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    var selected by remember { mutableIntStateOf(0) }
    var tab by remember { mutableIntStateOf(TAB_GAMES) }
    var settingSel by remember { mutableIntStateOf(1) }
    /** -1 = Übersicht der Ordner, sonst geöffneter Ordner */
    var settingsCat by remember { mutableIntStateOf(-1) }

    // Reiter gewechselt: Einstellungen beim nächsten Mal wieder in der Übersicht öffnen
    LaunchedEffect(tab) {
        if (tab != TAB_SETTINGS && settingsCat >= 0) {
            settingsCat = -1
            settingSel = 1
        }
    }

    /** Ordner schließen und auf ihm in der Übersicht stehen bleiben */
    fun closeSettingsFolder(): Boolean {
        if (settingsCat < 0) return false
        settingSel = settingsCat + 2 // davor steht noch die Zeile "Bedienung"
        settingsCat = -1
        return true
    }
    var ctrlSel by remember { mutableIntStateOf(1) }
    var storeRow by remember { mutableIntStateOf(0) }
    var storeSel by remember { mutableIntStateOf(0) }
    var diagOn by remember { mutableStateOf(GameLibrary.diagEnabled(ctx)) }
    var picker by remember { mutableStateOf(false) }
    var removeAsk by remember { mutableStateOf<GameEntry?>(null) }
    var newsOpen by remember { mutableStateOf(false) }
    var nameEdit by remember { mutableStateOf(false) }
    var bugOpen by remember { mutableStateOf(false) }
    // Neuheiten nach einem Update: einmal lesen und gleich als gesehen merken
    val newNotes = remember { WhatsNew.pending(ctx).also { WhatsNew.markSeen(ctx) } }
    var kbAuto by remember { mutableStateOf(PadKeyboard.auto(ctx)) }
    var summaryOn by remember { mutableStateOf(SessionStats.enabled(ctx)) }
    var sessionCard by remember { mutableStateOf<SessionStats.Summary?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf("") }
    var optFor by remember { mutableStateOf<GameEntry?>(null) }
    var newCollectionFor by remember { mutableStateOf<GameEntry?>(null) }
    var testerOpen by remember { mutableStateOf(false) }
    var testBuilds by remember { mutableStateOf(UpdateCheck.testChannel(ctx)) }
    var guided by remember { mutableStateOf(false) }
    var tourOpen by remember { mutableStateOf(!Tour.done(ctx)) }
    var restricted by remember { mutableStateOf(false) }
    var statsOpen by remember { mutableStateOf(false) }
    var launching by remember { mutableStateOf<GameEntry?>(null) }

    // Spiel mit kurzer Startanimation öffnen
    fun startGame(g: GameEntry) {
        if (launching != null) return
        launching = g
        SoundFx.unlock()
        scope.launch {
            delay(850)
            actions.play(g.pkg)
            delay(1500)
            launching = null
        }
    }
    // Obere Leiste mit dem Controller: 0–3 Reiter, 4 Glocke, 5 Profil (-1 = nicht in der Leiste)
    var topFocus by remember { mutableIntStateOf(-1) }
    var ui by remember { mutableStateOf(UiPrefs.load(ctx)) }
    var volume by remember { mutableIntStateOf(SoundFx.volume) }
    var sndStartup by remember { mutableStateOf(SoundFx.startupOn) }
    var sndClicks by remember { mutableStateOf(SoundFx.clicksOn) }
    var hapticsOn by remember { mutableStateOf(Haptics.on) }
    var trailerOn by remember { mutableStateOf(GameLibrary.trailerOn(ctx)) }
    var trailerSound by remember { mutableStateOf(GameLibrary.trailerSound(ctx)) }
    var trailerVol by remember { mutableIntStateOf(GameLibrary.trailerVolume(ctx)) }
    var ambientOn by remember { mutableStateOf(Ambient.on) }
    var ambientVol by remember { mutableIntStateOf(Ambient.volume) }
    var previewPkg by remember { mutableStateOf<String?>(null) }
    var storeTileRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var ctrlVer by remember { mutableIntStateOf(0) }
    var avatar by remember { mutableStateOf(loadAvatar(ctx)) }
    val catalog by StoreCatalog.sections
    // Wunschliste steht als eigene Reihe ganz oben im Store
    val wishVer = GameLibrary.wishVersion.intValue
    val wishes = remember(wishVer) { GameLibrary.wishes(ctx) }
    val sections = remember(catalog, wishes) {
        (if (wishes.isEmpty()) emptyList() else listOf(CatalogSection("Wunschliste", "Wishlist", wishes))) + catalog
    }
    val newsManual by NewsFeed.items
    val hubVideos by NewsHub.videos
    val hubArticles by NewsHub.articles
    val hubReleases by NewsHub.releases
    var newsRow by remember { mutableIntStateOf(0) }
    var newsSel by remember { mutableIntStateOf(0) }
    // Glocke: eigene Meldungen + Neuerscheinungen im Store, neueste zuerst
    val update by UpdateCheck.available
    var autoOpen by remember { mutableStateOf(GameLibrary.autoOpen(ctx)) }
    var gmOn by remember { mutableStateOf(GameMode.enabled(ctx)) }
    var gmDnd by remember { mutableStateOf(GameMode.dnd(ctx)) }
    var gmAwake by remember { mutableStateOf(GameMode.awake(ctx)) }
    var gmBright by remember { mutableIntStateOf(GameMode.brightness(ctx)) }
    val updData = GameUpdates.data.value
    val bellGone = Bell.removed(ctx)
    val bellLive = Bell.live(ctx)
    val recapNews = remember(tick, Lang.en) { Recap.bell(ctx) }
    val news = remember(newsManual, games, updData, Lang.en, update, bellGone, bellLive.map { it.id + it.text() }, wishes, hubArticles, hubVideos, recapNews) {
        val wishOnly = wishes.filter { w -> games.none { it.pkg == w.pkg } }
        Bell.items(
            update,
            newsManual + Bell.wishNews(wishOnly) + listOfNotNull(recapNews),
            games.map { it.pkg to it.label } + wishOnly.map { it.pkg to it.name },
            bellLive,
        ).filter { it.id !in bellGone }
    }
    var bellSel by remember { mutableIntStateOf(0) }
    var bellAsk by remember { mutableStateOf(false) }
    val accent = ui.accentColor()

    fun updateUi(n: UiPrefs) {
        ui = n
        UiPrefs.save(ctx, n)
    }

    // Eigenes Symbol oder Hintergrund für ein Spiel
    var suggestAsk by remember { mutableIntStateOf(0) }
    var artFor by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    val pickArt = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val a = artFor
        artFor = null
        if (uri != null && a != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { CustomArt.save(ctx, a.first, a.second, uri) }
                if (ok) {
                    if (a.second) HeroArt.load(ctx, a.first)
                    refresh++
                } else {
                    Toast.makeText(ctx, tr("Bild konnte nicht geladen werden", "Couldn't load the image"), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val pickAvatar = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { UiPrefs.saveAvatar(ctx, uri) }
                if (ok) {
                    avatar = loadAvatar(ctx)
                    updateUi(UiPrefs.load(ctx))
                }
            }
        }
    }

    var notifyOn by remember(tick) { mutableStateOf(Notify.enabled(ctx)) }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) {
            Notify.setEnabled(ctx, true)
            notifyOn = Notify.enabled(ctx)
        } else {
            // Schon früher abgelehnt: Android fragt nicht mehr, dann direkt die Einstellung öffnen
            Notify.openSettings(ctx)
        }
    }

    val exportFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { Backup.export(ctx, uri) }
                Toast.makeText(ctx, if (ok) tr("Belegungen gesichert", "Mappings saved") else tr("Sichern fehlgeschlagen", "Saving failed"), Toast.LENGTH_SHORT).show()
            }
        }
    }
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { Backup.import(ctx, uri) }
                Toast.makeText(ctx, if (ok) tr("Belegungen geladen", "Mappings loaded") else tr("Datei konnte nicht geladen werden", "Couldn't load the file"), Toast.LENGTH_SHORT).show()
                if (ok) (ctx as? Activity)?.recreate()
            }
        }
    }

    val backupFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            AutoBackup.setFolder(ctx, uri)
            scope.launch { AutoBackup.runIfDue(ctx) }
        }
    }

    LaunchedEffect(tick, refresh, filter) {
        checks = systemChecks(ctx)
        restricted = !checks[0].ok && restrictedSettings(ctx)
        if (filter.isNotEmpty() && filter != FILTER_FAV && filter !in GameLibrary.collections(ctx)) filter = ""
        if (filter == FILTER_FAV && !GameLibrary.hasFavs(ctx)) filter = ""
        val f = filter
        val loaded = withContext(Dispatchers.Default) { loadGames(ctx, f) }
        val prevPkg = games.getOrNull(selected)?.pkg
        games = loaded
        val idx = loaded.indexOfFirst { it.pkg == prevPkg }
        selected = if (idx >= 0) idx else selected.coerceIn(0, loaded.size)
    }
    // Store-Katalog und News im Hintergrund laden
    LaunchedEffect(Unit) {
        launch { NewsFeed.refresh(ctx) }
        launch { NewsHub.refresh(ctx) }
        launch { GameUpdates.refresh(ctx) }
    }
    // Katalog bei jedem Öffnen prüfen (höchstens alle 30 Min. neu laden)
    LaunchedEffect(tick) { StoreCatalog.refresh(ctx) }
    LaunchedEffect(sections, tick) {
        val all = sections.flatMap { it.games }
        installedIcons = withContext(Dispatchers.Default) { loadInstalledIcons(ctx, all.map { it.pkg }.toSet()) }
        StoreCatalog.loadIcons(ctx, all.filter { it.pkg !in installedIcons })
    }
    LaunchedEffect(hubVideos, hubArticles, hubReleases) {
        NewsHub.loadImages(ctx, hubVideos.map { it.image } + hubReleases.map { it.icon } + hubArticles.map { it.image })
    }
    // Home-Taste (über die Bedienungshilfe) im Menü → Kontrollzentrum
    val homeBus = PadHomeBus.home.intValue
    val lastHome = remember { mutableIntStateOf(homeBus) }
    LaunchedEffect(homeBus) {
        if (homeBus != lastHome.intValue) {
            lastHome.intValue = homeBus
            if (!booting) {
                ccOpen = !ccOpen
                if (ccOpen) SoundFx.confirm() else SoundFx.back()
            }
        }
    }
    // Helligkeit aus dem Kontrollzentrum auch im Menü anwenden
    LaunchedEffect(Unit) {
        ControlCenter.bright = ctx.getSharedPreferences("library", Context.MODE_PRIVATE).getInt("gameBright", -1)
    }
    LaunchedEffect(ControlCenter.bright) {
        (ctx as? android.app.Activity)?.window?.let { w ->
            val lp = w.attributes
            lp.screenBrightness = if (ControlCenter.bright < 0) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else ControlCenter.bright / 100f
            w.attributes = lp
        }
    }
    // Stream läuft: Zurück-Geste schließt ihn; Kontrollzentrum (Home) liegt sonst unsichtbar dahinter
    LaunchedEffect(ccOpen) {
        if (ccOpen) actions.twitch.close(true)
        if (ccOpen) Guide.tried = true
    }
    // Standby beim Laden: Bildschirm anlassen und nach einer Weile ohne Eingabe die Standby-Uhr zeigen
    LaunchedEffect(standbyOn, standbyMin, booting) {
        while (true) {
            val charging = DeviceStatus.battery(ctx)?.charging == true
            (ctx as? android.app.Activity)?.window?.let { w ->
                if (standbyOn && charging) w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            val idle = SystemClock.uptimeMillis() - Standby.lastInput
            if (!standby && !booting && standbyOn && charging && PadHomeVisible.now && idle > standbyMin * 60_000L &&
                !ccOpen && !mediaOpen && !trophiesOpen && hubFor == null && previewPkg == null && launching == null && TwitchHost.watching == null
            ) {
                standby = true
                Ambient.stop()
            }
            if (standby && !charging) standby = false
            delay(3000)
        }
    }

    // Trophäen prüfen (z. B. nach dem Spielen)
    LaunchedEffect(tick, booting) {
        if (!booting) {
            delay(1500)
            withContext(Dispatchers.IO) {
                try {
                    Trophies.check(ctx)
                } catch (_: Exception) {
                }
            }
        }
    }

    // Führung: selbst zum passenden Bereich wechseln
    LaunchedEffect(Guide.step, booting) {
        val s = Guide.stop
        if (s != null && !booting) {
            topFocus = -1
            ccOpen = false
            if (s.tab == TAB_GAMES) SubTabs.games = 0
            if (s.tab == TAB_MEDIA) SubTabs.media = 1
            if (s.tab == TAB_NEWS) SubTabs.social = 0
            tab = s.tab
            guided = true
        } else if (s == null && guided) {
            guided = false
            tab = TAB_GAMES
        }
    }
    LaunchedEffect(booting, tourOpen, Guide.active) {
        if (!booting && !tourOpen && !Guide.active && newNotes.isNotEmpty() && Panels.top == null) {
            delay(900)
            Panels.open(WhatsNewPanel(newNotes))
        }
    }
    // Zusammenfassung der letzten Runde kurz einblenden
    LaunchedEffect(tick, booting, SessionStats.ready) {
        if (booting) return@LaunchedEffect
        val s = SessionStats.fresh() ?: return@LaunchedEffect
        delay(700)
        sessionCard = s
        delay(9000)
        sessionCard = null
        SessionStats.ready = null
    }
    LaunchedEffect(tick) { AutoBackup.runIfDue(ctx) }
    // Wunschliste: Neuigkeiten aus dem Play Store holen (höchstens einmal am Tag pro Spiel)
    LaunchedEffect(tick, wishes) { wishes.take(30).forEach { GameUpdates.ensure(ctx, it.pkg) } }
    LaunchedEffect(SleepTimer.fired) { if (SleepTimer.fired > 0) actions.twitch.close(false) }

    // Einrichtung / Controller laufend prüfen (beim Start öfter)
    LaunchedEffect(booting) {
        while (true) {
            delay(if (booting) 800 else 3000)
            checks = systemChecks(ctx)
        }
    }

    val addIndex = games.size // letzte Kachel = "Spiel hinzufügen"
    val current = games.getOrNull(selected)
    val bgColor = when {
        booting -> Themes.boot(ui, BootBlue)
        tab == TAB_GAMES && SubTabs.games == 1 -> EmuLibrary.systemsWithGames().getOrNull(EMU_NAV.sys)?.color?.let { lerp(it, Color.Black, 0.65f) } ?: Color(0xFF231A2E)
        tab == TAB_STORE -> Color(0xFF0E2A3A)
        tab == TAB_MEDIA -> Color(0xFF14202A)
        tab == TAB_NEWS && SubTabs.social == 1 -> Color(0xFF1F1433)
        tab == TAB_NEWS -> Color(0xFF2A1420)
        tab == TAB_CONTROLLER -> Color(0xFF221A3A)
        tab == TAB_SETTINGS -> Color(0xFF161A26)
        else -> current?.color ?: Color(0xFF1A1A19)
    }
    val unreadNews = Bell.seen(ctx)?.let { s -> news.any { it.id !in s } } ?: (news.isNotEmpty() && news.first().id != ui.lastNews)

    // ---------- Zeilen für Einstellungen ----------
    LaunchedEffect(Unit) {
        Twitch.init(ctx)
        // Für die Glocke: wer ist gerade live?
        while (true) {
            if (PadHomeVisible.now && TwitchHost.watching == null && LivePrefs.flag(ctx, LivePrefs.FOLLOW)) {
                Twitch.loadLive(ctx.applicationContext)
            }
            delay(120_000)
        }
    }
    // Was in der offenen Glocke steht, gilt als gesehen
    LaunchedEffect(newsOpen, news) { if (newsOpen) Bell.markSeen(ctx, news.map { it.id }) }
    fun liveSwitch(key: String, title: String, icon: ImageVector) =
        SRow(RowKind.SWITCH, title, icon, checked = LivePrefs.flag(ctx, key), onA = { LivePrefs.toggle(ctx, key) })

    val allSettingsRows: List<SRow> = run {
        val acc = checks[0]
        val ime = checks[1]
        listOfNotNull(
            SRow(RowKind.HEADER, tr("Profil", "Profile")),
            SRow(
                RowKind.ACTION,
                tr("Spielername", "Player name"),
                Icons.Rounded.Person,
                subtitle = ui.name.ifEmpty { tr("Noch kein Name – zum Ändern öffnen", "No name yet – open to change") },
                onA = { nameEdit = true },
            ),
            SRow(
                RowKind.ACTION,
                tr("Profilbild", "Profile picture"),
                Icons.Rounded.Photo,
                subtitle = if (avatar != null) tr("Gesetzt – zum Ändern öffnen", "Set – open to change") else tr("Bild aus der Galerie wählen", "Pick an image from your gallery"),
                onA = { pickAvatar.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            ),
            SRow(
                RowKind.ACTION,
                tr("Monatsrückblick", "Monthly recap"),
                Icons.Rounded.Insights,
                onA = { Panels.open(RecapPanel(ctx, ui.name)) },
            ),
            SRow(RowKind.HEADER, tr("Einrichtung", "Setup")),
            SRow(
                RowKind.ACTION,
                tr("Bedienungshilfe", "Accessibility service"),
                Icons.Rounded.Accessibility,
                subtitle = if (acc.ok) tr("Aktiv", "On") else tr("Aus – zum Einschalten öffnen", "Off – open to turn on"),
                ok = acc.ok,
                sw = acc.ok,
                onA = { actions.openAccessibility() },
            ),
            // Nur bis Android 13 nötig: reicht die Sticks an den Mapper weiter
            if (!keyboardNeeded) null else SRow(
                RowKind.ACTION,
                tr("PadDeck-Tastatur", "PadDeck keyboard"),
                Icons.Rounded.Keyboard,
                subtitle = if (ime.ok) tr("Aktiviert – schaltet im Spiel automatisch um", "Enabled – switches automatically in games") else tr("Nicht aktiviert – zum Aktivieren öffnen", "Not enabled – open to enable"),
                ok = ime.ok,
                sw = ime.ok,
                onA = { actions.openKeyboards() },
            ),
            SRow(
                RowKind.ACTION,
                tr("Controller-Tastatur", "Controller keyboard"),
                Icons.Rounded.Keyboard,
                subtitle = if (PadKeyboard.enabled(ctx)) {
                    tr("Bereit – in jedem Textfeld mit den Sticks tippen", "Ready – type with the sticks in any text field")
                } else {
                    tr("Einmal aktivieren, um überall mit dem Controller zu tippen", "Enable once to type with the controller everywhere")
                },
                sw = PadKeyboard.enabled(ctx),
                onA = { actions.openKeyboards() },
            ),
            SRow(
                RowKind.SWITCH,
                tr("Controller-Tastatur automatisch benutzen", "Use the controller keyboard automatically"),
                Icons.Rounded.Keyboard,
                checked = kbAuto,
                onA = {
                    kbAuto = !kbAuto
                    PadKeyboard.setAuto(ctx, kbAuto)
                    GamepadMode.instance?.keyboardSwitch?.run()
                },
            ),
            SRow(
                RowKind.ACTION,
                tr("Menü-Taste", "Menu button"),
                Icons.Rounded.SportsEsports,
                subtitle = tr("Öffnet das Menü in App und Spiel: ", "Opens the menu in app and game: ") + (if (MenuKey.keys.isEmpty()) "Home" else "Home " + tr("oder", "or") + " " + MenuKey.label()),
                onA = { Panels.open(MenuKeyPanel()) },
            ),
            SRow(
                RowKind.ACTION,
                tr("Einrichtung erneut zeigen", "Show setup again"),
                Icons.Rounded.School,
                onA = { tourOpen = true },
            ),
            SRow(
                RowKind.ACTION,
                tr("Tutorial starten", "Start tutorial"),
                Icons.Rounded.School,
                subtitle = tr("Zeigt dir in einer Minute die ganze App", "Shows you the whole app in a minute"),
                onA = { Guide.start() },
            ),
            SRow(RowKind.HEADER, tr("Töne", "Sounds")),
            SRow(
                RowKind.SLIDER,
                tr("Lautstärke", "Volume"),
                Icons.Rounded.MusicNote,
                value = volume / 100f,
                valueText = "$volume %",
                onStep = { d ->
                    volume = (volume + d * 5).coerceIn(0, 100)
                    SoundFx.setVolume(ctx, volume)
                },
                onSlide = { f ->
                    volume = (f * 100).roundToInt().coerceIn(0, 100)
                    SoundFx.setVolume(ctx, volume)
                },
            ),
            SRow(
                RowKind.SWITCH,
                tr("Startklang", "Startup sound"),
                Icons.Rounded.MusicNote,
                checked = sndStartup,
                onA = {
                    sndStartup = !sndStartup
                    SoundFx.setToggles(ctx, sndStartup, sndClicks)
                },
            ),
            SRow(
                RowKind.SWITCH,
                tr("Menü-Klicks", "Menu clicks"),
                Icons.Rounded.MusicNote,
                checked = sndClicks,
                onA = {
                    sndClicks = !sndClicks
                    SoundFx.setToggles(ctx, sndStartup, sndClicks)
                },
            ),
            SRow(
                RowKind.SWITCH,
                tr("Vibration", "Vibration"),
                Icons.Rounded.Vibration,
                subtitle = tr("Leichtes Rumpeln bei Auswahl, Zurück und Spielstart", "Light rumble on select, back and game start"),
                checked = hapticsOn,
                onA = {
                    hapticsOn = !hapticsOn
                    Haptics.set(ctx, hapticsOn)
                },
            ),
            SRow(
                RowKind.SWITCH,
                tr("Spielkarte im Store", "Game card in store"),
                Icons.Rounded.Movie,
                subtitle = tr("2 Sekunden auf einem Spiel bleiben – Karte mit Trailer und Infos", "Stay on a game for 2 seconds – card with trailer and info"),
                checked = trailerOn,
                onA = {
                    trailerOn = !trailerOn
                    GameLibrary.setTrailer(ctx, trailerOn, trailerSound, trailerVol)
                },
            ),
            SRow(
                RowKind.SWITCH,
                tr("Trailer mit Ton", "Trailer sound"),
                Icons.Rounded.MusicNote,
                checked = trailerSound,
                onA = {
                    trailerSound = !trailerSound
                    GameLibrary.setTrailer(ctx, trailerOn, trailerSound, trailerVol)
                },
            ),
            SRow(
                RowKind.SLIDER,
                tr("Trailer-Lautstärke", "Trailer volume"),
                Icons.Rounded.MusicNote,
                value = trailerVol / 100f,
                valueText = "$trailerVol %",
                onStep = { d ->
                    trailerVol = (trailerVol + d * 5).coerceIn(0, 100)
                    GameLibrary.setTrailer(ctx, trailerOn, trailerSound, trailerVol)
                },
                onSlide = { f ->
                    trailerVol = (f * 100).roundToInt().coerceIn(0, 100)
                    GameLibrary.setTrailer(ctx, trailerOn, trailerSound, trailerVol)
                },
            ),
            SRow(
                RowKind.SWITCH,
                tr("Menümusik", "Menu music"),
                Icons.Rounded.MusicNote,
                checked = ambientOn,
                onA = {
                    ambientOn = !ambientOn
                    Ambient.set(ctx, ambientOn, ambientVol)
                },
            ),
            SRow(
                RowKind.SLIDER,
                tr("Musik-Lautstärke", "Music volume"),
                Icons.Rounded.MusicNote,
                value = ambientVol / 100f,
                valueText = "$ambientVol %",
                onStep = { d ->
                    ambientVol = (ambientVol + d * 5).coerceIn(0, 100)
                    Ambient.set(ctx, ambientOn, ambientVol)
                },
                onSlide = { f ->
                    ambientVol = (f * 100).roundToInt().coerceIn(0, 100)
                    Ambient.set(ctx, ambientOn, ambientVol)
                },
            ),
            SRow(
                RowKind.CHOICE,
                tr("Schlaf-Timer", "Sleep timer") + if (SleepTimer.minutes > 0) tr(" (noch ${SleepTimer.left()} Min)", " (${SleepTimer.left()} min left)") else "",
                Icons.Rounded.Bedtime,
                choices = SleepTimer.STEPS.map { if (it == 0) tr("Aus", "Off") else "$it Min" },
                choice = SleepTimer.STEPS.indexOf(SleepTimer.minutes).coerceAtLeast(0),
                onChoose = { SleepTimer.set(ctx, SleepTimer.STEPS[it]) },
            ),
            SRow(RowKind.HEADER, tr("Aussehen", "Appearance")),
            SRow(
                RowKind.CHOICE,
                "Theme",
                Icons.Rounded.AutoAwesome,
                choices = Themes.ALL.map { tr(it.de, it.en) },
                choice = ui.theme.coerceIn(0, Themes.ALL.size - 1),
                onChoose = { updateUi(Themes.apply(ctx, ui, it)) },
            ),
            SRow(
                RowKind.CHOICE,
                tr("Akzentfarbe", "Accent colour"),
                Icons.Rounded.Palette,
                choices = UiPrefs.ACCENTS.map { tr(it.first.first, it.first.second) },
                choiceColors = UiPrefs.ACCENTS.map { it.second },
                choice = ui.accent,
                onChoose = { updateUi(ui.copy(accent = it)) },
            ),
            SRow(
                RowKind.CHOICE,
                tr("Hintergrund", "Background"),
                Icons.Rounded.Wallpaper,
                choices = UiPrefs.BG_STYLES.map { tr(it.first, it.second) },
                choice = ui.bgStyle,
                onChoose = { updateUi(ui.copy(bgStyle = it)) },
            ),
            SRow(
                RowKind.CHOICE,
                tr("Bildschirm-Ausrichtung", "Screen orientation"),
                Icons.Rounded.ScreenRotation,
                choices = UiPrefs.ORIENTATIONS.map { tr(it.first, it.second) },
                choice = ui.orientation,
                onChoose = {
                    val nu = ui.copy(orientation = it)
                    updateUi(nu)
                    (ctx as? Activity)?.requestedOrientation = nu.orientationFlag()
                },
            ),
            SRow(
                RowKind.CHOICE,
                tr("Sprache", "Language"),
                Icons.Rounded.Language,
                choices = listOf("Deutsch", "English"),
                choice = if (Lang.en) 1 else 0,
                onChoose = {
                    Lang.set(ctx, it == 1)
                    checks = systemChecks(ctx)
                },
            ),
            SRow(
                RowKind.CHOICE,
                tr("Tastensymbole", "Button symbols"),
                Icons.Rounded.SportsEsports,
                choices = listOf("Auto", "A B · L1", "Xbox", "✕ ○ □ △"),
                choice = PadStyle.choice,
                onChoose = { PadStyle.set(ctx, it) },
            ),
            SRow(
                RowKind.SWITCH,
                tr("Standby beim Laden", "Standby while charging"),
                Icons.Rounded.BatteryChargingFull,
                subtitle = tr("Am Ladekabel: Bildschirm bleibt an, nach einer Weile große Uhr mit Spielbildern", "On the charger: screen stays on, after a while a big clock with game art"),
                checked = standbyOn,
                onA = {
                    standbyOn = !standbyOn
                    Standby.set(ctx, standbyOn, standbyMin)
                },
            ),
            SRow(
                RowKind.CHOICE,
                tr("Standby nach", "Standby after"),
                Icons.Rounded.Timer,
                choices = Standby.STEPS.map { "$it Min" },
                choice = Standby.STEPS.indexOf(standbyMin).coerceAtLeast(0),
                onChoose = {
                    standbyMin = Standby.STEPS[it]
                    Standby.set(ctx, standbyOn, standbyMin)
                },
            ),
            SRow(RowKind.HEADER, tr("Spiel-Modus", "Game mode")),
            SRow(
                RowKind.SWITCH,
                tr("Spiel-Modus", "Game mode"),
                Icons.Rounded.RocketLaunch,
                checked = gmOn,
                onA = {
                    gmOn = !gmOn
                    GameMode.setEnabled(ctx, gmOn)
                },
            ),
            if (GameMode.dndAllowed(ctx)) {
                SRow(
                    RowKind.SWITCH,
                    tr("Nicht stören im Spiel", "Do not disturb in game"),
                    Icons.Rounded.DoNotDisturbOn,
                    checked = gmDnd,
                    onA = {
                        gmDnd = !gmDnd
                        GameMode.setDnd(ctx, gmDnd)
                    },
                )
            } else {
                SRow(
                    RowKind.ACTION,
                    tr("Nicht stören im Spiel", "Do not disturb in game"),
                    Icons.Rounded.DoNotDisturbOn,
                    subtitle = tr("Erlaubnis fehlt – zum Erteilen öffnen", "Permission missing – open to grant"),
                    ok = false,
                    sw = false,
                    onA = { GameMode.openDndPermission(ctx) },
                )
            },
            SRow(
                RowKind.SWITCH,
                tr("Bildschirm bleibt an", "Keep screen on"),
                Icons.Rounded.Smartphone,
                checked = gmAwake,
                onA = {
                    gmAwake = !gmAwake
                    GameMode.setAwake(ctx, gmAwake)
                },
            ),
            run {
                val steps = listOf(-1, 30, 50, 70, 100)
                SRow(
                    RowKind.CHOICE,
                    tr("Feste Helligkeit im Spiel", "Fixed brightness in game"),
                    Icons.Rounded.Brightness6,
                    choices = steps.map { if (it < 0) tr("Auto", "Auto") else "$it %" },
                    choice = steps.indexOf(gmBright).coerceAtLeast(0),
                    onChoose = {
                        gmBright = steps[it]
                        GameMode.setBrightness(ctx, gmBright)
                    },
                )
            },
            SRow(
                RowKind.SWITCH,
                tr("Zusammenfassung nach dem Spielen", "Summary after playing"),
                Icons.Rounded.Insights,
                checked = summaryOn,
                onA = {
                    summaryOn = !summaryOn
                    SessionStats.setEnabled(ctx, summaryOn)
                },
            ),
            SRow(RowKind.HEADER, "Twitch"),
            SRow(
                RowKind.ACTION,
                tr("Konto", "Account"),
                Icons.Rounded.LiveTv,
                subtitle = if (Twitch.loggedIn) Twitch.user else tr("Nicht verbunden – zum Anmelden öffnen", "Not connected – open to sign in"),
                ok = Twitch.loggedIn,
                onA = {
                    SubTabs.social = 1
                    tab = TAB_NEWS
                },
            ),
            liveSwitch(LivePrefs.FOLLOW, tr("Gefolgte Streamer in der Glocke melden", "Show followed streamers in the bell"), Icons.Rounded.Notifications),
            SRow(
                RowKind.CHOICE,
                tr("Stream-Qualität", "Stream quality"),
                Icons.Rounded.HighQuality,
                choices = Live.QUALITIES.map { "${it.h}p${it.fps}" },
                choice = LivePrefs.quality(ctx),
                onChoose = { LivePrefs.setQuality(ctx, it) },
            ),
            SRow(
                RowKind.ACTION,
                tr("Stream-Titel", "Stream title"),
                Icons.Rounded.Edit,
                subtitle = LivePrefs.title(ctx, "", ""),
                onA = { ctx.startActivity(Intent(ctx, LiveActivity::class.java).putExtra("title", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) },
            ),
            liveSwitch(LivePrefs.MIC, tr("Mikrofon beim Start an", "Microphone on at start"), Icons.Rounded.Mic),
            liveSwitch(LivePrefs.TEST, tr("Als Testlauf starten (niemand sieht zu)", "Start as test run (nobody can watch)"), Icons.Rounded.VisibilityOff),
            if (GameMode.dndAllowed(ctx)) {
                liveSwitch(LivePrefs.DND, tr("Benachrichtigungen beim Streamen stumm", "Silence notifications while streaming"), Icons.Rounded.DoNotDisturbOn)
            } else {
                SRow(
                    RowKind.ACTION,
                    tr("Benachrichtigungen beim Streamen stumm", "Silence notifications while streaming"),
                    Icons.Rounded.DoNotDisturbOn,
                    subtitle = tr("Erlaubnis fehlt – zum Erteilen öffnen", "Permission missing – open to grant"),
                    ok = false,
                    sw = false,
                    onA = { GameMode.openDndPermission(ctx) },
                )
            },
            liveSwitch(LivePrefs.CLEAN, tr("PadDeck-Einblendungen beim Streamen ausblenden", "Hide PadDeck overlays while streaming"), Icons.Rounded.LayersClear),
            liveSwitch(LivePrefs.PRIVATE, tr("Außerhalb des Spiels schwarzes Bild senden", "Send a black picture outside the game"), Icons.Rounded.Lock),
            liveSwitch(LivePrefs.PILL, tr("LIVE-Anzeige mit Zeit und Zuschauern", "LIVE badge with time and viewers"), Icons.Rounded.Timer),
            SRow(RowKind.HEADER, "Discord"),
            SRow(
                RowKind.ACTION,
                tr("Kanal und Sprach-Blase", "Channel and voice bubble"),
                Icons.Rounded.Forum,
                subtitle = if (Discord.link.isEmpty()) tr("Discord-Knopf im Menü, auf Wunsch direkt in deinen Kanal", "Discord button in the menu, straight to your channel if you like") else Discord.link,
                onA = { Panels.open(DiscordPanel()) },
            ),
            SRow(RowKind.HEADER, tr("Gerät", "Device")),
            SRow(RowKind.INFO, "", Icons.Rounded.PhoneAndroid, preview = { DeviceOverview(accent) }),
            SRow(
                RowKind.ACTION,
                tr("Spiele aufräumen", "Clean up games"),
                Icons.Rounded.DeleteSweep,
                onA = { Panels.open(CleanupPanel(ctx)) },
            ),
            SRow(
                RowKind.ACTION,
                tr("Controller testen", "Test controller"),
                Icons.Rounded.SportsEsports,
                onA = {
                    PadInput.open()
                    testerOpen = true
                },
            ),
            SRow(RowKind.ACTION, tr("Speicher-Einstellungen", "Storage settings"), Icons.Rounded.Storage, onA = { actions.openStorage() }),
            SRow(RowKind.ACTION, tr("Anzeige-Einstellungen", "Display settings"), Icons.Rounded.Smartphone, onA = { actions.openSystem(Settings.ACTION_DISPLAY_SETTINGS) }),
            SRow(RowKind.ACTION, tr("Ton-Einstellungen", "Sound settings"), Icons.AutoMirrored.Rounded.VolumeUp, onA = { actions.openSystem(Settings.ACTION_SOUND_SETTINGS) }),
            SRow(RowKind.ACTION, tr("WLAN", "Wi-Fi"), Icons.Rounded.Wifi, onA = { actions.openSystem(Settings.ACTION_WIFI_SETTINGS) }),
            SRow(RowKind.ACTION, "Bluetooth", Icons.Rounded.Bluetooth, onA = { actions.openSystem(Settings.ACTION_BLUETOOTH_SETTINGS) }),
            SRow(RowKind.ACTION, tr("Akku", "Battery"), Icons.Rounded.BatteryStd, onA = { actions.openSystem(Intent.ACTION_POWER_USAGE_SUMMARY) }),
            SRow(RowKind.HEADER, tr("Sichern", "Backup")),
            SRow(
                RowKind.ACTION,
                tr("Belegungen sichern", "Save mappings"),
                Icons.Rounded.Download,
                subtitle = tr("Alle Belegungen und Einstellungen als Datei speichern", "Save all mappings and settings to a file"),
                onA = { exportFile.launch("PadDeck-Sicherung.json") },
            ),
            SRow(
                RowKind.ACTION,
                tr("Belegungen laden", "Load mappings"),
                Icons.Rounded.Upload,
                subtitle = tr("Eine gespeicherte Sicherung wiederherstellen", "Restore a saved backup"),
                onA = { importFile.launch(arrayOf("application/json", "application/octet-stream", "*/*")) },
            ),
            SRow(
                RowKind.ACTION,
                tr("Automatisch sichern (wöchentlich)", "Automatic backup (weekly)"),
                Icons.Rounded.CloudDone,
                subtitle = AutoBackup.status(ctx),
                sw = AutoBackup.folder(ctx) != null,
                onA = { if (AutoBackup.folder(ctx) == null) backupFolder.launch(null) else AutoBackup.off(ctx) },
            ),
            SRow(RowKind.HEADER, tr("Sonstiges", "Other")),
            run {
                val u = update
                val cur = UpdateCheck.currentNumber(ctx)
                SRow(
                    RowKind.ACTION,
                    tr("PadDeck-Version", "PadDeck version"),
                    Icons.Rounded.SystemUpdate,
                    subtitle = if (u != null) {
                        tr("KM-${u.number} ist da – zum Installieren öffnen", "KM-${u.number} is out – open to install")
                    } else {
                        (if (cur > 0) "KM-$cur" else "?") + tr(" · aktuell", " · up to date")
                    },
                    ok = u == null,
                    onA = { u?.let { n -> Panels.open(UpdatePanel(n, ctx) { actions.openUrl(it) }) } },
                )
            },
            SRow(
                RowKind.SWITCH,
                tr("Testversionen", "Test versions"),
                Icons.Rounded.BugReport,
                subtitle = tr("Neues zuerst ausprobieren, kann Fehler haben. Aus = nur stabile Versionen.", "Try new things first, may have bugs. Off = stable versions only."),
                checked = testBuilds,
                onA = {
                    testBuilds = !testBuilds
                    UpdateCheck.setTestChannel(ctx, testBuilds)
                    scope.launch { UpdateCheck.check(ctx) }
                },
            ),
            SRow(
                RowKind.SWITCH,
                tr("Benachrichtigung bei Updates und News", "Notify about updates and news"),
                Icons.Rounded.Notifications,
                checked = notifyOn,
                onA = {
                    when {
                        notifyOn -> Notify.setEnabled(ctx, false)
                        Notify.needsPermission(ctx) -> askNotify.launch("android.permission.POST_NOTIFICATIONS")
                        else -> {
                            Notify.setEnabled(ctx, true)
                            if (!Notify.allowed(ctx)) Notify.openSettings(ctx)
                        }
                    }
                    notifyOn = Notify.enabled(ctx)
                },
            ),
            SRow(
                RowKind.SWITCH,
                tr("Öffnen, wenn Controller verbunden wird", "Open when a controller connects"),
                Icons.Rounded.SportsEsports,
                checked = autoOpen,
                onA = {
                    autoOpen = !autoOpen
                    GameLibrary.setAutoOpen(ctx, autoOpen)
                },
            ),
            SRow(RowKind.HEADER, "Experiment"),
            SRow(
                RowKind.SWITCH,
                tr("Touch und Controller gleichzeitig", "Touch and controller at the same time"),
                Icons.Rounded.TouchApp,
                subtitle = if (DualTouch.supported) {
                    tr("Noch in der Testphase. Beim Start eines Spiels fragt Android nach der Aufnahme: „Eine App“ und das Spiel wählen. Gespeichert wird nichts.", "Still being tested. When a game starts, Android asks for screen capture: choose \"A single app\" and the game. Nothing is saved.")
                } else {
                    tr("Braucht Android 14 oder neuer", "Needs Android 14 or newer")
                },
                checked = DualTouch.on,
                onA = { DualTouch.set(ctx, !DualTouch.on) },
            ),
            *(
                if (DualTouch.on) {
                    arrayOf(
                        SRow(
                            RowKind.ACTION,
                            tr("Touch-Test starten", "Start touch test"),
                            Icons.Rounded.PlayArrow,
                            subtitle = tr("Im Android-Fenster „Eine App“ und dann PadDeck wählen", "In Android's window choose \"A single app\", then PadDeck"),
                            onA = { DualTouch.startTest(ctx) },
                        ),
                    )
                } else {
                    emptyArray<SRow>()
                }
                ),
            SRow(RowKind.HEADER, tr("Hilfe & Fehler melden", "Help & bug reports")),
            SRow(
                RowKind.SWITCH,
                tr("Diagnose im Spiel anzeigen", "Show diagnostics in game"),
                Icons.Rounded.BugReport,
                checked = diagOn,
                onA = {
                    diagOn = !diagOn
                    GameLibrary.setDiag(ctx, diagOn)
                },
            ),
            SRow(
                RowKind.ACTION,
                tr("Fehler melden", "Report a bug"),
                Icons.Rounded.Feedback,
                onA = { bugOpen = true },
            ),
            SRow(
                RowKind.ACTION,
                tr("Was ist neu?", "What's new?"),
                Icons.Rounded.NewReleases,
                onA = { Panels.open(WhatsNewPanel(WhatsNew.all())) },
            ),
        )
    }

    LaunchedEffect(tab, storeRow, storeSel, trailerOn, booting, tick) {
        // Touch: die Karte kommt sofort beim Antippen (siehe onStore), nicht von selbst
        if (InputMode.touch) {
            if (tab != TAB_STORE) previewPkg = null
            return@LaunchedEffect
        }
        previewPkg = null
        if (booting || !trailerOn || tab != TAB_STORE || storeRow < 1) return@LaunchedEffect
        delay(2000)
        val g = sections.getOrNull(storeRow - 1)?.games?.getOrNull(storeSel) ?: return@LaunchedEffect
        if (GameUpdates.trailerFor(g.pkg) == null) GameUpdates.ensure(ctx, g.pkg)
        // Karte kommt immer – mit Trailer, wenn es einen gibt
        previewPkg = g.pkg
    }

    // Einstellungen als Ordner wie bei der PS5: erst die Übersicht, dann die Einträge eines Ordners
    val settingsSections: List<Pair<SRow, List<SRow>>> = run {
        val out = ArrayList<Pair<SRow, List<SRow>>>()
        var head: SRow? = null
        var rows = ArrayList<SRow>()
        for (r in allSettingsRows) {
            if (r.kind == RowKind.HEADER) {
                head?.let { out += it to rows }
                head = r
                rows = ArrayList()
            } else {
                rows += r
            }
        }
        head?.let { out += it to rows }
        out
    }
    val settingsRows: List<SRow> = if (settingsCat !in settingsSections.indices) {
        listOf(
            SRow(RowKind.HEADER, tr("Einstellungen", "Settings")),
            SRow(
                RowKind.CHOICE,
                tr("Bedienung", "Controls"),
                Icons.Rounded.TouchApp,
                choices = listOf(tr("Automatisch", "Automatic"), "Controller", "Touch"),
                choice = InputMode.choice,
                onChoose = { InputMode.set(ctx, it) },
            ),
        ) +
            settingsSections.mapIndexed { i, (h, rows) ->
                SRow(
                    RowKind.ACTION,
                    h.title,
                    rows.firstOrNull { it.icon != null }?.icon,
                    ok = if (rows.any { it.ok == false }) false else null,
                    onA = {
                        SoundFx.confirm()
                        settingsCat = i
                        settingSel = 1 + rows.indexOfFirst { it.selectable }.coerceAtLeast(0)
                    },
                )
            }
    } else {
        val (h, rows) = settingsSections[settingsCat]
        listOf(SRow(RowKind.HEADER, tr("Einstellungen", "Settings") + "  ›  " + h.title)) + rows
    }

    // ---------- Zeilen für den Controller-Reiter ----------
    @Suppress("UNUSED_EXPRESSION")
    val ctrlRows: List<SRow> = run {
        ctrlVer // bei Änderungen neu aufbauen
        fun stickRows(s: StickSettings): List<SRow> {
            fun changed() {
                CtrlSettings.save(ctx)
                ctrlVer++
            }
            val curves = listOf(CurveType.LINEAR, CurveType.EXPO, CurveType.SCURVE)
            return listOf(
                SRow(
                    RowKind.SLIDER,
                    "Deadzone",
                    Icons.Rounded.GpsFixed,
                    subtitle = tr("Kleine Bewegungen um die Mitte ignorieren", "Ignore small movements around the centre"),
                    value = s.dzIn / 0.3f,
                    valueText = pct(s.dzIn),
                    onStep = { d ->
                        s.dzIn = ((s.dzIn * 100).roundToInt() + d).coerceIn(0, 30) / 100f
                        changed()
                    },
                    onSlide = { f ->
                        s.dzIn = (f * 30).roundToInt().coerceIn(0, 30) / 100f
                        changed()
                    },
                ),
                SRow(
                    RowKind.CHOICE,
                    tr("Stick-Kurve", "Stick curve"),
                    Icons.Rounded.AutoAwesome,
                    choices = listOf(tr("Linear", "Linear"), tr("Expo", "Expo"), tr("S-Kurve", "S-curve")),
                    choice = curves.indexOf(s.curve).coerceAtLeast(0),
                    onChoose = {
                        s.curve = curves[it]
                        changed()
                    },
                    preview = {
                        val c = s.curve
                        val e = s.expo
                        CurvePreview(c, e, accent)
                    },
                ),
            )
        }
        val pad = checks[2]
        listOf(
            SRow(RowKind.HEADER, tr("Verbunden", "Connected")),
            SRow(
                RowKind.ACTION,
                if (pad.ok) pad.detail else tr("Kein Controller", "No controller"),
                Icons.Rounded.SportsEsports,
                subtitle = if (pad.ok) tr("Bereit", "Ready") else tr("Schließ deinen Controller an", "Connect your controller"),
                ok = pad.ok,
            ),
            SRow(
                RowKind.ACTION,
                tr("Menü-Taste", "Menu button"),
                Icons.Rounded.SportsEsports,
                subtitle = tr("Öffnet das Menü in App und Spiel: ", "Opens the menu in app and game: ") + (if (MenuKey.keys.isEmpty()) "Home" else "Home " + tr("oder", "or") + " " + MenuKey.label()),
                onA = { Panels.open(MenuKeyPanel()) },
                spot = Guide.MENU_KEY,
            ),
            SRow(
                RowKind.ACTION,
                tr("Controller testen", "Test controller"),
                Icons.Rounded.SportsEsports,
                onA = {
                    PadInput.open()
                    testerOpen = true
                },
            ),
            SRow(RowKind.HEADER, tr("Linker Stick – Bewegen", "Left stick – move")),
        ) +
            stickRows(CtrlSettings.left) +
            listOf(SRow(RowKind.HEADER, tr("Rechter Stick – Umsehen", "Right stick – look"))) +
            stickRows(CtrlSettings.right) +
            listOf(
                SRow(RowKind.HEADER, tr("Maus (L3 + R3 gleichzeitig drücken)", "Mouse (press L3 + R3 together)")),
                SRow(
                    RowKind.SLIDER,
                    tr("Mausgeschwindigkeit", "Mouse speed"),
                    Icons.Rounded.Mouse,
                    subtitle = trk(
                        "Sticks bewegen den Zeiger, A klickt, A halten zieht, B = zurück",
                        "Sticks move the pointer, A clicks, hold A to drag, B = back",
                    ),
                    value = (CtrlSettings.mouseSpeed - 0.2f) / 2.8f,
                    valueText = "${(CtrlSettings.mouseSpeed * 100).roundToInt()} %",
                    onStep = { d ->
                        CtrlSettings.mouseSpeed = ((CtrlSettings.mouseSpeed * 10).roundToInt() + d).coerceIn(2, 30) / 10f
                        CtrlSettings.save(ctx)
                        ctrlVer++
                    },
                    onSlide = { f ->
                        CtrlSettings.mouseSpeed = ((0.2f + f * 2.8f) * 10).roundToInt().coerceIn(2, 30) / 10f
                        CtrlSettings.save(ctx)
                        ctrlVer++
                    },
                ),
            )
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(booting, picker, removeAsk, newsOpen, nameEdit, bugOpen, optFor, newCollectionFor, TwitchHost.watching, Panels.top, Guide.active) {
        if (Guide.active || nameEdit || bugOpen || optFor != null || newCollectionFor != null) return@LaunchedEffect
        try {
            focus.requestFocus()
        } catch (_: Exception) {
        }
    }

    fun select(i: Int) {
        if (i != selected) {
            selected = i
            SoundFx.move()
        }
    }

    fun emuStoreOpen(e: StoreEmu) {
        SoundFx.confirm()
        when {
            e.play != null -> actions.openStore("https://play.google.com/store/apps/details?id=${e.play}")
            e.url != null -> actions.openUrl(e.url)
        }
    }

    fun switchTab(t: Int) {
        if (t != tab) {
            tab = t
            SoundFx.move()
        }
    }

    fun newsRowSize(r: Int) = when (r) {
        0 -> hubVideos.size
        1 -> hubReleases.size
        else -> hubArticles.size
    }

    fun storeRowSize(r: Int) = if (r == 0) storeLinks.size else sections.getOrNull(r - 1)?.games?.size ?: 0

    fun moveInRows(rows: List<SRow>, cur: Int, dir: Int): Int {
        var i = cur + dir
        while (i in rows.indices && !rows[i].selectable) i += dir
        return if (i in rows.indices) i else cur
    }

    fun rowA(r: SRow?) {
        r ?: return
        when (r.kind) {
            RowKind.ACTION, RowKind.SWITCH, RowKind.SLIDER_INFO -> r.onA()
            RowKind.CHOICE -> r.onChoose((r.choice + 1) % r.choices.size.coerceAtLeast(1))
            else -> {}
        }
    }

    fun rowStep(r: SRow?, d: Int) {
        r ?: return
        when (r.kind) {
            RowKind.SLIDER -> r.onStep(d)
            RowKind.CHOICE -> r.onChoose((r.choice + d).coerceIn(0, r.choices.size - 1))
            else -> return
        }
        SoundFx.move()
    }

    fun primary() {
        SoundFx.confirm()
        when (tab) {
            TAB_GAMES -> if (selected == addIndex) picker = true else current?.let { startGame(it) }
            TAB_STORE -> if (storeRow == 0) {
                storeLinks.getOrNull(storeSel)?.let { actions.openStore(it.url) }
            } else {
                sections.getOrNull(storeRow - 1)?.games?.getOrNull(storeSel)?.let { g ->
                    val inst = previewPkg == g.pkg && installedIcons.containsKey(g.pkg)
                    previewPkg = null
                    if (inst) actions.play(g.pkg) else actions.openStore(storeUrl(g.pkg))
                }
            }
            TAB_NEWS -> when (newsRow) {
                0 -> hubVideos.getOrNull(newsSel)?.let { actions.openUrl(it.url) }
                1 -> hubReleases.getOrNull(newsSel)?.let { actions.openStore(storeUrl(it.pkg)) }
                else -> hubArticles.getOrNull(newsSel)?.let { actions.openUrl(it.url) }
            }
            TAB_CONTROLLER -> rowA(ctrlRows.getOrNull(ctrlSel))
            else -> rowA(settingsRows.getOrNull(settingSel))
        }
    }

    fun fixFirstMissing() {
        when {
            !checks[0].ok -> {
                SoundFx.confirm()
                actions.openAccessibility()
            }
            !checks[1].ok -> {
                SoundFx.confirm()
                actions.openKeyboards()
            }
        }
    }

    fun openNews() {
        SoundFx.confirm()
        newsOpen = true
        bellSel = 0
        bellAsk = false
        Notify.cancel(ctx)
    }

    /** Streamer direkt in PadDeck ansehen, alles andere im Browser oder Play Store öffnen */
    fun openNewsLink(url: String) {
        SoundFx.confirm()
        newsOpen = false
        if (url == Recap.LINK) {
            Panels.open(RecapPanel(ctx, ui.name))
            return
        }
        update?.takeIf { it.url == url }?.let { u ->
            Panels.open(UpdatePanel(u, ctx) { actions.openUrl(it) })
            return
        }
        val s = Twitch.streams.firstOrNull { it.link == url }
        if (s != null) actions.twitch.open(s) else actions.openUrl(url)
    }

    fun removeNews(ids: List<String>) {
        SoundFx.back()
        Haptics.tick()
        val left = news.filter { it.id !in ids }
        Bell.remove(ctx, ids)
        bellAsk = false
        bellSel = bellSel.coerceIn(0, maxOf(0, left.size - 1))
    }

    /** Alles, was es gibt, mit einem Suchbegriff; ohne Begriff die zuletzt gespielten Spiele */
    fun find(q: String): List<Hit> {
        val gameKind = tr("Spiel", "Game")
        fun own(list: List<GameEntry>) = list.map { g -> Hit(g.label, gameKind, g.icon) { startGame(g) } }
        if (q.isEmpty()) return listOf(Hit(tr("Was soll ich spielen?", "What should I play?"), tr("Vorschlag", "Suggestion"), null) { suggestAsk++ }) + own(games.take(8))
        val parts = q.lowercase().split(' ').filter { it.isNotEmpty() }
        fun ok(t: String) = t.lowercase().let { l -> parts.all { it in l } }
        fun rank(t: String) = if (t.lowercase().startsWith(parts[0])) 0 else 1
        val mine = games.filter { ok(it.label) }.sortedBy { rank(it.label) }
        val have = mine.map { it.pkg }.toSet()
        val store = sections.flatMap { it.games }.distinctBy { it.pkg }.filter { it.pkg !in have && ok(it.name) }.sortedBy { rank(it.name) }.take(12)
        val roms = EmuLibrary.systemsWithGames().flatMap { sy -> EmuLibrary.romsOf(sy.id).filter { ok(it.title) }.map { sy to it } }.take(12)
        val sets = settingsSections.flatMapIndexed { c, (h, rows) -> rows.mapIndexed { i, row -> Triple(c, i, row) to h.title } }
            .filter { (t, h) -> t.third.selectable && (ok(t.third.title) || ok(h)) }.take(10)
        return own(mine) +
            roms.map { (sy, rom) ->
                Hit(rom.title, sy.name, EmuLibrary.coverOf(rom)) {
                    if (!EmuLibrary.launch(ctx, rom)) Toast.makeText(ctx, tr("Start fehlgeschlagen", "Launch failed"), Toast.LENGTH_SHORT).show()
                }
            } +
            store.map { g -> Hit(g.name, "Store", installedIcons[g.pkg] ?: StoreCatalog.icons[g.pkg]) { actions.openStore(storeUrl(g.pkg)) } } +
            sets.map { (t, h) ->
                Hit(t.third.title, h, null) {
                    topFocus = -1
                    tab = TAB_SETTINGS
                    settingsCat = t.first
                    settingSel = t.second + 1
                }
            }
    }

    fun openSuggest() {
        SoundFx.confirm()
        Panels.open(
            SuggestPanel(ctx, games.map { SuggestPanel.Game(it.pkg, it.label, it.icon) }) { pkg ->
                games.firstOrNull { it.pkg == pkg }?.let { startGame(it) }
            },
        )
    }

    /** Y im Store: auf die Wunschliste und wieder herunter */
    fun toggleWish() {
        val g = sections.getOrNull(storeRow - 1)?.games?.getOrNull(storeSel) ?: return
        val had = wishes.isNotEmpty()
        val on = GameLibrary.toggleWish(ctx, g)
        val has = GameLibrary.wishes(ctx).isNotEmpty()
        val inWish = had && storeRow == 1
        // Die Auswahl bleibt auf demselben Spiel, auch wenn die Reihe erscheint oder verschwindet
        if (!had && has) storeRow++
        if (had && !has && storeRow > 1) storeRow--
        if (inWish) storeSel = if (has) storeSel.coerceAtMost(GameLibrary.wishes(ctx).size - 1) else 0
        previewPkg = null
        SoundFx.confirm()
        Toast.makeText(ctx, if (on) tr("Auf der Wunschliste", "Added to your wishlist") else tr("Von der Wunschliste entfernt", "Removed from your wishlist"), Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(suggestAsk) { if (suggestAsk > 0) openSuggest() }

    fun openSearch() {
        SoundFx.confirm()
        Panels.open(SearchPanel { find(it) })
    }

    // Auf eine Benachrichtigung getippt: Glocke öffnen, sobald das Menü da ist
    LaunchedEffect(PadHomeBus.bell.value, booting) {
        if (PadHomeBus.bell.value && !booting) {
            PadHomeBus.bell.value = false
            if (!newsOpen) openNews()
        }
    }

    BackHandler(enabled = !booting && (Panels.top != null || TwitchHost.watching != null || tourOpen || Guide.active || ccOpen || mediaOpen || trophiesOpen || hubFor != null || picker || removeAsk != null || newsOpen || nameEdit || bugOpen || optFor != null || newCollectionFor != null || testerOpen || statsOpen || tab != TAB_GAMES)) {
        SoundFx.back()
        when {
            Guide.active -> Guide.end()
            Panels.top != null -> Panels.close()
            TwitchHost.watching != null -> actions.twitch.close(true)
            ccOpen -> ccOpen = false
            mediaOpen -> if (mediaNav.viewing) mediaNav.viewing = false else mediaOpen = false
            trophiesOpen -> trophiesOpen = false
            hubFor != null -> hubFor = null
            statsOpen -> statsOpen = false
            testerOpen -> {
                PadInput.close()
                testerOpen = false
            }
            newCollectionFor != null -> newCollectionFor = null
            tourOpen -> {
                tourOpen = false
                Tour.setDone(ctx)
            }
            optFor != null -> optFor = null
            nameEdit -> nameEdit = false
            bugOpen -> bugOpen = false
            newsOpen -> newsOpen = false
            removeAsk != null -> removeAsk = null
            picker -> picker = false
            tab == TAB_SETTINGS && settingsCat >= 0 -> closeSettingsFolder()
            tab == TAB_NEWS && SubTabs.social == 1 && TWITCH_NAV.page != null -> TWITCH_NAV.back()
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
                if (launching != null) return@onPreviewKeyEvent true
                if (previewPkg != null && ev.type == KeyEventType.KeyDown && ev.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_BUTTON_B) {
                    SoundFx.back()
                    previewPkg = null
                    return@onPreviewKeyEvent true
                }
                if (statsOpen) {
                    if (ev.type == KeyEventType.KeyDown) {
                        val c = ev.nativeKeyEvent.keyCode
                        if (c == KeyEvent.KEYCODE_BUTTON_B || c == KeyEvent.KEYCODE_BUTTON_A || c == KeyEvent.KEYCODE_DPAD_CENTER) {
                            SoundFx.back()
                            statsOpen = false
                        } else if (c == KeyEvent.KEYCODE_BUTTON_Y) {
                            SoundFx.confirm()
                            statsOpen = false
                            Panels.open(RecapPanel(ctx, ui.name))
                        } else if (c == KeyEvent.KEYCODE_BUTTON_X) {
                            SoundFx.confirm()
                            statsOpen = false
                            topFocus = -1
                            tab = TAB_SETTINGS
                            settingsCat = 0
                            settingSel = 1
                        }
                    }
                    return@onPreviewKeyEvent true
                }
                if (testerOpen) {
                    val ne = ev.nativeKeyEvent
                    PadInput.onKey(ne)
                    // B 1 Sekunde halten = beenden
                    if (ne.keyCode == KeyEvent.KEYCODE_BUTTON_B && ne.eventTime - ne.downTime >= 1000) {
                        PadInput.close()
                        testerOpen = false
                        SoundFx.back()
                    }
                    return@onPreviewKeyEvent true
                }
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val code = ev.nativeKeyEvent.keyCode
                if (standby) {
                    standby = false
                    Ambient.start(200L)
                    SoundFx.confirm()
                    return@onPreviewKeyEvent true
                }
                if (booting) {
                    if (code == KeyEvent.KEYCODE_BUTTON_A || code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
                        if (bootAwaitA) {
                            SoundFx.unlock()
                            Haptics.launch()
                            bootAwaitA = false
                            booting = false
                        } else {
                            fixFirstMissing()
                        }
                        return@onPreviewKeyEvent true
                    }
                    return@onPreviewKeyEvent false
                }
                if (Panels.key(code, ev.nativeKeyEvent.repeatCount)) return@onPreviewKeyEvent true
                // Home-Taste direkt (wenn die Bedienungshilfe aus ist): Kontrollzentrum
                if (code == KeyEvent.KEYCODE_BUTTON_MODE && !ccOpen) {
                    SoundFx.confirm()
                    ccOpen = true
                    return@onPreviewKeyEvent true
                }
                if (ccOpen) {
                    when (ControlCenter.onKey(ctx, ccNav, code)) {
                        ControlCenter.CLOSE -> ccOpen = false
                        ControlCenter.OPEN_MEDIA -> {
                            ccOpen = false
                            SubTabs.media = 0
                            MEDIA_NAV.folder = null
                            MEDIA_NAV.version++
                            switchTab(TAB_MEDIA)
                        }
                        ControlCenter.OPEN_TROPHIES -> {
                            ccOpen = false
                            trophyNav.sel = 0
                            trophiesOpen = true
                        }
                    }
                    return@onPreviewKeyEvent true
                }
                if (mediaOpen) {
                    if (MediaKeys.onKey(ctx, mediaNav, shots, code)) mediaOpen = false
                    return@onPreviewKeyEvent true
                }
                if (trophiesOpen) {
                    when (code) {
                        KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_A -> {
                            SoundFx.back()
                            trophiesOpen = false
                        }
                        KeyEvent.KEYCODE_DPAD_UP -> if (trophyNav.sel > 0) {
                            trophyNav.sel--
                            SoundFx.move()
                        }
                        KeyEvent.KEYCODE_DPAD_DOWN -> if (trophyNav.sel < Trophies.all().size - 1) {
                            trophyNav.sel++
                            SoundFx.move()
                        }
                    }
                    return@onPreviewKeyEvent true
                }
                hubFor?.let { g ->
                    when (code) {
                        KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_START -> {
                            SoundFx.back()
                            hubFor = null
                        }
                        KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                            SoundFx.confirm()
                            hubFor = null
                            startGame(g)
                        }
                        KeyEvent.KEYCODE_BUTTON_X -> {
                            SoundFx.confirm()
                            actions.openStore(storeUrl(g.pkg))
                        }
                        KeyEvent.KEYCODE_DPAD_UP -> if (hubNav.sel > 0) {
                            hubNav.sel--
                            SoundFx.move()
                        }
                        KeyEvent.KEYCODE_DPAD_DOWN -> if (hubNav.sel < 3) {
                            hubNav.sel++
                            SoundFx.move()
                        }
                    }
                    return@onPreviewKeyEvent true
                }
                // ☰ (Start) auf einem Spiel: Spiel-Hub
                if (code == KeyEvent.KEYCODE_BUTTON_START && tab == TAB_GAMES && SubTabs.games == 0 && current != null && topFocus < 0) {
                    SoundFx.confirm()
                    hubNav.sel = 0
                    hubFor = current
                    return@onPreviewKeyEvent true
                }
                if (newsOpen) {
                    val cur = news.getOrNull(bellSel.coerceIn(0, maxOf(0, news.size - 1)))
                    if (code != KeyEvent.KEYCODE_BUTTON_Y) bellAsk = false
                    when (code) {
                        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                            val to = bellSel.coerceIn(0, maxOf(0, news.size - 1)) + if (code == KeyEvent.KEYCODE_DPAD_UP) -1 else 1
                            if (to in news.indices) {
                                bellSel = to
                                SoundFx.move()
                            } else {
                                Haptics.bump()
                            }
                        }
                        KeyEvent.KEYCODE_BUTTON_X -> cur?.let { removeNews(listOf(it.id)) }
                        KeyEvent.KEYCODE_BUTTON_Y -> if (news.isNotEmpty()) {
                            if (bellAsk) {
                                removeNews(news.map { it.id })
                            } else {
                                bellAsk = true
                                SoundFx.move()
                            }
                        }
                        KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> cur?.link?.let { openNewsLink(it) }
                        KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_SELECT -> {
                            SoundFx.back()
                            newsOpen = false
                        }
                        else -> return@onPreviewKeyEvent false
                    }
                    return@onPreviewKeyEvent true
                }
                if (tourOpen || Guide.active || picker || removeAsk != null || nameEdit || bugOpen || optFor != null || newCollectionFor != null) return@onPreviewKeyEvent false
                if (topFocus >= 0) {
                    when (code) {
                        // Pfeile links/rechts bewegen oben nichts mehr – dafür L1/R1
                        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP -> {}
                        KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_BUTTON_B -> {
                            topFocus = -1
                            SoundFx.back()
                        }
                        KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                            val f = topFocus
                            topFocus = -1
                            when {
                                f <= TAB_SETTINGS -> {
                                    SoundFx.confirm()
                                    tab = f
                                }
                                f == TOP_BELL -> openNews()
                                else -> {
                                    SoundFx.confirm()
                                    statsOpen = true
                                }
                            }
                        }
                        // L1/R1: … Einstellungen → Glocke → Profil und zurück
                        KeyEvent.KEYCODE_BUTTON_R1 -> if (topFocus == TOP_BELL) {
                            topFocus = TOP_PROFILE
                            SoundFx.move()
                            Haptics.tab()
                        } else {
                            Haptics.bump()
                        }
                        KeyEvent.KEYCODE_BUTTON_L1 -> when (topFocus.also { Haptics.tab() }) {
                            TOP_PROFILE -> {
                                topFocus = TOP_BELL
                                SoundFx.move()
                            }
                            else -> {
                                topFocus = -1
                                tab = TAB_SETTINGS
                                SoundFx.move()
                            }
                        }
                        else -> return@onPreviewKeyEvent false
                    }
                    return@onPreviewKeyEvent true
                }
                // L3 (linken Stick drücken): Spiel vorschlagen
                if (code == KeyEvent.KEYCODE_BUTTON_THUMBL) {
                    openSuggest()
                    return@onPreviewKeyEvent true
                }
                // R3 (rechten Stick drücken): Suche über alles
                if (code == KeyEvent.KEYCODE_BUTTON_THUMBR) {
                    openSearch()
                    return@onPreviewKeyEvent true
                }
                // L2/R2: Unterbereich wechseln (Play Store ↔ Emulator) in Spiele und Store
                if (code == KeyEvent.KEYCODE_BUTTON_L2 || code == KeyEvent.KEYCODE_BUTTON_R2) {
                    val to = if (code == KeyEvent.KEYCODE_BUTTON_L2) 0 else 1
                    when (tab) {
                        TAB_GAMES -> if (SubTabs.games != to) {
                            SubTabs.games = to
                            SoundFx.move()
                            Haptics.tab()
                        } else {
                            Haptics.bump()
                        }
                        TAB_MEDIA -> if (SubTabs.media != to) {
                            SubTabs.media = to
                            SoundFx.move()
                            Haptics.tab()
                        } else {
                            Haptics.bump()
                        }
                        TAB_NEWS -> if (SubTabs.social != to) {
                            SubTabs.social = to
                            SoundFx.move()
                            Haptics.tab()
                        } else {
                            Haptics.bump()
                        }
                    }
                    return@onPreviewKeyEvent true
                }
                if (tab == TAB_NEWS && SubTabs.social == 1 && TWITCH_NAV.onKey(ctx, code, { actions.openUrl(it) }) { actions.twitch.open(it) }) {
                    return@onPreviewKeyEvent true
                }
                // Emulator-Bereiche haben eigene Steuerung (B, L1/R1, Select laufen normal weiter)
                if (tab == TAB_MEDIA && (if (SubTabs.media == 1) Music.onKey(ctx, code) else MediaTabKeys.onKey(ctx, MEDIA_NAV, code))) {
                    return@onPreviewKeyEvent true
                }
                if (tab == TAB_GAMES && SubTabs.games == 1 && EMU_NAV.onKey(ctx, code, { EmuLibrary.picker?.invoke() }, { actions.openStore(it) }) { emuStoreOpen(it) }) {
                    return@onPreviewKeyEvent true
                }
                when (code) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        when (tab) {
                            TAB_GAMES -> select(max(0, selected - 1))
                            TAB_STORE -> if (storeSel > 0) {
                                storeSel--
                                SoundFx.move()
                            }
                            TAB_NEWS -> if (newsSel > 0) {
                                newsSel--
                                SoundFx.move()
                            }
                            TAB_CONTROLLER -> rowStep(ctrlRows.getOrNull(ctrlSel), -1)
                            else -> rowStep(settingsRows.getOrNull(settingSel), -1)
                        }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        when (tab) {
                            TAB_GAMES -> select((selected + 1).coerceAtMost(addIndex))
                            TAB_STORE -> if (storeSel < storeRowSize(storeRow) - 1) {
                                storeSel++
                                SoundFx.move()
                            }
                            TAB_NEWS -> if (newsSel < newsRowSize(newsRow) - 1) {
                                newsSel++
                                SoundFx.move()
                            }
                            TAB_CONTROLLER -> rowStep(ctrlRows.getOrNull(ctrlSel), 1)
                            else -> rowStep(settingsRows.getOrNull(settingSel), 1)
                        }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                        val dir = if (code == KeyEvent.KEYCODE_DPAD_UP) -1 else 1
                        when (tab) {
                            TAB_GAMES -> {
                                val fl = gameFilters(ctx)
                                if (fl.size > 1) {
                                    val i = fl.indexOf(filter).coerceAtLeast(0)
                                    filter = fl[(i + dir + fl.size) % fl.size]
                                    selected = 0
                                    SoundFx.move()
                                }
                            }
                            TAB_STORE -> {
                                val nr = (storeRow + dir).coerceIn(0, sections.size)
                                if (nr != storeRow) {
                                    storeRow = nr
                                    storeSel = 0 // neue Reihe beginnt immer am Anfang
                                    SoundFx.move()
                                }
                            }
                            TAB_NEWS -> {
                                val nr = (newsRow + dir).coerceIn(0, 2)
                                if (nr != newsRow) {
                                    newsRow = nr
                                    newsSel = 0
                                    SoundFx.move()
                                }
                            }
                            TAB_CONTROLLER -> {
                                val n = moveInRows(ctrlRows, ctrlSel, dir)
                                if (n != ctrlSel) {
                                    ctrlSel = n
                                    SoundFx.move()
                                }
                            }
                            TAB_SETTINGS -> {
                                val n = moveInRows(settingsRows, settingSel, dir)
                                if (n != settingSel) {
                                    settingSel = n
                                    SoundFx.move()
                                }
                            }
                        }
                        true
                    }
                    KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        primary()
                        true
                    }
                    KeyEvent.KEYCODE_BUTTON_Y -> {
                        if (tab == TAB_GAMES && current != null) {
                            SoundFx.move()
                            removeAsk = current
                        } else if (tab == TAB_STORE) {
                            toggleWish()
                        }
                        true
                    }
                    KeyEvent.KEYCODE_BUTTON_X -> {
                        if (tab == TAB_GAMES && current != null) {
                            SoundFx.confirm()
                            optFor = current
                        }
                        true
                    }
                    KeyEvent.KEYCODE_BUTTON_SELECT -> {
                        openNews()
                        true
                    }
                    KeyEvent.KEYCODE_BUTTON_L1 -> {
                        // am linken Rand etwas deutlicher rumpeln
                        if (tab == TAB_GAMES) Haptics.bump() else Haptics.tab()
                        switchTab(max(TAB_GAMES, tab - 1))
                        true
                    }
                    KeyEvent.KEYCODE_BUTTON_R1 -> {
                        Haptics.tab()
                        if (tab == TAB_SETTINGS) {
                            topFocus = TOP_BELL
                            SoundFx.move()
                        } else {
                            switchTab(tab + 1)
                        }
                        true
                    }
                    KeyEvent.KEYCODE_BUTTON_B -> {
                        if (tab == TAB_SETTINGS && closeSettingsFolder()) {
                            SoundFx.back()
                            true
                        } else if (tab != TAB_GAMES) {
                            SoundFx.back()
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
        LivingBackground(
            if (booting) bgColor else Themes.tint(ui, bgColor),
            ui.bgStyle,
            hero = !booting && tab == TAB_GAMES && SubTabs.games == 0 && current != null && HeroArt.images.containsKey(current.pkg),
        )
        // Einstellungen/Controller: weiches Licht von oben links wie bei einem Konsolenmenü
        AnimatedVisibility(
            visible = !booting && (tab == TAB_SETTINGS || tab == TAB_CONTROLLER),
            enter = fadeIn(tween(500)),
            exit = fadeOut(tween(300)),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRect(
                            Brush.radialGradient(
                                listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.05f), Color.Transparent),
                                center = Offset(size.width * 0.12f, -size.height * 0.05f),
                                radius = size.maxDimension * 0.62f,
                            ),
                        )
                        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f))))
                    },
            )
        }
        // PS5: großes Spielbild des ausgewählten Spiels
        AnimatedVisibility(
            visible = !booting && tab == TAB_GAMES && SubTabs.games == 0 && current != null,
            enter = fadeIn(tween(600)),
            exit = fadeOut(tween(400)),
        ) {
            HeroBackdrop(current?.pkg, lerp(Themes.tint(ui, bgColor), Color.Black, 0.35f))
        }

        AnimatedVisibility(
            visible = booting,
            enter = fadeIn(),
            exit = fadeOut(tween(700)),
        ) {
            BootScreen(
                checks = checks,
                padSkipped = padSkipped,
                accent = accent,
                restricted = restricted,
                onUnlock = {
                    SoundFx.confirm()
                    actions.openAppInfo()
                },
                onFix = { i ->
                    SoundFx.confirm()
                    if (i == 0) actions.openAccessibility() else actions.openKeyboards()
                },
                onSkipPad = {
                    SoundFx.confirm()
                    padSkipped = true
                },
                onDone = { booting = false },
                awaitA = bootAwaitA,
                onAwaitA = { bootAwaitA = it },
                onPressA = {
                    SoundFx.unlock()
                    Haptics.launch()
                    bootAwaitA = false
                    booting = false
                },
            )
        }

        val blurAmount by animateDpAsState(if (previewPkg != null) 18.dp else 0.dp, tween(450), label = "previewBlur")
        AnimatedVisibility(
            visible = !booting,
            enter = fadeIn(tween(900, delayMillis = 200)) + scaleIn(tween(900, delayMillis = 200), initialScale = 1.04f),
            exit = fadeOut(),
            modifier = Modifier.blur(blurAmount),
        ) {
            HomeScreen(
                games = games,
                selected = selected,
                tab = tab,
                checks = checks,
                accent = accent,
                ui = ui,
                avatar = avatar,
                unreadNews = unreadNews,
                topFocus = topFocus,
                sections = sections,
                installedIcons = installedIcons,
                storeRow = storeRow,
                storeSel = storeSel,
                settingsRows = settingsRows,
                settingSel = settingSel,
                settingsPage = settingsCat,
                ctrlRows = ctrlRows,
                ctrlSel = ctrlSel,
                onSelect = { i ->
                    if (i == selected) {
                        SoundFx.confirm()
                        if (i == addIndex) picker = true else games.getOrNull(i)?.let { startGame(it) }
                    } else {
                        select(i)
                    }
                },
                onLongPress = { i ->
                    games.getOrNull(i)?.let {
                        SoundFx.move()
                        optFor = it
                    }
                },
                onTab = { switchTab(it) },
                onPlay = {
                    current?.let { startGame(it) }
                },
                onAdd = {
                    SoundFx.confirm()
                    picker = true
                },
                onStore = { row, i ->
                    storeRow = row
                    storeSel = i
                    val g = if (InputMode.touch && row > 0) sections.getOrNull(row - 1)?.games?.getOrNull(i) else null
                    if (g != null) {
                        SoundFx.confirm()
                        previewPkg = g.pkg
                        scope.launch { GameUpdates.ensure(ctx, g.pkg) }
                    } else {
                        primary()
                    }
                },
                onStoreTileRect = { storeTileRect = it },
                onEmuStore = { emuStoreOpen(it) },
                onOpenUrl = { actions.openUrl(it) },
                onWatch = { actions.twitch.open(it) },
                newsRow = newsRow,
                newsSel = newsSel,
                onNewsItem = { row, i ->
                    newsRow = row
                    newsSel = i
                    primary()
                },
                onLink = { url ->
                    SoundFx.confirm()
                    actions.openUrl(url)
                },
                filter = filter,
                onFilter = { f ->
                    if (f != filter) {
                        SoundFx.move()
                        filter = f
                        selected = 0
                    }
                },
                onRow = { isCtrl, i ->
                    if (isCtrl) ctrlSel = i else settingSel = i
                    primary()
                },
                onRowFocus = { isCtrl, i ->
                    if (isCtrl) ctrlSel = i else settingSel = i
                },
                onNews = { openNews() },
                onSearch = { openSearch() },
                onControl = {
                    SoundFx.confirm()
                    ccOpen = true
                },
                onProfile = {
                    SoundFx.confirm()
                    statsOpen = true
                },
            )
        }

        if (picker) {
            PopIn {
                AppPicker(
                    exclude = games.map { it.pkg }.toSet(),
                    onPick = { pkg ->
                        SoundFx.confirm()
                        GameLibrary.add(ctx, pkg)
                        picker = false
                        scope.launch {
                            val loaded = withContext(Dispatchers.Default) { loadGames(ctx) }
                            games = loaded
                            selected = loaded.indexOfFirst { it.pkg == pkg }.coerceAtLeast(0)
                        }
                    },
                    onClose = {
                        SoundFx.back()
                        picker = false
                    },
                )
            }
        }

        if (tourOpen && !booting) {
            PopIn {
                SetupTour(
                    accOk = checks.getOrNull(0)?.ok == true,
                    imeNeeded = keyboardNeeded,
                    imeOk = checks.getOrNull(1)?.ok == true,
                    padName = controllerName(),
                    accent = accent,
                    restricted = restricted,
                    onUnlock = { actions.openAppInfo() },
                    onOpenAccessibility = { actions.openAccessibility() },
                    onOpenKeyboards = { actions.openKeyboards() },
                    onSkip = {
                        tourOpen = false
                        Tour.setDone(ctx)
                    },
                    onDone = {
                        tourOpen = false
                        Tour.setDone(ctx)
                        Guide.start()
                    },
                )
            }
        }

        if (Guide.active && !booting) {
            GuideOverlay(accent, menuOpen = ccOpen) {
                SoundFx.confirm()
                ccOpen = true
            }
        }

        optFor?.let { g ->
            PopIn {
                GameOptions(
                    pkg = g.pkg,
                    label = g.label,
                    icon = g.icon,
                    accent = accent,
                    onNewCollection = {
                        optFor = null
                        newCollectionFor = g
                    },
                    onPickArt = { hero ->
                        optFor = null
                        artFor = g.pkg to hero
                        pickArt.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onRemove = {
                        optFor = null
                        removeAsk = g
                    },
                    onChanged = { refresh++ },
                    onClose = { optFor = null },
                )
            }
        }

        newCollectionFor?.let { g ->
            PopIn {
                NameDialog(
                    initial = "",
                    accent = accent,
                    title = tr("Neue Sammlung für ${g.label}", "New collection for ${g.label}"),
                    onSave = { n ->
                        SoundFx.confirm()
                        if (n.isNotBlank()) GameLibrary.setCollection(ctx, g.pkg, n)
                        newCollectionFor = null
                        refresh++
                    },
                    onCancel = {
                        SoundFx.back()
                        newCollectionFor = null
                    },
                )
            }
        }

        if (statsOpen) {
            PopIn {
                WeekReview(
                    accent = accent,
                    name = ui.name,
                    onRecap = {
                        SoundFx.confirm()
                        statsOpen = false
                        Panels.open(RecapPanel(ctx, ui.name))
                    },
                    onEditProfile = {
                        SoundFx.confirm()
                        statsOpen = false
                        topFocus = -1
                        tab = TAB_SETTINGS
                        settingsCat = 0
                        settingSel = 1
                    },
                ) {
                    SoundFx.back()
                    statsOpen = false
                }
            }
        }

        previewPkg?.let { pkg ->
            val g = sections.flatMap { it.games }.firstOrNull { it.pkg == pkg }
            if (g != null) {
                GameCard(
                    yt = GameUpdates.trailerFor(pkg),
                    game = g,
                    icon = installedIcons[pkg] ?: StoreCatalog.icons[pkg],
                    installed = installedIcons.containsKey(pkg),
                    info = GameUpdates.infoFor(pkg),
                    from = storeTileRect,
                    sound = trailerSound,
                    volume = trailerVol,
                    accent = accent,
                    host = actions.trailer,
                    onClose = {
                        SoundFx.back()
                        previewPkg = null
                    },
                )
            }
        }

        launching?.let { g ->
            LaunchOverlay(g.icon, g.label, g.color)
        }

        if (testerOpen) {
            PopIn {
                ControllerTester(accent) {
                    PadInput.close()
                    testerOpen = false
                }
            }
        }

        removeAsk?.let { g ->
            PopIn {
                ConfirmRemove(
                    game = g,
                    onYes = {
                        SoundFx.confirm()
                        GameLibrary.remove(ctx, g.pkg)
                        removeAsk = null
                        refresh++
                    },
                    onNo = {
                        SoundFx.back()
                        removeAsk = null
                    },
                )
            }
        }

        hubFor?.let { g ->
            PopIn {
                GameHub(g.pkg, g.label, g.icon, accent, hubNav) {
                    SoundFx.back()
                    hubFor = null
                }
            }
        }
        if (trophiesOpen) {
            PopIn {
                TrophyList(trophyNav, accent) {
                    SoundFx.back()
                    trophiesOpen = false
                }
            }
        }
        if (mediaOpen) {
            PopIn {
                MediaGallery(mediaNav, accent, shots) {
                    SoundFx.back()
                    mediaOpen = false
                }
            }
        }
        ControlCenterBar(ccNav, accent, ccOpen) { i ->
            if (i < 0) {
                ccOpen = false
            } else {
                when (ControlCenter.activate(ctx, i)) {
                    ControlCenter.CLOSE -> ccOpen = false
                    ControlCenter.OPEN_MEDIA -> {
                        ccOpen = false
                        shots = Media.list(ctx)
                        mediaNav.sel = 0
                        mediaNav.viewing = false
                        mediaOpen = true
                    }
                    ControlCenter.OPEN_TROPHIES -> {
                        ccOpen = false
                        trophiesOpen = true
                    }
                }
            }
        }
        TrophyToast()
        androidx.compose.animation.AnimatedVisibility(visible = standby, enter = fadeIn(tween(1200)), exit = fadeOut(tween(400))) {
            StandbyScreen(games.map { it.pkg }) {
                standby = false
                Ambient.start(200L)
            }
        }

        if (newsOpen) {
            PopIn {
                NewsPanel(
                    news,
                    sel = bellSel.coerceIn(0, maxOf(0, news.size - 1)),
                    askAll = bellAsk,
                    onRemove = { removeNews(listOf(it)) },
                    onRemoveAll = { if (bellAsk) removeNews(news.map { it.id }) else bellAsk = true },
                    accent = accent,
                    onLink = { openNewsLink(it) },
                ) {
                    SoundFx.back()
                    newsOpen = false
                }
            }
        }

        AnimatedVisibility(
            visible = sessionCard != null && Panels.top == null,
            enter = fadeIn(tween(350)) + slideInHorizontally(tween(350)) { it / 3 },
            exit = fadeOut(tween(300)),
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 84.dp, end = 30.dp),
        ) {
            val s = remember { sessionCard }
            if (s != null) {
                SessionCard(s, accent) {
                    sessionCard = null
                    SessionStats.ready = null
                }
            }
        }

        Panels.top?.let { p -> androidx.compose.runtime.key(p) { PopIn { p.Content(accent) } } }

        if (bugOpen) {
            PopIn {
                BugDialog(
                    accent = accent,
                    onUrl = { url ->
                        SoundFx.confirm()
                        bugOpen = false
                        actions.openUrl(url)
                    },
                    onClose = {
                        SoundFx.back()
                        bugOpen = false
                    },
                )
            }
        }

        if (nameEdit) {
            PopIn {
                NameDialog(
                    initial = ui.name,
                    accent = accent,
                    onSave = { n ->
                        SoundFx.confirm()
                        updateUi(ui.copy(name = n.trim().take(24)))
                        nameEdit = false
                    },
                    onCancel = {
                        SoundFx.back()
                        nameEdit = false
                    },
                )
            }
        }
    }
}

// ----------------------- Bewegter Hintergrund -----------------------

/** style: 0 Wellen, 1 Lichtpunkte, 2 Ruhig, 3 Aus */
@Composable
private fun LivingBackground(target: Color, style: Int, hero: Boolean = false) {
    val color by animateColorAsState(target, tween(1800, easing = FastOutSlowInEasing), label = "bg")
    val t = rememberInfiniteTransition(label = "bgAnim")
    val slow = if (style == 2) 2.2f else 1f
    val phase by t.animateFloat(
        0f,
        (2 * PI).toFloat(),
        infiniteRepeatable(tween((16000 * slow).toInt(), easing = LinearEasing)),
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
        drawRect(
            Brush.verticalGradient(
                listOf(lerp(color, Color.White, 0.06f), color, lerp(color, Color.Black, 0.7f)),
            ),
        )
        if (style == 3) return@Canvas
        if (style == 4) {
            neonGrid(drift, sun = !hero)
            return@Canvas
        }
        if (style == 5) {
            pixelStars(drift)
            return@Canvas
        }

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
        if (style == 2) return@Canvas

        if (style == 0) {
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
        }
        val n = if (style == 1) 80 else 46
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

/** Kleine Vorschau der Stick-Kurve (bekommt die Werte direkt, damit sie sich bei jeder Änderung neu zeichnet). */
@Composable
private fun CurvePreview(curve: CurveType, expo: Float, accent: Color) {
    val s = StickSettings(curve = curve, expo = expo)
    Canvas(
        Modifier
            .size(width = 70.dp, height = 46.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.25f)),
    ) {
        val pad = 6f
        val w = size.width - 2 * pad
        val h = size.height - 2 * pad
        val path = Path()
        for (i in 0..30) {
            val x = i / 30f
            val y = s.curveValue(x)
            val px = pad + x * w
            val py = pad + h - y * h
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        drawPath(path, accent, style = Stroke(width = 4f))
    }
}

// ----------------------- Startvorgang -----------------------

@Composable
private fun BootScreen(
    checks: List<CheckItem>,
    padSkipped: Boolean,
    accent: Color,
    restricted: Boolean,
    onUnlock: () -> Unit,
    onFix: (Int) -> Unit,
    onSkipPad: () -> Unit,
    onDone: () -> Unit,
    awaitA: Boolean,
    onAwaitA: (Boolean) -> Unit,
    onPressA: () -> Unit,
) {
    val setupHints = listOf(
        tr("Überträgt deine Eingaben als Berührungen ins Spiel", "Turns your inputs into touches in the game"),
        tr("Liefert die Stick-Bewegungen – nur im Spiel aktiv", "Delivers the stick movement – only active in games"),
        tr("Schließ deinen Controller an", "Connect your controller"),
    )
    // Phase 1: Sog (schwarzes Loch zieht an) – passend zum Anrauschen des Startklangs
    val suck = remember { Animatable(0f) }
    // Phase 2: Einschlag – Logo bricht auf, Schockwelle, Blitz, Wackeln
    var hit by remember { mutableStateOf(false) }
    val logoScale = remember { Animatable(0.04f) }
    val logoRot = remember { Animatable(-220f) }
    val shock = remember { Animatable(0f) }
    val flash = remember { Animatable(0f) }
    var shakeX by remember { mutableStateOf(0f) }
    var shakeY by remember { mutableStateOf(0f) }
    // Phase 3: Schrift
    val textAlpha = remember { Animatable(0f) }
    val spacing = remember { Animatable(30f) }
    val line = remember { Animatable(0f) }
    val powered = remember { Animatable(0f) }
    var logoDone by remember { mutableStateOf(false) }
    var hadMissing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        SoundFx.startup()
        suck.animateTo(1f, tween(320, easing = LinearEasing))
        hit = true
        launch { logoScale.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 260f)) }
        launch { logoRot.animateTo(0f, tween(1100, easing = FastOutSlowInEasing)) }
        launch { shock.animateTo(1f, tween(1000, easing = LinearOutSlowInEasing)) }
        launch {
            flash.snapTo(0.6f)
            flash.animateTo(0f, tween(500))
        }
        launch {
            var amp = 26f
            repeat(12) {
                shakeX = (Math.random().toFloat() * 2f - 1f) * amp
                shakeY = (Math.random().toFloat() * 2f - 1f) * amp
                amp *= 0.72f
                delay(28)
            }
            shakeX = 0f
            shakeY = 0f
        }
        delay(420)
        launch { textAlpha.animateTo(1f, tween(600)) }
        launch { spacing.animateTo(8f, tween(1100, easing = FastOutSlowInEasing)) }
        delay(300)
        line.animateTo(1f, tween(600, easing = FastOutSlowInEasing))
        powered.animateTo(1f, tween(500))
        delay(150)
        logoDone = true
    }

    val missing = listOf(!checks[0].ok, !checks[1].ok, !checks[2].ok && !padSkipped)
    val ready = missing.none { it }
    val setupMissing = missing[0] || missing[1]
    val padConnected = checks[2].ok
    // Flacher Bildschirm (z. B. Außendisplay des Fold): Logo links, Rest rechts
    val conf = androidx.compose.ui.platform.LocalConfiguration.current
    val wide = conf.screenHeightDp < 520 && conf.screenWidthDp > conf.screenHeightDp * 1.5f
    val logoDp = if (wide) minOf(170, (conf.screenHeightDp * 0.36f).toInt()) else 170

    LaunchedEffect(logoDone, ready, padConnected) {
        if (!logoDone) return@LaunchedEffect
        if (ready) {
            if (padConnected) {
                // Controller da: pulsierendes A – Drücken öffnet das Hauptmenü
                delay(200)
                onAwaitA(true)
            } else {
                // ohne Controller weiter (übersprungen)
                if (hadMissing) SoundFx.unlock()
                delay(350)
                onDone()
            }
        } else {
            hadMissing = true
            onAwaitA(false)
        }
    }

    val inf = rememberInfiniteTransition(label = "bootInf")
    val pulse by inf.animateFloat(
        0.35f,
        1f,
        infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    // Das Logo dreht sich danach ganz langsam weiter (wie eine Blende)
    val spin by inf.animateFloat(
        0f,
        360f,
        infiniteRepeatable(tween(60000, easing = LinearEasing)),
        label = "spin",
    )

    Box(Modifier.fillMaxSize()) {
        // Sog-Ringe, Kern und Schockwelle
        Canvas(Modifier.fillMaxSize()) {
            // Mitte des Logos (auf flachen Bildschirmen links)
            val c = if (wide) Offset(size.width * 0.25f + 12f, size.height * 0.39f) else Offset(size.width / 2f, size.height * 0.36f)
            val maxR = size.maxDimension * 0.75f
            if (!hit) {
                for (i in 0 until 6) {
                    val p = (suck.value * 1.6f + i / 6f) % 1f
                    val r = maxR * 0.5f * (1f - p)
                    drawCircle(
                        accent.copy(alpha = 0.08f + 0.35f * p),
                        radius = r.coerceAtLeast(1f),
                        center = c,
                        style = Stroke(width = 2f + 6f * p),
                    )
                }
                val core = 6f + 34f * suck.value
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color.Black, Color.Black, accent.copy(alpha = 0.6f), Color.Transparent),
                        center = c,
                        radius = core * 2.2f,
                    ),
                    radius = core * 2.2f,
                    center = c,
                )
            } else {
                // Leuchten hinter dem Logo
                drawCircle(
                    Brush.radialGradient(
                        listOf(accent.copy(alpha = 0.35f * (1f - shock.value * 0.6f)), Color.Transparent),
                        center = c,
                        radius = 360f,
                    ),
                    radius = 360f,
                    center = c,
                )
                // Zwei Schockwellen
                for (k in 0 until 2) {
                    val sv = (shock.value - k * 0.18f).coerceIn(0f, 1f)
                    if (sv <= 0f || sv >= 1f) continue
                    drawCircle(
                        Color.White.copy(alpha = 0.75f * (1f - sv)),
                        radius = maxR * sv,
                        center = c,
                        style = Stroke(width = 14f * (1f - sv) + 1f),
                    )
                }
            }
        }

        // Logo, Titel und Hinweise – auf flachen Bildschirmen (Außendisplay) nebeneinander
        val logoPart: @Composable ColumnScope.() -> Unit = {
        Box(Modifier.size(logoDp.dp), contentAlignment = Alignment.Center) {
            Image(
                painterResource(R.drawable.pm_logo_emblem),
                contentDescription = "OsirisLabs",
                modifier = Modifier
                    .size(logoDp.dp)
                    .graphicsLayer {
                        scaleX = logoScale.value
                        scaleY = logoScale.value
                        rotationZ = logoRot.value + spin
                        alpha = if (hit) 1f else 0f
                    },
            )
        }
        Spacer(Modifier.height(22.dp))
        Text(
            "PADDECK",
            color = Color.White,
            fontSize = 34.sp,
            fontWeight = FontWeight.Light,
            letterSpacing = spacing.value.sp,
            modifier = Modifier.alpha(textAlpha.value),
        )
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier
                .width(260.dp * line.value)
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, accent.copy(alpha = 0.9f), Color.Transparent),
                    ),
                ),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "powered by OsirisLabs",
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 12.sp,
            letterSpacing = 2.sp,
            modifier = Modifier.alpha(powered.value),
        )

        }
        val promptPart: @Composable ColumnScope.() -> Unit = {
        // Kein Controller: übersichtliche eigene Ansicht
        AnimatedVisibility(
            visible = logoDone && !setupMissing && missing[2],
            enter = fadeIn(tween(500)) + expandVertically(tween(500)),
            exit = fadeOut(tween(300)) + shrinkVertically(tween(400)),
        ) {
            ControllerWait(accent, pulse, onSkipPad)
        }
        // Controller verbunden: A pulsiert
        AnimatedVisibility(
            visible = logoDone && awaitA,
            enter = fadeIn(tween(500)) + scaleIn(tween(500), initialScale = 0.7f),
            exit = fadeOut(tween(250)),
        ) {
            PressA(accent, onPressA)
        }
        AnimatedVisibility(
            visible = logoDone && hadMissing && setupMissing,
            enter = fadeIn(tween(500)) + expandVertically(tween(500)),
            exit = fadeOut(tween(300)) + shrinkVertically(tween(400)),
        ) {
            Column(
                Modifier
                    .padding(top = 28.dp)
                    .widthIn(max = 460.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.Black.copy(alpha = 0.32f))
                    .padding(horizontal = 22.dp, vertical = 18.dp),
            ) {
                // Einrichtungs-Assistent: immer nur ein Schritt, automatisch weiter
                val required = listOf(0, 1).filter { it != 1 || keyboardNeeded }
                val cur = required.firstOrNull { missing[it] } ?: 0
                val stepNo = required.indexOf(cur) + 1
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        tr("Einrichtung · Schritt $stepNo von ${required.size}", "Setup · step $stepNo of ${required.size}"),
                        color = accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    required.forEachIndexed { k, _ ->
                        Box(
                            Modifier
                                .padding(start = 5.dp)
                                .size(if (k + 1 == stepNo) 10.dp else 7.dp)
                                .clip(CircleShape)
                                .background(if (k + 1 <= stepNo) accent else Color.White.copy(alpha = 0.25f)),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                AnimatedContent(targetState = cur, label = "setupStep") { step ->
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                checks[step].icon,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = if (step == 2) pulse else 1f),
                                modifier = Modifier.size(34.dp),
                            )
                            Spacer(Modifier.width(14.dp))
                            Text(
                                when (step) {
                                    0 -> tr("Bedienungshilfe einschalten", "Turn on the accessibility service")
                                    1 -> tr("Tastatur aktivieren", "Enable the keyboard")
                                    else -> tr("Controller anschließen", "Connect your controller")
                                },
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            when (step) {
                                0 -> tr(
                                    "Damit verwandelt PadDeck deine Tasten in Berührungen im Spiel. PadDeck liest dabei nur, welches Spiel offen ist – sonst nichts.",
                                    "This lets PadDeck turn your buttons into touches in the game. It only reads which game is open – nothing else.",
                                )
                                1 -> tr(
                                    "Darüber kommen die Stick-Bewegungen an. Schalte in der Liste „Key Mapper Input Method“ ein – PadDeck wechselt die Tastatur danach selbst, nur im Spiel.",
                                    "Stick movement arrives through it. Turn on “Key Mapper Input Method” in the list – PadDeck switches keyboards by itself afterwards, only in games.",
                                )
                                else -> tr("Steck den Kishi an oder verbinde einen Bluetooth-Controller.", "Plug in your Kishi or connect a Bluetooth controller.")
                            },
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 14.sp,
                        )
                        if (step == 0) {
                            Spacer(Modifier.height(12.dp))
                            AccessibilitySteps(tr("Jetzt einschalten", "Turn on now"))
                        }
                        if (step == 0 && restricted) {
                            Spacer(Modifier.height(12.dp))
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(WarnAmber.copy(alpha = 0.14f))
                                    .padding(12.dp),
                            ) {
                                Text(tr("Schalter grau?", "Switch greyed out?"), color = WarnAmber, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    tr(
                                        "Android sperrt das bei Apps außerhalb des Play Stores. 1) Tippe einmal auf den grauen Schalter. 2) Tippe hier auf „Freischalten“. 3) Oben rechts ⋮ → „Eingeschränkte Einstellungen zulassen“. Danach geht der Schalter.",
                                        "Android blocks this for apps outside the Play Store. 1) Tap the grey switch once. 2) Tap “Unlock” here. 3) Top right ⋮ → “Allow restricted settings”. Then the switch works.",
                                    ),
                                    color = Color.White.copy(alpha = 0.8f),
                                    fontSize = 13.sp,
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            when (step) {
                                0 -> {
                                    ChoiceButton(tr("Jetzt einschalten", "Turn on now"), active = true) { onFix(0) }
                                    if (restricted) ChoiceButton(tr("Freischalten", "Unlock"), active = false, onClick = onUnlock)
                                }
                                1 -> ChoiceButton(tr("Tastatur aktivieren", "Enable keyboard"), active = true) { onFix(1) }
                                else -> {
                                    Text(tr("Warte auf Controller …", "Waiting for controller …"), color = Color.White.copy(alpha = pulse), fontSize = 14.sp)
                                    Text(
                                        tr("Ohne Controller weiter", "Continue without controller"),
                                        color = Color.White.copy(alpha = 0.55f),
                                        fontSize = 13.sp,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(onClick = onSkipPad)
                                            .padding(6.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }
        if (wide) {
            Row(
                Modifier
                    .fillMaxSize()
                    .offset { IntOffset(shakeX.roundToInt(), shakeY.roundToInt()) }
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, content = logoPart)
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    content = promptPart,
                )
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .offset { IntOffset(shakeX.roundToInt(), shakeY.roundToInt()) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.weight(0.36f))
                logoPart()
                promptPart()
                Spacer(Modifier.weight(0.64f))
            }
        }

        // Blitz beim Einschlag
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.White.copy(alpha = flash.value)),
        )
    }
}

/**
 * Startbildschirm ohne Controller: drei Szenen wechseln sich langsam ab –
 * 1) Kabel: Stecker gleitet ins Handy, Display leuchtet, Haken
 * 2) Bluetooth: Home-Knopf pulsiert, Funkwellen gehen raus
 * 3) Kishi-Stil: Handy wird zwischen die Griffe geschoben, Griffe klemmen zu
 */
@Composable
private fun ControllerWait(accent: Color, pulse: Float, onSkip: () -> Unit) {
    val inf = rememberInfiniteTransition(label = "padWait")
    val cycle by inf.animateFloat(0f, 3f, infiniteRepeatable(tween(12600, easing = LinearEasing)), label = "cycle")
    val scene = cycle.toInt().coerceIn(0, 2)
    val local = cycle - scene // 0..1 innerhalb der Szene
    val vis = (minOf(local, 1f - local) / 0.1f).coerceIn(0f, 1f)
    val white = Color.White.copy(alpha = 0.92f)
    Column(
        Modifier.padding(top = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(
            Modifier
                .size(360.dp, 180.dp)
                .graphicsLayer { alpha = vis },
        ) {
            val u = size.height / 180f
            val cy = size.height / 2f
            val stroke = Stroke(3.5f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)

            /** Generischer Controller (Xbox-Form), Mitte (cx, cyy), Maßstab sc, Home-Knopf leuchtet mit glow */
            fun xpad(cx: Float, cyy: Float, sc: Float, glow: Float) {
                val k = u * sc
                fun P(x: Float, y: Float) = Offset(cx + x * k, cyy + y * k)
                val body = androidx.compose.ui.graphics.Path().apply {
                    moveTo(P(-50f, -42f).x, P(-50f, -42f).y)
                    val c = listOf(
                        listOf(-20f, -48f, 20f, -48f, 50f, -42f),
                        listOf(70f, -38f, 80f, -10f, 82f, 15f),
                        listOf(85f, 40f, 78f, 55f, 62f, 55f),
                        listOf(48f, 55f, 40f, 40f, 30f, 28f),
                        listOf(18f, 18f, -18f, 18f, -30f, 28f),
                        listOf(-40f, 40f, -48f, 55f, -62f, 55f),
                        listOf(-78f, 55f, -85f, 40f, -82f, 15f),
                        listOf(-80f, -10f, -70f, -38f, -50f, -42f),
                    )
                    for (q in c) {
                        val p1 = P(q[0], q[1])
                        val p2 = P(q[2], q[3])
                        val p3 = P(q[4], q[5])
                        cubicTo(p1.x, p1.y, p2.x, p2.y, p3.x, p3.y)
                    }
                    close()
                }
                drawPath(body, white, style = stroke)
                // Schultertasten
                drawLine(white, P(-56f, -50f), P(-30f, -53f), 3.5f * u, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(white, P(30f, -53f), P(56f, -50f), 3.5f * u, androidx.compose.ui.graphics.StrokeCap.Round)
                // linker Stick oben, Steuerkreuz unten links, rechter Stick unten rechts (Xbox-Anordnung)
                drawCircle(white, 10f * k, P(-44f, -14f), style = Stroke(3f * u))
                drawCircle(white, 10f * k, P(22f, 10f), style = Stroke(3f * u))
                val d = P(-20f, 10f)
                drawLine(white, Offset(d.x - 9f * k, d.y), Offset(d.x + 9f * k, d.y), 4f * u)
                drawLine(white, Offset(d.x, d.y - 9f * k), Offset(d.x, d.y + 9f * k), 4f * u)
                for ((ox, oy) in listOf(0f to -9f, 9f to 0f, 0f to 9f, -9f to 0f)) drawCircle(white, 3.6f * k, P(46f + ox, -14f + oy))
                // Home-Knopf
                val h = P(0f, -26f)
                if (glow > 0f) drawCircle(accent.copy(alpha = 0.35f * glow), (7f + 11f * glow) * k, h)
                drawCircle(if (glow > 0f) accent else white, (5f + 1.5f * glow) * k, h)
            }

            fun phone(l: Float, t: Float, w: Float, h: Float) {
                drawRoundRect(white, Offset(l, t), androidx.compose.ui.geometry.Size(w, h), androidx.compose.ui.geometry.CornerRadius(12f * u), style = stroke)
            }

            fun screenOn(l: Float, t: Float, w: Float, h: Float, on: Float) {
                if (on <= 0f) return
                drawRoundRect(
                    accent.copy(alpha = 0.32f * on),
                    Offset(l + 5f * u, t + 5f * u),
                    androidx.compose.ui.geometry.Size(w - 10f * u, h - 10f * u),
                    androidx.compose.ui.geometry.CornerRadius(8f * u),
                )
                val mx = l + w / 2f
                val my = t + h / 2f
                val ck = androidx.compose.ui.graphics.Path().apply {
                    moveTo(mx - 12f * u, my)
                    lineTo(mx - 3f * u, my + 9f * u)
                    lineTo(mx + 13f * u, my - 9f * u)
                }
                drawPath(ck, Color.White.copy(alpha = on), style = Stroke(4f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            }

            val ease = androidx.compose.animation.core.FastOutSlowInEasing
            when (scene) {
                0 -> {
                    // ---------- Kabel ----------
                    val padX = size.width * 0.27f
                    xpad(padX, cy + 6f * u, 0.85f, 0f)
                    val phL = size.width * 0.63f
                    val phW = size.width * 0.32f
                    val phT = cy - 34f * u
                    phone(phL, phT, phW, 68f * u)
                    drawRect(white, Offset(phL - 2f * u, cy - 6f * u), androidx.compose.ui.geometry.Size(4f * u, 12f * u))
                    val ins = ease.transform(((local - 0.15f) / 0.35f).coerceIn(0f, 1f))
                    val plugLen = 18f * u
                    val plugTip = phL - 28f * u + 28f * u * ins
                    val plugStart = plugTip - plugLen
                    // Kabel kommt oben in der Mitte aus dem Controller (wie ein USB-Anschluss)
                    val padTop = cy + 6f * u - 45f * u * 0.85f
                    drawRoundRect(
                        white,
                        Offset(padX - 6f * u, padTop - 7f * u),
                        androidx.compose.ui.geometry.Size(12f * u, 8f * u),
                        androidx.compose.ui.geometry.CornerRadius(2f * u),
                    )
                    val cable = androidx.compose.ui.graphics.Path().apply {
                        moveTo(padX, padTop - 7f * u)
                        cubicTo(padX, cy - 85f * u, plugStart - 70f * u, cy - 55f * u, plugStart, cy)
                    }
                    drawPath(cable, white, style = Stroke(3f * u))
                    drawRoundRect(white, Offset(plugStart, cy - 7f * u), androidx.compose.ui.geometry.Size(plugLen, 14f * u), androidx.compose.ui.geometry.CornerRadius(3f * u))
                    val on = ((local - 0.5f) / 0.12f).coerceIn(0f, 1f)
                    screenOn(phL, phT, phW, 68f * u, on)
                    val sp = 1f - ((local - 0.5f) / 0.15f).coerceIn(0f, 1f)
                    if (on > 0f && sp > 0f) drawCircle(accent.copy(alpha = sp), (6f + 14f * (1f - sp)) * u, Offset(phL, cy), style = Stroke(2.5f * u))
                }
                1 -> {
                    // ---------- Bluetooth ----------
                    val cx = size.width / 2f
                    val padY = cy + 26f * u
                    val press = if (local < 0.45f) kotlin.math.abs(kotlin.math.sin(local / 0.45f * 3f * Math.PI.toFloat())) else 0.6f
                    xpad(cx, padY, 1f, press)
                    val hc = Offset(cx, padY - 26f * u)
                    for (k in 0 until 3) {
                        val a = ((local - (0.42f + k * 0.12f)) / 0.1f).coerceIn(0f, 1f)
                        if (a <= 0f) continue
                        val r = (28f + k * 18f) * u
                        drawArc(
                            accent.copy(alpha = a * (0.55f + 0.45f * pulse)),
                            startAngle = 225f,
                            sweepAngle = 90f,
                            useCenter = false,
                            topLeft = Offset(hc.x - r, hc.y - r - 10f * u),
                            size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
                            style = Stroke(4.5f * u, cap = androidx.compose.ui.graphics.StrokeCap.Round),
                        )
                    }
                }
                else -> {
                    // ---------- Kishi-Stil: Handy wird zwischen die Griffe geschoben ----------
                    val cx = size.width / 2f
                    val phW = 150f * u
                    val phH = 72f * u
                    // Handy gleitet von oben herein (0.05–0.4)
                    val slide = ease.transform(((local - 0.05f) / 0.35f).coerceIn(0f, 1f))
                    val phT = cy - phH / 2f - (1f - slide) * 110f * u
                    // Griffe klemmen zu (0.4–0.55)
                    val clamp = ease.transform(((local - 0.4f) / 0.15f).coerceIn(0f, 1f))
                    val gap = phW / 2f + (1f - clamp) * 22f * u
                    val gw = 40f * u
                    val gh = 92f * u
                    for (side in listOf(-1f, 1f)) {
                        val inner = cx + side * gap
                        val outer = inner + side * gw
                        val l = minOf(inner, outer)
                        val grip = androidx.compose.ui.graphics.Path().apply {
                            addRoundRect(
                                androidx.compose.ui.geometry.RoundRect(
                                    l, cy - gh / 2f, l + gw, cy + gh / 2f,
                                    topLeftCornerRadius = androidx.compose.ui.geometry.CornerRadius(if (side < 0) 20f * u else 6f * u),
                                    topRightCornerRadius = androidx.compose.ui.geometry.CornerRadius(if (side > 0) 20f * u else 6f * u),
                                    bottomRightCornerRadius = androidx.compose.ui.geometry.CornerRadius(if (side > 0) 26f * u else 6f * u),
                                    bottomLeftCornerRadius = androidx.compose.ui.geometry.CornerRadius(if (side < 0) 26f * u else 6f * u),
                                ),
                            )
                        }
                        drawPath(grip, white, style = stroke)
                        val gx = l + gw / 2f
                        if (side < 0) {
                            drawCircle(white, 9f * u, Offset(gx, cy - 18f * u), style = Stroke(3f * u))
                            drawLine(white, Offset(gx - 8f * u, cy + 18f * u), Offset(gx + 8f * u, cy + 18f * u), 4f * u)
                            drawLine(white, Offset(gx, cy + 10f * u), Offset(gx, cy + 26f * u), 4f * u)
                        } else {
                            for ((ox, oy) in listOf(0f to -8f, 8f to 0f, 0f to 8f, -8f to 0f)) drawCircle(white, 3.3f * u, Offset(gx + ox * u, cy - 18f * u + oy * u))
                            drawCircle(white, 9f * u, Offset(gx, cy + 18f * u), style = Stroke(3f * u))
                        }
                    }
                    // Brücke hinten (zeigt, dass die Griffe verbunden sind)
                    drawLine(white.copy(alpha = 0.5f), Offset(cx - gap, cy + gh / 2f - 6f * u), Offset(cx + gap, cy + gh / 2f - 6f * u), 3f * u)
                    phone(cx - phW / 2f, phT, phW, phH)
                    val on = ((local - 0.56f) / 0.12f).coerceIn(0f, 1f)
                    screenOn(cx - phW / 2f, phT, phW, phH, on)
                    if (clamp in 0.05f..0.95f) {
                        for (side in listOf(-1f, 1f)) drawCircle(accent.copy(alpha = 0.6f * (1f - clamp)), 10f * u, Offset(cx + side * phW / 2f, cy), style = Stroke(2.5f * u))
                    }
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        Text(
            tr("Ohne Controller weiter", "Continue without controller"),
            color = Color.White.copy(alpha = 0.75f),
            fontSize = 14.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(50))
                .clickable(onClick = onSkip)
                .padding(horizontal = 18.dp, vertical = 9.dp),
        )
    }
}

/** Controller verbunden: pulsierende A-Taste – drücken (oder tippen) öffnet das Hauptmenü */
@Composable
private fun PressA(accent: Color, onPress: () -> Unit) {
    val inf = rememberInfiniteTransition(label = "pressA")
    val beat by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "beat")
    val name = remember {
        InputDevice.getDeviceIds().toList().mapNotNull { InputDevice.getDevice(it) }
            .firstOrNull { it.sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD && !it.isVirtual }?.name
    }
    // Herzschlag: kurz größer, dann ruhig
    val s = 1f + 0.12f * kotlin.math.max(0f, kotlin.math.sin(beat * 2f * Math.PI.toFloat())).let { it * it }
    Column(Modifier.padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(140.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2f, size.height / 2f)
                for (k in 0 until 2) {
                    val p = (beat + k * 0.5f) % 1f
                    drawCircle(accent.copy(alpha = 0.5f * (1f - p)), 36.dp.toPx() + p * 34.dp.toPx(), c, style = Stroke(3.dp.toPx() * (1f - p) + 0.5f))
                }
            }
            Box(
                Modifier
                    .size(72.dp)
                    .graphicsLayer {
                        scaleX = s
                        scaleY = s
                    }
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(accent, accent.copy(alpha = 0.75f))))
                    .border(2.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                    .clickable(onClick = onPress),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (InputMode.touch) "▶" else PadStyle.text("A"), color = inkOn(accent), fontSize = 34.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(trk("Drücke A", "Press A"), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium)
        if (name != null) {
            Spacer(Modifier.height(4.dp))
            Text(name, color = Color.White.copy(alpha = 0.45f), fontSize = 13.sp)
        }
    }
}

// ----------------------- Startbildschirm -----------------------

@Composable
private fun HomeScreen(
    games: List<GameEntry>,
    selected: Int,
    tab: Int,
    checks: List<CheckItem>,
    accent: Color,
    ui: UiPrefs,
    avatar: ImageBitmap?,
    unreadNews: Boolean,
    topFocus: Int,
    sections: List<CatalogSection>,
    installedIcons: Map<String, ImageBitmap>,
    storeRow: Int,
    storeSel: Int,
    settingsRows: List<SRow>,
    settingSel: Int,
    settingsPage: Int,
    ctrlRows: List<SRow>,
    ctrlSel: Int,
    onSelect: (Int) -> Unit,
    onLongPress: (Int) -> Unit,
    onTab: (Int) -> Unit,
    onPlay: () -> Unit,
    onAdd: () -> Unit,
    onStore: (Int, Int) -> Unit,
    onStoreTileRect: (androidx.compose.ui.geometry.Rect) -> Unit,
    onEmuStore: (StoreEmu) -> Unit,
    onOpenUrl: (String) -> Unit,
    onWatch: (TwItem) -> Unit,
    newsRow: Int,
    newsSel: Int,
    onNewsItem: (Int, Int) -> Unit,
    onLink: (String) -> Unit,
    filter: String,
    onFilter: (String) -> Unit,
    onRow: (Boolean, Int) -> Unit,
    onRowFocus: (Boolean, Int) -> Unit,
    onNews: () -> Unit,
    onSearch: () -> Unit,
    onControl: () -> Unit,
    onProfile: () -> Unit,
) {
    var clock by remember { mutableStateOf(nowClock()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000)
            clock = nowClock()
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > 760.dp
        // Kopfzeile passt auf jeden Bildschirm: unter 1000 dp kompakter
        val compactBar = maxWidth < 1000.dp
        val tabGap = if (maxWidth > 1100.dp) 18.dp else if (maxWidth > 800.dp) 6.dp else 0.dp
        val side = if (maxWidth > 1000.dp) 48.dp else if (maxWidth > 700.dp) 28.dp else 18.dp
        val tabFont = if (compactBar) 15.sp else 17.sp
        Column(
            Modifier
                .fillMaxSize()
                .padding(start = side, end = side, top = 24.dp),
        ) {
            // Kopfzeile
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Reiter bekommen den restlichen Platz (notfalls verschiebbar) – rechts bleibt alles in voller Größe
                val tabScroll = rememberScrollState()
                // Reicht der Platz nicht, den aktiven Reiter ganz ins Bild schieben
                LaunchedEffect(tab, tabScroll.maxValue) {
                    if (tabScroll.maxValue in 1 until Int.MAX_VALUE) {
                        tabScroll.animateScrollTo(tabScroll.maxValue * tab.coerceAtMost(TAB_SETTINGS) / TAB_SETTINGS)
                    }
                }
                Row(
                    Modifier
                        .weight(1f)
                        .horizontalScroll(tabScroll),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                TabLabel(tr("Spiele", "Games"), TAB_GAMES, tab == TAB_GAMES, topFocus == TAB_GAMES, accent, tabFont) { onTab(TAB_GAMES) }
                Spacer(Modifier.width(tabGap))
                TabLabel("Store", TAB_STORE, tab == TAB_STORE, topFocus == TAB_STORE, accent, tabFont) { onTab(TAB_STORE) }
                Spacer(Modifier.width(tabGap))
                TabLabel(tr("Medien", "Media"), TAB_MEDIA, tab == TAB_MEDIA, topFocus == TAB_MEDIA, accent, tabFont) { onTab(TAB_MEDIA) }
                Spacer(Modifier.width(tabGap))
                TabLabel("Social", TAB_NEWS, tab == TAB_NEWS, topFocus == TAB_NEWS, accent, tabFont) { onTab(TAB_NEWS) }
                Spacer(Modifier.width(tabGap))
                TabLabel("Controller", TAB_CONTROLLER, tab == TAB_CONTROLLER, topFocus == TAB_CONTROLLER, accent, tabFont) { onTab(TAB_CONTROLLER) }
                Spacer(Modifier.width(tabGap))
                TabLabel(tr("Einstellungen", "Settings"), TAB_SETTINGS, tab == TAB_SETTINGS, topFocus == TAB_SETTINGS, accent, tabFont) { onTab(TAB_SETTINGS) }
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onSearch),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = tr("Suche", "Search"), tint = Color.White, modifier = Modifier.size(22.dp))
                }
                // News-Glocke
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .border(if (topFocus == TOP_BELL) 2.dp else 0.dp, if (topFocus == TOP_BELL) accent else Color.Transparent, CircleShape)
                        .background(if (topFocus == TOP_BELL) Color.White.copy(alpha = 0.15f) else Color.Transparent)
                        .clickable(onClick = onNews),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Notifications, contentDescription = "News", tint = Color.White, modifier = Modifier.size(22.dp))
                    if (unreadNews) {
                        Box(
                            Modifier
                                .offset(x = 7.dp, y = (-7).dp)
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(accent),
                        )
                    }
                }
                Spacer(Modifier.width(if (InputMode.touch && compactBar) 4.dp else 12.dp))
                // Antippen öffnet das Kontrollzentrum (Lautstärke, Helligkeit, WLAN …)
                Row(
                    Modifier
                        .guideSpot(Guide.STATUS)
                        .clip(CircleShape)
                        .background(if (InputMode.touch) Color.White.copy(alpha = 0.12f) else Color.Transparent)
                        .clickable(onClick = onControl)
                        .padding(horizontal = if (!InputMode.touch) 0.dp else if (compactBar) 9.dp else 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusIcons(clock, compact = compactBar)
                    Spacer(Modifier.width(if (compactBar) 8.dp else 12.dp))
                    Text(clock, color = Color.White, fontSize = 15.sp, maxLines = 1)
                    if (InputMode.touch) {
                        // Zeigt, dass sich hier das Menü öffnen lässt (am Controller: Home-Taste)
                        Icon(
                            Icons.Rounded.KeyboardArrowDown,
                            contentDescription = tr("Kontrollzentrum öffnen", "Open control center"),
                            tint = Color.White,
                            modifier = Modifier.padding(start = 2.dp).size(20.dp),
                        )
                    }
                }
                Spacer(Modifier.width(if (compactBar) 8.dp else 14.dp))
                // Profil
                Row(
                    Modifier
                        .clip(CircleShape)
                        .background(if (topFocus == TOP_PROFILE) Color.White.copy(alpha = 0.15f) else Color.Transparent)
                        .border(if (topFocus == TOP_PROFILE) 2.dp else 0.dp, if (topFocus == TOP_PROFILE) Color.White else Color.Transparent, CircleShape)
                        .clickable(onClick = onProfile)
                        .padding(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.35f))
                            .border(2.dp, accent, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (avatar != null) {
                            Image(avatar, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        } else {
                            Icon(Icons.Rounded.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                    // Bei Touch braucht die Kapsel mit Akku und Uhr den Platz – das Bild reicht dann
                    if (wide && ui.name.isNotEmpty() && !(InputMode.touch && compactBar)) {
                        Spacer(Modifier.width(8.dp))
                        Text(ui.name, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 140.dp))
                    }
                }
            }

            Spacer(Modifier.height(22.dp))

            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (
                        fadeIn(tween(320, delayMillis = 60)) +
                            slideInHorizontally(tween(380, easing = FastOutSlowInEasing)) { dir * it / 6 }
                        ) togetherWith (
                        fadeOut(tween(200)) +
                            slideOutHorizontally(tween(320, easing = FastOutSlowInEasing)) { -dir * it / 8 }
                        ) using SizeTransform(clip = false)
                },
                label = "tab",
                modifier = Modifier.weight(1f).swipeX { d ->
                    when {
                        tab == TAB_MEDIA && SubTabs.media == 0 && MEDIA_NAV.folder != null && MEDIA_NAV.viewing ->
                            InputMode.press(if (d > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT)
                        d < 0 && ((tab == TAB_SETTINGS && settingsPage >= 0) || (tab == TAB_MEDIA && SubTabs.media == 0 && MEDIA_NAV.folder != null)) ->
                            InputMode.press(KeyEvent.KEYCODE_BUTTON_B)
                        tab + d in TAB_GAMES..TAB_SETTINGS -> onTab(tab + d)
                    }
                },
            ) { t ->
                when (t) {
                    TAB_GAMES -> SubTabs.Pane(SubTabs.games, accent, { SubTabs.games = it }) { sub ->
                        if (sub == 0) {
                            GamesTab(games, selected, checks, accent, onSelect, onLongPress, onPlay, onAdd, onLink, filter, onFilter) {
                                onTab(TAB_SETTINGS)
                            }
                        } else {
                            EmuTab(EMU_NAV, accent, onPickFolder = { EmuLibrary.picker?.invoke() }, onOpenStore = onEmuStore)
                        }
                    }
                    TAB_STORE -> StoreTab(sections, installedIcons, accent, storeRow, storeSel, onStore, onStoreTileRect)
                    TAB_MEDIA -> SubTabs.Pane(SubTabs.media, accent, { SubTabs.media = it }, "Screenshots", tr("Musik", "Music")) { sub ->
                        if (sub == 0) MediaTab(MEDIA_NAV, accent, remember(games) { games.associate { it.pkg to it.icon } }) else MusicTab(accent)
                    }
                    TAB_NEWS -> SubTabs.Pane(SubTabs.social, accent, { SubTabs.social = it }, "News", "Twitch") { sub ->
                        if (sub == 0) NewsTab(accent, newsRow, newsSel, onNewsItem) else TwitchTab(TWITCH_NAV, accent, onOpenUrl, onWatch)
                    }
                    TAB_CONTROLLER -> RowsTab(ctrlRows, ctrlSel, accent, { onRow(true, it) }, { onRowFocus(true, it) })
                    else -> RowsTab(settingsRows, settingSel, accent, { onRow(false, it) }, { onRowFocus(false, it) }, page = settingsPage) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, top = 14.dp)) {
                            Icon(Icons.Rounded.Info, contentDescription = null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                tr("PadDeck basiert auf Key Mapper von sds100 (GPL-3.0).", "PadDeck is based on Key Mapper by sds100 (GPL-3.0)."),
                                color = Color.White.copy(alpha = 0.5f),
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }

        }
        // Tastenhilfe: halbtransparente Leiste, Inhalte laufen darunter durch
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.7f))))
                .padding(start = side, end = side, top = 18.dp, bottom = 14.dp),
            contentAlignment = Alignment.CenterEnd,
        ) {
                val hint = when (tab) {
                    TAB_GAMES -> if (SubTabs.games == 1) {
                        trk("A Spielen   X Emulator   Y Ordner   Start Neu einlesen   L2/R2 Bereich", "A Play   X Emulator   Y Folder   Start Rescan   L2/R2 Section")
                    } else {
                        trk("A Spielen   ☰ Spiel-Hub   X Optionen   L3 Vorschlag   R3 Suche   L2/R2 Bereich", "A Play   ☰ Game hub   X Options   L3 Suggest   R3 Search   L2/R2 Section")
                    }
                    TAB_STORE -> trk("A Im Play Store öffnen   Y Merken   B Zurück   R3 Suche   L1/R1 Reiter", "A Open in Play Store   Y Wishlist   B Back   R3 Search   L1/R1 Tabs")
                    TAB_MEDIA -> if (SubTabs.media == 1) {
                        if (Playlists.focus >= 0) trk("A Abspielen   Y Entfernen   B Zurück   Start Spotify-Konto   L2/R2 Bereich", "A Play   Y Remove   B Back   Start Spotify account   L2/R2 Section") else trk("A Abspielen/Pause   ◀▶ Titel   ▼ Playlists   X App öffnen   Start Spotify-Konto", "A Play/Pause   ◀▶ Track   ▼ Playlists   X Open app   Start Spotify account")
                    } else if (MEDIA_NAV.folder == null) {
                        trk("A Öffnen   L2/R2 Bereich   L1/R1 Reiter", "A Open   L2/R2 Section   L1/R1 Tabs")
                    } else {
                        trk("A Ansehen   X Teilen   B Zurück   L1/R1 Reiter", "A View   X Share   B Back   L1/R1 Tabs")
                    }
                    TAB_NEWS -> if (SubTabs.social == 0) {
                        trk("A Öffnen   ▲▼ Reihe   B Zurück   L2/R2 Bereich", "A Open   ▲▼ Row   B Back   L2/R2 Section")
                    } else if (Twitch.loggedIn) {
                        if (TWITCH_NAV.page != null) trk("A Ansehen   X Twitch-App   Y Suche   B Zurück", "A Watch   X Twitch app   Y Search   B Back") else trk("A Öffnen   X Twitch-App   Y Suche   Start Aktualisieren   L2/R2 Bereich", "A Open   X Twitch app   Y Search   Start Refresh   L2/R2 Section")
                    } else {
                        trk("A Verbinden   B Zurück   L2/R2 Bereich", "A Connect   B Back   L2/R2 Section")
                    }
                    else -> trk("A Auswählen   ◀ ▶ Ändern   B Zurück   L1/R1 Reiter", "A Select   ◀ ▶ Change   B Back   L1/R1 Tabs")
                }
                if (InputMode.touch) {
                    val back = KeyEvent.KEYCODE_BUTTON_B to tr("Zurück", "Back")
                    val refresh = KeyEvent.KEYCODE_BUTTON_START to tr("Neu laden", "Refresh")
                    val search = KeyEvent.KEYCODE_BUTTON_Y to tr("Kanal suchen", "Search channel")
                    TouchButtons(
                        when (tab) {
                            TAB_GAMES -> if (SubTabs.games == 1) {
                                if (EmuLibrary.folder == null) {
                                    emptyList()
                                } else {
                                    listOf(refresh, KeyEvent.KEYCODE_BUTTON_Y to tr("ROM-Ordner", "ROM folder"))
                                }
                            } else {
                                listOfNotNull(
                                    KeyEvent.KEYCODE_BUTTON_THUMBL to tr("Vorschlag", "Suggest"),
                                    (KeyEvent.KEYCODE_BUTTON_START to tr("Spiel-Hub", "Game hub")).takeIf { selected < games.size },
                                    (KeyEvent.KEYCODE_BUTTON_X to tr("Optionen", "Options")).takeIf { selected < games.size },
                                )
                            }
                            TAB_MEDIA -> when {
                                SubTabs.media == 1 || MEDIA_NAV.folder == null -> emptyList()
                                MEDIA_NAV.viewing -> listOf(back, KeyEvent.KEYCODE_BUTTON_X to tr("Teilen", "Share"))
                                else -> listOf(back)
                            }
                            TAB_NEWS -> when {
                                SubTabs.social == 0 || !Twitch.loggedIn -> emptyList()
                                TWITCH_NAV.page != null -> listOf(back, search)
                                else -> listOf(refresh, search)
                            }
                            TAB_SETTINGS -> if (settingsPage >= 0) listOf(back) else emptyList()
                            else -> emptyList()
                        },
                        Modifier.guideSpot(Guide.HINTS),
                    )
                } else {
                    KeyHints(hint, Modifier.guideSpot(Guide.HINTS), color = Color.White.copy(alpha = 0.7f))
                }
        }
    }
}

/** Akku und Netz (WLAN/Mobil) neben der Uhr – aktualisiert sich mit der Uhr. */
@Composable
private fun StatusIcons(refreshKey: Any, compact: Boolean = false) {
    val ctx = LocalContext.current
    var bat by remember { mutableStateOf(DeviceStatus.battery(ctx)) }
    var net by remember { mutableStateOf(netKind(ctx)) }
    LaunchedEffect(refreshKey) {
        bat = DeviceStatus.battery(ctx)
        net = netKind(ctx)
    }
    val dim = Color.White.copy(alpha = 0.85f)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            when (net) {
                1 -> Icons.Rounded.Wifi
                2 -> Icons.Rounded.SignalCellularAlt
                else -> Icons.Rounded.SignalWifiOff
            },
            contentDescription = null,
            tint = if (net == 0) WarnAmber else dim,
            modifier = Modifier.size(18.dp),
        )
        if (net == 2 && !compact) {
            Spacer(Modifier.width(3.dp))
            Text(tr("Mobil", "Mobile"), color = dim, fontSize = 12.sp)
        }
        bat?.let { b ->
            Spacer(Modifier.width(10.dp))
            Icon(
                when {
                    b.charging -> Icons.Rounded.BatteryChargingFull
                    b.percent <= 15 -> Icons.Rounded.BatteryAlert
                    b.percent <= 40 -> Icons.Rounded.Battery2Bar
                    b.percent <= 80 -> Icons.Rounded.Battery4Bar
                    else -> Icons.Rounded.BatteryFull
                },
                contentDescription = null,
                tint = if (b.percent <= 15 && !b.charging) WarnAmber else if (b.charging) OkGreen else dim,
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = 90f },
            )
            Spacer(Modifier.width(2.dp))
            Text("${b.percent} %", color = dim, fontSize = 13.sp)
        }
    }
}

/** 0 offline, 1 WLAN/LAN, 2 Mobil */
private fun netKind(ctx: Context): Int = try {
    val cm = ctx.getSystemService(android.net.ConnectivityManager::class.java)
    val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
    when {
        caps == null -> 0
        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> 2
        else -> 1
    }
} catch (_: Exception) {
    0
}

private fun nowClock(): String = SimpleDateFormat("HH:mm", Locale.GERMAN).format(Date())

@Composable
private fun TabLabel(text: String, index: Int, active: Boolean, focused: Boolean, accent: Color, fontSize: androidx.compose.ui.unit.TextUnit = 17.sp, onClick: () -> Unit) {
    Column(
        Modifier
            .guideSpot(Guide.tabKey(index))
            .clip(RoundedCornerShape(14.dp))
            .border(if (focused) 2.dp else 0.dp, if (focused) accent else Color.Transparent, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = if (InputMode.touch) 10.dp else 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text,
            color = if (active) Color.White else Color.White.copy(alpha = 0.55f),
            fontSize = fontSize,
            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
        )
        Spacer(Modifier.height(5.dp))
        val w by animateDpAsState(if (active) 26.dp else 0.dp, tween(300), label = "tabLine")
        Box(
            Modifier
                .width(w)
                .height(3.dp)
                .clip(CircleShape)
                .background(accent),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
/** Rechts neben dem Spieltitel: "Neu im Spiel" aus dem Play Store und passende News */
@Composable
private fun GameNewsCard(
    pkg: String,
    label: String,
    accent: Color,
    onLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    LaunchedEffect(pkg) { GameUpdates.ensure(ctx, pkg) }
    val info = GameUpdates.infoFor(pkg)
    val news = GameUpdates.newsFor(label)
    val hasUpdate = info != null && info.text.isNotBlank()
    if (!hasUpdate && news.isEmpty()) return
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color.Black.copy(alpha = 0.35f))
            .padding(16.dp),
    ) {
        if (info != null && hasUpdate) {
            val parts = info.date.split("-")
            val date = if (parts.size == 3) "${parts[2]}.${parts[1]}.${parts[0]}" else info.date
            val head = tr("Neu im Spiel", "What's new") +
                (if (date.isNotBlank()) "  ·  $date" else "") +
                (if (info.version.isNotBlank() && info.version.length <= 16) "  ·  v${info.version}" else "")
            Text(head, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Text(
                info.text,
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 14.sp,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (news.isNotEmpty()) {
            if (hasUpdate) Spacer(Modifier.height(12.dp))
            Text(tr("Aktuelle News", "Latest news"), color = accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            news.forEach { n ->
                Text(
                    "• " + n.title,
                    color = Color.White,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { if (NetGuard.isLinkOk(n.url)) onLink(n.url) }
                        .padding(vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun GamesTab(
    games: List<GameEntry>,
    selected: Int,
    checks: List<CheckItem>,
    accent: Color,
    onSelect: (Int) -> Unit,
    onLongPress: (Int) -> Unit,
    onPlay: () -> Unit,
    onAdd: () -> Unit,
    onLink: (String) -> Unit,
    filter: String,
    onFilter: (String) -> Unit,
    onFixSetup: () -> Unit,
) {
    val listState = rememberLazyListState()
    val filters = gameFilters(LocalContext.current)
    LaunchedEffect(selected) {
        try {
            listState.animateScrollToItem(max(0, selected - 1))
        } catch (_: Exception) {
        }
    }
    val addIndex = games.size

    // Passt sich jedem Bildschirm an: hoch/quadratisch (Fold offen, Handy hochkant) → Infos direkt unter den Kacheln,
    // breit → Infos unten, flach (Außendisplay, Handy quer) → kompakter
    BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = if (InputMode.touch) 80.dp else 52.dp)) {
    // Am ganzen Bildschirm messen (nicht am Bereich unter den Leisten): fast quadratisch (Fold offen) oder hochkant
    val screen = androidx.compose.ui.platform.LocalConfiguration.current
    val tall = screen.screenHeightDp > screen.screenWidthDp * 0.7f
    val short = maxHeight < 420.dp
    Column(Modifier.fillMaxSize()) {
        if (filters.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                filters.forEach { f ->
                    val on = f == filter
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(if (on) accent.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.12f))
                            .clickable { onFilter(f) }
                            .padding(horizontal = if (InputMode.touch) 20.dp else 14.dp, vertical = if (InputMode.touch) 11.dp else 6.dp),
                    ) {
                        Text(
                            when (f) {
                                "" -> tr("Alle", "All")
                                FILTER_FAV -> tr("★ Favoriten", "★ Favourites")
                                else -> f
                            },
                            color = if (on) Color.Black else Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
        LazyRow(
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            contentPadding = PaddingValues(end = 40.dp),
            modifier = Modifier
                .guideSpot(Guide.GAMES)
                .fillMaxWidth()
                .height(if (short) 108.dp else 132.dp),
        ) {
            itemsIndexed(games, key = { _, g -> g.pkg }) { i, g ->
                val sel = i == selected
                val s by animateDpAsState(if (sel) (if (short) 92.dp else 112.dp) else (if (short) 68.dp else 80.dp), spring(dampingRatio = 0.55f, stiffness = 500f), label = "tile")
                Box(
                    Modifier
                        .size(s)
                        .onGloballyPositioned { if (sel) LastTile.rect = it.boundsInRoot() }
                        .clip(RoundedCornerShape(22.dp))
                        .border(if (sel) 3.dp else 0.dp, accent, RoundedCornerShape(22.dp))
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
                    if (g.fav) {
                        Text(
                            "★",
                            color = Color(0xFFFFD25A),
                            fontSize = 18.sp,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp),
                        )
                    }
                }
            }
            item(key = "add") {
                val sel = selected == addIndex
                val s by animateDpAsState(if (sel) (if (short) 92.dp else 112.dp) else (if (short) 68.dp else 80.dp), tween(250), label = "tileAdd")
                Box(
                    Modifier
                        .size(s)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color.White.copy(alpha = if (sel) 0.22f else 0.12f))
                        .border(if (sel) 3.dp else 0.dp, accent, RoundedCornerShape(22.dp))
                        .clickable { onSelect(addIndex) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = tr("Spiel hinzufügen", "Add game"), tint = Color.White, modifier = Modifier.size(36.dp))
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
                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = WarnAmber, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    tr("Einrichtung unvollständig – in den Einstellungen beheben", "Setup incomplete – fix it in settings"),
                    color = Color.White,
                    fontSize = 14.sp,
                )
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
            val info: @Composable (Modifier) -> Unit = { m ->
            Column(m) {
                Text(
                    g?.label ?: tr("Spiel hinzufügen", "Add game"),
                    color = Color.White,
                    fontSize = if (short) 32.sp else 44.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                if (g != null) {
                    val ctx = LocalContext.current
                    Text(
                        PlayTime.describe(ctx, g.pkg) + (BatteryModel.text(ctx, g.pkg)?.let { tr("  ·  Akku reicht $it", "  ·  battery lasts $it") } ?: ""),
                        color = accent,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(2.dp))
                }
                Text(
                    if (g != null) profileInfo(g.pkg) else tr("Wähle eine installierte App aus, die PadDeck steuern soll", "Pick an installed app for PadDeck to control"),
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 16.sp,
                )
                Spacer(Modifier.height(if (short) 12.dp else 22.dp))
                if (g != null) {
                    val resume = selected == 0 && filter.isEmpty() && PlayTime.lastPlayed(LocalContext.current, g.pkg) > 0
                    PillButton(
                        if (resume) tr("Weiterspielen", "Continue") else tr("Spielen", "Play"),
                        Icons.Rounded.PlayArrow,
                        primary = true,
                        onClick = onPlay,
                    )
                } else {
                    PillButton(tr("App auswählen", "Choose app"), Icons.Rounded.Add, primary = true, onClick = onAdd)
                }
            }
            }
            if (tall) {
                // Hoher Bildschirm: Infos am unteren Rand des Spielbilds, darunter drei Karten nebeneinander
                Column {
                    info(Modifier.fillMaxWidth())
                    if (g != null) {
                        Spacer(Modifier.height(26.dp))
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(if (short) 165.dp else 196.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            TallUpdateCard(g.pkg, accent, Modifier.weight(1f).fillMaxHeight())
                            TallWeekCard(g.pkg, accent, Modifier.weight(1f).fillMaxHeight())
                            TallNewsCard(g.label, accent, onLink, Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
            } else {
            Row(verticalAlignment = Alignment.Bottom) {
            info(Modifier.weight(1f))
            if (g != null) {
                Spacer(Modifier.width(24.dp))
                GameNewsCard(
                    g.pkg,
                    g.label,
                    accent,
                    onLink,
                    Modifier
                        .weight(0.9f)
                        .widthIn(max = 460.dp),
                )
            }
            }
        }
        if (tall) Spacer(Modifier.weight(0.35f))
    }
}
}
}

/** Aktivitätskarte im Konsolen-Stil: Glas mit leichtem Verlauf, heller Rand oben, Symbol und kleine Überschrift */
@Composable
private fun TallCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    modifier: Modifier,
    badge: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.13f), Color.White.copy(alpha = 0.04f))))
            .border(
                1.dp,
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.04f))),
                shape,
            )
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(
                title.uppercase(),
                color = Color.White.copy(alpha = 0.75f),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.4.sp,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            if (badge != null) {
                Text(
                    badge,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(accent.copy(alpha = 0.55f))
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
private fun TallUpdateCard(pkg: String, accent: Color, modifier: Modifier) {
    val ctx = LocalContext.current
    LaunchedEffect(pkg) { GameUpdates.ensure(ctx, pkg) }
    val info = GameUpdates.infoFor(pkg)
    val parts = info?.date?.split("-") ?: emptyList()
    val date = if (parts.size == 3) "${parts[2]}.${parts[1]}.${parts[0]}" else info?.date.orEmpty()
    val ver = info?.version?.takeIf { it.isNotBlank() && it.length <= 12 }?.let { "v$it" }
    TallCard(tr("Neu im Spiel", "What's new"), Icons.Rounded.NewReleases, accent, modifier, badge = ver) {
        if (date.isNotBlank()) {
            Text(date, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
        }
        Text(
            info?.text?.takeIf { it.isNotBlank() } ?: tr("Keine Update-Infos gefunden.", "No update info found."),
            color = Color.White.copy(alpha = 0.72f),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TallWeekCard(pkg: String, accent: Color, modifier: Modifier) {
    val ctx = LocalContext.current
    val days = remember(pkg) { PlayTime.lastDays(ctx, pkg, 7) }
    val names = remember {
        val c = java.util.Calendar.getInstance()
        c.add(java.util.Calendar.DAY_OF_YEAR, -6)
        val n = if (Lang.en) listOf("S", "M", "T", "W", "T", "F", "S") else listOf("S", "M", "D", "M", "D", "F", "S")
        (0 until 7).map {
            val s = n[c.get(java.util.Calendar.DAY_OF_WEEK) - 1]
            c.add(java.util.Calendar.DAY_OF_YEAR, 1)
            s
        }
    }
    val total = days.sum()
    val played = days.count { it > 0 }
    TallCard(tr("Diese Woche", "This week"), Icons.Rounded.Timer, accent, modifier, badge = if (played > 0) (if (played == 1) tr("1 Tag", "1 day") else tr("$played Tage", "$played days")) else null) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(PlayTime.fmt(total), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            if (played > 0) {
                Spacer(Modifier.width(8.dp))
                Text("Ø " + PlayTime.fmt(total / played) + tr(" / Tag", " / day"), color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp, modifier = Modifier.padding(bottom = 4.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        val mx = max(1L, days.maxOrNull() ?: 1L)
        Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            days.forEachIndexed { i, v ->
                val today = i == 6
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
                    // Balken bekommt nur den Platz über dem Buchstaben, sonst schiebt er ihn aus der Karte
                    Box(Modifier.weight(1f), contentAlignment = Alignment.BottomCenter) {
                    if (v > 0) {
                        Box(
                            Modifier
                                .width(12.dp)
                                .fillMaxHeight((v.toFloat() / mx).coerceIn(0.08f, 1f))
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (today) {
                                        Brush.verticalGradient(listOf(Color.White, accent))
                                    } else {
                                        Brush.verticalGradient(listOf(accent.copy(alpha = 0.95f), accent.copy(alpha = 0.35f)))
                                    },
                                ),
                        )
                    } else {
                        // kein Spieltag: kleiner Punkt
                        Box(
                            Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.22f)),
                        )
                    }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        names[i],
                        color = if (today) Color.White else Color.White.copy(alpha = 0.45f),
                        fontSize = 11.sp,
                        fontWeight = if (today) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

@Composable
private fun TallNewsCard(label: String, accent: Color, onLink: (String) -> Unit, modifier: Modifier) {
    val ctx = LocalContext.current
    val news = GameUpdates.newsFor(label)
    LaunchedEffect(news.map { it.image }) { NewsHub.loadImages(ctx, news.map { it.image }) }
    if (news.isEmpty()) {
        // Keine News zu diesem Spiel: stattdessen Trophäen-Fortschritt
        val unlocked = remember { Trophies.unlocked(ctx) }
        val all = Trophies.all()
        TallCard(tr("Trophäen", "Trophies"), Icons.Rounded.EmojiEvents, accent, modifier, badge = "${unlocked.size}/${all.size}") {
            val pct = unlocked.size.toFloat() / all.size.coerceAtLeast(1)
            Text("${(pct * 100).roundToInt()} %", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.12f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(pct.coerceIn(0.02f, 1f))
                        .fillMaxHeight()
                        .background(Brush.horizontalGradient(listOf(accent, Color.White))),
                )
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                for (tier in Trophies.Tier.entries) {
                    val n = all.count { it.tier == tier && it.id in unlocked }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TrophyIcon(tier, n > 0, 22)
                        Spacer(Modifier.width(5.dp))
                        Text("$n", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
                    }
                }
            }
        }
        return
    }
    TallCard("News", Icons.Rounded.Newspaper, accent, modifier) {
        news.take(3).forEach { n ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onLink(n.url) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val img = NewsHub.images[n.image]
                Box(
                    Modifier
                        .size(width = 64.dp, height = 38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.08f)),
                ) {
                    if (img != null) Image(img, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(n.title, color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 15.sp)
                    if (n.source.isNotBlank()) Text(n.source, color = Color.White.copy(alpha = 0.45f), fontSize = 10.sp, maxLines = 1)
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
            .padding(horizontal = 26.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fg = if (primary) Color(0xFF111111) else Color.White
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = fg, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}

// ----------------------- Store -----------------------

@Composable
private fun StoreTab(
    sections: List<CatalogSection>,
    installedIcons: Map<String, ImageBitmap>,
    accent: Color,
    row: Int,
    sel: Int,
    onOpen: (Int, Int) -> Unit,
    onTileRect: (androidx.compose.ui.geometry.Rect) -> Unit = {},
) {
    val outer = rememberLazyListState()
    LaunchedEffect(row) {
        try {
            outer.animateScrollToItem(row)
        } catch (_: Exception) {
        }
    }
    val remoteIcons = StoreCatalog.icons

    LazyColumn(
        state = outer,
        verticalArrangement = Arrangement.spacedBy(26.dp),
        contentPadding = PaddingValues(bottom = 120.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "links") {
            val st = rememberLazyListState()
            LaunchedEffect(row, sel) {
                if (row == 0) {
                    try {
                        st.animateScrollToItem(max(0, sel - 1))
                    } catch (_: Exception) {
                    }
                }
            }
            Column {
                Text(tr("Stöbern", "Browse"), color = Color.White.copy(alpha = 0.75f), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(12.dp))
                LazyRow(state = st, horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(end = 40.dp)) {
                    itemsIndexed(storeLinks) { i, l ->
                        val s = row == 0 && i == sel
                        Row(
                            Modifier
                                .width(220.dp)
                                .height(80.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(Color.White.copy(alpha = if (s) 0.24f else 0.1f))
                                .border(if (s) 3.dp else 0.dp, accent, RoundedCornerShape(22.dp))
                                .clickable { onOpen(0, i) }
                                .padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(l.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text(tr(l.de, l.en), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                                Text(tr(l.subDe, l.subEn), color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
        sections.forEachIndexed { si, sec ->
            val r = si + 1
            item(key = "sec_" + sec.de) {
                val st = rememberLazyListState()
                LaunchedEffect(row, sel) {
                    if (row == r) {
                        try {
                            st.animateScrollToItem(max(0, sel - 1))
                        } catch (_: Exception) {
                        }
                    }
                }
                Column {
                    Text(sec.title(), color = Color.White.copy(alpha = 0.75f), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(12.dp))
                    LazyRow(state = st, horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(end = 40.dp)) {
                        itemsIndexed(sec.games, key = { _, g -> g.pkg }) { i, g ->
                            val s = row == r && i == sel
                            val size by animateDpAsState(if (s) 140.dp else 120.dp, spring(dampingRatio = 0.55f, stiffness = 500f), label = "storeTile")
                            val installed = installedIcons[g.pkg]
                            val icon = installed ?: remoteIcons[g.pkg]
                            Column(
                                Modifier
                                    .width(140.dp)
                                    .clickable { onOpen(r, i) },
                            ) {
                                Box(
                                    Modifier
                                        .height(140.dp)
                                        .fillMaxWidth(),
                                    contentAlignment = Alignment.BottomStart,
                                ) {
                                    Box(
                                        Modifier
                                            .size(size)
                                            .onGloballyPositioned { if (s) onTileRect(it.boundsInRoot()) }
                                            .clip(RoundedCornerShape(26.dp))
                                            .background(Color.White.copy(alpha = 0.1f))
                                            .border(if (s) 3.dp else 0.dp, accent, RoundedCornerShape(26.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (icon != null) {
                                            val ia = remember(g.pkg) { Animatable(if (installed != null) 1f else 0f) }
                                            LaunchedEffect(g.pkg) { ia.animateTo(1f, tween(400)) }
                                            Image(
                                                icon,
                                                contentDescription = g.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .graphicsLayer { alpha = ia.value },
                                            )
                                        } else {
                                            Text(g.name.take(1), color = Color.White, fontSize = 48.sp, fontWeight = FontWeight.Light)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    g.name,
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (installed != null) {
                                        Text(tr("Installiert", "Installed"), color = OkGreen, fontSize = 12.sp)
                                    } else {
                                        if (g.score > 0) {
                                            Icon(Icons.Rounded.Star, contentDescription = null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(12.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text(
                                                String.format(Locale.GERMAN, "%.1f", g.score),
                                                color = Color.White.copy(alpha = 0.7f),
                                                fontSize = 12.sp,
                                            )
                                            Spacer(Modifier.width(6.dp))
                                        }
                                        Text(
                                            g.genre.ifEmpty { sec.title() },
                                            color = Color.White.copy(alpha = 0.55f),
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
        }
    }
}

// ----------------------- News -----------------------

@Composable
private fun NewsTab(accent: Color, row: Int, sel: Int, onOpen: (Int, Int) -> Unit) {
    val videos by NewsHub.videos
    val releases by NewsHub.releases
    val articles by NewsHub.articles
    val images = NewsHub.images
    val outer = rememberLazyListState()
    LaunchedEffect(row) {
        try {
            outer.animateScrollToItem(row)
        } catch (_: Exception) {
        }
    }
    if (videos.isEmpty() && articles.isEmpty() && releases.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(tr("News werden geladen …", "Loading news …"), color = Color.White.copy(alpha = 0.6f), fontSize = 15.sp)
        }
        return
    }
    LazyColumn(
        state = outer,
        verticalArrangement = Arrangement.spacedBy(26.dp),
        contentPadding = PaddingValues(bottom = 120.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = "videos") {
            NewsRow(tr("Neu von Mobile-Creatorn", "New from mobile creators"), row == 0, sel) { st ->
                LazyRow(state = st, horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(start = 12.dp, end = 52.dp), modifier = Modifier.bleedX(12.dp)) {
                    itemsIndexed(videos) { i, v ->
                        MediaCard(
                            image = images[v.image],
                            title = v.title,
                            sub = v.source + "  ·  " + ago(v.date),
                            width = 260.dp,
                            height = 146.dp,
                            selected = row == 0 && i == sel,
                            accent = accent,
                            isVideo = true,
                        ) { onOpen(0, i) }
                    }
                }
            }
        }
        item(key = "releases") {
            NewsRow(tr("Neu im Store", "New in the store"), row == 1, sel) { st ->
                if (releases.isEmpty()) {
                    Text(
                        tr("Neue Spiele erscheinen hier nach dem nächsten Katalog-Lauf (montags).", "New games show up here after the next catalogue run (Mondays)."),
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 13.sp,
                    )
                } else {
                    LazyRow(state = st, horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(start = 12.dp, end = 52.dp), modifier = Modifier.bleedX(12.dp)) {
                        itemsIndexed(releases) { i, r ->
                            MediaCard(
                                image = images[r.icon],
                                title = r.name,
                                sub = r.section(),
                                width = 130.dp,
                                height = 130.dp,
                                selected = row == 1 && i == sel,
                                accent = accent,
                                isVideo = false,
                            ) { onOpen(1, i) }
                        }
                    }
                }
            }
        }
        item(key = "articles") {
            NewsRow(tr("Mobile-Gaming-News", "Mobile gaming news"), row == 2, sel) { st ->
                LazyRow(state = st, horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(start = 12.dp, end = 52.dp), modifier = Modifier.bleedX(12.dp)) {
                    itemsIndexed(articles) { i, a ->
                        MediaCard(
                            image = images[a.image],
                            title = a.title,
                            sub = a.source + "  ·  " + ago(a.date),
                            width = 260.dp,
                            height = 146.dp,
                            selected = row == 2 && i == sel,
                            accent = accent,
                            isVideo = false,
                        ) { onOpen(2, i) }
                    }
                }
            }
        }
    }
}

@Composable
private fun NewsRow(
    title: String,
    active: Boolean,
    sel: Int,
    content: @Composable (LazyListState) -> Unit,
) {
    val st = rememberLazyListState()
    LaunchedEffect(active, sel) {
        if (active) {
            try {
                st.animateScrollToItem(max(0, sel - 1))
            } catch (_: Exception) {
            }
        }
    }
    Column {
        Text(title, color = Color.White.copy(alpha = 0.75f), fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(12.dp))
        content(st)
    }
}

@Composable
private fun MediaCard(
    image: ImageBitmap?,
    title: String,
    sub: String,
    width: Dp,
    height: Dp,
    selected: Boolean,
    accent: Color,
    isVideo: Boolean,
    onClick: () -> Unit,
) {
    val sc by animateFloatAsState(
        if (selected) 1.05f else 1f,
        spring(dampingRatio = 0.55f, stiffness = 500f),
        label = "mediaScale",
    )
    Column(
        Modifier
            .width(width)
            .clickable(onClick = onClick),
    ) {
        Box(
            Modifier
                .width(width)
                .height(height)
                .graphicsLayer {
                    scaleX = sc
                    scaleY = sc
                }
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White.copy(alpha = 0.1f))
                .border(if (selected) 3.dp else 0.dp, if (selected) accent else Color.Transparent, RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (image != null) {
                Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            if (isVideo) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(sub, color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ----------------------- Einstellungs-Listen -----------------------

@Composable
private fun RowsTab(
    rows: List<SRow>,
    sel: Int,
    accent: Color,
    onClick: (Int) -> Unit,
    onFocus: (Int) -> Unit,
    page: Int = 0,
    footer: (@Composable () -> Unit)? = null,
) {
    // Ordner öffnen/schließen: neue Seite gleitet von rechts herein, zurück von links
    AnimatedContent(
        targetState = Triple(page, rows, sel),
        contentKey = { it.first },
        transitionSpec = {
            val open = targetState.first > initialState.first
            val dir = if (open) 1 else -1
            (
                fadeIn(tween(300, delayMillis = 40)) +
                    slideInHorizontally(tween(360, easing = FastOutSlowInEasing)) { dir * it / 4 } +
                    scaleIn(tween(360), initialScale = if (open) 0.97f else 1.03f)
                ) togetherWith (
                fadeOut(tween(180)) +
                    slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { -dir * it / 6 }
                ) using SizeTransform(clip = false)
        },
        label = "rowsPage",
        modifier = Modifier.fillMaxSize(),
    ) { (_, pRows, pSel) ->
        RowsPage(pRows, pSel, accent, onClick, onFocus, footer)
    }
}

@Composable
private fun RowsPage(
    rows: List<SRow>,
    sel: Int,
    accent: Color,
    onClick: (Int) -> Unit,
    onFocus: (Int) -> Unit,
    footer: (@Composable () -> Unit)?,
) {
    val st = rememberLazyListState()
    val opened = remember { System.currentTimeMillis() }
    LaunchedEffect(sel) {
        try {
            st.animateScrollToItem(max(0, sel - 3))
        } catch (_: Exception) {
        }
    }
    val title = rows.firstOrNull()?.takeIf { it.kind == RowKind.HEADER }
    val list = if (title != null) rows.drop(1) else rows
    val off = if (title != null) 1 else 0
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            if (title != null) {
                Text(
                    title.title,
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Light,
                    // bündig mit den Symbolen der Liste
                    modifier = Modifier.padding(start = 16.dp, top = 2.dp, bottom = 18.dp),
                )
            }
            LazyColumn(
                state = st,
                contentPadding = PaddingValues(bottom = 80.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 880.dp),
            ) {
                itemsIndexed(list) { j, r ->
                    val i = j + off
                    StaggerIn(j, opened) {
                        if (r.kind == RowKind.INFO) {
                            r.preview?.invoke()
                        } else if (r.kind == RowKind.HEADER) {
                            Text(
                                r.title,
                                color = Color.White.copy(alpha = 0.5f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(top = 22.dp, bottom = 6.dp, start = 16.dp),
                            )
                        } else {
                            val nextSel = i + 1 == sel
                            SettingRowView(r, i == sel, divider = !nextSel && j < list.size - 1, accent, onClick = { onClick(i) }, onFocus = { onFocus(i) })
                        }
                    }
                }
                if (footer != null) item { footer() }
            }
        }
    }
}

/** Zeilen erscheinen kurz nacheinander – nur direkt nach dem Öffnen, nicht beim Scrollen. */
@Composable
private fun StaggerIn(index: Int, openedAt: Long, content: @Composable () -> Unit) {
    val delayMs = (index.coerceAtMost(10) * 35L)
    val fresh = remember { System.currentTimeMillis() - openedAt < delayMs + 250 }
    val a = remember { Animatable(if (fresh) 0f else 1f) }
    if (fresh) {
        LaunchedEffect(Unit) {
            delay(max(0L, openedAt + delayMs - System.currentTimeMillis()))
            a.animateTo(1f, tween(280, easing = FastOutSlowInEasing))
        }
    }
    Box(
        Modifier.graphicsLayer {
            alpha = a.value
            translationY = (1f - a.value) * 18.dp.toPx()
        },
    ) { content() }
}

/** Overlays und Dialoge: sanft einblenden und leicht aufzoomen. */
@Composable
fun PopIn(content: @Composable () -> Unit) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 420f)) }
    Box(
        Modifier.graphicsLayer {
            alpha = a.value.coerceIn(0f, 1f)
            val sc = 0.94f + 0.06f * a.value
            scaleX = sc
            scaleY = sc
        },
    ) { content() }
}

@Composable
private fun SettingRowView(r: SRow, selected: Boolean, divider: Boolean, accent: Color, onClick: () -> Unit, onFocus: () -> Unit) {
    val selA by animateFloatAsState(if (selected) 1f else 0f, tween(200), label = "rowSel")
    val shape = RoundedCornerShape(6.dp)
    Column(
        Modifier
            .then(if (r.spot.isEmpty()) Modifier else Modifier.guideSpot(r.spot))
            .fillMaxWidth()
            .drawBehind {
                // dünne Trennlinie unter der Zeile (nicht neben der Auswahl)
                if (divider && selA < 0.5f) {
                    val x = 56.dp.toPx()
                    drawLine(
                        Color.White.copy(alpha = 0.10f * (1f - selA * 2f)),
                        Offset(x, size.height - 0.5f),
                        Offset(size.width - 8.dp.toPx(), size.height - 0.5f),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
            }
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    listOf(Color.White.copy(alpha = 0.10f * selA), Color.White.copy(alpha = 0.04f * selA)),
                ),
            )
            .border(1.5.dp, Color.White.copy(alpha = 0.7f * selA), shape)
            .clickable(enabled = r.kind == RowKind.ACTION || r.kind == RowKind.SWITCH || r.kind == RowKind.SLIDER_INFO, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (r.icon != null) {
                Icon(r.icon, contentDescription = null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(18.dp))
            } else {
                Spacer(Modifier.width(40.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(r.title, color = Color.White.copy(alpha = if (selected) 1f else 0.88f), fontSize = 17.sp, fontWeight = FontWeight.Normal)
                // Wie auf einer Konsole: keine Erklärtexte bei Schaltern/Reglern, nur Status bei Einträgen
                if (r.subtitle.isNotEmpty() && r.kind == RowKind.ACTION) {
                    Text(r.subtitle, color = Color.White.copy(alpha = 0.62f), fontSize = 13.sp)
                }
            }
            when (r.kind) {
                RowKind.SWITCH -> PadToggle(r.checked, accent)
                RowKind.SLIDER, RowKind.SLIDER_INFO -> Text(r.valueText, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                RowKind.ACTION -> if (r.sw != null) PadToggle(r.sw, accent) else when (r.ok) {
                    true -> Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = OkGreen)
                    false -> Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = WarnAmber)
                    else -> Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color.White.copy(alpha = 0.6f))
                }
                RowKind.CHOICE -> r.preview?.invoke()
                else -> {}
            }
        }
        if (r.kind == RowKind.SLIDER) {
            Slider(
                value = r.value.coerceIn(0f, 1f),
                onValueChange = {
                    onFocus()
                    r.onSlide(it)
                },
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = accent,
                    inactiveTrackColor = Color.White.copy(alpha = 0.2f),
                ),
            )
        }
        if (r.kind == RowKind.SLIDER_INFO) {
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.15f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(r.value.coerceIn(0f, 1f))
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(if (r.ok == false) WarnAmber else accent),
                )
            }
            Spacer(Modifier.height(4.dp))
        }
        if (r.kind == RowKind.CHOICE) {
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(r.choices) { ci, c ->
                    val on = ci == r.choice
                    val col = r.choiceColors?.getOrNull(ci)
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .background(if (on) Color.White else Color.White.copy(alpha = 0.12f))
                            .clickable {
                                onFocus()
                                r.onChoose(ci)
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (col != null) {
                            Box(
                                Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(col)
                                    .border(1.dp, Color.Black.copy(alpha = 0.3f), CircleShape),
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(c, color = if (on) Color(0xFF111111) else Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

// ----------------------- News -----------------------

@Composable
private fun NewsPanel(
    items: List<NewsItem>,
    sel: Int,
    askAll: Boolean,
    onRemove: (String) -> Unit,
    onRemoveAll: () -> Unit,
    accent: Color,
    onLink: (String) -> Unit,
    onClose: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(onClick = onClose),
        contentAlignment = Alignment.TopEnd,
    ) {
        Column(
            Modifier
                .padding(top = 70.dp, end = 30.dp, start = 30.dp)
                .widthIn(max = 460.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF15171C))
                .clickable(enabled = false) {}
                .padding(22.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Notifications, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Text(tr("Neuigkeiten", "News"), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                if (items.isNotEmpty()) {
                    Text(
                        if (askAll) tr("Wirklich alle?", "Really all?") else tr("Alle entfernen", "Remove all"),
                        color = if (askAll) WarnAmber else Color.White.copy(alpha = 0.6f),
                        fontSize = 13.sp,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onRemoveAll).padding(8.dp),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            if (items.isEmpty()) {
                Text(tr("Noch keine Neuigkeiten.", "No news yet."), color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp)
            }
            val st = rememberLazyListState()
            LaunchedEffect(sel) {
                try {
                    st.animateScrollToItem(max(0, sel - 1))
                } catch (_: Exception) {
                }
            }
            LazyColumn(state = st, verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f, fill = false)) {
                itemsIndexed(items, key = { _, n -> n.id }) { i, n ->
                    val link = n.link
                    Row(
                        Modifier
                            .animateItem()
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = if (i == sel) 0.14f else 0.05f))
                            .border(1.5.dp, if (i == sel) Color.White.copy(alpha = 0.7f) else Color.Transparent, RoundedCornerShape(14.dp))
                            .clickable(enabled = link != null) { link?.let(onLink) }
                            .padding(start = 14.dp, top = 12.dp, bottom = 12.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(n.date, color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
                            Text(n.title(), color = if (link != null) accent else Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                            Text(n.text(), color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp)
                        }
                        Text(
                            "✕",
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = 16.sp,
                            modifier = Modifier.clip(CircleShape).clickable { onRemove(n.id) }.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }
            if (items.isNotEmpty()) {
                if (!InputMode.touch) {
                    KeyHints(trk("A Öffnen   X Entfernen   Y Alle entfernen   B Schließen", "A Open   X Remove   Y Remove all   B Close"), Modifier.padding(top = 12.dp), fontSize = 11.sp)
                }
            }
            if (InputMode.touch) KeyHints(tr("B Schließen", "B Close"), Modifier.padding(top = 12.dp))
        }
    }
}

// ----------------------- Name ändern -----------------------

@Composable
private fun NameDialog(
    initial: String,
    accent: Color,
    onSave: (String) -> Unit,
    onCancel: () -> Unit,
    title: String = tr("Spielername", "Player name"),
) {
    var text by remember { mutableStateOf(initial) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.7f))
            .clickable(onClick = onCancel),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 420.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xFF15171C))
                .clickable(enabled = false) {}
                .padding(24.dp),
        ) {
            Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(24) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = accent,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                    cursorColor = accent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ChoiceButton(tr("Abbrechen", "Cancel"), active = false, onClick = onCancel)
                ChoiceButton(tr("Speichern", "Save"), active = true) { onSave(text) }
            }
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
            Text(tr("Spiel hinzufügen", "Add game"), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Medium)
            Text(tr("Wähle eine App aus, die in deiner Spielereihe erscheinen soll", "Pick an app to show in your game row"), color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp)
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
            Text(tr("${game.label} aus der Liste entfernen?", "Remove ${game.label} from the list?"), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
            Text(tr("Das Spiel bleibt installiert. Die Belegung ist dann aus.", "The game stays installed. Mapping is turned off."), color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ChoiceButton(tr("Behalten", "Keep"), active = !yes, onClick = onNo)
                ChoiceButton(tr("Entfernen", "Remove"), active = yes, onClick = onYes)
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
