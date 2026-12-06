package io.github.sds100.keymapper.base.padmapper

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.PathMeasure
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Simuliert mehrere Finger gleichzeitig über die Bedienungshilfe.
 *
 * Prinzip (wie bei Key Mapper): Ein Finger wird mit einer kurzen Berührung
 * "mit Fortsetzung" aufgesetzt – danach hält Android ihn von selbst gedrückt.
 * Es wird NUR etwas gesendet, wenn sich etwas ändert (Bewegung, neuer Finger,
 * Loslassen). Gültige Fortsetzungen reiht Android hintereinander ein, man muss
 * nicht auf eine Rückmeldung warten.
 *
 * Wichtig: Jede neue Nachricht muss ALLE noch gedrückten Finger fortsetzen,
 * sonst lehnt Android sie ab.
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

    /** Erhöht sich bei jedem Neustart; alte Rückmeldungen werden ignoriert. */
    private var generation = 0
    private var scheduled = false
    private var lastSend = 0L

    /** Android hält möglicherweise noch Finger von uns gedrückt. */
    private var open = false
    private var flushX = 1f
    private var flushY = 1f

    var maxX = 4000f
    var maxY = 4000f

    private fun cx(x: Float) = x.coerceIn(0f, maxX - 1f)
    private fun cy(y: Float) = y.coerceIn(0f, maxY - 1f)
    private fun now() = SystemClock.uptimeMillis()

    private val stepRunnable = Runnable { step() }

    /** restartAtHome: nach einem Abbruch wieder hier aufsetzen (z. B. Mitte des Joysticks). */
    fun down(x: Float, y: Float, restartAtHome: Boolean = false): Int {
        val id = nextId++
        fingers[id] = Finger(cx(x), cy(y), cx(x), cy(y), restartAtHome)
        schedule()
        return id
    }

    fun move(id: Int, x: Float, y: Float) {
        val f = fingers[id] ?: return
        if (f.wantUp) return
        f.x = cx(x)
        f.y = cy(y)
        schedule()
    }

    fun up(id: Int) {
        val f = fingers[id] ?: return
        f.wantUp = true
        schedule()
    }

    fun releaseAll() {
        fingers.values.forEach { it.wantUp = true }
        schedule()
    }

    /** Harter Neustart (z. B. beim App-Wechsel): alles vergessen, offene Finger sauber beenden. */
    fun reset() {
        val wasOpen = open || fingers.isNotEmpty()
        fingers.values.firstOrNull()?.let { flushX = it.lastX; flushY = it.lastY }
        fingers.clear()
        generation++
        handler.removeCallbacks(stepRunnable)
        scheduled = false
        if (wasOpen) flush() else open = false
    }

    /** Änderungen sammeln und höchstens alle MIN_GAP_MS senden. */
    private fun schedule() {
        if (scheduled) return
        scheduled = true
        val wait = (lastSend + MIN_GAP_MS - now()).coerceAtLeast(0)
        handler.postDelayed(stepRunnable, wait)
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

    private fun step() {
        scheduled = false
        // Nichts zu tun, wenn sich nichts geändert hat – gehaltene Finger bleiben von selbst unten
        val changed = fingers.values.any { it.stroke == null || it.wantUp || it.x != it.lastX || it.y != it.lastY }
        if (!changed) return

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
            val moved = f.x != f.lastX || f.y != f.lastY
            val path = Path()
            path.moveTo(f.lastX, f.lastY)
            if (moved) path.lineTo(f.x, f.y)
            val keepGoing = !f.wantUp
            val dur = if (moved) MOVE_MS else HOLD_MS
            val stroke = if (prev == null) {
                GestureDescription.StrokeDescription(path, 0, dur, keepGoing)
            } else {
                prev.continueStroke(path, 0, dur, keepGoing)
            }
            builder.addStroke(stroke)
            count++
            f.stroke = stroke
            if (moved) {
                // Endpunkt genau so berechnen wie Android, damit die nächste Fortsetzung passt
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
        open = anyOpen
        send(builder.build())
    }

    /** Kurze, abschließende Berührung: beendet alle offenen Finger, die Android noch hält. */
    private fun flush() {
        val path = Path().apply { moveTo(flushX, flushY) }
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 1))
            .build()
        Diag.flushes++
        open = false
        send(g)
    }

    private fun send(g: GestureDescription) {
        val gen = generation
        val sentAt = now()
        lastSend = sentAt
        Diag.dispatched++
        val ok = try {
            svc.dispatchGesture(g, object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    Diag.completed++
                    Diag.latency = ((Diag.latency * 7) + (now() - sentAt)) / 8
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    Diag.cancelled++
                    // Mehrere Abbrüche derselben Runde nur einmal behandeln
                    if (gen != generation) return
                    generation++
                    open = true
                    dropStrokes() // Finger beim nächsten Mal neu aufsetzen
                    schedule()
                }
            }, handler)
        } catch (e: RuntimeException) {
            false
        }
        if (!ok) {
            Diag.failed++
            generation++
            open = true
            dropStrokes()
            handler.postDelayed({ schedule() }, 50)
        }
    }

    companion object {
        /** Mindestabstand zwischen zwei Nachrichten an Android */
        const val MIN_GAP_MS = 8L
        /** Dauer eines Bewegungsstücks */
        const val MOVE_MS = 8L
        /** Dauer beim Aufsetzen/Halten ohne Bewegung (wie Key Mapper) */
        const val HOLD_MS = 1L
    }
}
