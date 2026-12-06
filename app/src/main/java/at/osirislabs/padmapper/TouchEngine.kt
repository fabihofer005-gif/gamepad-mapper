package at.osirislabs.padmapper

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.PathMeasure
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Simuliert mehrere Finger gleichzeitig über die Bedienungshilfe.
 * Jeder Finger ist eine fortlaufende Wischbewegung, die nach jeder Rückmeldung
 * von Android um ein kurzes Stück verlängert wird. So gehen Halten, Ziehen und
 * mehrere Tasten gleichzeitig.
 *
 * Wichtig: Ein Finger darf nie "vergessen" werden, solange Android ihn noch hält.
 * Ist das unklar, wird eine kurze Abschluss-Berührung gesendet, die alle offenen
 * Finger beendet.
 */
class TouchEngine(private val svc: AccessibilityService) {

    private class Finger(var x: Float, var y: Float, val homeX: Float, val homeY: Float, val restartAtHome: Boolean) {
        var lastX = x
        var lastY = y
        var stroke: GestureDescription.StrokeDescription? = null
        var wantUp = false
    }

    private val handler = Handler(Looper.getMainLooper())
    private val fingers = LinkedHashMap<Int, Finger>()
    private val maxStrokes = GestureDescription.getMaxStrokeCount()
    private val endPos = FloatArray(2)
    private var nextId = 1
    private var busy = false
    private var dispatchNo = 0
    private var sentAt = 0L

    /** Android hält möglicherweise noch Finger von uns gedrückt. */
    private var open = false
    private var flushX = 1f
    private var flushY = 1f

    var maxX = 4000f
    var maxY = 4000f

    private fun cx(x: Float) = x.coerceIn(0f, maxX - 1f)
    private fun cy(y: Float) = y.coerceIn(0f, maxY - 1f)
    private fun now() = SystemClock.uptimeMillis()

    /** restartAtHome: nach einem Abbruch wieder hier aufsetzen (z. B. Mitte des Joysticks). */
    fun down(x: Float, y: Float, restartAtHome: Boolean = false): Int {
        val id = nextId++
        fingers[id] = Finger(cx(x), cy(y), cx(x), cy(y), restartAtHome)
        kick()
        return id
    }

    fun move(id: Int, x: Float, y: Float) {
        val f = fingers[id] ?: return
        if (f.wantUp) return
        f.x = cx(x)
        f.y = cy(y)
        kick()
    }

    fun up(id: Int) {
        val f = fingers[id] ?: return
        f.wantUp = true
        kick()
    }

    fun releaseAll() {
        fingers.values.forEach { it.wantUp = true }
        kick()
    }

    /** Harter Neustart (z. B. beim App-Wechsel): alles vergessen, offene Finger sauber beenden. */
    fun reset() {
        val wasOpen = open || fingers.isNotEmpty()
        fingers.values.firstOrNull()?.let { flushX = it.lastX; flushY = it.lastY }
        fingers.clear()
        dispatchNo++ // alte Rückmeldungen ignorieren
        busy = false
        if (wasOpen) flush() else open = false
    }

    private fun kick() {
        if (!busy) step()
    }

    private fun step() {
        busy = false

        val builder = GestureDescription.Builder()
        var count = 0
        var anyOpen = false
        var needFlush = false
        val it = fingers.entries.iterator()
        while (it.hasNext()) {
            val f = it.next().value
            val prev = f.stroke
            if (prev == null && f.wantUp) {
                // Nie (neu) aufgesetzt. Hält Android evtl. noch einen alten Finger: sicher beenden.
                if (open) {
                    needFlush = true
                    flushX = f.lastX
                    flushY = f.lastY
                }
                it.remove()
                continue
            }
            if (count >= maxStrokes) continue
            val path = Path()
            path.moveTo(f.lastX, f.lastY)
            if (f.x != f.lastX || f.y != f.lastY) path.lineTo(f.x, f.y)
            val keepGoing = !f.wantUp
            val stroke = if (prev == null) {
                GestureDescription.StrokeDescription(path, 0, SEGMENT_MS, keepGoing)
            } else {
                prev.continueStroke(path, 0, SEGMENT_MS, keepGoing)
            }
            builder.addStroke(stroke)
            count++
            f.stroke = stroke
            // Endpunkt genau so berechnen wie Android (PathMeasure am Ende des Pfads).
            // Sonst passt der Anfang des nächsten Stücks um Bruchteile nicht und Android bricht ab.
            if (f.x != f.lastX || f.y != f.lastY) {
                val pm = PathMeasure(path, false)
                if (pm.getPosTan(pm.length, endPos, null)) {
                    f.lastX = endPos[0]
                    f.lastY = endPos[1]
                } else {
                    f.lastX = f.x
                    f.lastY = f.y
                }
            }
            if (keepGoing) anyOpen = true else it.remove()
        }
        Diag.fingers = fingers.size

        if (count == 0) {
            if (needFlush) flush()
            return
        }
        send(builder.build(), anyOpen)
    }

    /** Kurze, abschließende Berührung: beendet alle offenen Finger, die Android noch hält. */
    private fun flush() {
        val path = Path().apply { moveTo(flushX, flushY) }
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 1))
            .build()
        Diag.flushes++
        send(g, false)
    }

    private fun dropStrokes() {
        fingers.values.forEach { f ->
            f.stroke = null
            if (f.restartAtHome) {
                f.lastX = f.homeX
                f.lastY = f.homeY
            }
        }
    }

    private fun send(g: GestureDescription, staysOpen: Boolean) {
        busy = true
        val myNo = ++dispatchNo
        sentAt = now()
        Diag.dispatched++
        // Sicherheitsnetz: kommt sehr lange keine Rückmeldung, neu ansetzen (ohne Finger zu verlieren)
        handler.postDelayed({
            if (busy && dispatchNo == myNo) {
                // Android antwortet gar nicht mehr: alle Finger sauber beenden, dann neu ansetzen
                Diag.watchdog++
                busy = false
                open = true
                dropStrokes()
                fingers.entries.removeAll { it.value.wantUp }
                flushX = fingers.values.firstOrNull()?.lastX ?: flushX
                flushY = fingers.values.firstOrNull()?.lastY ?: flushY
                flush()
            }
        }, WATCHDOG_MS)
        val ok = try {
            svc.dispatchGesture(g, object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    Diag.completed++
                    Diag.latency = ((Diag.latency * 7) + (now() - sentAt)) / 8
                    if (dispatchNo != myNo) return
                    open = staysOpen
                    step()
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    Diag.cancelled++
                    if (dispatchNo != myNo) return
                    // Abgebrochen: Finger beim nächsten Mal neu aufsetzen (wie Version 1)
                    open = true
                    dropStrokes()
                    step()
                }
            }, handler)
        } catch (e: RuntimeException) {
            false
        }
        if (!ok) {
            Diag.failed++
            busy = false
            open = true
            dropStrokes()
            handler.postDelayed({ kick() }, 50)
        }
    }

    companion object {
        const val SEGMENT_MS = 16L
        const val WATCHDOG_MS = 2000L
    }
}
