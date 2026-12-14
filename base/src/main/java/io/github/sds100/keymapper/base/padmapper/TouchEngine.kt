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
 * Regeln, damit auch viele schnelle Tasten stabil bleiben:
 * 1. Ein Finger wird mit einer kurzen Berührung "mit Fortsetzung" aufgesetzt – danach hält
 *    Android ihn von selbst gedrückt (Prinzip wie bei Key Mapper).
 * 2. Es ist immer nur EINE Nachricht an Android unterwegs. Alles, was in der Zwischenzeit
 *    passiert (drücken, loslassen, bewegen), wird gesammelt und danach gemeinsam gesendet.
 *    So entsteht kein Stau, in dem eine Ablehnung alles Wartende mitreißt.
 * 3. Jede Nachricht führt ALLE gedrückten Finger weiter (sonst lehnt Android ab).
 *    Neue Finger kommen dabei erst 1 ms nach Beginn dazu (sonst lehnt Android ebenfalls ab).
 * 4a. Nie eine Nachricht ohne echte Änderung schicken: Android rundet auf ganze Pixel, und eine
 *    Fortsetzung, aus der keine einzige Bewegung/Berührung entsteht, wird abgelehnt.
 * 4. Höchstens so viele Finger wie Android pro Nachricht erlaubt.
 * 5. Lehnt Android ab: alle offenen Finger sauber beenden und nur die wirklich
 *    gehaltenen neu aufsetzen.
 * 6. Antwortet Android 1 s lang nicht: genauso neu aufsetzen.
 */
class TouchEngine(private val svc: AccessibilityService) {

    private class Finger(
        var x: Float,
        var y: Float,
        val homeX: Float,
        val homeY: Float,
        val restartAtHome: Boolean,
    ) {
        var lastX = x
        var lastY = y
        var stroke: GestureDescription.StrokeDescription? = null
        var wantUp = false

        /**
         * Joystick-Finger (restartAtHome): nach dem Aufsetzen so lange in der Mitte bleiben.
         * Spiele mit "schwebendem" Joystick (z. B. Arena Breakout) setzen den Mittelpunkt dort, wo der
         * Finger im ersten Bild liegt. Kommen Aufsetzen und Bewegung im selben Bild an, liegt der
         * Mittelpunkt schon am Rand -> die Figur bleibt stehen, bis man den Stick loslässt.
         */
        var settleUntil = 0L

        fun settling(now: Long) = restartAtHome && now < settleUntil
    }

    private val handler = Handler(Looper.getMainLooper())
    private val fingers = LinkedHashMap<Int, Finger>()
    private val maxStrokes = GestureDescription.getMaxStrokeCount()
    private val endPos = FloatArray(2)
    private var nextId = 1

    /** Nummer der aktuell unterwegs befindlichen Nachricht (0 = keine). */
    private var inFlight = 0
    private var sendNo = 0
    private var stepPosted = false

    /** Android hält möglicherweise noch Finger von uns gedrückt. */
    private var open = false

    /**
     * Wie viele Finger-Nummern Android seit dem letzten "alle Finger oben" vergeben hat.
     * Android hat nur 10 Nummern und gibt sie erst frei, wenn ALLE Finger oben sind.
     * Werden sie knapp, heben wir kurz alle Finger gemeinsam ab und setzen neu auf.
     */
    private var idsUsed = 0

    var maxX = 4000f
    var maxY = 4000f

    // Android rundet jeden Punkt auf ganze Pixel (GestureDescription.getPointsForTime).
    // Wir rechnen deshalb auch nur mit ganzen Pixeln – sonst glauben wir an eine Bewegung,
    // die bei Android gar nicht ankommt.
    private fun cx(x: Float) = Math.round(x.coerceIn(0f, maxX - 1f)).toFloat()
    private fun cy(y: Float) = Math.round(y.coerceIn(0f, maxY - 1f)).toFloat()
    private fun now() = SystemClock.uptimeMillis()

    private val stepRunnable = Runnable {
        stepPosted = false
        step()
    }

    /** restartAtHome: nach einem Neuaufsetzen wieder hier beginnen (z. B. Mitte des Joysticks). */
    fun down(x: Float, y: Float, restartAtHome: Boolean = false): Int {
        val id = nextId++
        // Mehr Finger als Android pro Nachricht erlaubt -> diesen ignorieren (ID bleibt gültig)
        if (fingers.size >= maxStrokes) return id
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

    /**
     * Beim App-Wechsel: alle Finger sauber abheben (über eine Fortsetzung mit Loslassen).
     * Kein hartes Neuansetzen – Androids Abbruch-Meldung beschreibt nur einen Finger,
     * die anderen blieben sonst für das Spiel "hängen".
     */
    fun reset() {
        releaseAll()
    }

    /** Etwas hat sich geändert: senden, sobald keine Nachricht mehr unterwegs ist. */
    private fun kick() {
        if (inFlight != 0 || stepPosted) return
        stepPosted = true
        handler.post(stepRunnable)
    }

    /** Alle gehaltenen Finger gleichzeitig sauber abheben (gibt Androids Finger-Nummern frei). */
    private fun refreshAll() {
        Diag.refreshes++
        val builder = GestureDescription.Builder()
        var count = 0
        val it = fingers.entries.iterator()
        while (it.hasNext()) {
            val f = it.next().value
            val prev = f.stroke
            if (prev == null) {
                if (f.wantUp) it.remove()
                continue
            }
            val path = Path().apply { moveTo(f.lastX, f.lastY) }
            builder.addStroke(prev.continueStroke(path, 0, STROKE_MS, false))
            count++
            if (f.wantUp) {
                it.remove()
            } else {
                // Gleich danach neu aufsetzen
                f.stroke = null
                if (f.restartAtHome) {
                    f.lastX = f.homeX
                    f.lastY = f.homeY
                }
            }
        }
        if (count == 0) return
        holdNewUntil = now() + REDOWN_GAP_MS
        send(builder.build(), false)
    }

    private fun resync() {
        // Alle Finger beim nächsten Mal als neue Berührung aufsetzen.
        // Eine neue (nicht fortgesetzte) Nachricht beendet bei Android automatisch alle offenen Finger.
        idsUsed = 0
        holdNewUntil = now() + REDOWN_GAP_MS
        fingers.entries.removeAll { it.value.wantUp }
        fingers.values.forEach { f ->
            f.stroke = null
            if (f.restartAtHome) {
                f.lastX = f.homeX
                f.lastY = f.homeY
            }
        }
        open = true
    }

    private val settleRunnable = Runnable { kick() }

    /**
     * Nach einem Neu-Aufsetzen (alle Finger kurz hoch) erst nach dieser Zeit wieder aufsetzen.
     * Kommen "Loslassen" und "neu Aufsetzen" im selben Bild an, verliert z. B. Unity (Arena Breakout)
     * den Finger: Der Joystick reagiert dann nicht mehr, bis man den Stick loslässt.
     */
    private var holdNewUntil = 0L
    private val gapRunnable = Runnable { kick() }

    private fun step() {
        if (inFlight != 0) return
        val t = now()
        if (t < holdNewUntil && fingers.values.none { it.stroke != null }) {
            handler.removeCallbacks(gapRunnable)
            handler.postDelayed(gapRunnable, holdNewUntil - t)
            return
        }
        val changed = fingers.values.any {
            it.stroke == null || it.wantUp || ((it.x != it.lastX || it.y != it.lastY) && !it.settling(t))
        }
        if (!changed) {
            // Nur ein Joystick wartet noch in der Mitte -> danach weitermachen
            val wait = fingers.values.filter { it.settling(t) && (it.x != it.lastX || it.y != it.lastY) }
                .minOfOrNull { it.settleUntil }
            if (wait != null) {
                handler.removeCallbacks(settleRunnable)
                handler.postDelayed(settleRunnable, (wait - t).coerceAtLeast(1L))
            }
            return
        }

        // Gehen Androids Finger-Nummern aus? Dann erst alle kurz abheben.
        val newStrokes = fingers.values.count { it.stroke == null && !it.wantUp }
        val held = fingers.values.count { it.stroke != null }
        if (newStrokes > 0 && held > 0 && idsUsed + newStrokes > ID_LIMIT) {
            refreshAll()
            return
        }

        // Android-Regel (MotionEventInjector.prepareToContinueOldGesture): Im ERSTEN Zeitschritt einer
        // fortgesetzten Nachricht müssen genau die bisher gehaltenen Finger stehen – nicht mehr.
        // Ein neuer Finger, der bei 0 ms beginnt, wird mitgezählt -> Android bricht ALLES ab.
        // Deshalb setzen neue Finger in so einer Nachricht erst 1 ms später auf.
        val continuing = fingers.values.any { it.stroke != null }

        val builder = GestureDescription.Builder()
        var count = 0
        var anyOpen = false
        var nNew = 0
        var nUp = 0
        var nMove = 0
        val it = fingers.entries.iterator()
        while (it.hasNext()) {
            val f = it.next().value
            val prev = f.stroke
            if (prev == null && f.wantUp) {
                // Nie (neu) aufgesetzt -> einfach vergessen
                it.remove()
                continue
            }
            if (count >= maxStrokes) continue
            val isNew = prev == null
            val ending = f.wantUp
            if (isNew && f.restartAtHome) f.settleUntil = t + SETTLE_MS
            // Ein Joystick-Finger bewegt sich erst, wenn er sich in der Mitte "gesetzt" hat
            val moved = (f.x != f.lastX || f.y != f.lastY) && !f.settling(t)
            val path = Path()
            path.moveTo(f.lastX, f.lastY)
            if (moved) path.lineTo(f.x, f.y)
            val keepGoing = !ending
            // WICHTIG: Alle Finger einer Nachricht bekommen dieselbe Dauer. Sonst fehlt ein kürzerer
            // Finger im letzten Zeitschritt, und Android lehnt die nächste Fortsetzung ab.
            val dur = STROKE_MS
            val stroke = if (prev == null) {
                if (continuing) {
                    // Gleiches Ende wie alle anderen, aber nicht im ersten Zeitschritt
                    GestureDescription.StrokeDescription(path, NEW_DELAY_MS, dur - NEW_DELAY_MS, keepGoing)
                } else {
                    GestureDescription.StrokeDescription(path, 0, dur, keepGoing)
                }
            } else {
                prev.continueStroke(path, 0, dur, keepGoing)
            }
            builder.addStroke(stroke)
            count++
            if (prev == null) idsUsed++
            f.stroke = stroke
            if (moved) {
                // Endpunkt genau so berechnen wie Android, damit die nächste Fortsetzung passt
                val pm = PathMeasure(path, false)
                if (pm.getPosTan(pm.length, endPos, null)) {
                    f.lastX = Math.round(endPos[0]).toFloat()
                    f.lastY = Math.round(endPos[1]).toFloat()
                } else {
                    f.lastX = f.x
                    f.lastY = f.y
                }
            }
            if (isNew) nNew++
            if (!keepGoing) nUp++
            if (moved) nMove++
            if (keepGoing) anyOpen = true else it.remove()
        }
        Diag.fingers = fingers.size
        lastComposition = "$count Finger: $nNew neu, $nUp hoch, $nMove bewegt"

        if (count == 0) {
            // Nichts mehr gehalten, aber Android hält evtl. noch alte Finger -> sauber beenden
            if (open) flush()
            return
        }
        send(builder.build(), anyOpen)
        // Weitere Wechsel stehen noch aus -> gleich nach der Antwort weitermachen (kick in onCompleted)
        fingers.values.filter { it.settling(t) }.minOfOrNull { it.settleUntil }?.let { until ->
            handler.removeCallbacks(settleRunnable)
            handler.postDelayed(settleRunnable, (until - t).coerceAtLeast(1L))
        }
    }

    /** Zusammensetzung der zuletzt gesendeten Nachricht (für die Diagnose). */
    private var lastComposition = ""

    /** Kurze Berührung in der Ecke: beendet alle offenen Finger, die Android noch hält. */
    private fun flush() {
        val path = Path().apply { moveTo(1f, 1f) }
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 1))
            .build()
        Diag.flushes++
        send(g, false)
    }

    private fun send(g: GestureDescription, staysOpen: Boolean) {
        val no = ++sendNo
        inFlight = no
        val comp = lastComposition
        val sentAt = now()
        Diag.dispatched++

        // Sicherheitsnetz: 1 s keine Antwort -> neu aufsetzen
        handler.postDelayed({
            if (inFlight == no) {
                Diag.watchdog++
                inFlight = 0
                resync()
                kick()
            }
        }, WATCHDOG_MS)

        val ok = try {
            svc.dispatchGesture(g, object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    Diag.completed++
                    Diag.latency = ((Diag.latency * 7) + (now() - sentAt)) / 8
                    if (inFlight != no) return
                    inFlight = 0
                    open = staysOpen
                    if (!staysOpen) idsUsed = 0
                    kick() // inzwischen gesammelte Änderungen senden
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    Diag.cancelled++
                    Diag.lastRejected = comp
                    if (inFlight != no) return
                    inFlight = 0
                    resync()
                    kick()
                }
            }, handler)
        } catch (e: RuntimeException) {
            false
        }
        if (!ok) {
            Diag.failed++
            inFlight = 0
            resync()
            handler.postDelayed({ kick() }, 50)
        }
    }

    companion object {
        /** Einheitliche Dauer jedes Stücks (für alle Finger einer Nachricht gleich) */
        const val STROKE_MS = 8L

        /** Neue Finger in einer fortgesetzten Nachricht setzen so viel später auf */
        const val NEW_DELAY_MS = 1L

        /** So lange bleibt ein neu aufgesetzter Joystick-Finger in der Mitte (gut 3 Bilder bei 60 Hz) */
        const val SETTLE_MS = 50L

        /** Pause zwischen "alle Finger hoch" und neu Aufsetzen (gut 2 Bilder bei 60 Hz) */
        const val REDOWN_GAP_MS = 40L

        /** Android vergibt nur die Finger-Nummern 0–9 */
        const val ID_LIMIT = 10

        /** Notfall-Neustart, wenn Android so lange nicht antwortet */
        const val WATCHDOG_MS = 1000L
    }
}
