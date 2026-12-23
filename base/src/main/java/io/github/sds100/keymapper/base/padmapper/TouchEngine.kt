package io.github.sds100.keymapper.base.padmapper

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.PathMeasure
import android.os.Build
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
 * 7. Android gibt seine 10 Finger-Nummern erst frei, wenn alle Finger oben sind. Schickt man aber
 *    GENAU dieselbe Berührung (dasselbe StrokeDescription-Objekt, also dieselbe Kennung) noch einmal,
 *    bekommt sie ihre alte Nummer zurück (MotionEventInjector.mStrokeIdToPointerId). Deshalb wird jede
 *    Berührung pro Stelle nur einmal gebaut und immer wieder verwendet: Ein Knopf verbraucht eine
 *    Nummer, egal wie oft er gedrückt wird.
 * 6. Antwortet Android 1 s lang nicht: genauso neu aufsetzen.
 */
class TouchEngine(private val svc: AccessibilityService, private val displayId: Int = 0) {

    /** Meldet jede Antwort von Android (true = angenommen) */
    var onResult: ((Boolean) -> Unit)? = null

    /** Nachricht für unseren Bildschirm; der normale Mapper nutzt immer den eingebauten (0) */
    private fun newGesture() = GestureDescription.Builder().apply {
        if (displayId != 0 && Build.VERSION.SDK_INT >= 30) setDisplayId(displayId)
    }

    private class Finger(
        var x: Float,
        var y: Float,
        var homeX: Float,
        var homeY: Float,
        val restartAtHome: Boolean,
        /** Kurz Abheben stört nicht (Joystick, Kamera) – im Gegensatz zu gehaltenen Knöpfen wie Zielen */
        var soft: Boolean,
    ) {
        var lastX = x
        var lastY = y

        /** Versatz zwischen gewünschter und echter Aufsetz-Stelle (siehe [grid]); bleibt beim Bewegen gleich */
        var offX = 0f
        var offY = 0f
        var stroke: GestureDescription.StrokeDescription? = null
        var wantUp = false

        /** Aufsetz-Stelle (ganze Pixel) = Schlüssel für die wiederverwendbare Berührung */
        val key get() = (homeX.toLong() shl 32) or homeY.toLong()
    }

    private val handler = Handler(Looper.getMainLooper())
    private val fingers = LinkedHashMap<Int, Finger>()
    private val maxStrokes = GestureDescription.getMaxStrokeCount()
    private val endPos = FloatArray(2)

    /** Nummer der aktuell unterwegs befindlichen Nachricht (0 = keine). */
    private var inFlight = 0
    private var sendNo = 0
    private var stepPosted = false

    /** Android hält möglicherweise noch Finger von uns gedrückt. */
    private var open = false

    /** Berührung pro Aufsetz-Stelle, siehe Regel 7 */
    private val taps = HashMap<Long, GestureDescription.StrokeDescription>()

    /** Stellen, die seit dem letzten "alle Finger oben" eine von Androids 10 Nummern belegen */
    private val used = HashSet<Long>()

    private fun keyOf(x: Float, y: Float) = (sx(cx(x)).toLong() shl 32) or sy(cy(y)).toLong()

    /** Aufsetzen an dieser Stelle kostet keine neue Nummer, oder es sind noch reichlich frei */
    fun cheap(x: Float, y: Float) = keyOf(x, y) in used || used.size < ID_LIMIT - RESERVE_CAM

    fun known(x: Float, y: Float) = keyOf(x, y) in used

    private fun numbersFree() {
        used.clear()
        if (taps.size > 200) taps.clear()
    }

    var maxX = 4000f
    var maxY = 4000f

    // Android rundet jeden Punkt auf ganze Pixel (GestureDescription.getPointsForTime).
    // Wir rechnen deshalb auch nur mit ganzen Pixeln – sonst glauben wir an eine Bewegung,
    // die bei Android gar nicht ankommt.
    private fun cx(x: Float) = Math.round(x.coerceIn(0f, maxX - 1f)).toFloat()
    private fun cy(y: Float) = Math.round(y.coerceIn(0f, maxY - 1f)).toFloat()
    private fun now() = SystemClock.uptimeMillis()

    /** Größer 0: Finger setzen nur in der Mitte dieser Kästchen auf (Löcher im Fenster, siehe [DualTouch.hole]) */
    var grid = 0
    private fun sx(x: Float) = if (grid > 0) DualTouch.hole(x, maxX, grid).toFloat() else x
    private fun sy(y: Float) = if (grid > 0) DualTouch.hole(y, maxY, grid).toFloat() else y

    private val stepRunnable = Runnable {
        stepPosted = false
        step()
    }

    /** restartAtHome: nach einem Neuaufsetzen wieder hier beginnen (z. B. Mitte des Joysticks). */
    fun down(x: Float, y: Float, restartAtHome: Boolean = false, soft: Boolean = restartAtHome): Int {
        val id = nextId++
        // Mehr Finger als Android pro Nachricht erlaubt -> diesen ignorieren (ID bleibt gültig)
        if (fingers.size >= maxStrokes) return id
        val hx = sx(cx(x))
        val hy = sy(cy(y))
        fingers[id] = Finger(hx, hy, hx, hy, restartAtHome, soft).apply {
            offX = hx - cx(x)
            offY = hy - cy(y)
        }
        kick()
        return id
    }

    fun move(id: Int, x: Float, y: Float) {
        val f = fingers[id] ?: return
        if (f.wantUp) return
        f.x = cx(x + f.offX)
        f.y = cy(y + f.offY)
        kick()
    }

    /** Dieser Finger wischt nur (kein gehaltener Knopf): kurz Abheben stört nicht */
    fun soften(id: Int) {
        fingers[id]?.soft = true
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
        val builder = newGesture()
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
                restart(f)
            }
        }
        if (count == 0) return
        send(builder.build(), false)
    }

    private fun resync() {
        // Alle Finger beim nächsten Mal als neue Berührung aufsetzen.
        // Eine neue (nicht fortgesetzte) Nachricht beendet bei Android automatisch alle offenen Finger.
        numbersFree()
        fingers.entries.removeAll { it.value.wantUp }
        fingers.values.forEach { f ->
            f.stroke = null
            restart(f)
        }
        open = true
    }

    /** Joystick beginnt wieder in der Mitte, alles andere dort, wo der Finger zuletzt war */
    private fun restart(f: Finger) {
        if (f.restartAtHome) {
            f.lastX = f.homeX
            f.lastY = f.homeY
        } else {
            val dx = sx(f.lastX) - f.lastX
            val dy = sy(f.lastY) - f.lastY
            f.lastX += dx
            f.lastY += dy
            f.homeX = f.lastX
            f.homeY = f.lastY
            if (dx != 0f || dy != 0f) {
                // Ziel mitverschieben, sonst springt die Kamera um den Versatz
                f.offX += dx
                f.offY += dy
                f.x = cx(f.x + dx)
                f.y = cy(f.y + dy)
            }
        }
    }

    private fun step() {
        if (inFlight != 0) return
        // Nie aufgesetzt und schon wieder losgelassen -> einfach vergessen
        fingers.entries.removeAll { it.value.stroke == null && it.value.wantUp }

        val held = fingers.values.filter { it.stroke != null }
        // Neue Finger. An einer Stelle nie zwei gleichzeitig: Sie hätten dieselbe Nummer. Wird ein Knopf
        // sofort wieder gedrückt, kommt er in der nächsten Nachricht dran (ein paar ms später).
        val busy = held.mapTo(HashSet()) { it.key }
        var fresh = fingers.values.filter { it.stroke == null && busy.add(it.key) }

        if (held.isNotEmpty() && fresh.isNotEmpty()) {
            // Ein gehaltener Knopf (Zielen!) darf nie zwischendurch abgehoben werden
            val hard = held.any { !it.soft && !it.wantUp }
            val needed = fresh.count { it.key !in used }
            if (!hard) {
                // Nur Joystick/Kamera unten: Bevor ein Knopf gedrückt wird, lieber jetzt kurz neu aufsetzen,
                // damit beim Zielen danach genug Nummern frei sind. Die Kamera allein stört das gar nicht.
                val running = held.any { it.restartAtHome && !it.wantUp }
                val button = fresh.any { !it.soft }
                val limit = if (button) (if (running) SOFT_LIMIT_RUN else SOFT_LIMIT) else ID_LIMIT
                if (used.size + needed > limit && used.size > held.size) {
                    refreshAll()
                    return
                }
            }
            if (used.size + needed > ID_LIMIT) {
                // Alle Nummern belegt: Tasten mit eigener Nummer gehen weiter, die übrigen warten,
                // bis der gehaltene Knopf losgelassen ist
                Diag.waiting++
                var room = ID_LIMIT - used.size
                fresh = fresh.filter { it.key in used || room-- > 0 }
            }
        }
        if (fresh.isEmpty() && held.none { it.wantUp || it.x != it.lastX || it.y != it.lastY }) {
            if (fingers.isEmpty() && open) flush()
            return
        }

        // Android-Regel (MotionEventInjector.prepareToContinueOldGesture): Im ERSTEN Zeitschritt einer
        // fortgesetzten Nachricht müssen genau die bisher gehaltenen Finger stehen – nicht mehr.
        // Neue Finger setzen deshalb immer erst bei 1 ms auf.
        // Reihenfolge: erst alle gehaltenen, dann die neuen – Android nimmt den Platz in der Nachricht
        // als Finger-Index.
        val builder = newGesture()
        var count = 0
        var anyOpen = false
        var nUp = 0
        var nMove = 0
        for (f in held) {
            val moved = f.x != f.lastX || f.y != f.lastY
            val path = Path()
            path.moveTo(f.lastX, f.lastY)
            if (moved) path.lineTo(f.x, f.y)
            // WICHTIG: Alle Finger einer Nachricht enden gleichzeitig. Sonst fehlt ein kürzerer
            // Finger im letzten Zeitschritt, und Android lehnt die nächste Fortsetzung ab.
            val stroke = f.stroke!!.continueStroke(path, 0, STROKE_MS, !f.wantUp)
            builder.addStroke(stroke)
            count++
            f.stroke = stroke
            if (moved) {
                nMove++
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
            if (f.wantUp) nUp++ else anyOpen = true
        }
        var nNew = 0
        for (f in fresh) {
            if (count >= maxStrokes) break
            // Immer ohne Bewegung aufsetzen (die folgt in der nächsten Nachricht), sonst wäre die
            // Berührung nicht wiederverwendbar
            val stroke = taps.getOrPut(f.key) {
                val path = Path().apply { moveTo(f.homeX, f.homeY) }
                GestureDescription.StrokeDescription(path, NEW_DELAY_MS, STROKE_MS - NEW_DELAY_MS, true)
            }
            builder.addStroke(stroke)
            count++
            nNew++
            used += f.key
            f.stroke = stroke
            f.lastX = f.homeX
            f.lastY = f.homeY
            anyOpen = true
        }
        fingers.entries.removeAll { it.value.wantUp && it.value.stroke != null }
        Diag.fingers = fingers.size
        Diag.numbers = used.size
        lastComposition = "$count Finger: $nNew neu, $nUp hoch, $nMove bewegt"
        send(builder.build(), anyOpen)
        // Weitere Wechsel stehen noch aus -> gleich nach der Antwort weitermachen (kick in onCompleted)
    }

    /** Zusammensetzung der zuletzt gesendeten Nachricht (für die Diagnose). */
    private var lastComposition = ""

    /** Kurze Berührung in der Ecke: beendet alle offenen Finger, die Android noch hält. */
    private fun flush() {
        val path = Path().apply { moveTo(sx(1f), sy(1f)) }
        val g = newGesture()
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
                    onResult?.invoke(true)
                    Diag.latency = ((Diag.latency * 7) + (now() - sentAt)) / 8
                    if (inFlight != no) return
                    inFlight = 0
                    open = staysOpen
                    if (!staysOpen) numbersFree()
                    kick() // inzwischen gesammelte Änderungen senden
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    Diag.cancelled++
                    onResult?.invoke(false)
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
        /** Gemeinsam für alle Engines, damit nach einem Wechsel keine alte Kennung einen neuen Finger trifft */
        private var nextId = 1

        /** Einheitliche Dauer jedes Stücks (für alle Finger einer Nachricht gleich) */
        const val STROKE_MS = 8L

        /** Neue Finger in einer fortgesetzten Nachricht setzen so viel später auf */
        const val NEW_DELAY_MS = 1L

        /** Android vergibt nur die Finger-Nummern 0–9 */
        const val ID_LIMIT = 10

        /** Ab so vielen belegten Nummern wird vor einem Knopfdruck neu aufgesetzt: nur Kamera unten … */
        const val SOFT_LIMIT = 5

        /** … oder auch der Joystick (kurzer Aussetzer beim Laufen, deshalb später) */
        const val SOFT_LIMIT_RUN = 7

        /** So viele Nummern lässt die Kamera beim Aufsetzen an einer neuen Stelle für Knöpfe frei */
        const val RESERVE_CAM = 4

        /** Notfall-Neustart, wenn Android so lange nicht antwortet */
        const val WATCHDOG_MS = 1000L
    }
}
