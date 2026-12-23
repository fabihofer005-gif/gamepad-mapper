package io.github.sds100.keymapper.base.padmapper

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Point
import android.hardware.HardwareBuffer
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Experiment: echter Finger und simulierter Stick gleichzeitig, ohne Root und ohne Debugging.
 *
 * Android bricht simulierte Berührungen ab, sobald ein echter Finger DENSELBEN Bildschirm berührt
 * (MotionEventInjector, einer pro Bildschirm). Eine Aufnahme nur dieser App erzeugt einen zweiten,
 * unsichtbaren Bildschirm mit einer Kopie des Fensters; Berührungen auf der Kopie leitet Android an das
 * echte Fenster weiter. Ein Fenster über dem Spiel fängt den echten Finger ab, und Stick und Finger gehen
 * zusammen an die Kopie. Das Bild wird sofort verworfen, nichts wird gespeichert.
 *
 * Standard: aus. Solange der Schalter aus ist, läuft hiervon nichts.
 */
object DualTouch {
    /** Aufnahme nur einer App gibt es ab Android 14 */
    val supported get() = Build.VERSION.SDK_INT >= 34

    var on by mutableStateOf(false)
        private set

    internal var service: DualTouchService? = null
    internal var job: Job? = null

    /** pkg leer = Touch-Test */
    internal class Job(val code: Int, val data: Intent, val pkg: String)

    /** Für dieses Spiel wurde schon gefragt; nicht noch einmal, bis man es verlässt */
    internal var asked: String? = null

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("ui", Context.MODE_PRIVATE)

    fun init(ctx: Context) {
        if (service == null) asked = null
        on = supported && prefs(ctx).getBoolean("dual_touch", false)
    }

    fun set(ctx: Context, v: Boolean) {
        on = v && supported
        prefs(ctx).edit().putBoolean("dual_touch", on).apply()
        if (!on) service?.end()
    }

    fun startTest(ctx: Context) {
        val why = when {
            !on -> return
            GamepadMode.instance == null -> tr("Erst die Bedienungshilfe von PadDeck einschalten", "Turn on PadDeck's accessibility service first")
            Live.on -> tr("Geht nicht, während du streamst", "Not possible while you're streaming")
            service != null -> tr("Der Test läuft schon", "The test is already running")
            else -> null
        }
        if (why != null) {
            Toast.makeText(ctx, why, Toast.LENGTH_LONG).show()
            return
        }
        ctx.startActivity(Intent(ctx, DualTouchAskActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Im Spiel: Android fragt nach der Aufnahme, danach laufen Stick und Finger über die Kopie */
    fun startGame(ctx: Context, pkg: String) {
        if (!on || service != null || Live.on) return
        asked = pkg
        Toast.makeText(ctx, tr("„Eine App“ und dann das Spiel wählen", "Choose \"A single app\", then the game"), Toast.LENGTH_LONG).show()
        try {
            ctx.startActivity(Intent(ctx, DualTouchAskActivity::class.java).putExtra("pkg", pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }

    /** Von uns selbst simulierte Berührung (keine echte): dann wurde der ganze Bildschirm statt des Spiels gewählt */
    internal fun simulated(e: MotionEvent) = e.deviceId <= 0

    internal val wrongChoice get() = tr("Bitte „Eine App“ und das Spiel wählen, nicht den ganzen Bildschirm", "Please choose \"A single app\" and the game, not the whole screen")

    /** Was in der Testfläche wirklich ankommt */
    internal object Seen {
        var target = false
        var events = 0
        var cancels = 0
        var together = 0L

        fun reset() {
            target = false
            events = 0
            cancels = 0
            together = 0L
        }
    }
}

/** Fragt Androids Aufnahme-Erlaubnis ab (unsichtbar) */
class DualTouchAskActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        if (!DualTouch.on) {
            finish()
            return
        }
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent(), 1)
        } catch (_: Exception) {
            Toast.makeText(this, tr("Bildschirmaufnahme nicht möglich", "Screen capture isn't available"), Toast.LENGTH_LONG).show()
            finish()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val pkg = intent.getStringExtra("pkg").orEmpty()
        if (resultCode == RESULT_OK && data != null) {
            DualTouch.job = DualTouch.Job(resultCode, data, pkg)
            try {
                startForegroundService(Intent(this, DualTouchService::class.java))
            } catch (_: Exception) {
                DualTouch.job = null
            }
        } else if (pkg.isNotEmpty()) {
            GamepadMode.instance?.notice(tr("Ohne gleichzeitigen Touch. Starten geht jederzeit über 🎮", "Without simultaneous touch. You can start it any time via 🎮"))
        }
        if (pkg.isNotEmpty()) GamepadMode.instance?.backToGame(pkg)
        finish()
    }
}

/** Testfläche: zeigt jede Berührung, die wirklich in der App ankommt */
class DualTouchTargetActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (DualTouch.service == null) {
            finish()
            return
        }
        setContentView(Area(this))
        DualTouch.Seen.target = true
    }

    override fun onResume() {
        super.onResume()
        if (DualTouch.service == null) finish()
    }

    private class Area(ctx: Context) : View(ctx) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val dots = ArrayList<Pair<Float, Float>>()
        private var last = 0L

        init {
            setBackgroundColor(Color.rgb(12, 16, 26))
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            val s = DualTouch.Seen
            s.events++
            if (e.actionMasked == MotionEvent.ACTION_CANCEL) s.cancels++
            // Zeit, in der Stick UND Finger gleichzeitig unten sind
            if (dots.size >= 2 && e.pointerCount >= 2) s.together += (e.eventTime - last).coerceIn(0L, 200L)
            last = e.eventTime
            dots.clear()
            if (e.actionMasked != MotionEvent.ACTION_UP && e.actionMasked != MotionEvent.ACTION_CANCEL) {
                for (i in 0 until e.pointerCount) {
                    if (e.actionMasked == MotionEvent.ACTION_POINTER_UP && i == e.actionIndex) continue
                    dots += e.getX(i) to e.getY(i)
                }
            }
            invalidate()
            return true
        }

        override fun onDraw(c: Canvas) {
            paint.style = Paint.Style.FILL
            paint.color = Color.rgb(60, 220, 130)
            for ((x, y) in dots) c.drawCircle(x, y, 26f * resources.displayMetrics.density, paint)
        }
    }
}

/**
 * Unsichtbares Fenster über dem Spiel: fängt den echten Finger ab und gibt ihn an die Engine der Kopie.
 */
@SuppressLint("ViewConstructor")
class DualTouchView(
    ctx: Context,
    private val engine: TouchEngine,
    private val onSimulated: () -> Unit,
    private val onNavBar: (Boolean) -> Unit,
) : View(ctx) {
    private class Real(val id: Int, val startX: Float, val startY: Float, val offX: Float, val offY: Float, var swipe: Boolean = false)

    private val real = HashMap<Int, Real>()
    private val at = IntArray(2)

    fun liftAll() {
        real.values.forEach { engine.up(it.id) }
        real.clear()
    }

    /** Navigationsleiste mit Tasten ist sichtbar: Berührungen müssen dorthin durch */
    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        if (Build.VERSION.SDK_INT >= 30) {
            val b = insets.getInsets(WindowInsets.Type.tappableElement())
            onNavBar(insets.isVisible(WindowInsets.Type.navigationBars()) && (b.bottom > 0 || b.left > 0 || b.right > 0))
        }
        return super.onApplyWindowInsets(insets)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val i = e.actionIndex
        if (DualTouch.simulated(e)) {
            if (e.actionMasked == MotionEvent.ACTION_DOWN) onSimulated()
            return true
        }
        getLocationOnScreen(at)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                    liftAll()
                    // Bewegungen sofort liefern statt gesammelt pro Bild
                    requestUnbufferedDispatch(e)
                }
                val x = e.getX(i) + at[0]
                val y = e.getY(i) + at[1]
                // Auf ein feines Raster aufsetzen: derselbe Knopf braucht so immer nur eine von Androids 10 Nummern.
                // Der kleine Versatz bleibt während des Wischens gleich, es springt also nichts.
                val g = minOf(width, height).coerceAtLeast(400) / 45f
                val sx = (floor(x / g) + 0.5f) * g
                val sy = (floor(y / g) + 0.5f) * g
                real[e.getPointerId(i)] = Real(engine.down(sx, sy), x, y, sx - x, sy - y)
            }

            MotionEvent.ACTION_MOVE -> for (k in 0 until e.pointerCount) {
                val r = real[e.getPointerId(k)] ?: continue
                val x = e.getX(k) + at[0]
                val y = e.getY(k) + at[1]
                if (!r.swipe) {
                    // Kleines Zittern beim Drücken ist keine Bewegung
                    if (hypot(x - r.startX, y - r.startY) < 3f * resources.displayMetrics.density) continue
                    r.swipe = true
                    engine.soften(r.id)
                }
                engine.move(r.id, x + r.offX, y + r.offY)
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> real.remove(e.getPointerId(i))?.let { engine.up(it.id) }

            MotionEvent.ACTION_CANCEL -> liftAll()
        }
        return true
    }
}

class DualTouchService : Service() {
    companion object {
        private const val CHANNEL = "paddeck_dual"
        private const val NOTE_ID = 7302
        private const val MAX_MS = 120_000L

        /** DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR und _SUPPORTS_TOUCH: ohne letzteres nimmt die Kopie keine Berührung an */
        private const val FLAG_AUTO_MIRROR = 1 shl 4
        private const val FLAG_SUPPORTS_TOUCH = 1 shl 6
    }

    /** Spiel, für das die Kopie läuft; leer = Touch-Test */
    var pkg = ""
        private set

    /** Kennung der Kopie, 0 = noch nicht bereit */
    var displayId = 0
        private set

    /** Meldung von Android, ob die gewählte App gerade zu sehen ist (null = noch keine) */
    var visible: Boolean? = null
        private set

    private val handler = Handler(Looper.getMainLooper())
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var engine: TouchEngine? = null
    private var wm: WindowManager? = null
    private var overlay: Overlay? = null
    private var size = Point()
    private var ended = false
    private var startedAt = 0L

    private var ok = 0
    private var broken = 0
    private var stick = 0

    /** Echte Finger auf dem Bildschirm und wie lange insgesamt schon */
    private val real = HashMap<Int, Int>()
    private var realSince = 0L
    private var realTotal = 0L
    private var error: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val job = DualTouch.job
        DualTouch.job = null
        if (job == null || projection != null) {
            if (projection == null) stopSelf()
            return START_NOT_STICKY
        }
        DualTouch.service = this
        DualTouch.Seen.reset()
        try {
            pkg = job.pkg
            begin(job.code, job.data)
        } catch (e: Exception) {
            val msg = tr("Touch-Test konnte nicht starten", "Touch test couldn't start") + ": " + (e.message ?: e.javaClass.simpleName)
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            end()
        }
        return START_NOT_STICKY
    }

    private fun begin(code: Int, data: Intent) {
        getSystemService(NotificationManager::class.java)
            ?.createNotificationChannel(NotificationChannel(CHANNEL, tr("Touch und Controller", "Touch and controller"), NotificationManager.IMPORTANCE_LOW))
        val note = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(io.github.sds100.keymapper.base.R.drawable.ic_paddeck_note)
            .setContentTitle(tr("Touch und Controller gleichzeitig (nichts wird gespeichert)", "Touch and controller together (nothing is saved)"))
            .setOngoing(true)
            .build()
        ServiceCompat.startForeground(this, NOTE_ID, note, if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION else 0)

        val svc = GamepadMode.instance?.ctx as? AccessibilityService
            ?: throw IllegalStateException(tr("Bedienungshilfe ist aus", "accessibility service is off"))
        val mp = getSystemService(MediaProjectionManager::class.java).getMediaProjection(code, data)
            ?: throw IllegalStateException("MediaProjection")
        projection = mp
        mp.registerCallback(
            object : MediaProjection.Callback() {
                override fun onStop() {
                    // Z. B. Bildschirm gesperrt: beim nächsten Mal wieder fragen
                    if (!ended) DualTouch.asked = null
                    end()
                }

                override fun onCapturedContentVisibilityChanged(isVisible: Boolean) {
                    visible = isVisible
                }
            },
            handler,
        )
        size = screenSize()
        val r = newReader()
        reader = r
        val flags = DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or
            FLAG_AUTO_MIRROR or FLAG_SUPPORTS_TOUCH
        val d = mp.createVirtualDisplay("PadDeckTouch", size.x, size.y, resources.displayMetrics.densityDpi, flags, r.surface, null, handler)
            ?: throw IllegalStateException("VirtualDisplay")
        display = d
        startedAt = SystemClock.uptimeMillis()
        // Die gewählte App kommt gerade erst nach vorne, und Android muss die Kopie noch anmelden
        handler.postDelayed({
            if (ended) return@postDelayed
            displayId = d.display.displayId
            if (pkg.isEmpty()) run(svc, displayId) else GamepadMode.instance?.updateDual()
        }, 1800L)
    }

    private fun screenSize(): Point {
        val p = Point()
        @Suppress("DEPRECATION")
        getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealSize(p)
        return p
    }

    /** Nimmt das Bild an und wirft es sofort weg */
    private fun newReader(): ImageReader {
        // Nur für die Grafikeinheit: Wir schauen das Bild nie an, das spart Strom
        val r = if (Build.VERSION.SDK_INT >= 29) {
            ImageReader.newInstance(size.x, size.y, PixelFormat.RGBA_8888, 2, HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE)
        } else {
            ImageReader.newInstance(size.x, size.y, PixelFormat.RGBA_8888, 2)
        }
        r.setOnImageAvailableListener({
            try {
                it.acquireLatestImage()?.close()
            } catch (_: Exception) {
            }
        }, handler)
        return r
    }

    private fun run(svc: AccessibilityService, displayId: Int) {
        // PadDeck selbst gewählt: Testfläche davor öffnen
        if (PadHomeVisible.now) {
            try {
                startActivity(Intent(this, DualTouchTargetActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
            }
        }
        val e = TouchEngine(svc, displayId)
        e.maxX = size.x.toFloat()
        e.maxY = size.y.toFloat()
        e.onResult = { good -> if (good) ok++ else broken++ }
        engine = e
        val w = svc.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val v = Overlay(svc)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )
        if (Build.VERSION.SDK_INT >= 28) lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        try {
            w.addView(v, lp)
        } catch (_: Exception) {
            end()
            return
        }
        wm = w
        overlay = v
        handler.postDelayed(tick, 800L)
    }

    /** Der „Stick“ läuft von selbst im Kreis; so zählt nur, ob er beim Tippen weiterläuft */
    private val tick = object : Runnable {
        override fun run() {
            val e = engine ?: return
            val now = SystemClock.uptimeMillis()
            if (ended) return
            if (now - startedAt > MAX_MS || GamepadMode.instance == null) {
                end()
                return
            }
            val s = screenSize()
            if (s != size) resize(s)
            val cx = size.x * 0.17f
            val cy = size.y * 0.70f
            val r = minOf(size.x, size.y) * 0.13f
            if (stick == 0) stick = e.down(cx, cy, restartAtHome = true)
            val a = now / 450.0
            e.move(stick, cx + (r * cos(a)).toFloat(), cy + (r * sin(a)).toFloat())
            overlay?.invalidate()
            handler.postDelayed(this, 16L)
        }
    }

    /** Bildschirm gedreht oder Fold auf-/zugeklappt */
    fun fit(w: Int, h: Int) {
        if (!ended && display != null && (size.x != w || size.y != h)) resize(Point(w, h))
    }

    /** Beenden mit Grund; dieses Spiel fragt dann nicht von selbst noch einmal */
    fun fail(msg: String) {
        if (ended) return
        DualTouch.asked = pkg
        GamepadMode.instance?.notice(msg)
        end()
    }

    private fun resize(s: Point) {
        size = s
        engine?.apply {
            releaseAll()
            maxX = s.x.toFloat()
            maxY = s.y.toFloat()
        }
        stick = 0
        real.clear()
        realSince = 0L
        val old = reader
        val r = newReader()
        reader = r
        try {
            display?.resize(s.x, s.y, resources.displayMetrics.densityDpi)
            display?.surface = r.surface
        } catch (ex: Exception) {
            error = ex.message
        }
        old?.close()
    }

    private fun realMs() = realTotal + if (realSince > 0L) SystemClock.uptimeMillis() - realSince else 0L

    /** Ergebnis in einem Satz und seine Farbe */
    private fun verdict(): Pair<String, Int> {
        val seen = DualTouch.Seen
        val age = SystemClock.uptimeMillis() - startedAt
        val red = Color.rgb(255, 110, 100)
        val green = Color.rgb(90, 230, 140)
        return when {
            error != null -> "✗ $error" to red
            ok == 0 && age > 6000L -> tr("✗ Android nimmt auf der Kopie keine Berührungen an", "✗ Android rejects touches on the copy") to red
            seen.target && seen.events == 0 && age > 7000L ->
                tr("✗ Berührungen kommen nicht in der App an", "✗ Touches don't reach the app") to red
            realMs() < 4000L -> tr("Jetzt rechts den Finger auflegen und wischen (4 Sekunden)", "Now put a finger on the right side and swipe (4 seconds)") to Color.WHITE
            broken > 3 -> tr("✗ Der Stick wird beim Tippen abgebrochen", "✗ The stick gets interrupted while touching") to red
            !seen.target -> tr("Android sagt OK. Läuft die Figur beim Wischen weiter im Kreis?", "Android says OK. Does your character keep running in circles while you swipe?") to green
            seen.together > 2500L && seen.cancels == 0 -> tr("✓ KLAPPT! Finger und Stick kommen gleichzeitig an", "✓ WORKS! Finger and stick arrive together") to green
            else -> tr("✗ Finger und Stick kommen nicht gleichzeitig an", "✗ Finger and stick don't arrive together") to red
        }
    }

    fun end() {
        if (ended) return
        ended = true
        DualTouch.service = null
        // Zuerst zurück auf den normalen Weg, solange es die Kopie noch gibt
        GamepadMode.instance?.updateDual()
        handler.removeCallbacksAndMessages(null)
        engine?.releaseAll()
        engine = null
        try {
            overlay?.let { wm?.removeViewImmediate(it) }
        } catch (_: Exception) {
        }
        overlay = null
        val d = display
        val r = reader
        val p = projection
        display = null
        reader = null
        // Android kurz Zeit lassen, die Finger auf der Kopie noch loszulassen
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                d?.release()
                r?.close()
                p?.stop()
            } catch (_: Exception) {
            }
        }, 200L)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        end()
        super.onDestroy()
    }

    /** Liegt über der App, fängt den echten Finger ab und reicht ihn an die Kopie weiter */
    private inner class Overlay(ctx: Context) : View(ctx) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val den = resources.displayMetrics.density
        private val at = IntArray(2)
        private var closing = false

        private fun inClose(x: Float, y: Float) = hypot(x - (width - 40f * den), y - 40f * den) < 34f * den

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            val eng = engine ?: return true
            if (DualTouch.simulated(e)) {
                error = DualTouch.wrongChoice
                return true
            }
            getLocationOnScreen(at)
            val i = e.actionIndex
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                    if (inClose(e.getX(i), e.getY(i))) {
                        closing = true
                    } else {
                        if (real.isEmpty()) realSince = SystemClock.uptimeMillis()
                        real[e.getPointerId(i)] = eng.down(e.getX(i) + at[0], e.getY(i) + at[1])
                    }
                }

                MotionEvent.ACTION_MOVE -> for (k in 0 until e.pointerCount) {
                    real[e.getPointerId(k)]?.let { eng.move(it, e.getX(k) + at[0], e.getY(k) + at[1]) }
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                    if (closing && inClose(e.getX(i), e.getY(i))) {
                        post { end() }
                        return true
                    }
                    real.remove(e.getPointerId(i))?.let { eng.up(it) }
                    fingersGone()
                }

                MotionEvent.ACTION_CANCEL -> {
                    real.values.forEach { eng.up(it) }
                    real.clear()
                    fingersGone()
                }
            }
            return true
        }

        private fun fingersGone() {
            closing = false
            if (real.isNotEmpty() || realSince == 0L) return
            realTotal += SystemClock.uptimeMillis() - realSince
            realSince = 0L
        }

        override fun onDraw(c: Canvas) {
            val (text, color) = verdict()
            val seen = DualTouch.Seen
            val info = "OK $ok · " + tr("Abbrüche", "aborts") + " $broken · Finger %.1f s".format(realMs() / 1000f) +
                if (seen.target) " · App ${seen.events} / ${seen.cancels} / %.1f s".format(seen.together / 1000f) else ""
            paint.style = Paint.Style.FILL
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = 17f * den
            val wide = paint.measureText(text)
            if (wide > width - 140f * den) paint.textSize *= (width - 140f * den) / wide
            val w = maxOf(paint.measureText(text), 260f * den) / 2 + 16f * den
            paint.color = Color.argb(215, 0, 0, 0)
            c.drawRoundRect(width / 2f - w, 14f * den, width / 2f + w, 70f * den, 14f * den, 14f * den, paint)
            paint.color = color
            c.drawText(text, width / 2f, 38f * den, paint)
            paint.color = Color.LTGRAY
            paint.textSize = 11f * den
            c.drawText(info, width / 2f, 58f * den, paint)
            // Beenden
            paint.color = Color.argb(215, 0, 0, 0)
            c.drawCircle(width - 40f * den, 40f * den, 24f * den, paint)
            paint.color = Color.WHITE
            paint.textSize = 20f * den
            c.drawText("✕", width - 40f * den, 47f * den, paint)
        }
    }
}
