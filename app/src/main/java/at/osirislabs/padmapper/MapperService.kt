package at.osirislabs.padmapper

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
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
 * Herzstück: Bedienungshilfe, die Controller-Tasten empfängt, den Schwebeknopf
 * und den Editor anzeigt und die Touch-Eingaben ins Spiel tippt.
 * Stick-Bewegungen kommen über die Gamepad-Tastatur (GamepadIme) herein.
 */
class MapperService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: MapperService? = null
            private set
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var engine: TouchEngine
    private lateinit var wm: WindowManager

    var screenW = 1
        private set
    var screenH = 1
        private set

    private var profile: Profile? = null
    private var currentPkg: String? = null
    private var mappingOn = true
    private var editor: EditorOverlay? = null
    private var fab: TextView? = null
    private var fabParams: WindowManager.LayoutParams? = null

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
    /** Achsen, die in Ruhe schon Ausschlag zeigen (z. B. Trigger), werden ignoriert. */
    private var calibrated = false
    private var badZ = false
    private var badR = false
    private var badL = false
    private var ticking = false
    private var lastTick = 0L
    private val tickRunnable = Runnable { tick() }

    // ================= Lebenszyklus =================

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        ProfileStore.init(this)
        ProfileStore.onChange = { handler.post { reloadProfile() } }
        engine = TouchEngine(this)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        updateScreen()
        createFab()
        // Alte Joystick-Anforderung (frühere Version) sicher löschen – sie bricht sonst Gesten ab
        updateMotionSources(force = true)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        shutdown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        shutdown()
        super.onDestroy()
    }

    private fun shutdown() {
        if (profile != null) {
            profile = null
            applyKeyboard()
        }
        if (instance === this) instance = null
        ProfileStore.onChange = null
        try {
            fab?.let { wm.removeView(it) }
        } catch (_: Exception) {
        }
        fab = null
        handler.removeCallbacks(diagTick)
        try { diagView?.let { wm.removeView(it) } } catch (_: Exception) {}
        diagView = null
        editor?.dismiss(wm)
        editor = null
    }

    override fun onInterrupt() {}

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateScreen()
        editor?.refresh()
    }

    @Suppress("DEPRECATION")
    private fun updateScreen() {
        val dm = getSystemService(DisplayManager::class.java)
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY) ?: return
        val p = Point()
        display.getRealSize(p)
        screenW = p.x.coerceAtLeast(1)
        screenH = p.y.coerceAtLeast(1)
        if (::engine.isInitialized) {
            engine.maxX = screenW.toFloat()
            engine.maxY = screenH.toFloat()
        }
    }

    // ================= Welches Spiel ist offen? =================

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val type = event.eventType
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && type != AccessibilityEvent.TYPE_WINDOWS_CHANGED) return
        if (editor != null) return
        // Fenster-Änderungen kommen in Spielen oft – nicht bei jeder einzeln nachfragen
        if (type == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            val t = SystemClock.uptimeMillis()
            if (t - lastWindowsCheck < 700) return
            lastWindowsCheck = t
        }
        // Echte App im Vordergrund ermitteln (Overlays wie Game Booster, Tastatur, Benachrichtigungen ignorieren)
        val pkg = foregroundPkg() ?: return
        if (pkg == packageName) {
            if (currentPkg != null) switchTo(null)
            return
        }
        if (pkg == "com.android.systemui" || pkg == currentImePkg()) return
        if (pkg == currentPkg) {
            applyKeyboard()
            return
        }
        switchTo(pkg)
    }

    /** Paket der aktiven App (normales App-Fenster, nicht Overlay/Tastatur/System). */
    private fun foregroundPkg(): String? {
        try {
            val list = windows
            var fallback: String? = null
            for (w in list) {
                if (w.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
                val root = w.root ?: continue
                val p = root.packageName?.toString() ?: continue
                if (w.isActive || w.isFocused) return p
                if (fallback == null) fallback = p
            }
            return fallback
        } catch (_: Exception) {
            return null
        }
    }

    private fun currentImePkg(): String? =
        Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/')

    private fun switchTo(pkg: String?) {
        if (editor != null) closeEditor()
        releaseAll()
        if (::engine.isInitialized) engine.reset()
        currentPkg = pkg
        Diag.pkg = pkg ?: "–"
        val np = ProfileStore.forPackage(pkg)
        if (np != null && np !== profile) {
            Toast.makeText(this, "PadMapper aktiv: ${np.name}", Toast.LENGTH_SHORT).show()
        }
        profile = np
        updateScreen()
        updateFab()
        updateMotionSources()
        applyKeyboard()
    }

    // ================= Sticks direkt über die Bedienungshilfe (Android 14+) =================

    private var motionOn = false
    private var lastWindowsCheck = 0L

    /** Ab Android 14 bekommt die Bedienungshilfe die Sticks selbst – keine Tastatur nötig. */
    private fun updateMotionSources(force: Boolean = false) {
        if (Build.VERSION.SDK_INT < 34) return
        val want = Diag.directSticks(this) && ((profile != null && mappingOn) || editor != null)
        if (want == motionOn && !force) return
        try {
            val info = serviceInfo ?: return
            info.motionEventSources = if (want) InputDevice.SOURCE_JOYSTICK else 0
            info.flags = info.flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS or
                AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            serviceInfo = info
            motionOn = want
        } catch (_: Exception) {
        }
    }

    override fun onMotionEvent(event: MotionEvent) {
        Diag.motions++
        Diag.note = "⚠️ Sticks kommen direkt über die Bedienungshilfe – das stört das Tippen"
        if (event.isFromSource(InputDevice.SOURCE_JOYSTICK) && event.actionMasked == MotionEvent.ACTION_MOVE) {
            onMotion(event)
        }
    }

    // ================= Tastatur automatisch umschalten (nur Android 11–13) =================

    private val ourIme: String by lazy { ComponentName(this, GamepadIme::class.java).flattenToShortString() }

    private fun isOurIme(id: String?) = id != null && id.startsWith("$packageName/")

    /** Im Spiel: Gamepad-Tastatur. Sonst: wieder die normale Tastatur. */
    private fun applyKeyboard() {
        if (Build.VERSION.SDK_INT < 30) return
        try {
            val prefs = getSharedPreferences("ime", MODE_PRIVATE)
            val cur = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            val wantGamepad = profile != null && mappingOn &&
                (Build.VERSION.SDK_INT < 34 || !Diag.directSticks(this))
            if (wantGamepad) {
                if (!isOurIme(cur)) {
                    if (cur != null) prefs.edit().putString("normal", cur).apply()
                    softKeyboardController.switchToInputMethod(ourIme)
                }
            } else if (isOurIme(cur)) {
                val normal = prefs.getString("normal", null) ?: getSystemService(InputMethodManager::class.java)
                    ?.enabledInputMethodList?.firstOrNull { it.packageName != packageName }?.id
                if (normal != null) softKeyboardController.switchToInputMethod(normal)
            }
        } catch (_: Exception) {
        }
    }

    /** Tipp-Test: einfache Geste direkt an Android, ohne Touch-Engine. */
    fun testSimple(x: Float, y: Float, ms: Long, report: (String) -> Unit) = testGesture(x, y, x, y, ms, -1, report)

    /** Bildschirme laut Android (für den Fold mit zwei Displays). */
    @Suppress("DEPRECATION")
    fun displayInfo(): String {
        val dm = getSystemService(DisplayManager::class.java) ?: return "?"
        return dm.displays.joinToString("\n") { d ->
            val p = Point()
            d.getRealSize(p)
            "Display ${d.displayId}: ${p.x}×${p.y} ${d.name}" + (if (d.state == Display.STATE_ON) " (an)" else " (aus)")
        }
    }

    fun testGesture(x1: Float, y1: Float, x2: Float, y2: Float, ms: Long, displayId: Int, report: (String) -> Unit) {
        try {
            val path = android.graphics.Path().apply {
                moveTo(x1, y1)
                if (x1 != x2 || y1 != y2) lineTo(x2, y2)
            }
            val b = android.accessibilityservice.GestureDescription.Builder()
                .addStroke(android.accessibilityservice.GestureDescription.StrokeDescription(path, 0, ms))
            if (displayId >= 0 && Build.VERSION.SDK_INT >= 30) b.setDisplayId(displayId)
            val g = b.build()
            val ok = dispatchGesture(g, object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: android.accessibilityservice.GestureDescription?) {
                    report("Android: fertig")
                }

                override fun onCancelled(gestureDescription: android.accessibilityservice.GestureDescription?) {
                    report("Android: abgebrochen")
                }
            }, handler)
            if (!ok) report("Android: abgelehnt")
        } catch (e: Exception) {
            report("Fehler: ${e.message}")
        }
    }

    /** Tipp-Test aus der App: Finger aufsetzen, halten, loslassen. */
    fun testTap(x: Float, y: Float, holdMs: Long): String {
        val id = engine.down(x, y)
        handler.postDelayed({ engine.up(id) }, holdMs)
        return "Bildschirm laut PadMapper: ${screenW} × ${screenH}"
    }

    /** Einstellungen in der App geändert */
    fun settingsChanged() {
        handler.post {
            updateFab()
            updateMotionSources()
            applyKeyboard()
        }
    }

    private fun reloadProfile() {
        if (editor != null) return
        val np = ProfileStore.forPackage(currentPkg)
        if (np !== profile) {
            releaseAll()
            profile = np
        }
        updateFab()
        updateMotionSources()
    }

    // ================= Schwebeknopf =================

    @SuppressLint("ClickableViewAccessibility")
    private fun createFab() {
        val size = dp(48)
        val v = TextView(this).apply {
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
                        try { wm.updateViewLayout(v, lp) } catch (_: Exception) {}
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        if (SystemClock.uptimeMillis() - downTime > 500) toggleMapping() else openEditor()
                    }
                }
            }
            true
        }
        try {
            wm.addView(v, lp)
            fab = v
            fabParams = lp
        } catch (_: Exception) {
        }
    }

    private var diagView: TextView? = null
    private val diagTick = object : Runnable {
        override fun run() {
            val v = diagView ?: return
            v.text = Diag.text()
            handler.postDelayed(this, 250)
        }
    }

    private fun updateDiag() {
        val want = profile != null && Diag.showDiag(this)
        if (want && diagView == null) {
            val v = TextView(this).apply {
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
                wm.addView(v, lp)
                diagView = v
                handler.post(diagTick)
            } catch (_: Exception) {
            }
        } else if (!want && diagView != null) {
            handler.removeCallbacks(diagTick)
            try { wm.removeView(diagView) } catch (_: Exception) {}
            diagView = null
        }
    }

    private fun updateFab() {
        updateDiag()
        val f = fab ?: return
        f.visibility = if (profile != null && editor == null) View.VISIBLE else View.GONE
        f.alpha = if (mappingOn) 1f else 0.4f
    }

    private fun toggleMapping() {
        mappingOn = !mappingOn
        releaseAll()
        updateFab()
        updateMotionSources()
        applyKeyboard()
        Toast.makeText(
            this,
            if (mappingOn) "Belegung an" else "Belegung aus – normale Tastatur aktiv",
            Toast.LENGTH_SHORT,
        ).show()
    }

    private fun openEditor() {
        val p = profile ?: return
        releaseAll()
        val ed = EditorOverlay(this, p) { closeEditor() }
        try {
            ed.show(wm)
            editor = ed
            updateMotionSources()
        } catch (e: Exception) {
            Toast.makeText(this, "Editor konnte nicht geöffnet werden", Toast.LENGTH_SHORT).show()
        }
        updateFab()
    }

    private fun closeEditor() {
        editor?.dismiss(wm)
        editor = null
        ProfileStore.save()
        updateFab()
        updateMotionSources()
    }

    // ================= Tasten =================

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (!Keys.isGamepad(event)) return false
        val down = event.action == KeyEvent.ACTION_DOWN
        if (down && event.repeatCount == 0) {
            Diag.keys++
            Diag.lastKey = Keys.name(event.keyCode)
            Diag.lastKeyUsed = profile?.let { isMapped(it, event.keyCode) } == true
            Diag.note = when {
                profile == null -> "Kein Profil für diese App aktiv"
                !mappingOn -> "Belegung ist AUS (🎮 lange drücken)"
                editor != null -> "Editor offen"
                else -> ""
            }
        }
        val ed = editor
        if (ed != null) {
            if (ed.learning) {
                if (down && event.repeatCount == 0) ed.onLearn(event.keyCode)
                return true
            }
            return false
        }
        val used = handleKey(event.keyCode, down)
        // Ist die Belegung aktiv, bekommt das Spiel KEINE Controller-Tasten – sonst schaltet z. B.
        // CoD in seinen eigenen Controller-Modus und ignoriert die Touch-Eingaben.
        // Ausnahme: Home-Taste des Controllers.
        if (!used && profile != null && mappingOn && event.keyCode != KeyEvent.KEYCODE_BUTTON_MODE) return true
        return used
    }

    private fun hasDpadJoystick(p: Profile) =
        p.elements.any { it.type == ElemType.JOYSTICK && it.src == StickSrc.DPAD }

    private fun isMapped(p: Profile, code: Int): Boolean =
        code == p.left.aimKey || code == p.right.aimKey ||
            p.elements.any { it.type == ElemType.BUTTON && it.key == code } ||
            (code in Keys.DPADS && hasDpadJoystick(p))

    /** Taste gedrückt/losgelassen. true = Taste wurde von uns verwendet (Spiel bekommt sie nicht). */
    private fun handleKey(code: Int, down: Boolean): Boolean {
        val p = profile ?: return false
        if (!mappingOn || editor != null || code == 0) return false
        if (!isMapped(p, code)) return false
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
        val btns = p.elements.filter { it.type == ElemType.BUTTON && it.key == code }
        if (btns.isNotEmpty()) {
            val timed = btns.any { it.press != PressType.ANY }
            if (down) {
                fireGroup(p, code, PressType.ANY, true)
                if (timed) {
                    val ms = btns.filter { it.press == PressType.LONG }.minOfOrNull { it.longMs } ?: 1000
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
        val els = p.elements.filter { it.type == ElemType.BUTTON && it.key == code && it.press == kind }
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
        handleKey(code, down)
    }

    // ================= Sticks (von der Gamepad-Tastatur) =================

    /** Wird von GamepadIme aufgerufen. true = Bewegung verbraucht. */
    fun onMotion(e: MotionEvent): Boolean {
        Diag.imeMotions++
        val ed = editor
        val learning = ed?.learning == true
        val p = profile
        if (!learning && (p == null || !mappingOn || ed != null)) return false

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
        val p = profile
        if (p == null || !mappingOn || editor != null) {
            ticking = false
            return
        }
        val now = SystemClock.uptimeMillis()
        val dt = (now - lastTick).coerceIn(1L, 50L) / 1000f
        lastTick = now
        lHold = if (hypot(lx, ly) > 0.9f) lHold + dt else 0f
        rHold = if (hypot(rx, ry) > 0.9f) rHold + dt else 0f

        var active = false
        // MOBA: Finger vom Skill-Punkt in Stick-Richtung ziehen
        val aimSrcs = HashSet<StickSrc>()
        for (m in mobas.values) {
            aimSrcs.add(m.el.aimSrc)
            val v = when (m.el.aimSrc) {
                StickSrc.LEFT -> p.left.shape(lx, ly)
                StickSrc.RIGHT -> p.right.shape(rx, ry)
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
        StickSrc.LEFT -> p.left.shape(lx, ly)
        StickSrc.RIGHT -> p.right.shape(rx, ry)
        StickSrc.DPAD -> floatArrayOf(dpx, dpy)
    }

    private fun settingsFor(el: Element, p: Profile) = if (el.src == StickSrc.RIGHT) p.right else p.left

    private fun multiplier(s: StickSettings, hold: Float): Float {
        var m = 1f
        if (s.accel) m *= 1f + (s.accelMax - 1f) * (hold / s.accelTime.coerceAtLeast(0.05f)).coerceAtMost(1f)
        if (s.aimKey != 0 && s.aimKey in pressed) m *= s.aimSens
        return m
    }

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
        if (st == null) {
            cams[el.id] = CamState(engine.down(cx, cy), cx, cy)
            return true
        }
        st.idle = 0f
        val speed = 1200f * s.speed * multiplier(s, hold) * (minOf(screenW, screenH) / 1080f)
        val nx = st.x + v[0] * s.sensX * speed * dt
        val ny = st.y + v[1] * s.sensY * speed * dt
        if (nx < cx - hw || nx > cx + hw || ny < cy - hh || ny > cy + hh) {
            engine.up(st.finger)
            cams.remove(el.id) // nächster Durchlauf setzt in der Mitte neu an
        } else {
            st.x = nx
            st.y = ny
            engine.move(st.finger, nx, ny)
        }
        return true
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
        btnFingers.clear()
        joyFingers.clear()
        cams.clear()
        pressed.clear()
        lx = 0f; ly = 0f; rx = 0f; ry = 0f; dpx = 0f; dpy = 0f
        ltDown = false; rtDown = false; hatX = 0; hatY = 0
        calibrated = false
        stickDirs.fill(false)
        if (::engine.isInitialized) engine.releaseAll()
    }
}
