package io.github.sds100.keymapper.base.padmapper

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/** Wohin die Tastatur schreibt: ein Textfeld irgendeiner App oder ein Feld in PadDeck */
interface TypeTarget {
    fun insert(text: String)
    fun backspace()
    fun moveCursor(d: Int)
    fun enter()
    fun close()

    /** Text vor dem Cursor (für Vorschläge und die Vorschauzeile); leer, wenn unbekannt */
    fun before(): String

    /** [n] Zeichen vor dem Cursor durch [text] ersetzen */
    fun replace(n: Int, text: String)

    /** Passwortfeld: keine Vorschau, keine Vorschläge */
    val secret: Boolean
    val enterLabel: String

    /** Anderen Tastaturen Platz machen; null = Taste nicht anzeigen */
    val switchKeyboard: (() -> Unit)?

    /** Steuerkreuz über den oberen Rand hinaus; false = dort ist nichts */
    fun leaveUp(): Boolean = false
}

/** Wortvorschläge aus festen Listen (Deutsch/Englisch). Getipptes wird nie gespeichert. */
object WordList {
    @Volatile
    private var words: List<String> = emptyList()
    private var lang = ""

    fun load(ctx: Context) {
        val want = if (Lang.en) "en" else "de"
        if (lang == want) return
        lang = want
        val app = ctx.applicationContext
        Thread {
            words = try {
                app.assets.open("words/$want.txt").bufferedReader().readLines().filter { it.isNotEmpty() }
            } catch (_: Exception) {
                emptyList()
            }
        }.start()
    }

    fun suggest(typed: String, max: Int = 3): List<String> {
        if (typed.length < 2) return emptyList()
        val low = typed.lowercase()
        val out = ArrayList<String>()
        for (w in words) {
            if (w.length > low.length && w.startsWith(low, ignoreCase = true)) {
                out += w
                if (out.size == max) break
            }
        }
        // Vertippt? Wörter mit gleichem Anfang und genau einem falschen Buchstaben
        if (out.size < max && low.length >= 4) {
            for (w in words) {
                if (w.length != low.length || w.first().lowercaseChar() != low.first() || w in out) continue
                if (w.indices.count { w[it].lowercaseChar() != low[it] } == 1) {
                    out += w
                    if (out.size == max) break
                }
            }
        }
        return out.map {
            when {
                typed.length > 1 && typed.all { c -> c.isUpperCase() } -> it.uppercase()
                typed.first().isUpperCase() -> it.replaceFirstChar { c -> c.uppercaseChar() }
                else -> it
            }
        }
    }
}

/**
 * Tastatur für den Controller. Zwei Arten zu tippen:
 *  - beide Sticks: der linke zeigt auf die linke Hälfte, der rechte auf die rechte, L2/R2 tippen
 *  - Steuerkreuz und A wie auf einer Konsole
 * Antippen mit dem Finger geht auch.
 */
@SuppressLint("ViewConstructor")
class PadKeysView(ctx: Context, private val target: TypeTarget) : View(ctx) {
    private class Key(val label: String, val text: String? = null, val act: Act? = null, val span: Int = 1)
    private enum class Act { SHIFT, SYMBOLS, BACK, SPACE, ENTER, GLOBE, LEFT, RIGHT }

    private val d = resources.displayMetrics.density
    private val accent = 0xFFFFFFFF.toInt()
    private val main = Handler(Looper.getMainLooper())

    private var symbols = false
    private var shift = false
    private var caps = false

    // Steuerkreuz-Cursor
    private var row = 2
    private var col = 4
    private var dpad = true

    /** Zeile -1: Auswahl in den Vorschlägen */
    private var words: List<String> = emptyList()

    // Stick-Cursor je Hälfte
    private class Cur(var r: Int, var c: Int, var live: Boolean = false)
    private val curL = Cur(2, 2)
    private val curR = Cur(2, 7)
    private var flash: Pair<Int, Int>? = null

    private var rows: List<List<Key>> = build()
    private val cols get() = if (Lang.en) 10 else 11

    init {
        WordList.load(ctx)
        refresh()
    }

    private fun chars(s: String) = s.map { Key(it.toString(), it.toString()) }

    private fun build(): List<List<Key>> {
        val de = !Lang.en
        val top = chars("1234567890") + if (de) chars("ß") else emptyList()
        val mid = when {
            symbols && de -> listOf(chars("@#€_&-+()/%"), chars("*\"':;!?<>=~"), chars("[]{}^°§$£|\\"))
            symbols -> listOf(chars("@#$€&-+()/"), chars("*\"':;!?<>="), chars("[]{}^_~%|\\"))
            de -> listOf(chars("qwertzuiopü"), chars("asdfghjklöä"), chars("yxcvbnm,.-?"))
            else -> listOf(chars("qwertyuiop"), chars("asdfghjkl'"), chars("zxcvbnm,.?"))
        }
        val globe = target.switchKeyboard != null
        val n = if (de) 11 else 10
        val bottom = ArrayList<Key>()
        bottom += Key("⇧", act = Act.SHIFT)
        bottom += Key(if (symbols) "abc" else "?123", act = Act.SYMBOLS)
        if (globe) bottom += Key("🌐", act = Act.GLOBE)
        val used = bottom.size + 2 + 1 + 1
        bottom += Key(tr("Leerzeichen", "Space"), act = Act.SPACE, span = n - used)
        bottom += Key("◀", act = Act.LEFT)
        bottom += Key("▶", act = Act.RIGHT)
        bottom += Key("⌫", act = Act.BACK)
        bottom += Key("⏎", act = Act.ENTER)
        return listOf(top) + mid + listOf(bottom)
    }

    /** Nach jeder Eingabe: Vorschläge und automatische Großschreibung am Satzanfang */
    fun refresh() {
        val b = if (target.secret) "" else target.before()
        words = if (target.secret || symbols) emptyList() else WordList.suggest(b.takeLastWhile { it.isLetter() || it == '\'' })
        if (row == -1 && words.isEmpty()) row = 0
        invalidate()
    }

    /** Beim Öffnen eines Feldes: groß anfangen, wenn das Feld es verlangt */
    fun setShift(on: Boolean) {
        if (!caps) shift = on
        invalidate()
    }

    /** Taste an einer Rasterposition; breite Tasten decken mehrere Spalten ab */
    private fun keyAt(r: Int, c: Int): Key? {
        val line = rows.getOrNull(r) ?: return null
        var x = 0
        for (k in line) {
            if (c < x + k.span) return k
            x += k.span
        }
        return line.lastOrNull()
    }

    private fun startOf(r: Int, k: Key): Int {
        var x = 0
        for (q in rows[r]) {
            if (q === k) return x
            x += q.span
        }
        return x
    }

    private fun press(r: Int, c: Int) {
        val k = keyAt(r, c) ?: return
        flash = r to startOf(r, k)
        main.postDelayed({
            flash = null
            invalidate()
        }, 90)
        Haptics.tick()
        when (k.act) {
            null -> type(k.text.orEmpty())
            Act.SHIFT -> toggleShift()
            Act.SYMBOLS -> toggleSymbols()
            Act.BACK -> back()
            Act.SPACE -> type(" ")
            Act.ENTER -> target.enter()
            Act.GLOBE -> target.switchKeyboard?.invoke()
            Act.LEFT -> target.moveCursor(-1)
            Act.RIGHT -> target.moveCursor(1)
        }
        refresh()
    }

    private fun type(t: String) {
        target.insert(if (shift || caps) t.uppercase().let { if (t == "ß") "ß" else it } else t)
        if (shift && !caps) shift = false
        // Neuer Satz
        if (t == " " && Regex("[.!?] $").containsMatchIn(target.before()) && !target.secret) shift = true
    }

    private fun back() = target.backspace()

    private var shiftAt = 0L
    private fun toggleShift() {
        val now = SystemClock.uptimeMillis()
        when {
            caps -> {
                caps = false
                shift = false
            }
            shift && now - shiftAt < 450 -> caps = true
            else -> shift = !shift
        }
        shiftAt = now
    }

    private fun toggleSymbols() {
        symbols = !symbols
        rows = build()
    }

    private fun accept(i: Int) {
        val w = words.getOrNull(i) ?: return
        val part = target.before().takeLastWhile { it.isLetter() || it == '\'' }
        target.replace(part.length, "$w ")
        shift = false
        Haptics.tick()
        refresh()
    }

    // ------------------------------------------------------------------ Controller

    /** true = von der Tastatur verarbeitet */
    private var dirCode = 0
    private var dirAt = 0L
    private var dirHat = false

    /** Manche Controller melden das Steuerkreuz als Taste und als Achse – jeder Druck zählt nur einmal */
    private fun doubled(code: Int, repeat: Int, hat: Boolean): Boolean {
        if (code != KeyEvent.KEYCODE_DPAD_UP && code != KeyEvent.KEYCODE_DPAD_DOWN &&
            code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT
        ) {
            return false
        }
        if (repeat > 0) return !hat && (hatX != 0 || hatY != 0)
        val now = SystemClock.uptimeMillis()
        if (code == dirCode && hat != dirHat && now - dirAt < 40) return true
        dirCode = code
        dirAt = now
        dirHat = hat
        return false
    }

    fun onPad(code: Int, repeat: Int, hat: Boolean = false): Boolean {
        if (doubled(code, repeat, hat)) return true
        val first = repeat == 0
        when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                dpad = true
                when {
                    row > 0 -> row--
                    row == 0 && words.isNotEmpty() -> {
                        row = -1
                        col = (col * words.size / cols).coerceIn(0, words.size - 1)
                    }
                    first && !target.leaveUp() -> row = rows.size - 1
                }
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                dpad = true
                if (row == -1) col = ((col + 0.5f) * cols / words.size.coerceAtLeast(1)).toInt().coerceIn(0, cols - 1)
                row = if (row >= rows.size - 1) 0 else row + 1
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                dpad = true
                val dir = if (code == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1
                if (row == -1) {
                    col = (col + dir + words.size) % words.size.coerceAtLeast(1)
                } else {
                    val k = keyAt(row, col)
                    val s = if (k != null) startOf(row, k) else col
                    val next = if (dir < 0) s - 1 else s + (k?.span ?: 1)
                    col = (next + cols) % cols
                }
            }
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER -> if (first) {
                if (row == -1) accept(col) else press(row, col)
            }
            KeyEvent.KEYCODE_BUTTON_L2 -> if (first) trigger(curL)
            KeyEvent.KEYCODE_BUTTON_R2 -> if (first) trigger(curR)
            KeyEvent.KEYCODE_BUTTON_X -> {
                back()
                refresh()
            }
            KeyEvent.KEYCODE_BUTTON_Y -> if (first) {
                Haptics.tick()
                type(" ")
                refresh()
            }
            KeyEvent.KEYCODE_BUTTON_L1 -> {
                target.moveCursor(-1)
                refresh()
            }
            KeyEvent.KEYCODE_BUTTON_R1 -> {
                target.moveCursor(1)
                refresh()
            }
            KeyEvent.KEYCODE_BUTTON_THUMBL -> if (first) toggleShift()
            KeyEvent.KEYCODE_BUTTON_THUMBR -> if (first) {
                toggleSymbols()
                refresh()
            }
            KeyEvent.KEYCODE_BUTTON_START -> if (first) target.enter()
            KeyEvent.KEYCODE_BUTTON_SELECT -> if (first) accept(0)
            KeyEvent.KEYCODE_BUTTON_B -> if (first) target.close()
            else -> return false
        }
        invalidate()
        return true
    }

    private var trigAt = longArrayOf(0L, 0L)

    /** Manche Controller melden L2/R2 als Taste und als Achse – nur einmal tippen */
    private fun trigger(c: Cur) {
        val i = if (c === curL) 0 else 1
        val now = SystemClock.uptimeMillis()
        if (now - trigAt[i] < 140) return
        trigAt[i] = now
        dpad = false
        press(c.r, c.c)
    }

    private var ltDown = false
    private var rtDown = false
    private var hatX = 0
    private var hatY = 0

    fun onStick(e: MotionEvent): Boolean {
        if (e.source and InputDevice.SOURCE_JOYSTICK != InputDevice.SOURCE_JOYSTICK) return false
        val half = (cols + 1) / 2
        point(curL, e.getAxisValue(MotionEvent.AXIS_X), e.getAxisValue(MotionEvent.AXIS_Y), 0, half)
        val z = e.device?.getMotionRange(MotionEvent.AXIS_Z, e.source)
        val useZ = z == null || z.min < -0.5f
        point(
            curR,
            e.getAxisValue(if (useZ) MotionEvent.AXIS_Z else MotionEvent.AXIS_RX),
            e.getAxisValue(if (useZ) MotionEvent.AXIS_RZ else MotionEvent.AXIS_RY),
            cols - half,
            half,
        )
        val l = max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE))
        val r = max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS))
        if (!ltDown && l > 0.5f) {
            ltDown = true
            trigger(curL)
        } else if (l < 0.3f) {
            ltDown = false
        }
        if (!rtDown && r > 0.5f) {
            rtDown = true
            trigger(curR)
        } else if (r < 0.3f) {
            rtDown = false
        }
        // Steuerkreuz als Achse
        // Bei schnellem Tippen kann Android mehrere Zwischenstände in einer Meldung bündeln: alle ansehen
        for (h in 0 until e.historySize) {
            hat(e.getHistoricalAxisValue(MotionEvent.AXIS_HAT_X, h).roundToInt(), e.getHistoricalAxisValue(MotionEvent.AXIS_HAT_Y, h).roundToInt())
        }
        hat(e.getAxisValue(MotionEvent.AXIS_HAT_X).roundToInt(), e.getAxisValue(MotionEvent.AXIS_HAT_Y).roundToInt())
        return true
    }

    private fun hat(hx: Int, hy: Int) {
        if (hx != hatX) {
            hatX = hx
            holdX = hold(holdX, if (hx < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT, hx != 0)
        }
        if (hy != hatY) {
            hatY = hy
            holdY = hold(holdY, if (hy < 0) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN, hy != 0)
        }
    }

    private var holdX: Runnable? = null
    private var holdY: Runnable? = null

    /**
     * Drücken und bei Gedrückthalten wiederholen. Die Wiederholung des vorigen Drucks wird immer beendet –
     * sonst springt die Auswahl bei schnellem Tippen doppelt.
     */
    private fun hold(old: Runnable?, code: Int, pressed: Boolean): Runnable? {
        old?.let { main.removeCallbacks(it) }
        if (!pressed) return null
        onPad(code, 0, hat = true)
        val step = object : Runnable {
            private var n = 1
            override fun run() {
                if (!isAttachedToWindow) return
                onPad(code, n++, hat = true)
                main.postDelayed(this, 90)
            }
        }
        main.postDelayed(step, 380)
        return step
    }

    /**
     * Stick zeigt direkt auf eine Taste: Mitte = Grundstellung, Anschlag = Rand. Der runde Stickweg wird auf das
     * Rechteck gestreckt, damit auch die Ecken erreichbar sind. An den Grenzen bleibt die Auswahl etwas kleben.
     */
    private fun point(cur: Cur, x: Float, y: Float, from: Int, n: Int) {
        val r = hypot(x, y)
        val live = r > 0.14f
        if (!live && !cur.live) return
        cur.live = live
        if (live) dpad = false
        val m = max(abs(x), abs(y)).coerceAtLeast(0.001f)
        val k = if (live) (r / m) * 1.08f else 0f
        val u = ((x * k).coerceIn(-1f, 1f) + 1f) / 2f * n - 0.5f
        val v = ((y * k).coerceIn(-1f, 1f) + 1f) / 2f * rows.size - 0.5f
        val c = cur.c - from
        val nc = if (abs(u - c) > 0.62f) u.roundToInt().coerceIn(0, n - 1) else c
        val nr = if (abs(v - cur.r) > 0.62f) v.roundToInt().coerceIn(0, rows.size - 1) else cur.r
        if (nc != c || nr != cur.r) {
            cur.c = nc + from
            cur.r = nr
            SoundFx.move()
        }
        invalidate()
    }

    // ------------------------------------------------------------------ Zeichnen

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val rect = RectF()

    private val headH get() = 40f * d
    private val footH get() = 20f * d

    override fun onMeasure(w: Int, h: Int) {
        val width = MeasureSpec.getSize(w)
        val screen = resources.displayMetrics.heightPixels
        // Höchstens knapp die Hälfte des Bildschirms, damit vom Spiel genug zu sehen bleibt
        val want = minOf((headH + footH + 5 * 46f * d).toInt(), (screen * 0.5f).toInt())
        setMeasuredDimension(width, if (MeasureSpec.getMode(h) == MeasureSpec.EXACTLY) MeasureSpec.getSize(h) else want)
    }

    private val side get() = max(8f * d, (width - 900f * d) / 2f)

    private fun cell(r: Int, start: Int, span: Int, out: RectF) {
        val cw = (width - 2 * side) / cols
        val rh = (height - headH - footH) / rows.size
        val g = 2.5f * d
        out.set(side + start * cw + g, headH + r * rh + g, side + (start + span) * cw - g, headH + (r + 1) * rh - g)
    }

    override fun onDraw(c: Canvas) {
        p.color = 0xD6101217.toInt()
        rect.set(0f, 0f, width.toFloat(), height + 30f * d)
        c.drawRoundRect(rect, 22f * d, 22f * d, p)
        head(c)
        for ((r, line) in rows.withIndex()) {
            var x = 0
            for (k in line) {
                cell(r, x, k.span, rect)
                val onPadCur = dpad && r == row && col >= x && col < x + k.span
                val onL = !dpad && curL.r == r && curL.c >= x && curL.c < x + k.span
                val onR = !dpad && curR.r == r && curR.c >= x && curR.c < x + k.span
                val hot = flash?.first == r && flash?.second == x
                val on = onPadCur || onL || onR
                val lit = k.act == Act.SHIFT && (shift || caps)
                p.style = Paint.Style.FILL
                p.color = when {
                    hot || onPadCur -> accent
                    onL -> 0xFF8FC2FF.toInt()
                    onR -> 0xFFFFC48F.toInt()
                    lit -> 0x66FFFFFF
                    k.act != null -> 0x1FFFFFFF
                    else -> 0x33FFFFFF
                }
                c.drawRoundRect(rect, 9f * d, 9f * d, p)
                tp.color = if (hot || on) 0xFF111111.toInt() else 0xFFFFFFFF.toInt()
                tp.textSize = (if (k.act == null) 19f else 14f) * d
                val label = if (k.act == null && (shift || caps) && k.label != "ß") k.label.uppercase() else k.label
                c.drawText(if (k.act == Act.SHIFT && caps) "⇪" else label, rect.centerX(), rect.centerY() - (tp.ascent() + tp.descent()) / 2, tp)
                x += k.span
            }
        }
        if (InputMode.touch && !KeyboardSwitch.padConnected()) return
        tp.color = 0x99FFFFFF.toInt()
        tp.textSize = 11f * d
        c.drawText(
            trk(
                "L2/R2 tippen   X löschen   Y Leerzeichen   L1/R1 Cursor   L3 groß   R3 Zeichen   ☰ ${target.enterLabel}   B schließen",
                "L2/R2 type   X delete   Y space   L1/R1 cursor   L3 shift   R3 symbols   ☰ ${target.enterLabel}   B close",
            ),
            width / 2f, height - 6f * d, tp,
        )
    }

    private fun wordRect(i: Int, out: RectF) {
        val w = (width - 2 * side) * 0.56f / 3
        val x0 = width - side - w * words.size
        out.set(x0 + i * w + 3 * d, 5f * d, x0 + (i + 1) * w - 3 * d, headH - 4f * d)
    }

    private fun head(c: Canvas) {
        // links: was gerade im Feld steht (in vielen Spielen verdeckt die Tastatur das Feld)
        if (!target.secret) {
            val t = target.before().substringAfterLast('\n').takeLast(40) + "|"
            tp.textAlign = Paint.Align.LEFT
            tp.color = 0xCCFFFFFF.toInt()
            tp.textSize = 15f * d
            val room = (width - 2 * side) * 0.42f
            var s = t
            while (s.length > 2 && tp.measureText(s) > room) s = s.drop(1)
            c.drawText(s, side + 6 * d, headH / 2 - (tp.ascent() + tp.descent()) / 2, tp)
            tp.textAlign = Paint.Align.CENTER
        }
        for (i in words.indices) {
            wordRect(i, rect)
            val on = dpad && row == -1 && col == i
            p.color = if (on) accent else 0x26FFFFFF
            c.drawRoundRect(rect, 8f * d, 8f * d, p)
            tp.color = if (on) 0xFF111111.toInt() else 0xFFFFFFFF.toInt()
            tp.textSize = 14f * d
            var s = words[i]
            while (s.length > 3 && tp.measureText(s) > rect.width() - 10 * d) s = s.dropLast(1)
            c.drawText(if (s == words[i]) s else "$s…", rect.centerX(), rect.centerY() - (tp.ascent() + tp.descent()) / 2, tp)
        }
    }

    // ------------------------------------------------------------------ Antippen

    private val repeatBack = object : Runnable {
        override fun run() {
            back()
            refresh()
            main.postDelayed(this, 60)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val x = e.getX(i)
                val y = e.getY(i)
                if (y < headH) {
                    for (w in words.indices) {
                        wordRect(w, rect)
                        if (rect.contains(x, y)) accept(w)
                    }
                } else {
                    val cw = (width - 2 * side) / cols
                    val rh = (height - headH - footH) / rows.size
                    val r = ((y - headH) / rh).toInt()
                    val cc = ((x - side) / cw).toInt()
                    if (r in rows.indices && cc in 0 until cols) {
                        if (keyAt(r, cc)?.act == Act.BACK) main.postDelayed(repeatBack, 400)
                        press(r, cc)
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_UP -> main.removeCallbacks(repeatBack)
        }
        return true
    }

    override fun onDetachedFromWindow() {
        main.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }
}
