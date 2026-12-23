package io.github.sds100.keymapper.base.padmapper

import android.annotation.SuppressLint
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Region
import android.hardware.HardwareBuffer
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionConfig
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
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlin.math.floor
import kotlin.math.hypot

/**
 * Experiment: echter Finger und simulierter Stick gleichzeitig, ohne Root und ohne Debugging.
 *
 * Android bricht simulierte Berührungen ab, sobald ein echter Finger DENSELBEN Bildschirm berührt
 * (MotionEventInjector, einer pro Bildschirm). Eine Aufnahme nur dieser App erzeugt einen zweiten,
 * unsichtbaren Bildschirm mit einer Kopie des Fensters; Berührungen auf der Kopie leitet Android an das
 * echte Fenster weiter. Ein Fenster über dem Spiel fängt den echten Finger ab, und Stick und Finger gehen
 * zusammen an die Kopie. Das Bild wird sofort verworfen, nichts wird gespeichert.
 *
 * Zwei Wege:
 * 1. Ganzer Bildschirm (Standard): ein einziges Fenster ohne App-Liste, gilt für alle Spiele, bis das Handy
 *    gesperrt wird. Unser Fenster ist dann selbst in der Kopie und würde die Berührungen abfangen. Deshalb hat es
 *    winzige Löcher in einem Raster (setTouchableRegion), und die Engine setzt nur genau dort auf.
 * 2. Nur das Spiel: Reserve, falls 1. auf einem Gerät nicht geht.
 *
 * Pro Spiel einschaltbar, Standard: aus. Solange der Schalter aus ist, läuft hiervon nichts.
 */
object DualTouch {
    /** Aufnahme nur einer App gibt es ab Android 14 */
    val supported get() = Build.VERSION.SDK_INT >= 34

    /** Pro Spiel, Standard: aus (Spiel-Optionen in PadDeck) */
    fun enabled(ctx: Context, pkg: String) = supported && !Edition.play(ctx) && GameLibrary.dualTouch(ctx, pkg)

    /** Androids Freigabe-Fenster ist offen: Der Controller gehört so lange Android, nicht dem Mapper */
    var asking = false
        internal set

    internal var service: DualTouchService? = null
    internal var job: Job? = null

    /** full = ganzer Bildschirm */
    internal class Job(val code: Int, val data: Intent, val pkg: String, val full: Boolean)

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("ui", Context.MODE_PRIVATE)

    internal fun full(ctx: Context) = !prefs(ctx).getBoolean("dual_app_only", false)

    /** Löcher gehen hier nicht: ab jetzt nur noch das Spiel aufnehmen */
    internal fun appOnly(ctx: Context) = prefs(ctx).edit().putBoolean("dual_app_only", true).apply()

    /** Kästchengröße des Loch-Rasters in Pixeln */
    internal fun cell(w: Int, h: Int) = (minOf(w, h) / 45).coerceAtLeast(30)

    /** Mitte des Kästchens, in dem [v] liegt (ganze Pixel, immer im Bild) */
    internal fun hole(v: Float, max: Float, cell: Int): Int {
        var c = floor(v / cell).toInt().coerceAtLeast(0) * cell + cell / 2
        while (c > max - 3 && c >= cell) c -= cell
        return c
    }

    /** Für dieses Spiel wurde schon gefragt; nicht noch einmal, bis man es verlässt */
    internal var asked: String? = null
        set(v) {
            field = v
            askedAt = SystemClock.uptimeMillis()
        }
    private var askedAt = 0L

    /** Zurück in PadDeck: beim nächsten Spielstart darf wieder gefragt werden */
    fun reset() {
        // PadDeck blitzt zwischen Frage und Spiel kurz auf, das zählt nicht
        if (service == null && SystemClock.uptimeMillis() - askedAt > 5000L) asked = null
    }

    fun set(ctx: Context, pkg: String, v: Boolean) {
        GameLibrary.setDualTouch(ctx, pkg, v)
        if (!v) service?.let { if (it.pkg == pkg && !it.full) it.end() }
    }

    /**
     * Spielstart aus PadDeck: erst fragen, dann das Spiel öffnen. true = wir starten das Spiel selbst.
     * Nur beim Weg über den ganzen Bildschirm; für „nur das Spiel“ muss es schon laufen.
     */
    fun launch(ctx: Context, pkg: String): Boolean {
        if (!enabled(ctx, pkg) || !full(ctx) || service != null || Live.on || GamepadMode.instance == null) return false
        if (GameLibrary.mapperOff(ctx, pkg) || ProfileStore.forPackage(pkg)?.elements?.isNotEmpty() != true) return false
        asked = pkg
        return try {
            ctx.startActivity(
                Intent(ctx, DualTouchAskActivity::class.java).putExtra("pkg", pkg).putExtra("launch", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Im Spiel: Android fragt nach der Aufnahme, danach laufen Stick und Finger über die Kopie */
    fun startGame(ctx: Context, pkg: String) {
        if (!enabled(ctx, pkg) || service != null || Live.on) return
        asked = pkg
        if (!full(ctx)) Toast.makeText(ctx, tr("„Weiter“ drücken und dann das Spiel wählen", "Press \"Next\", then choose the game"), Toast.LENGTH_LONG).show()
        try {
            ctx.startActivity(Intent(ctx, DualTouchAskActivity::class.java).putExtra("pkg", pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }

    /** Von uns selbst simulierte Berührung (keine echte): dann wurde der ganze Bildschirm statt des Spiels gewählt */
    internal fun simulated(e: MotionEvent) = e.deviceId <= 0

    internal val wrongChoice get() = tr("Bitte „Eine App“ und das Spiel wählen, nicht den ganzen Bildschirm", "Please choose \"A single app\" and the game, not the whole screen")
}

/** Fragt Androids Aufnahme-Erlaubnis ab (unsichtbar) */
class DualTouchAskActivity : Activity() {
    private var full = true

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("full", full)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        full = savedInstanceState?.getBoolean("full") ?: DualTouch.full(this)
        ask(true)
        if (savedInstanceState != null) return
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(captureIntent(), 1)
        } catch (_: Exception) {
            Toast.makeText(this, tr("Bildschirmaufnahme nicht möglich", "Screen capture isn't available"), Toast.LENGTH_LONG).show()
            finish()
        }
    }

    /** Nur die passende Quelle anbieten; ab Android 17 auch den Namen des Spiels mitgeben */
    private fun captureIntent(): Intent {
        val m = getSystemService(MediaProjectionManager::class.java)
        if (Build.VERSION.SDK_INT >= 37) {
            try {
                val pkg = intent.getStringExtra("pkg").orEmpty()
                val name = packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
                return m.createScreenCaptureIntent(
                    MediaProjectionConfig.Builder()
                        .setSourceEnabled(MediaProjectionConfig.PROJECTION_SOURCE_APP, !full)
                        .setSourceEnabled(MediaProjectionConfig.PROJECTION_SOURCE_DISPLAY, full)
                        .setInitiallySelectedSource(if (full) MediaProjectionConfig.PROJECTION_SOURCE_DISPLAY else MediaProjectionConfig.PROJECTION_SOURCE_APP)
                        .setRequesterHint(name)
                        .build(),
                )
            } catch (_: Exception) {
            }
        }
        if (full && Build.VERSION.SDK_INT >= 34) {
            return m.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
        }
        return m.createScreenCaptureIntent()
    }

    private fun ask(on: Boolean) {
        DualTouch.asking = on
        GamepadMode.instance?.dualAsking()
    }

    override fun onDestroy() {
        ask(false)
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        // Sofort, denn onDestroy kommt oft erst Sekunden später
        ask(false)
        val pkg = intent.getStringExtra("pkg").orEmpty()
        if (resultCode == RESULT_OK && data != null) {
            DualTouch.job = DualTouch.Job(resultCode, data, pkg, full)
            try {
                startForegroundService(Intent(this, DualTouchService::class.java))
            } catch (_: Exception) {
                DualTouch.job = null
            }
        } else if (pkg.isNotEmpty()) {
            GamepadMode.instance?.notice(tr("Ohne gleichzeitigen Touch. Starten geht jederzeit über 🎮", "Without simultaneous touch. You can start it any time via 🎮"))
        }
        if (intent.getBooleanExtra("launch", false)) {
            try {
                packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                GamepadMode.instance?.expectGame(pkg)
            } catch (_: Exception) {
            }
        } else if (pkg.isNotEmpty()) {
            GamepadMode.instance?.backToGame(pkg)
        }
        finish()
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

    /** Kästchengröße des Loch-Rasters, 0 = keine Löcher */
    private var cell = 0
    private var holesW = 0
    private var holesH = 0

    /** Überall berührbar, außer an den 3 × 3 Pixel großen Löchern, durch die unsere eigenen Finger ins Spiel kommen */
    fun setHoles(cell: Int, w: Int, h: Int) {
        if (this.cell == cell && holesW == w && holesH == h) return
        this.cell = cell
        holesW = w
        holesH = h
        applyHoles()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (changed) post { applyHoles() }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        applyHoles()
    }

    private fun applyHoles() {
        if (Build.VERSION.SDK_INT < 34 || cell <= 0 || holesW <= 0) return
        val root = rootSurfaceControl ?: return
        getLocationOnScreen(at)
        // Zeilenweise aufgebaut: erst eine Zeile mit Löchern, dann nach unten kopiert
        val row = Region(0, 0, holesW, 3)
        var x = cell / 2
        while (x <= holesW - 3) {
            row.op(x - 1, 0, x + 2, 3, Region.Op.DIFFERENCE)
            x += cell
        }
        val all = Region(0, 0, holesW, holesH)
        val moved = Region()
        var y = cell / 2
        while (y <= holesH - 3) {
            all.op(0, y - 1, holesW, y + 2, Region.Op.DIFFERENCE)
            row.translate(0, y - 1, moved)
            all.op(moved, Region.Op.UNION)
            y += cell
        }
        all.translate(-at[0], -at[1])
        root.setTouchableRegion(all)
    }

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
                if (cell > 0) {
                    // Hier rastet die Engine selbst auf die Löcher ein
                    real[e.getPointerId(i)] = Real(engine.down(x, y), x, y, 0f, 0f)
                    return true
                }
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

        /** DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR und _SUPPORTS_TOUCH: ohne letzteres nimmt die Kopie keine Berührung an */
        private const val FLAG_AUTO_MIRROR = 1 shl 4
        private const val FLAG_SUPPORTS_TOUCH = 1 shl 6
    }

    /** Spiel, für das die Kopie läuft */
    var pkg = ""
        private set

    /** Ganzer Bildschirm (gilt für alle Spiele) statt nur [pkg] */
    var full = false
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
    private var size = Point()
    private var ended = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val job = DualTouch.job
        DualTouch.job = null
        if (job == null || projection != null) {
            if (projection == null) stopSelf()
            return START_NOT_STICKY
        }
        DualTouch.service = this
        try {
            pkg = job.pkg
            full = job.full
            begin(job.code, job.data)
        } catch (e: Exception) {
            val msg = tr("Gleichzeitiger Touch konnte nicht starten", "Simultaneous touch couldn't start") + ": " + (e.message ?: e.javaClass.simpleName)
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
        // Die gewählte App kommt gerade erst nach vorne, und Android muss die Kopie noch anmelden
        handler.postDelayed({
            if (ended) return@postDelayed
            displayId = d.display.displayId
            GamepadMode.instance?.updateDual()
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

    /** Bildschirm gedreht oder Fold auf-/zugeklappt */
    fun fit(w: Int, h: Int) {
        if (!ended && display != null && (size.x != w || size.y != h)) resize(Point(w, h))
    }

    private val idleEnd = Runnable { end() }

    /** Länger kein passendes Spiel vorne: Kopie beenden, damit sie nicht umsonst läuft */
    fun idle(on: Boolean) {
        handler.removeCallbacks(idleEnd)
        if (on && !ended) handler.postDelayed(idleEnd, 10 * 60_000L)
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
        val old = reader
        val r = newReader()
        reader = r
        try {
            display?.resize(s.x, s.y, resources.displayMetrics.densityDpi)
            display?.surface = r.surface
        } catch (_: Exception) {
        }
        old?.close()
    }

    fun end() {
        if (ended) return
        ended = true
        DualTouch.service = null
        // Zuerst zurück auf den normalen Weg, solange es die Kopie noch gibt
        GamepadMode.instance?.updateDual()
        handler.removeCallbacksAndMessages(null)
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
}
