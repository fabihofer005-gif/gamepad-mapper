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
 * Pro Spiel einschaltbar, Standard: aus. Solange der Schalter aus ist, läuft hiervon nichts.
 */
object DualTouch {
    /** Aufnahme nur einer App gibt es ab Android 14 */
    val supported get() = Build.VERSION.SDK_INT >= 34

    /** Pro Spiel, Standard: aus (Spiel-Optionen in PadDeck) */
    fun enabled(ctx: Context, pkg: String) = supported && GameLibrary.dualTouch(ctx, pkg)

    /** Androids Freigabe-Fenster ist offen: Der Controller gehört so lange Android, nicht dem Mapper */
    var asking = false
        internal set

    internal var service: DualTouchService? = null
    internal var job: Job? = null

    internal class Job(val code: Int, val data: Intent, val pkg: String)

    /** Für dieses Spiel wurde schon gefragt; nicht noch einmal, bis man es verlässt */
    internal var asked: String? = null

    /** Zurück in PadDeck: beim nächsten Spielstart darf wieder gefragt werden */
    fun reset() {
        if (service == null) asked = null
    }

    fun set(ctx: Context, pkg: String, v: Boolean) {
        GameLibrary.setDualTouch(ctx, pkg, v)
        if (!v) service?.let { if (it.pkg == pkg) it.end() }
    }

    /** Im Spiel: Android fragt nach der Aufnahme, danach laufen Stick und Finger über die Kopie */
    fun startGame(ctx: Context, pkg: String) {
        if (!enabled(ctx, pkg) || service != null || Live.on) return
        asked = pkg
        Toast.makeText(ctx, tr("„Weiter“ drücken und dann das Spiel wählen", "Press \"Next\", then choose the game"), Toast.LENGTH_LONG).show()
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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

    /** Ab Android 17: „ganzer Bildschirm“ gar nicht erst anbieten und den Namen des Spiels mitgeben */
    private fun captureIntent(): Intent {
        val m = getSystemService(MediaProjectionManager::class.java)
        if (Build.VERSION.SDK_INT >= 37) {
            try {
                val pkg = intent.getStringExtra("pkg").orEmpty()
                val name = packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
                return m.createScreenCaptureIntent(
                    MediaProjectionConfig.Builder()
                        .setSourceEnabled(MediaProjectionConfig.PROJECTION_SOURCE_APP, true)
                        .setSourceEnabled(MediaProjectionConfig.PROJECTION_SOURCE_DISPLAY, false)
                        .setInitiallySelectedSource(MediaProjectionConfig.PROJECTION_SOURCE_APP)
                        .setRequesterHint(name)
                        .build(),
                )
            } catch (_: Exception) {
            }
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

        /** DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR und _SUPPORTS_TOUCH: ohne letzteres nimmt die Kopie keine Berührung an */
        private const val FLAG_AUTO_MIRROR = 1 shl 4
        private const val FLAG_SUPPORTS_TOUCH = 1 shl 6
    }

    /** Spiel, für das die Kopie läuft */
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
