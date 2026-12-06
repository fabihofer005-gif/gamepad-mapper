package at.osirislabs.padmapper

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper

/**
 * Simuliert mehrere Finger gleichzeitig über die Bedienungshilfe.
 * Jeder Finger ist eine fortlaufende Wischbewegung, die alle ~16 ms
 * um ein kurzes Stück verlängert wird. So gehen Halten, Ziehen und
 * mehrere Tasten gleichzeitig.
 */
class TouchEngine(private val svc: AccessibilityService) {

    private class Finger(var x: Float, var y: Float) {
        var lastX = x
        var lastY = y
        var stroke: GestureDescription.StrokeDescription? = null
        var wantUp = false
    }

    private val handler = Handler(Looper.getMainLooper())
    private val fingers = LinkedHashMap<Int, Finger>()
    private val maxStrokes = GestureDescription.getMaxStrokeCount()
    private var nextId = 1
    private var busy = false
    private var dispatchNo = 0
    /** Notbremse: bis zu diesem Zeitpunkt nichts tippen (der Nutzer fasst den Bildschirm an). */
    private var pausedUntil = 0L

    var maxX = 4000f
    var maxY = 4000f

    private fun cx(x: Float) = x.coerceIn(0f, maxX - 1f)
    private fun cy(y: Float) = y.coerceIn(0f, maxY - 1f)

    /** Finger aufsetzen. Gibt eine ID zurück. */
    fun down(x: Float, y: Float): Int {
        val id = nextId++
        fingers[id] = Finger(cx(x), cy(y))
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

    private fun kick() {
        if (!busy) step()
    }

    private fun now() = android.os.SystemClock.uptimeMillis()

    private fun step() {
        busy = false
        if (fingers.isEmpty()) return
        val wait = pausedUntil - now()
        if (wait > 0) {
            // Losgelassene Finger sofort vergessen, gehaltene nach der Pause neu aufsetzen
            fingers.entries.removeAll { it.value.wantUp }
            busy = true
            handler.postDelayed({ busy = false; step() }, wait)
            return
        }
        val builder = GestureDescription.Builder()
        var count = 0
        val it = fingers.entries.iterator()
        while (it.hasNext()) {
            val f = it.next().value
            val prev = f.stroke
            if (prev == null && f.wantUp) { // nie aufgesetzt -> einfach vergessen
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
            f.lastX = f.x
            f.lastY = f.y
            if (!keepGoing) it.remove()
        }
        Diag.fingers = fingers.size
        if (count == 0) return
        busy = true
        Diag.dispatched++
        val myNo = ++dispatchNo
        // Sicherheitsnetz: kommt keine Rückmeldung von Android (z. B. beim App-Wechsel), neu starten
        handler.postDelayed({
            if (busy && dispatchNo == myNo) {
                Diag.watchdog++
                busy = false
                fingers.values.forEach { f -> f.stroke = null }
                step()
            }
        }, 300)
        val ok = try {
            svc.dispatchGesture(builder.build(), object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    Diag.completed++
                    if (dispatchNo == myNo) step()
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    // Abgebrochen – meist weil du selbst den Bildschirm berührst: kurz Pause machen
                    Diag.cancelled++
                    if (dispatchNo != myNo) return
                    fingers.values.forEach { f -> f.stroke = null }
                    pausedUntil = now() + 400
                    step()
                }
            }, handler)
        } catch (e: RuntimeException) {
            false
        }
        if (!ok) {
            Diag.failed++
            busy = false
            fingers.values.forEach { f -> f.stroke = null }
            handler.postDelayed({ kick() }, 50)
        }
    }

    companion object {
        const val SEGMENT_MS = 16L
    }
}
