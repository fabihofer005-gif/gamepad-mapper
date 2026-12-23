package io.github.sds100.keymapper.base.padmapper

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.ComponentName
import timber.log.Timber
import androidx.core.content.ContextCompat
import android.hardware.input.InputManager
import android.content.IntentFilter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Display
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * PadDeck-Gamepad-Modus: Controller-Tasten und -Sticks auf die Touch-Steuerung von Spielen legen.
 * Läuft innerhalb von Key Mappers Bedienungshilfe mit.
 *
 * - Schwebeknopf 🎮 in Spielen: antippen = Schnellmenü, lange drücken = Belegung an/aus
 * - Tasten kommen über die Bedienungshilfe (onKeyEvent)
 * - Sticks kommen über Key Mappers Tastatur (onMotion), die im Spiel automatisch aktiviert wird
 */
/** Ab so langem Drücken gilt eine Taste als "gehalten" */
const val LONG_MS = 500L

class GamepadMode(private val svc: AccessibilityService) {

    val ctx: Context get() = svc

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var engine: TouchEngine
    private var wm: WindowManager? = null
    private var started = false

    var screenW = 1
        private set
    var screenH = 1
        private set

    private var profile: Profile? = null
    private var currentPkg: String? = null
    private var currentIsGame = false
    private var mappingOn = true
    private var editor: EditorOverlay? = null
    private var fab: TextView? = null
    private var fabLp: WindowManager.LayoutParams? = null
    private var lastWindowsCheck = 0L

    // ---- Eingabezustand ----
    private val pressed = HashSet<Int>()
    private val btnFingers = HashMap<Long, Int>()
    private val turbo = HashMap<Long, Runnable>()
    private val joyFingers = HashMap<Long, Int>()
    private val seqCounter = HashMap<String, Int>()
    private val activeSeq = HashMap<String, Element>()
    private val longTimers = HashMap<Int, Runnable>()
    private val longFired = HashSet<Int>()

    private class MobaState(val el: Element, val finger: Int)

    private val mobas = HashMap<Long, MobaState>()
    private val comboActive = HashSet<Long>()

    private class CamState(var finger: Int, var x: Float, var y: Float, var idle: Float = 0f)

    private val cams = HashMap<Long, CamState>()
    private var lx = 0f
    private var ly = 0f
    private var rx = 0f
    private var ry = 0f
    private var dpx = 0f
    private var dpy = 0f
    private var lHold = 0f
    private var rHold = 0f
    private var ltDown = false
    private var rtDown = false
    private var hatX = 0
    private var hatY = 0
    private val stickDirs = BooleanArray(8)
    private var calibrated = false
    private var badZ = false
    private var badR = false
    private var badL = false
    private var ticking = false
    private var lastTick = 0L
    private val tickRunnable = Runnable { tick() }

    // ---- Mausmodus (L3+R3) ----
    private var thumbL = false
    private var thumbR = false
    /** Nach dem Umschalten die losgelassenen L3/R3 nicht ans Spiel geben */
    private var swallowThumbs = false
    private var lastMouseToggle = 0L
    private var mouseOn = false
    private var mouseX = 0f
    private var mouseY = 0f
    private var mouseFinger: Int? = null
    private var cursor: View? = null
    private var cursorLp: WindowManager.LayoutParams? = null
    private var pill: TextView? = null
    private val hidePill = Runnable { removePill() }

    // ---- Home-Taste: kurz = Schnellmenü (im Spiel), halten = Standby ----
    private var homeLongFired = false
    private val homeLong = Runnable {
        homeLongFired = true
        closeQuickMenu()
        if (editor != null) closeEditor()
        releaseAll()
        if (Build.VERSION.SDK_INT >= 28) {
            svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
        } else {
            openHome()
        }
    }

    // ---- Schnellmenü, Leistungs-Overlay, Akku-Warnung ----
    private var qam: QuickMenu? = null
    private var hud: TextView? = null
    private var sessionStart = 0L
    private var sessionPkg: String? = null
    private var statusTicks = 0
    private var warnedLow = false
    private var warnedHot = false
    private val statusTick = object : Runnable {
        override fun run() {
            if (!started) return
            statusTicks++
            updateHud()
            qam?.refresh()
            val now = if (screenOn) playingPkg() else null
            if (statusTicks % 2 == 0) SessionStats.tick(ctx, now)
            if (statusTicks % 15 == 0) {
                BatteryModel.sample(ctx, now)
                checkWarnings()
            }
            if (statusTicks % 30 == 0 && screenOn) Notify.tick(ctx, playingPkg() != null)
            handler.postDelayed(this, 2000L)
        }
    }

    // ---- Spielzeit ----
    private val playFlush = object : Runnable {
        override fun run() {
            if (!started) return
            PlayTime.flush(ctx)
            try {
                Trophies.check(ctx)
            } catch (_: Exception) {
            }
            handler.postDelayed(this, 60_000L)
        }
    }
    private var screenOn = true
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenOn = false
                    PlayTime.onForeground(ctx, null)
                }
                Intent.ACTION_USER_PRESENT, Intent.ACTION_SCREEN_ON -> if (!screenOn) {
                    screenOn = true
                    PlayTime.onForeground(ctx, playingPkg())
                    updateDual()
                    askDual()
                }
            }
        }
    }

    // ---- Controller verbunden -> PadDeck öffnen ----
    private var lastAutoOpen = 0L
    private val inputListener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) {
            val d = InputDevice.getDevice(deviceId) ?: return
            if (d.isVirtual) return
            val src = d.sources
            val pad = (src and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                (src and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
            if (pad) {
                PadStyle.refresh(ctx)
                PadKeyboard.dismissed = false
                handler.removeCallbacks(keyboardSwitch)
                handler.postDelayed(keyboardSwitch, 700)
            }
            if (!pad || !GameLibrary.autoOpen(ctx)) return
            // im Spiel nicht stören, und nicht mehrmals hintereinander (Wackelkontakt)
            if (currentIsGame || profile != null) return
            val now = SystemClock.elapsedRealtime()
            if (now - lastAutoOpen < 20_000L) return
            lastAutoOpen = now
            handler.postDelayed({ if (started) openHome() }, 400)
        }

        override fun onInputDeviceRemoved(deviceId: Int) {
            handler.removeCallbacks(keyboardSwitch)
            handler.postDelayed(keyboardSwitch, 1500)
        }

        override fun onInputDeviceChanged(deviceId: Int) {}
    }

    private fun dp(v: Number) = ctx.dp(v)

    // ================= Lebenszyklus =================

    companion object {
        /** der laufende Mapper (für PadHome im selben Prozess) */
        @Volatile
        var instance: GamepadMode? = null
    }

    /**
     * PadDeck startet ein Spiel selbst (Startbildschirm oder Schnell wechseln).
     * Androids Fenster-Meldung kommt dabei nicht immer an – darum sagen wir dem Mapper direkt Bescheid
     * und schauen kurz danach nach, ob er das Spiel übernommen hat.
     */
    fun expectGame(pkg: String) {
        if (!NetGuard.validPackage(pkg)) return
        for (delay in longArrayOf(900L, 2000L, 4000L)) {
            handler.postDelayed({
                if (started && editor == null && currentPkg != pkg && !PadHomeVisible.now) switchTo(pkg)
            }, delay)
        }
    }

    /**
     * Ein PadDeck-Fenster über dem Spiel (Live-Start, Stream-Titel) wurde geschlossen. Android meldet das Spiel
     * danach oft nicht neu – ohne das blieben Knopf und Mapper weg. Nur wenn inzwischen keine andere App vorne ist.
     */
    fun backToGame(pkg: String) {
        if (!NetGuard.validPackage(pkg)) return
        for (delay in longArrayOf(250L, 900L, 2000L)) {
            handler.postDelayed({
                if (started && editor == null && currentPkg == null && !PadHomeVisible.now) switchTo(pkg)
            }, delay)
        }
    }

    fun start() {
        if (started) return
        started = true
        instance = this
        Trophies.overlay = { d -> handler.post { showTrophy(d) } }
        ProfileStore.init(ctx)
        CtrlSettings.init(ctx)
        ProfileStore.onChange = { handler.post { reloadProfile() } }
        engine = TouchEngine(svc)
        wm = svc.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        updateScreen()
        createFab()
        try {
            val f = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
            ContextCompat.registerReceiver(ctx, screenReceiver, f, ContextCompat.RECEIVER_NOT_EXPORTED)
        } catch (_: Exception) {
        }
        try {
            ctx.getSystemService(InputManager::class.java)?.registerInputDeviceListener(inputListener, handler)
        } catch (_: Exception) {
        }
        handler.postDelayed(playFlush, 60_000L)
        handler.postDelayed(statusTick, 2000L)
        handler.postDelayed(keyboardSwitch, 3000L)
        Music.init(ctx)
        MenuKey.init(ctx)
        Discord.init(ctx)
    }

    fun stop() {
        if (!started) return
        if (instance === this) instance = null
        dualOff()
        DualTouch.service?.end()
        setMouse(false)
        removePill()
        handler.removeCallbacks(homeLong)
        handler.removeCallbacks(playFlush)
        handler.removeCallbacks(statusTick)
        handler.removeCallbacks(keyboardSwitch)
        closeQuickMenu()
        removeHud()
        updateLive(false)
        TwitchPip.update(svc, wm, false, screenW, screenH) { w, h -> overlayLp(w, h) }
        removeBright()
        GameMode.release(ctx, wm)
        Trophies.overlay = null
        PlayTime.onForeground(ctx, null)
        try {
            ctx.unregisterReceiver(screenReceiver)
        } catch (_: Exception) {
        }
        try {
            ctx.getSystemService(InputManager::class.java)?.unregisterInputDeviceListener(inputListener)
        } catch (_: Exception) {
        }
        started = false
        if (profile != null) {
            profile = null
            applyKeyboard()
        }
        applyStickSource()
        ProfileStore.onChange = null
        try {
            fab?.let { wm?.removeView(it) }
        } catch (_: Exception) {
        }
        fab = null
        updateDiag(false)
        wm?.let { editor?.dismiss(it) }
        editor = null
    }

    fun onConfigurationChanged() {
        if (!started) return
        updateScreen()
        editor?.refresh()
    }

    @Suppress("DEPRECATION")
    private fun updateScreen() {
        val dm = svc.getSystemService(DisplayManager::class.java)
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY) ?: return
        val p = Point()
        display.getRealSize(p)
        val turned = p.x != screenW || p.y != screenH
        if (turned && dualView != null) releaseAll()
        screenW = p.x.coerceAtLeast(1)
        screenH = p.y.coerceAtLeast(1)
        if (turned) DualTouch.service?.fit(screenW, screenH)
        if (::engine.isInitialized) {
            engine.maxX = screenW.toFloat()
            engine.maxY = screenH.toFloat()
            val v = dualView
            if (v != null && DualTouch.service?.full == true) {
                engine.grid = DualTouch.cell(screenW, screenH)
                v.setHoles(engine.grid, screenW, screenH)
            }
        }
    }

    // ================= Welches Spiel ist offen? =================

    /**
     * Welche App ist vorne? PadDeck liest dafür KEINE Bildschirminhalte: Android meldet bei jedem
     * Wechsel nur Paketname und Klasse des neuen Fensters (TYPE_WINDOW_STATE_CHANGED).
     * Die Bedienungshilfe hat das Recht "Fensterinhalte abrufen" gar nicht mehr.
     */
    fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!started) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (editor != null) return
        val pkg = event.packageName?.toString() ?: return
        val cls = event.className?.toString() ?: ""
        // Benachrichtigungsleiste, Tastatur, Lautstärke, Dialoge: Finger müssen dort direkt ankommen
        if (dualView != null && pkg != currentPkg && pkg != svc.packageName) dualPass(true)
        if (pkg == svc.packageName) {
            // nur echte Bildschirme von PadDeck zählen, nicht unsere eigenen Einblendungen
            if (isActivity(pkg, cls) && currentPkg != null) switchTo(null)
            return
        }
        if (pkg == "com.android.systemui" || pkg == "android" || pkg == currentImePkg()) return
        // Einblendungen über dem Spiel (Samsung Game Booster, Spiele-Tools) sind kein App-Wechsel
        if (pkg in OVERLAY_PKGS) return
        if (mouseOn && pkg != currentPkg) Diag.note = "Maus aus durch Fenster: $pkg/$cls"
        // Spiele und Apps mit Belegung: jede Meldung zählt (auch der Startbildschirm/Splash beim Starten).
        // Bei allen anderen Apps nur ganze Bildschirme – Dialoge und Popups sind kein App-Wechsel.
        val known = pkg == currentPkg || isGame(pkg) || ProfileStore.forPackage(pkg) != null
        if (!known && !isActivity(pkg, cls)) return
        if (pkg == currentPkg) {
            applyKeyboard()
            return
        }
        switchTo(pkg)
    }

    private val OVERLAY_PKGS = setOf(
        "com.samsung.android.game.gametools",
        "com.samsung.android.game.gos",
        "com.samsung.android.game.gamehome",
        "com.samsung.android.app.cocktailbarservice",
        "com.samsung.android.app.edgelighting",
    )

    private val activityCache = HashMap<String, Boolean>()

    /** Ist das ein ganzer App-Bildschirm (Activity) und nicht nur ein Dialog oder Popup? */
    private fun isActivity(pkg: String, cls: String): Boolean {
        if (cls.isEmpty()) return false
        val key = "$pkg/$cls"
        activityCache[key]?.let { return it }
        val r = try {
            ctx.packageManager.getActivityInfo(ComponentName(pkg, cls), 0)
            true
        } catch (_: Exception) {
            // App für uns nicht sichtbar: am Namen erkennen
            cls.endsWith("Activity") || cls.contains(".activity.", ignoreCase = true) ||
                cls.endsWith("Launcher")
        }
        if (activityCache.size > 300) activityCache.clear()
        activityCache[key] = r
        return r
    }

    private fun currentImePkg(): String? =
        Settings.Secure.getString(svc.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/')

    private fun isGame(pkg: String): Boolean = GameLibrary.isGame(ctx, pkg)

    private fun switchTo(pkg: String?) {
        if (editor != null) closeEditor()
        closeQuickMenu()
        setMouse(false)
        thumbL = false
        thumbR = false
        swallowThumbs = false
        releaseAll()
        engine.reset()
        currentPkg = pkg
        currentIsGame = pkg != null && isGame(pkg)
        // Beim Verlassen des Spiels sofort, nicht erst beim nächsten Takt
        if (Live.on) handler.post { Live.updateVideo(ctx, inGameNow()) }
        mappingOn = pkg == null || !GameLibrary.mapperOff(ctx, pkg)
        val np = ProfileStore.forPackage(pkg)
        if (mappingOn && np != null && np !== profile && np.elements.isNotEmpty()) {
            showPill("🎮  P${np.slot + 1}  ·  ${np.name}")
        }
        profile = np
        if (screenOn) PlayTime.onForeground(ctx, playingPkg())
        val playing = playingPkg()
        SessionStats.tick(ctx, if (screenOn) playing else null)
        if (playing != sessionPkg) {
            sessionPkg = playing
            sessionStart = SystemClock.elapsedRealtime()
        }
        updateHud()
        updateScreen()
        updateFab()
        applyKeyboard()
        // Andere App im Vordergrund als die kopierte: Kopie beenden (zu Hause in PadDeck läuft sie weiter)
        DualTouch.service?.let { if (pkg != null && !it.full && it.pkg != pkg && playingPkg() != null) it.end() }
        if (pkg != null && pkg != DualTouch.asked) DualTouch.asked = null
        updateDual()
        askDual()
        // "Steuerung" im Startbildschirm gedrückt -> Editor gleich öffnen
        if (pkg != null && GameLibrary.consumeEditorRequest(ctx, pkg)) {
            handler.postDelayed({
                if (started && currentPkg == pkg && editor == null) openEditor()
            }, 1200)
        }
    }

    /** Zählt als "gespielt": erkanntes Spiel oder App mit eigener Belegung */
    private fun playingPkg(): String? {
        val pkg = currentPkg ?: return null
        return if (currentIsGame || profile?.elements?.isNotEmpty() == true) pkg else null
    }

    private fun reloadProfile() {
        if (editor != null) return
        val np = ProfileStore.forPackage(currentPkg)
        if (np !== profile) {
            releaseAll()
            profile = np
        }
        updateFab()
        applyKeyboard()
        updateDual()
    }

    // ================= Tastatur automatisch umschalten =================

    /** Key Mappers eigene Tastatur – sie reicht die Stick-Bewegungen an die Bedienungshilfe weiter. */
    private val ourIme: String by lazy {
        ComponentName(
            svc.packageName,
            "io.github.sds100.keymapper.system.inputmethod.KeyMapperImeService",
        ).flattenToShortString()
    }

    private fun isOurIme(id: String?) = id != null && id.startsWith("${svc.packageName}/") && id.endsWith("KeyMapperImeService")

    /** Im Spiel mit Belegung: Key-Mapper-Tastatur (für die Sticks). Sonst: wieder die normale Tastatur. */
    /** Ab Android 14 bekommt die Bedienungshilfe die Sticks selbst – keine eigene Tastatur nötig. */
    private val directSticks get() = Build.VERSION.SDK_INT >= 34
    private var sticksClaimed = false

    /** Sticks nur abgreifen, solange im Spiel eine Belegung aktiv ist (sonst gehen sie ganz normal ans System). */
    /** im Spiel ohne Belegung zählt nur, ob es ein Spiel ist */
    private fun inGame(): Boolean = currentPkg != null && (currentIsGame || profile != null)

    private fun isPadKey(code: Int) = KeyEvent.isGamepadButton(code) || code in Keys.DPADS

    /** Braucht PadDeck gerade die Sticks? Belegung aktiv, Maus an oder Schnellmenü offen */
    private fun wantSticks(): Boolean {
        if (!started || DualTouch.asking) return false
        if (qam != null || mouseOn || PadKeyboard.shown != null) return true
        val p = profile
        return p != null && mappingOn && p.elements.isNotEmpty()
    }

    /** Controller-Tastatur auf oder zu */
    fun keyboardChanged() {
        handler.post {
            if (!started) return@post
            releaseAll()
            applyStickSource()
            if (dualView != null) dualPass(PadKeyboard.shown != null)
        }
    }

    /** Tastatur passend zum Controller umschalten */
    val keyboardSwitch = Runnable { if (started) KeyboardSwitch.apply(svc) }

    private fun applyStickSource() {
        if (Build.VERSION.SDK_INT < 34) return
        val want = wantSticks()
        try {
            val info = svc.serviceInfo ?: return
            val target = if (want) InputDevice.SOURCE_JOYSTICK else 0
            if (info.motionEventSources == target) {
                sticksClaimed = want
                return
            }
            info.motionEventSources = target
            svc.serviceInfo = info
            sticksClaimed = want
        } catch (e: Exception) {
            Timber.e(e, "PadDeck: motionEventSources")
        }
    }

    private fun applyKeyboard() {
        if (directSticks) {
            applyStickSource()
            // Früher wurde die PadDeck-Tastatur benutzt: falls sie noch aktiv ist, zurück zur normalen
            try {
                val cur = Settings.Secure.getString(svc.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
                if (isOurIme(cur)) {
                    val normal = ctx.getSharedPreferences("padmapper_ime", Context.MODE_PRIVATE).getString("normal", null)
                        ?: svc.getSystemService(InputMethodManager::class.java)
                            ?.enabledInputMethodList?.firstOrNull { it.packageName != svc.packageName }?.id
                    if (normal != null) svc.softKeyboardController.switchToInputMethod(normal)
                }
            } catch (_: Exception) {
            }
            return
        }
        if (Build.VERSION.SDK_INT < 30) return
        try {
            val prefs = ctx.getSharedPreferences("padmapper_ime", Context.MODE_PRIVATE)
            val cur = Settings.Secure.getString(svc.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            val p = profile
            val wantGamepad = (p != null && mappingOn && p.elements.isNotEmpty()) || mouseOn
            if (wantGamepad) {
                if (!isOurIme(cur)) {
                    if (cur != null) prefs.edit().putString("normal", cur).apply()
                    val ok = svc.softKeyboardController.switchToInputMethod(ourIme)
                    Toast.makeText(
                        ctx,
                        if (ok) "PadDeck: Tastatur für Sticks aktiv" else "PadDeck: Tastatur-Umschaltung fehlgeschlagen ($ourIme)",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            } else if (isOurIme(cur)) {
                val normal = prefs.getString("normal", null)
                    ?: svc.getSystemService(InputMethodManager::class.java)
                        ?.enabledInputMethodList?.firstOrNull { it.packageName != svc.packageName }?.id
                if (normal != null) svc.softKeyboardController.switchToInputMethod(normal)
            }
        } catch (e: Exception) {
            Toast.makeText(ctx, "PadDeck: Tastatur-Fehler: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    // ================= Schwebeknopf =================

    @SuppressLint("ClickableViewAccessibility")
    private fun createFab() {
        val w = wm ?: return
        val size = dp(48)
        val v = TextView(ctx).apply {
            text = "🎮"
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xDD4F8CFF.toInt())
                setStroke(dp(2), 0x66FFFFFF)
            }
            visibility = View.GONE
        }
        val lp = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = 0
        lp.y = dp(140)

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var downTime = 0L
        var moved = false
        v.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY
                    startX = lp.x; startY = lp.y
                    downTime = SystemClock.uptimeMillis()
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (!moved && abs(dx) + abs(dy) > dp(10)) moved = true
                    if (moved) {
                        lp.x = (startX + dx).roundToInt()
                        lp.y = (startY + dy).roundToInt()
                        try { w.updateViewLayout(v, lp) } catch (_: Exception) {}
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        if (SystemClock.uptimeMillis() - downTime > 500) toggleMapping() else if (editor == null) openQuickMenu(touch = true)
                    }
                }
            }
            true
        }
        try {
            w.addView(v, lp)
            fab = v
            fabLp = lp
        } catch (_: Exception) {
        }
    }

    // ================= Diagnose-Zeile (vorübergehend) =================

    private var diagView: TextView? = null
    private val diagTick = object : Runnable {
        override fun run() {
            val v = diagView ?: return
            val p = profile
            val ime = Settings.Secure.getString(svc.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
                ?.substringBefore('/')?.substringAfterLast('.') ?: "?"
            v.text = "PadDeck-Diagnose\n" +
                "Profil: ${p?.name ?: "keins"} (${p?.elements?.size ?: 0} Elemente) · Belegung ${if (mappingOn) "AN" else "AUS"} · Tastatur: $ime\n" +
                "Taste: ${Diag.lastKey} ${if (Diag.lastKeyUsed) "(belegt)" else "(nicht belegt)"} · Tasten ${Diag.keys} · Stick ${Diag.imeMotions}\n" +
                "Finger ${Diag.fingers} · gesendet ${Diag.dispatched} · ok ${Diag.completed} · abgebrochen ${Diag.cancelled} · " +
                "abgelehnt ${Diag.failed} · Notfall ${Diag.watchdog} · Abschluss ${Diag.flushes} · Neu-Aufsetzen ${Diag.refreshes} · Nummern ${Diag.numbers}/10 · gewartet ${Diag.waiting} · Antwort ⌀ ${Diag.latency} ms\n" +
                "Zuletzt abgelehnt: ${Diag.lastRejected}"
            handler.postDelayed(this, 300)
        }
    }

    private fun updateDiag(show: Boolean) {
        val w = wm ?: return
        if (show && diagView == null) {
            val v = TextView(ctx).apply {
                textSize = 10f
                setTextColor(Color.WHITE)
                setBackgroundColor(0x99000000.toInt())
                setPadding(dp(6), dp(3), dp(6), dp(3))
            }
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            )
            lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            lp.y = dp(4)
            try {
                w.addView(v, lp)
                diagView = v
                handler.post(diagTick)
            } catch (_: Exception) {
            }
        } else if (!show && diagView != null) {
            handler.removeCallbacks(diagTick)
            try { w.removeView(diagView) } catch (_: Exception) {}
            diagView = null
        }
    }

    private var fabHidden = false

    private fun updateFab() {
        val f = fab ?: return
        fabHidden = clean()
        val show = (profile != null || currentIsGame) && editor == null && !fabHidden && !DualTouch.asking
        f.visibility = if (show) View.VISIBLE else View.GONE
        // Mapper aus (Spielen per Touch): Knopf bleibt, nur grau und blasser
        (f.background?.mutate() as? GradientDrawable)?.setColor(if (mappingOn) 0xDD4F8CFF.toInt() else 0xDD5A5F6B.toInt())
        f.alpha = if (mappingOn) 1f else 0.6f
        updateDiag(show && GameLibrary.diagEnabled(ctx))
    }

    fun mapperOn() = mappingOn

    /** Mapper für das laufende Spiel an/aus – wird pro Spiel gemerkt */
    fun toggleMapping() {
        val pkg = currentPkg ?: return
        mappingOn = !mappingOn
        GameLibrary.setMapperOff(ctx, pkg, !mappingOn)
        setMouse(false)
        releaseAll()
        updateFab()
        applyKeyboard()
        updateDual()
        Toast.makeText(
            ctx,
            if (mappingOn) {
                tr("Mapper an", "Mapper on")
            } else {
                tr("Mapper aus für dieses Spiel – wieder an über 🎮 oder ${MenuKey.label()}", "Mapper off for this game – turn it back on via 🎮 or ${MenuKey.label()}")
            },
            Toast.LENGTH_SHORT,
        ).show()
    }

    private fun openEditor() {
        val w = wm ?: return
        val pkg = currentPkg ?: return
        // Wer die Belegung bearbeitet, will sie auch benutzen
        if (!mappingOn) toggleMapping()
        var p = profile
        if (p == null) {
            // Erstes Mal in diesem Spiel: Profil automatisch anlegen
            val label = try {
                svc.packageManager.getApplicationLabel(svc.packageManager.getApplicationInfo(pkg, 0)).toString()
            } catch (_: Exception) {
                pkg
            }
            val slot = ProfileStore.activeSlot(pkg)
            p = Profile(if (slot == 0) label else "$label – " + tr("Profil", "Profile") + " ${slot + 1}", pkg, slot = slot)
            ProfileStore.adoptGlobalSens(p)
            ProfileStore.profiles.add(p)
            profile = p
            if (Presets.seedNew(ctx, p)) {
                ProfileStore.save()
                showPill(tr("Vorlage für dieses Spiel geladen – Positionen prüfen", "Template for this game loaded – check the positions"))
            }
        }
        setMouse(false)
        releaseAll()
        val ed = EditorOverlay(this, p) { closeEditor() }
        try {
            ed.show(w)
            editor = ed
        } catch (e: Exception) {
            Toast.makeText(ctx, "Editor konnte nicht geöffnet werden", Toast.LENGTH_SHORT).show()
        }
        updateFab()
        updateDual()
    }

    /** Im Editor auf ein anderes Profil (1..5) dieses Spiels umschalten. */
    fun switchSlot(slot: Int) {
        val pkg = currentPkg ?: return
        if (slot == ProfileStore.activeSlot(pkg)) return
        // leere Profile nicht aufheben
        profile?.let { if (it.elements.isEmpty()) ProfileStore.profiles.remove(it) }
        ProfileStore.setActive(pkg, slot)
        wm?.let { editor?.dismiss(it) }
        editor = null
        ProfileStore.save()
        profile = ProfileStore.forPackage(pkg)
        openEditor()
        val used = profile?.elements?.isNotEmpty() == true
        showPill("P${slot + 1}  ·  " + if (used) tr("Profil geladen", "profile loaded") else tr("leeres Profil", "empty profile"))
    }

    /** Ein anderes Profil (Platz) dieses Spiels übernehmen: wird in das gerade offene Profil kopiert. */
    fun copyFromSlot(from: Int) {
        val pkg = currentPkg ?: return
        val src = ProfileStore.slot(pkg, from) ?: return
        val dst = profile ?: return
        if (src === dst) return
        dst.elements.clear()
        dst.left = src.left.copy()
        dst.right = src.right.copy()
        dst.ownSens = true
        src.elements.forEach { e ->
            dst.elements.add(Element.fromJson(e.toJson()).also { it.id = System.nanoTime() + dst.elements.size })
        }
        ProfileStore.save()
        wm?.let { editor?.dismiss(it) }
        editor = null
        openEditor()
        showPill(tr("P${from + 1} nach P${dst.slot + 1} kopiert", "Copied P${from + 1} to P${dst.slot + 1}"))
    }

    private fun closeEditor() {
        wm?.let { editor?.dismiss(it) }
        editor = null
        ProfileStore.save()
        updateFab()
        applyKeyboard()
        updateDual()
    }

    // ================= Tasten =================

    /** Von der Bedienungshilfe. true = Taste verbraucht (Key Mapper bekommt sie nicht). */
    fun onKeyEvent(event: KeyEvent): Boolean {
        if (!started) return false
        // Androids Freigabe-Fenster ist offen: Tasten gehen dorthin (Steuerkreuz wählt, A bestätigt, B bricht ab)
        if (DualTouch.asking) return false
        val pad = Keys.isGamepad(event)
        if ((pad || MenuKey.wants(event)) && menuKey(event.keyCode, event.action == KeyEvent.ACTION_DOWN, event.repeatCount)) return true
        if (Keys.isShot(event) && onShotKey(event)) return true
        if (!pad) return false
        val down = event.action == KeyEvent.ACTION_DOWN
        if (down && event.repeatCount == 0) {
            Diag.keys++
            Diag.lastKey = Keys.name(event.keyCode)
            Diag.lastKeyUsed = profile?.let { isMapped(it, event.keyCode) } == true
        }
        val menu = qam
        if (menu != null) {
            if (event.keyCode == KeyEvent.KEYCODE_BUTTON_MODE) {
                onHomeKey(down, event.repeatCount)
            } else {
                menu.onKey(event.keyCode, down, event.repeatCount)
            }
            return true
        }
        // Controller-Tastatur offen: alle Tasten außer Home gehen an sie
        PadKeyboard.shown?.let { if (event.keyCode != KeyEvent.KEYCODE_BUTTON_MODE) return it.onPad(event) }
        val ed = editor
        if (ed != null && ed.learning) {
            if (down && event.repeatCount == 0) ed.onLearn(event.keyCode)
            return true
        }
        // Home-Taste am Controller: kurz = Mapping-Menü (im Spiel), halten = PadDeck öffnen.
        // Wer sie im Profil selbst belegt, bekommt seine Belegung.
        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_MODE) {
            val p = profile
            if (ed != null || p == null || !isMapped(p, event.keyCode)) {
                onHomeKey(down, event.repeatCount)
                return true
            }
        }
        if (ed != null) return false
        if (down && event.repeatCount == 0) dualPass(false)
        return handleKey(event.keyCode, down)
    }

    /**
     * Screenshot-Taste am Controller: im Spiel und im Menü selbst aufnehmen, damit das Bild unter
     * „Medien“ landet. In anderen Apps macht Android wie gewohnt den normalen Screenshot.
     */
    private fun onShotKey(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        if (down && event.repeatCount == 0) {
            Diag.keys++
            Diag.lastKey = Keys.name(event.keyCode)
            shotKey = Media.supported() && (inGame() || PadHomeVisible.now) && profile?.let { isMapped(it, event.keyCode) } != true
            if (shotKey) screenshot(60L)
        }
        return shotKey
    }

    private var shotKey = false

    // ---- Eigene Menü-Taste oder -Kombi (Einstellung „Menü-Taste“) ----

    private val menuHeld = HashSet<Int>()

    /** Druck schon verbraucht: auch Wiederholen und Loslassen schlucken */
    private val menuEaten = HashSet<Int>()

    /** In der App: erste Tasten einer Kombi, die noch auf die übrigen warten */
    private val menuWaiting = LinkedHashSet<Int>()
    private val menuFlush = Runnable { flushMenuKeys() }
    private var menuAt = 0L

    /** Es wurde doch keine Kombi: die Tasten nachreichen */
    private fun flushMenuKeys() {
        handler.removeCallbacks(menuFlush)
        val l = menuWaiting.toList()
        menuWaiting.clear()
        if (PadHomeVisible.now) l.forEach { InputMode.press(it) }
    }

    /** true = Taste gehört zur Menü-Taste und ist verbraucht */
    fun menuKey(code: Int, down: Boolean, repeat: Int): Boolean {
        if (MenuKey.learning) {
            MenuKey.onLearn(code, down, repeat)
            return true
        }
        val ks = MenuKey.keys
        if (code in menuEaten) {
            if (down && repeat == 0) {
                menuEaten.remove(code)
            } else {
                if (!down) {
                    menuEaten.remove(code)
                    menuHeld.remove(code)
                }
                return true
            }
        }
        if (code !in ks) return false
        if (!down) {
            menuHeld.remove(code)
            if (code !in menuWaiting) return false
            flushMenuKeys()
            return true
        }
        if (repeat > 0) return code in menuWaiting
        val here = PadHomeVisible.now || inGame() || qam != null || editor != null
        if (!here || PadKeyboard.shown != null || editor?.learning == true) return false
        menuHeld += code
        // Im offenen Schnellmenü bedienen die Tasten das Menü; schließen geht dort mit B, Home oder einer Einzeltaste
        if (qam != null && ks.size > 1) return false
        if (menuHeld.containsAll(ks)) {
            handler.removeCallbacks(menuFlush)
            menuEaten += menuWaiting
            menuEaten += code
            menuWaiting.clear()
            // Manche Controller melden L2/R2 doppelt (Taste und Achse)
            val now = SystemClock.uptimeMillis()
            if (now - menuAt > 300) {
                menuAt = now
                toggleMenu()
            }
            return true
        }
        if (PadHomeVisible.now && editor == null) {
            // In der App kurz warten, sonst löst z. B. das A von „A + X“ sofort etwas aus
            menuWaiting += code
            handler.removeCallbacks(menuFlush)
            handler.postDelayed(menuFlush, 150)
            return true
        }
        return false
    }

    private fun toggleMenu() {
        when {
            qam != null -> closeQuickMenu()
            editor != null -> closeEditor()
            PadHomeVisible.now -> PadHomeBus.home.intValue++
            inGame() -> openQuickMenu()
        }
    }

    private fun onHomeKey(down: Boolean, repeat: Int) {
        if (down) {
            if (repeat == 0) {
                homeLongFired = false
                handler.removeCallbacks(homeLong)
                handler.postDelayed(homeLong, 500)
            }
            return
        }
        handler.removeCallbacks(homeLong)
        if (homeLongFired) return
        when {
            qam != null -> closeQuickMenu()
            editor != null -> closeEditor()
            // In PadDeck selbst: Kontrollzentrum (wie die PS-Taste auf der PS5)
            PadHomeVisible.now -> PadHomeBus.home.intValue++
            currentPkg != null && (currentIsGame || profile != null) -> openQuickMenu()
            else -> openHome()
        }
    }

    // ================= Schnellmenü =================

    private fun openQuickMenu(touch: Boolean = false) {
        val w = wm ?: return
        if (qam != null) return
        setMouse(false)
        releaseAll()
        SoundFx.init(ctx)
        Haptics.init(ctx)
        val m = QuickMenu(this, touch) { closeQuickMenu() }
        try {
            m.show(w)
            qam = m
            navX = 0
            navY = 0
            SoundFx.confirm()
        } catch (_: Exception) {
        }
        applyStickSource()
    }

    private fun closeQuickMenu() {
        val m = qam ?: return
        qam = null
        wm?.let { m.dismiss(it) }
        applyStickSource()
    }

    fun activeSlot(): Int = currentPkg?.let { ProfileStore.activeSlot(it) } ?: 0

    /** Profil (Platz 0..4) direkt wechseln, ohne Editor */
    fun setSlot(slot: Int) {
        val pkg = currentPkg ?: return
        if (slot == ProfileStore.activeSlot(pkg)) return
        ProfileStore.setActive(pkg, slot)
        ProfileStore.save()
        releaseAll()
        profile = ProfileStore.forPackage(pkg)
        updateFab()
        applyKeyboard()
        updateDual()
        val used = profile?.elements?.isNotEmpty() == true
        showPill("P${slot + 1}  ·  " + if (used) tr("Profil geladen", "profile loaded") else tr("leer – über Mapping einrichten", "empty – set up via mapping"))
    }

    fun openMappingEditor() {
        if (currentPkg != null && editor == null) openEditor()
    }

    fun goHome() = openHome()

    fun currentGame(): String? = currentPkg

    /** Schnell wechseln: anderes Spiel direkt starten */
    fun launchGame(pkg: String) {
        releaseAll()
        if (DualTouch.launch(ctx, pkg)) return
        try {
            val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            ctx.startActivity(i)
            expectGame(pkg)
        } catch (_: Exception) {
        }
    }

    fun sessionMs(): Long? = if (sessionPkg != null) SystemClock.elapsedRealtime() - sessionStart else null

    // ================= Leistungs-Overlay =================

    fun hudOn(): Boolean = GameLibrary.hudEnabled(ctx)

    fun setHud(on: Boolean) {
        GameLibrary.setHud(ctx, on)
        updateHud()
    }

    // ---- Helligkeit im Spiel (unsichtbares 1-Pixel-Fenster mit eigener Bildschirmhelligkeit) ----
    private var brightView: View? = null

    /** -1 = automatisch (System), sonst 10..100 % */
    fun brightness(): Int = ctx.getSharedPreferences("library", Context.MODE_PRIVATE).getInt("gameBright", -1)

    fun setBrightness(v: Int) {
        ctx.getSharedPreferences("library", Context.MODE_PRIVATE).edit().putInt("gameBright", v).apply()
        updateBright()
    }

    private fun updateBright() {
        val v = brightness()
        val show = started && v >= 0 && playingPkg() != null && screenOn
        if (!show) {
            removeBright()
            return
        }
        val w = wm ?: return
        val cur = brightView
        if (cur == null) {
            val nv = View(ctx)
            val lp = overlayLp(1, 1)
            lp.gravity = Gravity.TOP or Gravity.START
            lp.screenBrightness = v / 100f
            try {
                w.addView(nv, lp)
                brightView = nv
            } catch (_: Exception) {
            }
        } else {
            val lp = cur.layoutParams as? WindowManager.LayoutParams ?: return
            if (lp.screenBrightness != v / 100f) {
                lp.screenBrightness = v / 100f
                try {
                    w.updateViewLayout(cur, lp)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun removeBright() {
        val v = brightView ?: return
        brightView = null
        try {
            wm?.removeView(v)
        } catch (_: Exception) {
        }
    }

    private var livePill: TextView? = null

    fun notice(text: String) {
        if (started) showPill(text, true)
    }

    /** Startfenster für den Twitch-Stream über dem Spiel */
    fun goLive() {
        val pkg = currentPkg ?: return
        releaseAll()
        try {
            ctx.startActivity(
                Intent(ctx, LiveActivity::class.java).putExtra("pkg", pkg)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            )
        } catch (_: Exception) {
        }
    }

    /** Titel ändern, während der Stream läuft */
    fun editStreamTitle() {
        releaseAll()
        try {
            ctx.startActivity(
                Intent(ctx, LiveActivity::class.java).putExtra("pkg", currentPkg.orEmpty()).putExtra("title", true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            )
        } catch (_: Exception) {
        }
    }

    /** Vor dem Tippen sicherstellen, dass nicht noch die stumme Spiel-Tastatur aktiv ist */
    fun keyboardForTyping() {
        if (Build.VERSION.SDK_INT < 30) return
        KeyboardSwitch.apply(svc)
        try {
            val cur = Settings.Secure.getString(svc.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            if (!isOurIme(cur)) return
            val normal = ctx.getSharedPreferences("padmapper_ime", Context.MODE_PRIVATE).getString("normal", null)
                ?: svc.getSystemService(InputMethodManager::class.java)
                    ?.enabledInputMethodList?.firstOrNull { it.packageName != svc.packageName }?.id
            if (normal != null) svc.softKeyboardController.switchToInputMethod(normal)
        } catch (_: Exception) {
        }
    }

    /** Immer sichtbar, solange gestreamt wird – auch außerhalb des Spiels */
    private fun updateLive(show: Boolean) {
        val w = wm ?: return
        val cur = livePill
        if (!show) {
            livePill = null
            if (cur != null) {
                try {
                    w.removeView(cur)
                } catch (_: Exception) {
                }
            }
            return
        }
        val v = cur ?: TextView(ctx).apply {
            textSize = 11f
            setTextColor(Color.WHITE)
            setPadding(dp(10), dp(4), dp(10), dp(4))
        }.also { nv ->
            val lp = overlayLp(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT)
            lp.gravity = Gravity.TOP or Gravity.START
            lp.x = dp(44)
            lp.y = dp(4)
            try {
                w.addView(nv, lp)
            } catch (_: Exception) {
                return
            }
            livePill = nv
        }
        v.background = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            setColor(if (Live.test) 0xCC555B66.toInt() else 0xCCD0213A.toInt())
        }
        v.text = Live.pill(LivePrefs.flag(ctx, LivePrefs.PILL))
    }

    /** Twitch-Fenster nur im Spiel; nicht, während man selbst streamt (sonst würde man es mit übertragen) */
    fun inGameNow() = started && playingPkg() != null && screenOn

    fun updatePip() {
        TwitchPip.update(svc, wm, started && playingPkg() != null && screenOn && !Live.on, screenW, screenH) { w, h -> overlayLp(w, h) }
    }

    private fun updateHud() {
        updateLive(started && Live.on)
        updatePip()
        if (Live.on) Live.updateVideo(ctx, inGameNow())
        if (clean() != fabHidden) updateFab()
        updateBright()
        GameMode.update(ctx, wm, started && playingPkg() != null && screenOn) { overlayLp(1, 1) }
        val show = started && hudOn() && playingPkg() != null && screenOn && !clean()
        if (!show) {
            removeHud()
            return
        }
        val w = wm ?: return
        var v = hud
        if (v == null) {
            val nv = TextView(ctx).apply {
                textSize = 11f
                setTextColor(Color.WHITE)
                setShadowLayer(3f, 0f, 1f, Color.BLACK)
                setPadding(dp(10), dp(4), dp(10), dp(4))
                background = GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat()
                    setColor(0x99000000.toInt())
                }
            }
            val lp = overlayLp(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT)
            lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            lp.y = dp(4)
            try {
                w.addView(nv, lp)
            } catch (_: Exception) {
                return
            }
            hud = nv
            v = nv
        }
        if (statusTicks % 3 == 0) DeviceStatus.refreshPing()
        v.text = hudText()
    }

    private fun hudText(): String {
        val parts = mutableListOf<String>()
        DeviceStatus.battery(ctx)?.let { b ->
            var t = "🔋 ${b.percent}%" + if (b.charging) " ⚡" else ""
            playingPkg()?.let { BatteryModel.text(ctx, it) }?.let { t += " ($it)" }
            parts += t
            parts += "${b.tempC.roundToInt()}°C " + DeviceStatus.thermalText(DeviceStatus.thermal(ctx))
        }
        parts += (DeviceStatus.network(ctx) + "  " + DeviceStatus.pingText()).trim()
        parts += java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date())
        sessionMs()?.let { parts += "⏱ " + DeviceStatus.duration(it) }
        return parts.joinToString("   ·   ")
    }

    private fun removeHud() {
        hud?.let { v ->
            try {
                wm?.removeView(v)
            } catch (_: Exception) {
            }
        }
        hud = null
    }

    /** Hinweis bei wenig Akku (15 %) und wenn das Handy zu heiß wird – nur im Spiel */
    private fun checkWarnings() {
        val b = DeviceStatus.battery(ctx) ?: return
        if (b.charging || b.percent > 20) warnedLow = false
        if (playingPkg() == null || !screenOn) return
        if (!b.charging && b.percent <= 15 && !warnedLow) {
            warnedLow = true
            showPill(tr("🔋 Akku ${b.percent} % – bald laden", "🔋 Battery ${b.percent} % – charge soon"))
        }
        val th = DeviceStatus.thermal(ctx)
        if (th <= 1) warnedHot = false
        if (th >= 3 && !warnedHot) {
            warnedHot = true
            showPill(tr("🌡 Handy ist heiß – Leistung wird gedrosselt", "🌡 Phone is hot – performance is throttled"))
        }
    }

    private fun openHome() {
        setMouse(false)
        releaseAll()
        try {
            ctx.startActivity(
                Intent(ctx, PadHomeActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
            )
        } catch (_: Exception) {
        }
    }

    private fun hasDpadJoystick(p: Profile) =
        p.elements.any { it.type == ElemType.JOYSTICK && it.src == StickSrc.DPAD }

    private fun isMapped(p: Profile, code: Int): Boolean =
        code == p.left.aimKey || code == p.right.aimKey ||
            p.elements.any { it.type == ElemType.BUTTON && (it.key == code || it.key2 == code) } ||
            (code in Keys.DPADS && hasDpadJoystick(p))

    /** Taste gedrückt/losgelassen. true = Taste wurde von uns verwendet (Spiel bekommt sie nicht). */
    private fun handleKey(code: Int, down: Boolean): Boolean {
        val p = profile
        if (p == null && !inGame()) return false
        if (!mappingOn || editor != null || code == 0) return false
        // L3 + R3 gleichzeitig = Maus an/aus
        if (code == KeyEvent.KEYCODE_BUTTON_THUMBL || code == KeyEvent.KEYCODE_BUTTON_THUMBR) {
            // Gehaltene Tasten melden sich wiederholt – nur der echte Druck zählt,
            // sonst schaltet die Maus beim Halten mehrmals an und aus
            val was = if (code == KeyEvent.KEYCODE_BUTTON_THUMBL) thumbL else thumbR
            if (code == KeyEvent.KEYCODE_BUTTON_THUMBL) thumbL = down else thumbR = down
            if (down && !was && thumbL && thumbR) {
                swallowThumbs = true
                val now = SystemClock.uptimeMillis()
                if (now - lastMouseToggle > 500) {
                    lastMouseToggle = now
                    toggleMouse()
                }
                return true
            }
            if (swallowThumbs) {
                if (!thumbL && !thumbR) swallowThumbs = false
                return true
            }
        }
        if (mouseOn) return mouseKey(code, down)
        if (p == null || !isMapped(p, code)) {
            // Spiel kann mit der Taste nichts anfangen (z. B. grüner Fokus-Rahmen bei Unreal-Spielen)
            // Mit Belegung bekommt das Spiel deshalb nur, was belegt ist; ohne Belegung alles unverändert.
            return p != null && p.elements.isNotEmpty() && isPadKey(code)
        }
        val was = code in pressed
        if (down == was) return true
        if (down) pressed.add(code) else pressed.remove(code)

        if (code in Keys.DPADS && hasDpadJoystick(p)) {
            var x = 0f
            var y = 0f
            if (KeyEvent.KEYCODE_DPAD_LEFT in pressed) x -= 1f
            if (KeyEvent.KEYCODE_DPAD_RIGHT in pressed) x += 1f
            if (KeyEvent.KEYCODE_DPAD_UP in pressed) y -= 1f
            if (KeyEvent.KEYCODE_DPAD_DOWN in pressed) y += 1f
            if (x != 0f && y != 0f) {
                x *= 0.7071f; y *= 0.7071f
            }
            dpx = x; dpy = y
            ensureTick()
        }
        // Kombis (z. B. LT+RT): aktiv, solange beide Tasten gehalten werden
        for (c in p.elements) {
            if (!c.isCombo || (c.key != code && c.key2 != code)) continue
            val both = c.key in pressed && c.key2 in pressed
            if (both && comboActive.add(c.id)) {
                pressButton(c)
            } else if (!both && comboActive.remove(c.id)) {
                releaseButton(c)
            }
        }
        val btns = p.elements.filter { it.type == ElemType.BUTTON && it.key == code && it.key2 == 0 }
        if (btns.isNotEmpty()) {
            // Liegt auf der Taste etwas mit "halten", warten die normalen Knöpfe automatisch
            // bis zum Loslassen (kurzer Druck) – sonst lösen sie sofort aus.
            val timed = btns.any { it.press == PressType.LONG }
            if (down) {
                fireGroup(p, code, PressType.ANY, true)
                if (timed) {
                    val ms = LONG_MS
                    val r = Runnable {
                        longTimers.remove(code)
                        longFired.add(code)
                        fireGroup(p, code, PressType.LONG, true)
                    }
                    longTimers.put(code, r)?.let { handler.removeCallbacks(it) }
                    handler.postDelayed(r, ms.toLong())
                }
            } else {
                fireGroup(p, code, PressType.ANY, false)
                if (timed) {
                    longTimers.remove(code)?.let { handler.removeCallbacks(it) }
                    if (longFired.remove(code)) {
                        fireGroup(p, code, PressType.LONG, false)
                    } else {
                        fireGroup(p, code, PressType.SHORT, true)
                        handler.postDelayed({ fireGroup(p, code, PressType.SHORT, false) }, 60)
                    }
                }
            }
        }
        if (code == p.left.aimKey || code == p.right.aimKey) ensureTick()
        return true
    }

    /** Löst alle Tasten einer Gruppe aus; bei einer Reihenfolge nur den nächsten Punkt. */
    private fun fireGroup(p: Profile, code: Int, kind: PressType, down: Boolean) {
        val same = p.elements.filter { it.type == ElemType.BUTTON && it.key == code && it.key2 == 0 }
        val hasLong = same.any { it.press == PressType.LONG }
        // Wirksame Art: halten bleibt halten; normal wird automatisch "kurz", wenn es auf der Taste ein Halten gibt
        fun eff(e: Element) = when {
            e.press == PressType.LONG -> PressType.LONG
            hasLong -> PressType.SHORT
            else -> PressType.ANY
        }
        val els = same.filter { eff(it) == kind }
        if (els.isEmpty()) return
        val k = "$code:$kind"
        for (e in els) {
            if (e.seq != 0) continue
            if (down) pressButton(e) else releaseButton(e)
        }
        val seqs = els.filter { it.seq > 0 }.sortedBy { it.seq }
        if (seqs.isEmpty()) return
        if (down) {
            val i = (seqCounter[k] ?: 0) % seqs.size
            seqCounter[k] = i + 1
            activeSeq.put(k, seqs[i])?.let { releaseButton(it) }
            pressButton(seqs[i])
        } else {
            activeSeq.remove(k)?.let { releaseButton(it) }
        }
    }

    private fun pressButton(el: Element) {
        val x = el.x * screenW
        val y = el.y * screenH
        when (el.mode) {
            BtnMode.HOLD -> {
                btnFingers.remove(el.id)?.let { engine.up(it) }
                btnFingers[el.id] = engine.down(x, y)
            }
            BtnMode.TAP -> {
                val f = engine.down(x, y)
                handler.postDelayed({ engine.up(f) }, 50)
            }
            BtnMode.TURBO -> {
                val period = (1000f / el.turboHz.coerceIn(1f, 25f)).toLong()
                val r = object : Runnable {
                    override fun run() {
                        val f = engine.down(x, y)
                        handler.postDelayed({ engine.up(f) }, period / 2)
                        handler.postDelayed(this, period)
                    }
                }
                turbo.put(el.id, r)?.let { handler.removeCallbacks(it) }
                r.run()
            }
            BtnMode.MOBA -> {
                mobas.remove(el.id)?.let { engine.up(it.finger) }
                mobas[el.id] = MobaState(el, engine.down(x, y))
                ensureTick()
            }
        }
    }

    private fun releaseButton(el: Element) {
        btnFingers.remove(el.id)?.let { engine.up(it) }
        mobas.remove(el.id)?.let { engine.up(it.finger) } // MOBA: loslassen = Skill auslösen
        turbo.remove(el.id)?.let { handler.removeCallbacks(it) }
    }

    /** Virtuelle Taste (Trigger-Achse, Steuerkreuz-Achse, Stick-Richtung). */
    private fun vkey(code: Int, down: Boolean) {
        val ed = editor
        if (ed != null) {
            if (ed.learning && down) ed.onLearn(code)
            return
        }
        if (menuKey(code, down, 0)) return
        handleKey(code, down)
    }

    // ================= Sticks (von der Gamepad-Tastatur) =================

    /** Stick-Bewegung von Key Mappers Tastatur. true = verbraucht. */
    fun onMotion(e: MotionEvent): Boolean {
        if (!started || DualTouch.asking) return false
        qam?.let { m ->
            qamNav(m, e)
            return true
        }
        PadKeyboard.shown?.let { return it.onStick(e) }
        Diag.imeMotions++
        editor?.onStickSignal()

        val ed = editor
        val learning = ed?.learning == true
        val p = profile
        if (!learning && !mouseOn && (p == null || !mappingOn || ed != null)) return false

        val dev = e.device
        val zRange = dev?.getMotionRange(MotionEvent.AXIS_Z, e.source)
        val hasZ = dev == null || (zRange != null && zRange.min < -0.5f)
        if (!calibrated) {
            calibrated = true
            badL = abs(e.getAxisValue(MotionEvent.AXIS_X)) > 0.5f || abs(e.getAxisValue(MotionEvent.AXIS_Y)) > 0.5f
            badZ = abs(e.getAxisValue(MotionEvent.AXIS_Z)) > 0.5f || abs(e.getAxisValue(MotionEvent.AXIS_RZ)) > 0.5f
            badR = abs(e.getAxisValue(MotionEvent.AXIS_RX)) > 0.5f || abs(e.getAxisValue(MotionEvent.AXIS_RY)) > 0.5f
        }
        if (badL) {
            lx = 0f; ly = 0f
        } else {
            lx = e.getAxisValue(MotionEvent.AXIS_X)
            ly = e.getAxisValue(MotionEvent.AXIS_Y)
        }
        val useZ = hasZ && !badZ
        if ((useZ && badZ) || (!useZ && badR)) {
            rx = 0f; ry = 0f
        } else {
            rx = e.getAxisValue(if (useZ) MotionEvent.AXIS_Z else MotionEvent.AXIS_RX)
            ry = e.getAxisValue(if (useZ) MotionEvent.AXIS_RZ else MotionEvent.AXIS_RY)
        }

        val lt = maxOf(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE))
        val rt = maxOf(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS))
        ltDown = edge(ltDown, lt, KeyEvent.KEYCODE_BUTTON_L2)
        rtDown = edge(rtDown, rt, KeyEvent.KEYCODE_BUTTON_R2)

        val hx = e.getAxisValue(MotionEvent.AXIS_HAT_X).roundToInt()
        val hy = e.getAxisValue(MotionEvent.AXIS_HAT_Y).roundToInt()
        if (hx != hatX) {
            if (hatX < 0) vkey(KeyEvent.KEYCODE_DPAD_LEFT, false)
            if (hatX > 0) vkey(KeyEvent.KEYCODE_DPAD_RIGHT, false)
            if (hx < 0) vkey(KeyEvent.KEYCODE_DPAD_LEFT, true)
            if (hx > 0) vkey(KeyEvent.KEYCODE_DPAD_RIGHT, true)
            hatX = hx
        }
        if (hy != hatY) {
            if (hatY < 0) vkey(KeyEvent.KEYCODE_DPAD_UP, false)
            if (hatY > 0) vkey(KeyEvent.KEYCODE_DPAD_DOWN, false)
            if (hy < 0) vkey(KeyEvent.KEYCODE_DPAD_UP, true)
            if (hy > 0) vkey(KeyEvent.KEYCODE_DPAD_DOWN, true)
            hatY = hy
        }

        // Stick neu ausgelenkt: wieder im Spiel, Finger ab jetzt wieder über die Kopie
        val push = maxOf(maxOf(abs(lx), abs(ly)), maxOf(abs(rx), abs(ry)))
        if (push > 0.35f && dualRest) dualPass(false)
        if (push > 0.35f) dualRest = false else if (push < 0.2f) dualRest = true

        stickDir(0, -ly, Keys.LS_UP)
        stickDir(1, ly, Keys.LS_DOWN)
        stickDir(2, -lx, Keys.LS_LEFT)
        stickDir(3, lx, Keys.LS_RIGHT)
        stickDir(4, -ry, Keys.RS_UP)
        stickDir(5, ry, Keys.RS_DOWN)
        stickDir(6, -rx, Keys.RS_LEFT)
        stickDir(7, rx, Keys.RS_RIGHT)

        if (!learning) ensureTick()
        return true
    }

    /** -1/0/1 für hoch/runter und links/rechts (Steuerkreuz oder linker Stick) */
    private var navY = 0
    private var navX = 0

    private fun qamNav(m: QuickMenu, e: MotionEvent) {
        val hy = e.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val hx = e.getAxisValue(MotionEvent.AXIS_HAT_X)
        val sy = e.getAxisValue(MotionEvent.AXIS_Y)
        val sx = e.getAxisValue(MotionEvent.AXIS_X)
        fun dir(hat: Float, stick: Float, prev: Int): Int = when {
            hat < -0.5f || stick < -(if (prev == -1) 0.4f else 0.65f) -> -1
            hat > 0.5f || stick > (if (prev == 1) 0.4f else 0.65f) -> 1
            else -> 0
        }
        val ny = dir(hy, sy, navY)
        val nx = dir(hx, sx, navX)
        if (ny != navY) {
            navY = ny
            if (ny < 0) m.onKey(KeyEvent.KEYCODE_DPAD_UP, true, 0)
            if (ny > 0) m.onKey(KeyEvent.KEYCODE_DPAD_DOWN, true, 0)
        }
        if (nx != navX) {
            navX = nx
            if (nx < 0) m.onKey(KeyEvent.KEYCODE_DPAD_LEFT, true, 0)
            if (nx > 0) m.onKey(KeyEvent.KEYCODE_DPAD_RIGHT, true, 0)
        }
    }

    private fun edge(state: Boolean, v: Float, code: Int): Boolean {
        val now = if (state) v > 0.3f else v > 0.6f
        if (now != state) vkey(code, now)
        return now
    }

    private fun stickDir(i: Int, v: Float, code: Int) {
        val now = if (stickDirs[i]) v > 0.45f else v > 0.7f
        if (now != stickDirs[i]) {
            stickDirs[i] = now
            vkey(code, now)
        }
    }

    private fun ensureTick() {
        if (ticking) return
        ticking = true
        lastTick = SystemClock.uptimeMillis()
        handler.post(tickRunnable)
    }

    private fun tick() {
        val p0 = profile
        if ((p0 == null && !mouseOn) || !mappingOn || editor != null) {
            ticking = false
            return
        }
        val now = SystemClock.uptimeMillis()
        val dt = (now - lastTick).coerceIn(1L, 50L) / 1000f
        lastTick = now
        lHold = if (hypot(lx, ly) > 0.9f) lHold + dt else 0f
        rHold = if (hypot(rx, ry) > 0.9f) rHold + dt else 0f

        if (mouseOn) {
            if (mouseTick(dt)) handler.postDelayed(tickRunnable, 16) else ticking = false
            return
        }
        val p = p0 ?: run {
            ticking = false
            return
        }

        var active = false
        // MOBA: Finger vom Skill-Punkt in Stick-Richtung ziehen
        val aimSrcs = HashSet<StickSrc>()
        for (m in mobas.values) {
            aimSrcs.add(m.el.aimSrc)
            val v = when (m.el.aimSrc) {
                StickSrc.LEFT -> CtrlSettings.left.shape(lx, ly)
                StickSrc.RIGHT -> CtrlSettings.right.shape(rx, ry)
                StickSrc.DPAD -> floatArrayOf(dpx, dpy)
            }
            val r = m.el.aimR * minOf(screenW, screenH)
            engine.move(m.finger, m.el.x * screenW + v[0] * r, m.el.y * screenH + v[1] * r)
            active = true
        }
        for (el in p.elements) {
            if (el.type != ElemType.BUTTON && el.src in aimSrcs) {
                // Stick zielt gerade mit einem Skill -> Joystick/Kamera dieses Sticks ruhen lassen
                joyFingers.remove(el.id)?.let { engine.up(it) }
                cams.remove(el.id)?.let { engine.up(it.finger) }
                continue
            }
            when (el.type) {
                ElemType.JOYSTICK -> if (joystick(el, p)) active = true
                ElemType.CAMERA -> if (camera(el, p, dt)) active = true
                ElemType.BUTTON -> {}
            }
        }
        if (active) handler.postDelayed(tickRunnable, 16) else ticking = false
    }

    private fun input(el: Element, p: Profile): FloatArray = when (el.src) {
        StickSrc.LEFT -> CtrlSettings.left.shape(lx, ly)
        StickSrc.RIGHT -> CtrlSettings.right.shape(rx, ry)
        StickSrc.DPAD -> floatArrayOf(dpx, dpy)
    }

    /** Sensi und Zielhilfe: pro Profil (Spiel). Deadzone und Kurve kommen weiter aus CtrlSettings (für alle Spiele). */
    private fun settingsFor(el: Element, p: Profile) =
        if (el.type == ElemType.CAMERA || el.src == StickSrc.RIGHT) p.right else p.left

    private fun multiplier(s: StickSettings, hold: Float): Float {
        var m = 1f
        if (s.accel) m *= 1f + (s.accelMax - 1f) * (hold / s.accelTime.coerceAtLeast(0.05f)).coerceAtMost(1f)
        return m
    }

    /** Zielen-Taste gedrückt? Dann gilt die eigene Sensi beim Zielen (X und Y getrennt). */
    private fun aiming(s: StickSettings) = s.aimKey != 0 && s.aimKey in pressed

    /** Joystick-Modus: Finger sitzt in der Mitte und wird in Stick-Richtung gezogen. */
    private fun joystick(el: Element, p: Profile): Boolean {
        val v = input(el, p)
        val s = settingsFor(el, p)
        var dx = v[0]
        var dy = v[1]
        if (el.src != StickSrc.DPAD) {
            dx *= s.sensX; dy *= s.sensY
        }
        val len = hypot(dx, dy)
        if (len < 0.001f) {
            joyFingers.remove(el.id)?.let { engine.up(it) }
            return false
        }
        if (len > 1f) {
            dx /= len; dy /= len
        }
        val cx = el.x * screenW
        val cy = el.y * screenH
        val r = el.size * minOf(screenW, screenH)
        val tx = cx + dx * r
        val ty = cy + dy * r
        val f = joyFingers[el.id]
        if (f == null) {
            val nf = engine.down(cx, cy, restartAtHome = true)
            engine.move(nf, tx, ty)
            joyFingers[el.id] = nf
        } else {
            engine.move(f, tx, ty)
        }
        return true
    }

    /** Kamera-Modus: Finger wischt im Bereich, am Rand wird unbemerkt neu angesetzt. */
    private fun camera(el: Element, p: Profile, dt: Float): Boolean {
        val v = input(el, p)
        val s = settingsFor(el, p)
        val hold = if (el.src == StickSrc.RIGHT) rHold else lHold
        val st = cams[el.id]
        val mag = hypot(v[0], v[1])
        if (mag < 0.001f) {
            if (st == null) return false
            st.idle += dt
            if (st.idle > 0.15f) {
                engine.up(st.finger)
                cams.remove(el.id)
                return false
            }
            return true
        }
        val cx = el.x * screenW
        val cy = el.y * screenH
        val hw = el.w * screenW / 2f
        val hh = el.h * screenH / 2f
        // Wisch-Grenzen: eigener Bereich oder (fast) ganzer Bildschirm
        val margin = 0.02f * minOf(screenW, screenH)
        val minX = if (el.camFull) margin else cx - hw
        val maxX = if (el.camFull) screenW - margin else cx + hw
        val minY = if (el.camFull) margin else cy - hh
        val maxY = if (el.camFull) screenH - margin else cy + hh
        if (st == null) {
            val (lx0, ly0) = camLanding(el, p, v[0])
            cams[el.id] = CamState(engine.down(lx0, ly0, soft = true), lx0, ly0)
            return true
        }
        st.idle = 0f
        val speed = 1200f * s.speed * multiplier(s, hold) * (minOf(screenW, screenH) / 1080f)
        val aim = aiming(s)
        val dx = v[0] * s.sensX * (if (aim) s.aimSens else 1f) * speed * dt
        val dy = v[1] * s.sensY * (if (aim) s.aimSensY else 1f) * speed * dt
        val nx = st.x + dx
        val ny = st.y + dy
        if (nx < minX || nx > maxX || ny < minY || ny > maxY) {
            // Rand erreicht: abheben, neu aufsetzen und die Bewegung im selben Zug fortsetzen
            // (alles in einer Nachricht – so geht kein Bild verloren)
            engine.up(st.finger)
            val (lx1, ly1) = camLanding(el, p, v[0])
            val nf = engine.down(lx1, ly1, soft = true)
            val tx = (lx1 + dx).coerceIn(minX, maxX)
            val ty = (ly1 + dy).coerceIn(minY, maxY)
            engine.move(nf, tx, ty)
            cams[el.id] = CamState(nf, tx, ty)
        } else {
            st.x = nx
            st.y = ny
            engine.move(st.finger, nx, ny)
        }
        return true
    }

    /**
     * Nur zwei feste Aufsetz-Stellen (links/rechts, entgegen der Drehung): Jede neue Stelle kostet eine von
     * Androids 10 Finger-Nummern. Sind sie knapp, lieber die schon benutzte Seite nehmen.
     */
    private fun camLanding(el: Element, p: Profile, vx: Float): Pair<Float, Float> {
        val dir = if (vx >= 0f) 1f else -1f
        val best = landingPoint(el, p, dir, 0f)
        if (engine.cheap(best.first, best.second)) return best
        val other = landingPoint(el, p, -dir, 0f)
        return if (engine.known(other.first, other.second)) other else best
    }

    /**
     * Wo der Kamera-Finger aufsetzt: möglichst weit entgegen der Bewegungsrichtung im Bereich
     * (dann hat er den längsten Weg vor sich), aber nie auf oder neben einem Spiel-Knopf.
     */
    private fun landingPoint(el: Element, p: Profile, vx: Float, vy: Float): Pair<Float, Float> {
        val cx = el.x * screenW
        val cy = el.y * screenH
        val hw = el.w * screenW / 2f
        val hh = el.h * screenH / 2f
        val len = hypot(vx, vy)
        if (len < 0.05f) return Pair(cx, cy)
        val ux = vx / len
        val uy = vy / len
        val m = minOf(screenW, screenH).toFloat()
        val safe = 0.045f * m // Mindestabstand zu Knöpfen
        for (k in floatArrayOf(0.7f, 0.5f, 0.3f)) {
            val x = cx - ux * hw * k
            val y = cy - uy * hh * k
            val free = p.elements.none { b ->
                b.type == ElemType.BUTTON &&
                    hypot(x - b.x * screenW, y - b.y * screenH) < (if (b.isCombo) 0.02f * m else b.size * m / 2f) + safe
            }
            if (free) return Pair(x, y)
        }
        return Pair(cx, cy)
    }

    private fun releaseAll() {
        turbo.values.forEach { handler.removeCallbacks(it) }
        turbo.clear()
        longTimers.values.forEach { handler.removeCallbacks(it) }
        longTimers.clear()
        longFired.clear()
        activeSeq.clear()
        seqCounter.clear()
        mobas.clear()
        comboActive.clear()
        btnFingers.clear()
        joyFingers.clear()
        cams.clear()
        pressed.clear()
        lx = 0f; ly = 0f; rx = 0f; ry = 0f; dpx = 0f; dpy = 0f
        ltDown = false; rtDown = false; hatX = 0; hatY = 0
        calibrated = false
        stickDirs.fill(false)
        mouseFinger = null
        if (::engine.isInitialized) engine.releaseAll()
    }

    // ================= Touch und Controller gleichzeitig (siehe DualTouch) =================

    private var dualView: DualTouchView? = null
    private var dualLp: WindowManager.LayoutParams? = null

    /** Finger gerade direkt durchlassen (Tastatur, Benachrichtigungsleiste …) bis zur nächsten Controller-Eingabe */
    private var dualPassing = false
    private var dualNavBar = false
    private var dualRest = true

    /** Läuft (oder startet) die Kopie für das aktuelle Spiel? */
    fun dualRunning() = DualTouch.service?.let { it.full || it.pkg == currentPkg } == true

    fun toggleDual() {
        val pkg = currentPkg ?: return
        val s = DualTouch.service
        if (s != null) {
            DualTouch.asked = pkg
            s.end()
            return
        }
        if (Live.on) {
            notice(tr("Geht nicht, während du streamst", "Not possible while you're streaming"))
            return
        }
        if (!mapped()) {
            notice(tr("Erst eine Belegung für dieses Spiel anlegen", "Create a mapping for this game first"))
            return
        }
        releaseAll()
        DualTouch.startGame(ctx, pkg)
    }

    private fun mapped() = mappingOn && profile?.elements?.isNotEmpty() == true

    /** Beim Start eines Spiels mit Belegung einmal fragen (nur wenn der Schalter an ist) */
    private fun askDual() {
        val pkg = currentPkg ?: return
        if (!DualTouch.enabled(ctx, pkg) || DualTouch.asked == pkg || !mapped()) return
        handler.postDelayed({
            if (started && screenOn && currentPkg == pkg && DualTouch.asked != pkg && mapped() && editor == null && qam == null &&
                DualTouch.service == null && !PadHomeVisible.now
            ) {
                DualTouch.startGame(ctx, pkg)
            }
            // Spiele öffnen beim Start mehrere Fenster nacheinander; zu früh gefragt, verschwindet die Frage wieder
        }, 4000L)
    }

    /** Freigabe-Fenster geht auf oder zu */
    fun dualAsking() {
        if (!started) return
        if (DualTouch.asking) {
            setMouse(false)
            releaseAll()
        }
        updateFab()
        applyStickSource()
    }

    /** Weg der Berührungen an die aktuelle Lage anpassen */
    fun updateDual() {
        if (!started || !::engine.isInitialized) return
        val s = DualTouch.service
        val pkg = currentPkg
        val want = s != null && s.displayId != 0 && pkg != null && (s.full || s.pkg == pkg) && DualTouch.enabled(ctx, pkg) &&
            mapped() && editor == null && screenOn
        s?.idle(!want)
        if (want == (dualView != null)) return
        if (want) s?.let { dualOn(it) } else dualOff()
    }

    private fun dualOn(s: DualTouchService) {
        val w = wm ?: return
        releaseAll()
        val old = engine
        var good = 0
        var bad = 0
        var loops = 0
        val shownAt = SystemClock.uptimeMillis()
        val e = TouchEngine(svc, s.displayId)
        e.onResult = { ok ->
            if (ok) good++ else bad++
            if (good == 0 && bad == 6) {
                handler.post { s.fail(tr("Gleichzeitiger Touch geht auf diesem Gerät nicht", "Simultaneous touch doesn't work on this device")) }
            }
        }
        val v = DualTouchView(
            ctx,
            e,
            // Unsere eigenen Berührungen landen hier: ganzer Bildschirm statt Spiel gewählt
            onSimulated = {
                // Ganz am Anfang sind die Löcher noch nicht bei Android angekommen
                if (SystemClock.uptimeMillis() - shownAt > 1500L && ++loops == 3) {
                    handler.post {
                        if (s.full) {
                            DualTouch.appOnly(ctx)
                            s.fail(tr("Ein-Klick-Freigabe geht auf diesem Gerät nicht. Beim nächsten Mal bitte das Spiel auswählen", "One-tap sharing doesn't work on this device. Next time please choose the game"))
                        } else {
                            s.fail(DualTouch.wrongChoice)
                        }
                    }
                }
            },
            onNavBar = { shown ->
                if (dualNavBar != shown) {
                    dualNavBar = shown
                    handler.post { applyDualPass() }
                }
            },
        )
        val lp = overlayLp(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        lp.flags = lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        dualPassing = false
        dualNavBar = false
        try {
            w.addView(v, lp)
        } catch (_: Exception) {
            return
        }
        dualView = v
        dualLp = lp
        engine = e
        old.releaseAll()
        updateScreen()
        s.fit(screenW, screenH)
        // Der 🎮-Knopf muss über dem unsichtbaren Fenster liegen
        val f = fab
        val fl = fabLp
        if (f != null && fl != null) {
            try {
                w.removeViewImmediate(f)
                w.addView(f, fl)
            } catch (_: Exception) {
            }
        }
        showPill(tr("Touch und Controller gleichzeitig: an", "Touch and controller together: on"))
        handler.postDelayed({
            if (dualView === v && !s.full && s.visible == false) s.fail(tr("Es wurde eine andere App gewählt, bitte das Spiel wählen", "A different app was chosen, please choose the game"))
        }, 4000L)
    }

    private fun dualOff() {
        val v = dualView ?: return
        releaseAll()
        v.liftAll()
        dualView = null
        dualLp = null
        try {
            wm?.removeViewImmediate(v)
        } catch (_: Exception) {
        }
        engine = TouchEngine(svc)
        updateScreen()
    }

    private fun dualPass(on: Boolean) {
        if (dualView == null || dualPassing == on) return
        if (!on && PadKeyboard.shown != null) return
        dualPassing = on
        applyDualPass()
    }

    private fun applyDualPass() {
        val v = dualView ?: return
        val lp = dualLp ?: return
        val pass = dualPassing || dualNavBar
        val f = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        val flags = if (pass) lp.flags or f else lp.flags and f.inv()
        if (flags == lp.flags) return
        lp.flags = flags
        if (pass) v.liftAll()
        try {
            wm?.updateViewLayout(v, lp)
        } catch (_: Exception) {
        }
    }

    // ================= Mausmodus (L3 + R3) =================

    private fun toggleMouse() {
        setMouse(!mouseOn)
        showPill(
            if (mouseOn) {
                trk("Maus an  ·  A = klicken  ·  B = zurück  ·  L3+R3 = aus", "Mouse on  ·  A = click  ·  B = back  ·  L3+R3 = off")
            } else {
                tr("Maus aus", "Mouse off")
            },
        )
    }

    private fun setMouse(on: Boolean) {
        if (on == mouseOn) return
        if (on) {
            releaseAll()
            mouseOn = true
            if (mouseX <= 0f && mouseY <= 0f) {
                mouseX = screenW / 2f
                mouseY = screenH / 2f
            }
            mouseX = mouseX.coerceIn(0f, screenW - 1f)
            mouseY = mouseY.coerceIn(0f, screenH - 1f)
            showCursor()
            ensureTick()
        } else {
            mouseOn = false
            mouseFinger?.let { if (::engine.isInitialized) engine.up(it) }
            mouseFinger = null
            hideCursor()
        }
        if (started) applyKeyboard()
    }

    /** Tasten im Mausmodus: A = klicken / halten zum Ziehen, B = zurück. Alle anderen Tasten ruhen. */
    private fun mouseKey(code: Int, down: Boolean): Boolean {
        when (code) {
            KeyEvent.KEYCODE_BUTTON_A -> if (down) {
                if (mouseFinger == null) mouseFinger = engine.down(mouseX, mouseY)
            } else {
                mouseFinger?.let { engine.up(it) }
                mouseFinger = null
            }
            KeyEvent.KEYCODE_BUTTON_B -> if (down) svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        }
        ensureTick()
        return true
    }

    /** Zeiger mit beiden Sticks bewegen. true = weiter takten. */
    private fun mouseTick(dt: Float): Boolean {
        val l = CtrlSettings.left.shape(lx, ly)
        val r = CtrlSettings.right.shape(rx, ry)
        var vx = l[0] + r[0]
        var vy = l[1] + r[1]
        val len = hypot(vx, vy)
        if (len < 0.001f) return false
        if (len > 1f) {
            vx /= len; vy /= len
        }
        val speed = 1400f * CtrlSettings.mouseSpeed * (minOf(screenW, screenH) / 1080f)
        mouseX = (mouseX + vx * speed * dt).coerceIn(0f, screenW - 1f)
        mouseY = (mouseY + vy * speed * dt).coerceIn(0f, screenH - 1f)
        moveCursor()
        mouseFinger?.let { engine.move(it, mouseX, mouseY) }
        return true
    }

    private fun overlayLp(w: Int, h: Int) = WindowManager.LayoutParams(
        w, h,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
    ).apply {
        if (Build.VERSION.SDK_INT >= 28) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private fun showCursor() {
        val w = wm ?: return
        if (cursor != null) return
        val size = dp(26)
        val stroke = dp(1.5f).toFloat()
        val v = object : View(ctx) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val path = Path()

            override fun onDraw(c: Canvas) {
                val s = width.toFloat()
                path.reset()
                path.moveTo(stroke, stroke)
                path.lineTo(stroke, s * 0.84f)
                path.lineTo(s * 0.30f, s * 0.62f)
                path.lineTo(s * 0.50f, s * 0.97f)
                path.lineTo(s * 0.66f, s * 0.90f)
                path.lineTo(s * 0.46f, s * 0.56f)
                path.lineTo(s * 0.80f, s * 0.56f)
                path.close()
                paint.style = Paint.Style.FILL
                paint.color = Color.WHITE
                c.drawPath(path, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = stroke
                paint.color = Color.BLACK
                c.drawPath(path, paint)
            }
        }
        val lp = overlayLp(size, size)
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = mouseX.roundToInt()
        lp.y = mouseY.roundToInt()
        try {
            w.addView(v, lp)
            cursor = v
            cursorLp = lp
        } catch (_: Exception) {
        }
    }

    private fun moveCursor() {
        val v = cursor ?: return
        val lp = cursorLp ?: return
        val nx = mouseX.roundToInt()
        val ny = mouseY.roundToInt()
        if (nx == lp.x && ny == lp.y) return
        lp.x = nx
        lp.y = ny
        try {
            wm?.updateViewLayout(v, lp)
        } catch (_: Exception) {
        }
    }

    private fun hideCursor() {
        cursor?.let { v ->
            try {
                wm?.removeView(v)
            } catch (_: Exception) {
            }
        }
        cursor = null
        cursorLp = null
    }

    /** Standby (Bildschirm sperren) – true wenn möglich */
    fun lockScreen(): Boolean {
        if (Build.VERSION.SDK_INT < 28) return false
        return try {
            svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
        } catch (_: Exception) {
            false
        }
    }

    // ================= Screenshot =================

    fun screenshot(wait: Long = 450L) {
        // Menü erst verschwinden lassen
        handler.postDelayed({
            Media.capture(svc, currentPkg) { ok ->
                if (ok) {
                    flash()
                    SoundFx.confirm()
                    Haptics.tick()
                    showPill(tr("📷 Screenshot gespeichert", "📷 Screenshot saved"))
                } else {
                    showPill(
                        if (Media.supported()) {
                            tr("Screenshot nicht möglich – Bedienungshilfe einmal aus/ein schalten", "Screenshot failed – turn the accessibility service off and on once")
                        } else {
                            tr("Screenshots ab Android 11", "Screenshots need Android 11+")
                        },
                    )
                }
            }
        }, wait)
    }

    private fun flash() {
        val w = wm ?: return
        val v = View(ctx).apply { setBackgroundColor(Color.WHITE) }
        val lp = overlayLp(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        try {
            w.addView(v, lp)
            v.alpha = 0.7f
            v.animate().alpha(0f).setDuration(350).withEndAction {
                try {
                    w.removeView(v)
                } catch (_: Exception) {
                }
            }.start()
        } catch (_: Exception) {
        }
    }

    // ================= Trophäe freigeschaltet (Popup im Spiel) =================

    private fun showTrophy(d: Trophies.Def) {
        val w = wm ?: return
        val box = android.widget.LinearLayout(ctx).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(20), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(0xF01C1F26.toInt())
                setStroke(dp(1), 0x55FFFFFF)
            }
        }
        val dot = TextView(ctx).apply {
            text = "🏆"
            textSize = 20f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(d.tier.color.toArgbCompat())
            }
        }
        box.addView(dot, android.widget.LinearLayout.LayoutParams(dp(40), dp(40)))
        val col = android.widget.LinearLayout(ctx).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        col.addView(
            TextView(ctx).apply {
                text = tr("Trophäe freigeschaltet · ", "Trophy unlocked · ") + tr(d.tier.de, d.tier.en)
                textSize = 11f
                setTextColor(0xFFB8BEC9.toInt())
            },
        )
        col.addView(
            TextView(ctx).apply {
                text = d.title
                textSize = 15f
                setTextColor(Color.WHITE)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            },
        )
        box.addView(col)
        val lp = overlayLp(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT)
        lp.gravity = Gravity.TOP or Gravity.END
        lp.x = dp(24)
        lp.y = dp(20)
        try {
            w.addView(box, lp)
        } catch (_: Exception) {
            return
        }
        SoundFx.unlock()
        Haptics.bump()
        box.translationY = -dp(80).toFloat()
        box.alpha = 0f
        box.animate().translationY(0f).alpha(1f).setDuration(350).start()
        handler.postDelayed({
            box.animate().translationY(-dp(80).toFloat()).alpha(0f).setDuration(300).withEndAction {
                try {
                    w.removeView(box)
                } catch (_: Exception) {
                }
            }.start()
        }, 4500)
    }

    private fun androidx.compose.ui.graphics.Color.toArgbCompat(): Int =
        android.graphics.Color.argb((alpha * 255).toInt(), (red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt())

    // ================= Kurzer Hinweis oben (Profil, Maus) =================

    /** Beim Streamen nur das Spiel zeigen (Einstellungen → Twitch) */
    private fun clean() = Live.on && LivePrefs.flag(ctx, LivePrefs.CLEAN)

    private fun showPill(text: String, always: Boolean = false) {
        val w = wm ?: return
        if (!always && clean()) return
        handler.removeCallbacks(hidePill)
        var v = pill
        if (v == null) {
            val nv = TextView(ctx).apply {
                textSize = 14f
                setTextColor(Color.WHITE)
                setPadding(dp(16), dp(8), dp(16), dp(8))
                background = GradientDrawable().apply {
                    cornerRadius = dp(20).toFloat()
                    setColor(0xE61C1F26.toInt())
                    setStroke(dp(1), 0x55FFFFFF)
                }
            }
            val lp = overlayLp(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT)
            lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            lp.y = dp(18)
            try {
                w.addView(nv, lp)
            } catch (_: Exception) {
                return
            }
            pill = nv
            v = nv
        }
        v.text = text
        handler.postDelayed(hidePill, 1800)
    }

    private fun removePill() {
        handler.removeCallbacks(hidePill)
        pill?.let { v ->
            try {
                wm?.removeView(v)
            } catch (_: Exception) {
            }
        }
        pill = null
    }
}
