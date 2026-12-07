package io.github.sds100.keymapper.base.padmapper

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Editor über dem Spiel (Aufbau ähnlich wie Mantis):
 * - "+ Taste": Controller-Taste drücken -> Knopf erscheint -> hinschieben
 * - "+ Kombi": zwei Tasten nacheinander drücken (z. B. LT + RT) -> kleiner Tipp-Punkt
 * - "+ L-Stick" / "+ R-Stick": Joystick bzw. Kamera-Bereich
 * - Element antippen -> Einstellungen: Klick (normal / 0,5 s halten / MOBA mit Stick-Wahl;
 *   kurz ergibt sich automatisch), Reihenfolge (1X, 2X, 3X …), Löschen
 * - Pfeil am ausgewählten Element ziehen = Größe ändern (MOBA: zweiter Pfeil = Zielweite)
 *
 * Getippt wird immer genau in der Mitte (dem kleinen +), egal wie groß das Element ist.
 */
class EditorOverlay(
    private val gm: GamepadMode,
    private val profile: Profile,
    private val onDone: () -> Unit,
) {
    private val svc: Context = gm.ctx

    /** 0 = nichts, 1 = Taste lernen, 2 = Kombi erste Taste, 3 = Kombi zweite Taste, 4 = Zielen-Taste */
    private var learnStep = 0
    private var comboFirst = 0

    /** true = wartet auf eine Controller-Taste */
    val learning get() = learnStep != 0

    private var selected: Element? = null
        set(v) {
            field = v
            if (v != null) copyOpen = false
        }

    /** Zahnrad am Stick geöffnet: Empfindlichkeit einstellen */
    private var gearOpen = false
    private var copyOpen = false

    private fun stickSettings(e: Element) =
        if (e.type == ElemType.CAMERA || e.src == StickSrc.RIGHT) profile.right else profile.left

    private fun sensSlider(title: String, value: Float, onChange: (Float) -> Unit): View =
        svc.slider(title, 0.1f, 5f, value, { fmtPct(it) }) {
            onChange((Math.round(it * 20f) / 20f).coerceIn(0.1f, 5f))
            ProfileStore.save()
        }.apply {
            minimumWidth = svc.dp(320)
            getChildAt(1)?.minimumWidth = svc.dp(320)
        }

    private val root = FrameLayout(svc)
    private val board = Board()
    private val hint = svc.label("", 14f)
    private val rows = svc.column()
    private val panel = svc.column()

    init {
        root.setBackgroundColor(0x55000000)
        root.addView(board, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        val bar = svc.row().apply {
            background = rounded(0xEE1C1F26.toInt(), svc.dp(18).toFloat())
            setPadding(svc.dp(8), svc.dp(6), svc.dp(8), svc.dp(6))
        }
        // Profile 1..5 dieses Spiels
        val active = profile.slot
        for (i in 0 until ProfileStore.MAX_SLOTS) {
            val used = ProfileStore.slot(profile.pkg, i)?.elements?.isNotEmpty() == true || i == active
            val c = svc.chip("P${i + 1}", active = i == active) { gm.switchSlot(i) }
            if (!used) c.alpha = 0.45f
            bar.addInline(c, if (i == ProfileStore.MAX_SLOTS - 1) 14 else 4)
        }
        bar.addInline(
            svc.chip(tr("Kopieren", "Copy")) {
                copyOpen = !copyOpen
                learnStep = 0
                selected = null
                refreshPanel()
                board.invalidate()
            },
            14,
        )
        bar.addInline(svc.chip(tr("+ Taste", "+ Button")) { startLearn(1) }, 6)
        bar.addInline(svc.chip(tr("+ Kombi", "+ Combo")) { startLearn(2) }, 6)
        bar.addInline(svc.chip("+ L-Stick") { addStick(StickSrc.LEFT) }, 6)
        bar.addInline(svc.chip("+ R-Stick") { addStick(StickSrc.RIGHT) }, 6)
        bar.addInline(svc.chip(tr("Fertig", "Done"), active = true) { onDone() }, 0)
        val barScroll = HorizontalScrollView(svc).apply {
            isHorizontalScrollBarEnabled = false
            addView(bar)
        }
        root.addView(
            barScroll,
            FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
                .apply { topMargin = svc.dp(10) },
        )

        panel.background = rounded(0xEE1C1F26.toInt(), svc.dp(18).toFloat())
        panel.setPadding(svc.dp(14), svc.dp(10), svc.dp(14), svc.dp(10))
        panel.add(hint)
        panel.add(rows, 6)
        root.addView(
            panel,
            FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
                .apply { bottomMargin = svc.dp(12) },
        )
        refreshPanel()
    }

    fun show(wm: WindowManager) {
        val lp = WindowManager.LayoutParams(
            MATCH_PARENT, MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        )
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        wm.addView(root, lp)
    }

    fun dismiss(wm: WindowManager) {
        try {
            wm.removeView(root)
        } catch (_: Exception) {
        }
    }

    fun refresh() {
        board.invalidate()
    }

    /** Stick-Bewegung kam an (zur Kontrolle, ob die Tastatur-Leitung funktioniert). */
    fun onStickSignal() {
        if (!learning && selected == null) refreshPanel()
    }

    /** Controller-Taste gedrückt, während auf eine Taste gewartet wird. */
    fun onLearn(code: Int) {
        when (learnStep) {
            4 -> {
                learnStep = 0
                selected?.let { stickSettings(it).aimKey = code }
                ProfileStore.save()
            }
            1 -> {
                learnStep = 0
                val e = Element(type = ElemType.BUTTON, x = 0.5f, y = 0.5f, size = 0.09f, key = code)
                profile.elements.add(e)
                selected = e
            }
            2 -> {
                comboFirst = code
                learnStep = 3
            }
            3 -> {
                if (code == comboFirst) return
                learnStep = 0
                val e = Element(type = ElemType.BUTTON, x = 0.5f, y = 0.5f, size = 0.05f, key = comboFirst, key2 = code)
                profile.elements.add(e)
                selected = e
            }
            else -> return
        }
        refreshPanel()
        board.invalidate()
    }

    private fun startLearn(step: Int) {
        copyOpen = false
        learnStep = step
        comboFirst = 0
        selected = null
        refreshPanel()
        board.invalidate()
    }

    private fun addStick(src: StickSrc) {
        learnStep = 0
        val e = if (src == StickSrc.LEFT) {
            Element(type = ElemType.JOYSTICK, x = 0.2f, y = 0.7f, size = 0.12f, src = src)
        } else {
            Element(type = ElemType.CAMERA, x = 0.7f, y = 0.45f, w = 0.45f, h = 0.6f, src = src)
        }
        profile.elements.add(e)
        selected = e
        refreshPanel()
        board.invalidate()
    }

    // ---------- Reihenfolge ----------

    private fun seqGroup(e: Element) = profile.elements.filter {
        it.type == ElemType.BUTTON && it.key2 == 0 && it.key == e.key && it.press == e.press && it.seq > 0
    }

    /** Weiteren Punkt in der Reihenfolge anlegen (1X -> 2X -> 3X …). */
    private fun addNext(e: Element) {
        if (e.seq == 0) {
            val existing = seqGroup(e)
            e.seq = (existing.maxOfOrNull { it.seq } ?: 0) + 1
        }
        val n = (seqGroup(e).maxOfOrNull { it.seq } ?: e.seq) + 1
        val ne = Element(
            type = ElemType.BUTTON,
            x = (e.x + 0.07f).coerceIn(0.03f, 0.97f),
            y = e.y,
            size = e.size,
            key = e.key,
            mode = e.mode,
            press = e.press,
            seq = n,
            aimR = e.aimR,
            aimSrc = e.aimSrc,
        )
        profile.elements.add(ne)
        selected = ne
    }

    /** Nach dem Löschen: Reihenfolge lückenlos neu nummerieren. */
    private fun renumber(key: Int, press: PressType) {
        val g = profile.elements.filter {
            it.type == ElemType.BUTTON && it.key2 == 0 && it.key == key && it.press == press && it.seq > 0
        }.sortedBy { it.seq }
        if (g.size == 1) {
            g[0].seq = 0
        } else {
            g.forEachIndexed { i, el -> el.seq = i + 1 }
        }
    }

    private fun setPress(e: Element, p: PressType) {
        if (e.seq > 0) {
            // Die ganze Reihenfolge wechselt mit
            val g = seqGroup(e)
            g.forEach { it.press = p }
        } else {
            e.press = p
        }
    }

    // ---------- Einstellungs-Leiste ----------

    private fun labelOf(e: Element): String = when {
        e.isCombo -> "${Keys.name(e.key)}+${Keys.name(e.key2)}"
        e.seq > 0 -> "${e.seq}${Keys.name(e.key)}"
        else -> Keys.name(e.key)
    }

    private fun tagOf(e: Element): String {
        val parts = mutableListOf<String>()
        when (e.press) {
            PressType.LONG -> parts.add(tr("0,5 s", "0.5 s"))
            else -> {}
        }
        when (e.mode) {
            BtnMode.TAP -> parts.add(tr("tippen", "tap"))
            BtnMode.MOBA -> parts.add("MOBA")
            BtnMode.TURBO -> parts.add("Turbo")
            BtnMode.HOLD -> {}
        }
        return parts.joinToString(" · ")
    }

    private fun chipRow(title: String, vararg chips: Pair<String, Pair<Boolean, () -> Unit>>): LinearLayout {
        val r = svc.row()
        r.gravity = Gravity.CENTER_VERTICAL
        r.addInline(svc.label(title, 12f, 0xFFB8BCC8.toInt()).apply { minWidth = svc.dp(78) }, 4)
        for ((text, st) in chips) {
            r.addInline(
                svc.chip(text, active = st.first) {
                    st.second()
                    refreshPanel()
                    board.invalidate()
                },
                6,
            )
        }
        return r
    }

    private fun refreshPanel() {
        rows.removeAllViews()
        val e = selected
        when {
            learnStep == 1 -> {
                hint.text = tr("Drücke jetzt die Taste am Controller …", "Press the controller button now …")
                rows.add(chipRow("", tr("Abbrechen", "Cancel") to (false to { learnStep = 0 })))
            }
            learnStep == 4 -> {
                hint.text = tr("Drücke jetzt deine Zielen-Taste (z. B. LT) …", "Press your aim button now (e.g. LT) …")
                rows.add(chipRow("", tr("Abbrechen", "Cancel") to (false to { learnStep = 0 })))
            }
            learnStep == 2 -> {
                hint.text = tr("Kombi: erste Taste drücken (z. B. LT) …", "Combo: press the first button (e.g. LT) …")
                rows.add(chipRow("", tr("Abbrechen", "Cancel") to (false to { learnStep = 0 })))
            }
            learnStep == 3 -> {
                hint.text = tr("Kombi: jetzt die zweite Taste (z. B. RT) …", "Combo: now the second button (e.g. RT) …") +
                    "  ·  ${Keys.name(comboFirst)} + ?"
                rows.add(chipRow("", tr("Abbrechen", "Cancel") to (false to { learnStep = 0 })))
            }
            copyOpen -> {
                val from = (0 until ProfileStore.MAX_SLOTS).filter { i ->
                    i != profile.slot && ProfileStore.slot(profile.pkg, i)?.elements?.isNotEmpty() == true
                }
                if (from.isEmpty()) {
                    hint.text = tr("Noch kein anderes Profil mit Belegung zum Kopieren.", "No other profile with mappings to copy yet.")
                    rows.add(chipRow("", tr("OK", "OK") to (true to { copyOpen = false })))
                } else {
                    hint.text = tr(
                        "Welches Profil soll in P${profile.slot + 1} kopiert werden? Die Belegung von P${profile.slot + 1} wird ersetzt.",
                        "Which profile should be copied into P${profile.slot + 1}? The mapping of P${profile.slot + 1} is replaced.",
                    )
                    val chips = from.map { i -> "P${i + 1}" to (false to { copyOpen = false; gm.copyFromSlot(i) }) } +
                        (tr("Abbrechen", "Cancel") to (false to { copyOpen = false }))
                    rows.add(chipRow(tr("Von", "From"), *chips.toTypedArray()))
                }
            }
            e != null && e.type == ElemType.BUTTON -> {
                hint.text = buildString {
                    append(if (e.isCombo) tr("Kombi ", "Combo ") else tr("Taste ", "Button "))
                    append(labelOf(e))
                    val t = tagOf(e)
                    if (t.isNotEmpty()) append("  ·  ").append(t)
                    append(tr("  ·  Pfeil ziehen = Größe", "  ·  drag arrow = size"))
                }
                // Nur noch: Normal / 0,5 s halten / MOBA (Taste hält den Finger, solange sie gedrückt ist)
                val moba = e.mode == BtnMode.MOBA
                val clickChips = mutableListOf(
                    tr("Normal", "Normal") to ((!moba && e.press != PressType.LONG) to {
                        e.mode = BtnMode.HOLD
                        if (!e.isCombo) setPress(e, PressType.ANY)
                    }),
                )
                if (!e.isCombo) {
                    clickChips.add(
                        tr("0,5 s halten", "Hold 0.5 s") to ((!moba && e.press == PressType.LONG) to {
                            e.mode = BtnMode.HOLD
                            setPress(e, PressType.LONG)
                        }),
                    )
                }
                clickChips.add(
                    "MOBA" to (moba to {
                        e.mode = BtnMode.MOBA
                        if (!e.isCombo && e.press == PressType.LONG) setPress(e, PressType.ANY)
                    }),
                )
                rows.add(chipRow(tr("Klick", "Press"), *clickChips.toTypedArray()), 6)
                if (e.mode == BtnMode.MOBA) {
                    rows.add(
                        chipRow(
                            tr("Zielen mit", "Aim with"),
                            "L-Stick" to ((e.aimSrc == StickSrc.LEFT) to { e.aimSrc = StickSrc.LEFT }),
                            "R-Stick" to ((e.aimSrc == StickSrc.RIGHT) to { e.aimSrc = StickSrc.RIGHT }),
                        ),
                        6,
                    )
                }
                val actions = mutableListOf<Pair<String, Pair<Boolean, () -> Unit>>>()
                if (!e.isCombo) {
                    actions.add(tr("+ Reihenfolge", "+ Sequence") to (false to { addNext(e) }))
                }
                actions.add(tr("Löschen", "Delete") to (false to { delete(e) }))
                actions.add("OK" to (true to { selected = null }))
                rows.add(chipRow("", *actions.toTypedArray()), 8)
            }
            e != null && gearOpen && e.type != ElemType.BUTTON -> {
                val st = stickSettings(e)
                hint.text = (if (e.type == ElemType.JOYSTICK) tr("⚙ L-Stick – Empfindlichkeit", "⚙ L stick – sensitivity") else tr("⚙ R-Stick – Empfindlichkeit", "⚙ R stick – sensitivity")) +
                    tr("  ·  nur für dieses Spiel (P${profile.slot + 1})", "  ·  this game only (P${profile.slot + 1})")
                rows.add(sensSlider(tr("Empfindlichkeit X (links/rechts)", "Sensitivity X (left/right)"), st.sensX) { st.sensX = it })
                rows.add(sensSlider(tr("Empfindlichkeit Y (oben/unten)", "Sensitivity Y (up/down)"), st.sensY) { st.sensY = it }, 4)
                if (e.type == ElemType.CAMERA) {
                    // Zielhilfe (wie bei Konsolen-Shootern, kein Aimbot)
                    rows.add(svc.label(tr("Zielhilfe", "Aim help"), 13f, 0xFFFFFFFF.toInt(), true), 10)
                    rows.add(
                        chipRow(
                            tr("Zielen-Taste", "Aim button"),
                            (if (st.aimKey != 0) Keys.name(st.aimKey) else tr("keine", "none")) to ((st.aimKey != 0) to { learnStep = 4 }),
                            tr("Ändern", "Change") to (false to { learnStep = 4 }),
                            tr("Entfernen", "Remove") to (false to {
                                st.aimKey = 0
                                ProfileStore.save()
                            }),
                        ),
                        4,
                    )
                    if (st.aimKey != 0) {
                        val aimSlider = { title: String, value: Float, set: (Float) -> Unit ->
                            svc.slider(title, 0.1f, 2f, value, { fmtPct(it) }) {
                                set((Math.round(it * 20f) / 20f).coerceIn(0.1f, 2f))
                                ProfileStore.save()
                            }.apply {
                                minimumWidth = svc.dp(320)
                                getChildAt(1)?.minimumWidth = svc.dp(320)
                            }
                        }
                        rows.add(aimSlider(tr("Zielen: Sensi X (links/rechts)", "Aiming: sensitivity X (left/right)"), st.aimSens) { st.aimSens = it }, 4)
                        rows.add(aimSlider(tr("Zielen: Sensi Y (oben/unten)", "Aiming: sensitivity Y (up/down)"), st.aimSensY) { st.aimSensY = it }, 4)
                    }
                    rows.add(
                        chipRow(
                            tr("Dreh-Boost", "Turn boost"),
                            tr("Aus", "Off") to ((!st.accel) to {
                                st.accel = false
                                ProfileStore.save()
                            }),
                            tr("An", "On") to (st.accel to {
                                st.accel = true
                                ProfileStore.save()
                            }),
                        ),
                        4,
                    )
                    rows.add(
                        chipRow(
                            tr("Wischen in", "Swipe in"),
                            tr("Bereich", "Area") to ((!e.camFull) to { e.camFull = false }),
                            tr("Ganzer Bildschirm", "Whole screen") to (e.camFull to { e.camFull = true }),
                        ),
                        8,
                    )
                }
                rows.add(
                    chipRow(
                        "",
                        tr("Zurücksetzen", "Reset") to (false to {
                            st.sensX = 1f
                            st.sensY = 1f
                            ProfileStore.save()
                        }),
                        "OK" to (true to {
                            gearOpen = false
                            selected = null
                        }),
                    ),
                    8,
                )
            }
            e != null -> {
                hint.text = (if (e.type == ElemType.JOYSTICK) tr("L-Stick (Bewegen)", "L stick (move)") else tr("R-Stick (Umsehen)", "R stick (look)")) +
                    tr("  ·  Pfeil ziehen = Größe  ·  ⚙ = Empfindlichkeit", "  ·  drag arrow = size  ·  ⚙ = sensitivity")
                rows.add(
                    chipRow(
                        "",
                        tr("⚙ Empfindlichkeit", "⚙ Sensitivity") to (false to { gearOpen = true }),
                        tr("Löschen", "Delete") to (false to { delete(e) }),
                        "OK" to (true to { selected = null }),
                    ),
                )
            }
            else -> hint.text = tr(
                "Ziehen = verschieben · antippen = einstellen\nStick-Signale empfangen: ${Diag.imeMotions}",
                "Drag = move · tap = settings\nStick signals received: ${Diag.imeMotions}",
            )
        }
        rows.visibility = if (rows.childCount > 0) View.VISIBLE else View.GONE
        placePanel()
    }

    private fun delete(e: Element) {
        gearOpen = false
        profile.elements.remove(e)
        if (e.seq > 0) renumber(e.key, e.press)
        selected = null
    }

    /** Leiste nach oben schieben, wenn das ausgewählte Element unten liegt. */
    private fun placePanel() {
        val lp = panel.layoutParams as? FrameLayout.LayoutParams ?: return
        val low = (selected?.y ?: 0f) > 0.55f
        val g = if (low) Gravity.TOP or Gravity.CENTER_HORIZONTAL else Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        if (lp.gravity != g) {
            lp.gravity = g
            lp.topMargin = if (low) svc.dp(64) else 0
            lp.bottomMargin = if (low) 0 else svc.dp(12)
            panel.layoutParams = lp
        }
    }

    private fun order(t: ElemType) = when (t) {
        ElemType.CAMERA -> 0
        ElemType.JOYSTICK -> 1
        ElemType.BUTTON -> 2
    }

    @SuppressLint("ViewConstructor")
    private inner class Board : View(svc) {
        private val dens = svc.resources.displayMetrics.density
        private val fillBtn = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xAA4F8CFF.toInt() }
        private val fillLong = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xAAE08A3C.toInt() }
        private val fillShort = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xAA3CB98A.toInt() }
        private val fillCombo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCCB66CFF.toInt() }
        private val fillArea = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x334F8CFF }
        private val dashed = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2 * dens
            color = 0xFF4F8CFF.toInt()
            pathEffect = DashPathEffect(floatArrayOf(14 * dens, 8 * dens), 0f)
        }
        private val aimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f * dens
            color = 0xCCFFFFFF.toInt()
            pathEffect = DashPathEffect(floatArrayOf(8 * dens, 6 * dens), 0f)
        }
        private val selPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3 * dens
            color = Color.WHITE
        }
        private val cross = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2 * dens
            color = Color.WHITE
        }
        private val handleFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        private val gearFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xEE1C1F26.toInt() }
        private val gearTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = 15 * dens
        }
        private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = 14 * dens
            typeface = Typeface.DEFAULT_BOLD
        }
        private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xEEFFFFFF.toInt()
            textAlign = Paint.Align.CENTER
            textSize = 10 * dens
        }
        private val handleTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1C1F26.toInt()
            textAlign = Paint.Align.CENTER
            textSize = 13 * dens
            typeface = Typeface.DEFAULT_BOLD
        }
        private val loc = IntArray(2)

        /** 0 = verschieben, 1 = Größe, 2 = MOBA-Zielweite */
        private var dragKind = 0
        private var drag: Element? = null
        private var downX = 0f
        private var downY = 0f
        private var offX = 0f
        private var offY = 0f
        private var moved = false

        private val comboR get() = 11 * dens
        private val handleR get() = 13 * dens

        private fun text(c: Canvas, s: String, x: Float, y: Float, p: Paint = txt) {
            c.drawText(s, x, y - (p.descent() + p.ascent()) / 2f, p)
        }

        /** Mittelpunkt des Größen-Pfeils für ein Element (in Bildschirm-Koordinaten). */
        private fun sizeHandle(e: Element): Pair<Float, Float>? {
            val w = gm.screenW.toFloat()
            val h = gm.screenH.toFloat()
            val m = minOf(w, h)
            val x = e.x * w
            val y = e.y * h
            return when {
                e.isCombo -> null
                e.type == ElemType.CAMERA -> Pair(x + e.w * w / 2f, y + e.h * h / 2f)
                e.type == ElemType.JOYSTICK -> Pair(x + e.size * m * 0.7071f, y + e.size * m * 0.7071f)
                else -> Pair(x + e.size * m / 2f * 0.7071f + 6 * dens, y + e.size * m / 2f * 0.7071f + 6 * dens)
            }
        }

        private fun aimHandle(e: Element): Pair<Float, Float>? {
            if (e.type != ElemType.BUTTON || e.mode != BtnMode.MOBA) return null
            val m = minOf(gm.screenW, gm.screenH).toFloat()
            return Pair(e.x * gm.screenW + e.aimR * m, e.y * gm.screenH)
        }

        /** Position des Zahnrads an einem Stick-Element. */
        private fun gearPos(e: Element): Pair<Float, Float>? {
            val w = gm.screenW.toFloat()
            val h = gm.screenH.toFloat()
            val m = minOf(w, h)
            val x = e.x * w
            val y = e.y * h
            return when (e.type) {
                ElemType.JOYSTICK -> Pair(x + e.size * m * 0.7071f, y - e.size * m * 0.7071f)
                ElemType.CAMERA -> Pair(x + e.w * w / 2f - 22 * dens, y - e.h * h / 2f + 22 * dens)
                else -> null
            }
        }

        private fun drawHandle(c: Canvas, p: Pair<Float, Float>, label: String) {
            c.drawCircle(p.first, p.second, handleR, handleFill)
            text(c, label, p.first, p.second, handleTxt)
        }

        override fun onDraw(c: Canvas) {
            getLocationOnScreen(loc)
            c.save()
            c.translate(-loc[0].toFloat(), -loc[1].toFloat())
            val w = gm.screenW.toFloat()
            val h = gm.screenH.toFloat()
            val m = minOf(w, h)
            for (e in profile.elements.sortedBy { order(it.type) }) {
                val x = e.x * w
                val y = e.y * h
                when (e.type) {
                    ElemType.CAMERA -> {
                        val hw = e.w * w / 2f
                        val hh = e.h * h / 2f
                        c.drawRect(x - hw, y - hh, x + hw, y + hh, fillArea)
                        c.drawRect(x - hw, y - hh, x + hw, y + hh, dashed)
                        text(c, tr("R-Stick (Umsehen)", "R stick (look)"), x, y)
                        if (e.camFull) text(c, tr("wischt über ganzen Bildschirm", "swipes whole screen"), x, y + 18 * dens, small)
                        if (e === selected) c.drawRect(x - hw, y - hh, x + hw, y + hh, selPaint)
                    }
                    ElemType.JOYSTICK -> {
                        val r = e.size * m
                        c.drawCircle(x, y, r, fillArea)
                        c.drawCircle(x, y, r, dashed)
                        text(c, tr("L-Stick", "L stick"), x, y)
                        if (e === selected) c.drawCircle(x, y, r, selPaint)
                    }
                    ElemType.BUTTON -> if (e.isCombo) {
                        // Kombi: nur ein kleiner Tipp-Punkt mit +
                        c.drawCircle(x, y, comboR, fillCombo)
                        c.drawLine(x - comboR * 0.6f, y, x + comboR * 0.6f, y, cross)
                        c.drawLine(x, y - comboR * 0.6f, x, y + comboR * 0.6f, cross)
                        text(c, labelOf(e), x, y - comboR - 10 * dens)
                        val t = tagOf(e)
                        if (t.isNotEmpty()) text(c, t, x, y + comboR + 9 * dens, small)
                        if (e === selected) c.drawCircle(x, y, comboR + 4 * dens, selPaint)
                        if (e.mode == BtnMode.MOBA) c.drawCircle(x, y, e.aimR * m, aimPaint)
                    } else {
                        val r = e.size * m / 2f
                        val fill = when (e.press) {
                            PressType.LONG -> fillLong
                            else -> fillBtn
                        }
                        if (e.mode == BtnMode.MOBA) c.drawCircle(x, y, e.aimR * m, aimPaint)
                        c.drawCircle(x, y, r, fill)
                        val t = tagOf(e)
                        if (t.isEmpty()) {
                            text(c, labelOf(e), x, y)
                        } else {
                            text(c, labelOf(e), x, y - 6 * dens)
                            text(c, t, x, y + 9 * dens, small)
                        }
                        // Tipp-Punkt in der Mitte
                        val cr = 4 * dens
                        c.drawLine(x - cr, y + r - 8 * dens, x + cr, y + r - 8 * dens, cross)
                        if (e === selected) c.drawCircle(x, y, r, selPaint)
                    }
                }
            }
            for (e in profile.elements) {
                gearPos(e)?.let {
                    c.drawCircle(it.first, it.second, handleR, gearFill)
                    text(c, "⚙", it.first, it.second, gearTxt)
                }
            }
            selected?.let { s ->
                sizeHandle(s)?.let { drawHandle(c, it, "↘") }
                aimHandle(s)?.let { drawHandle(c, it, "↔") }
            }
            c.restore()
        }

        private fun hit(rx: Float, ry: Float): Element? {
            val w = gm.screenW.toFloat()
            val h = gm.screenH.toFloat()
            val m = minOf(w, h)
            for (e in profile.elements.sortedByDescending { order(it.type) }) {
                val x = e.x * w
                val y = e.y * h
                val inside = when (e.type) {
                    ElemType.BUTTON ->
                        if (e.isCombo) {
                            hypot(rx - x, ry - y) <= comboR + 14 * dens
                        } else {
                            hypot(rx - x, ry - y) <= e.size * m / 2f + 10 * dens
                        }
                    ElemType.JOYSTICK -> hypot(rx - x, ry - y) <= e.size * m
                    ElemType.CAMERA -> abs(rx - x) <= e.w * w / 2f && abs(ry - y) <= e.h * h / 2f
                }
                if (inside) return e
            }
            return null
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(ev: MotionEvent): Boolean {
            val w = gm.screenW.toFloat()
            val h = gm.screenH.toFloat()
            val m = minOf(w, h)
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX
                    downY = ev.rawY
                    moved = false
                    dragKind = 0
                    // Zahnrad an einem Stick?
                    val gearHit = profile.elements.firstOrNull { el ->
                        gearPos(el)?.let { g -> hypot(ev.rawX - g.first, ev.rawY - g.second) <= handleR * 1.6f } == true
                    }
                    if (gearHit != null) {
                        selected = gearHit
                        gearOpen = true
                        learnStep = 0
                        drag = null
                        dragKind = -1
                        refreshPanel()
                        invalidate()
                        return true
                    }
                    val sel = selected
                    val sh = sel?.let { sizeHandle(it) }
                    val ah = sel?.let { aimHandle(it) }
                    when {
                        sel != null && sh != null && hypot(ev.rawX - sh.first, ev.rawY - sh.second) <= handleR * 1.8f -> {
                            drag = sel
                            dragKind = 1
                        }
                        sel != null && ah != null && hypot(ev.rawX - ah.first, ev.rawY - ah.second) <= handleR * 1.8f -> {
                            drag = sel
                            dragKind = 2
                        }
                        else -> {
                            val d = hit(ev.rawX, ev.rawY)
                            drag = d
                            if (d != null) {
                                offX = d.x * w - ev.rawX
                                offY = d.y * h - ev.rawY
                            }
                        }
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    if (dragKind == -1) return true
                    val d = drag ?: return true
                    if (!moved && abs(ev.rawX - downX) + abs(ev.rawY - downY) > 8 * dens) moved = true
                    if (!moved) return true
                    val cx = d.x * w
                    val cy = d.y * h
                    when (dragKind) {
                        1 -> when (d.type) {
                            ElemType.CAMERA -> {
                                d.w = (abs(ev.rawX - cx) * 2f / w).coerceIn(0.1f, 1f)
                                d.h = (abs(ev.rawY - cy) * 2f / h).coerceIn(0.1f, 1f)
                            }
                            ElemType.JOYSTICK -> {
                                d.size = (hypot(ev.rawX - cx, ev.rawY - cy) / m).coerceIn(0.04f, 0.35f)
                            }
                            ElemType.BUTTON -> {
                                d.size = ((hypot(ev.rawX - cx, ev.rawY - cy) - 6 * dens) * 2f / m).coerceIn(0.035f, 0.3f)
                            }
                        }
                        2 -> d.aimR = (hypot(ev.rawX - cx, ev.rawY - cy) / m).coerceIn(0.03f, 0.45f)
                        else -> {
                            d.x = ((ev.rawX + offX) / w).coerceIn(0f, 1f)
                            d.y = ((ev.rawY + offY) / h).coerceIn(0f, 1f)
                        }
                    }
                    invalidate()
                }
                MotionEvent.ACTION_UP -> {
                    if (dragKind == -1) {
                        dragKind = 0
                        return true
                    }
                    if (!moved && dragKind == 0) {
                        gearOpen = false
                        selected = drag
                        learnStep = 0
                        refreshPanel()
                        invalidate()
                    } else if (moved && drag != null && dragKind == 0 && selected !== drag) {
                        selected = drag
                        refreshPanel()
                        invalidate()
                    } else if (moved) {
                        placePanel()
                    }
                    drag = null
                    dragKind = 0
                }
            }
            return true
        }
    }
}
