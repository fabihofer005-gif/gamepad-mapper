package io.github.sds100.keymapper.base.padmapper

import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import kotlin.math.roundToInt

/**
 * Schnellmenü im Spiel (Home-Taste kurz), wie der "…"-Knopf am Steam Deck.
 * Steuerung: ▲▼ wählen, ◀▶ ändern, A auswählen, B oder Home schließen. Antippen geht auch.
 */
class QuickMenu(private val gm: GamepadMode, private val touch: Boolean, private val onClose: () -> Unit) {
    private val ctx = gm.ctx
    private var root: FrameLayout? = null
    private var list: LinearLayout? = null
    private var info: TextView? = null
    private var scroll: ScrollView? = null
    private val rowViews = ArrayList<android.view.View>()
    private var sel = 0
    private val accent = UiPrefs.load(ctx).accentColor().toArgb()
    private val audio = ctx.getSystemService(AudioManager::class.java)

    private enum class Item { MAPPING, MAPPER, DUAL, PROFILE, MUSIC, PLAYLIST, VOLUME, BRIGHT, HUD, SHOT, TWITCH, TWCHANNEL, TWVOLUME, TWMOVE, LIVE, TITLE, MIC, VIDEO, DISCORD, HOME }

    private val items: List<Item>
        get() = Item.values().filter {
            when (it) {
                Item.MUSIC -> Music.track != null
                Item.PLAYLIST -> Playlists.items.isNotEmpty() && Music.allowed(ctx)
                Item.MIC, Item.VIDEO -> Live.on
                Item.TITLE -> Live.on && !Live.test
                Item.DISCORD -> Discord.installed(ctx)
                Item.DUAL -> gm.currentGame()?.let { p -> DualTouch.enabled(ctx, p) } == true
                Item.TWITCH -> Twitch.loggedIn && !Live.on
                Item.TWCHANNEL, Item.TWVOLUME, Item.TWMOVE -> Twitch.loggedIn && !Live.on && TwitchPip.channel != null
                else -> true
            }
        }

    /** Gewählte Playlist; A startet sie */
    private var playlist = 0

    /** Twitch-Fenster wird gerade verschoben: Menü ist so lange ausgeblendet */
    private var moving = false
    private var moveHint: TextView? = null
    private var askEnd = false

    /** Schnell wechseln: zuletzt gespielte Spiele (ohne das aktuelle) */
    private val recent: List<Pair<String, String>> = run {
        val pm = ctx.packageManager
        PlayTime.recent(ctx, gm.currentGame(), 6).mapNotNull { pkg ->
            try {
                if (pm.getLaunchIntentForPackage(pkg) == null) return@mapNotNull null
                pkg to pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (_: Exception) {
                null
            }
        }.take(4)
    }

    private val count get() = items.size + recent.size

    fun show(wm: WindowManager) {
        Music.init(ctx)
        Playlists.load(ctx)
        Playlists.loadAccount(ctx)
        Twitch.init(ctx)
        if (Twitch.loggedIn) Twitch.refresh(ctx)
        val dim = FrameLayout(ctx).apply {
            setBackgroundColor(0x88000000.toInt())
            setOnClickListener { onClose() }
        }
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ctx.dp(20), ctx.dp(18), ctx.dp(20), ctx.dp(14))
            background = GradientDrawable().apply {
                cornerRadius = ctx.dp(24).toFloat()
                setColor(0xF01A1C22.toInt())
                setStroke(ctx.dp(1), 0x33FFFFFF)
            }
            isClickable = true // Tippen auf die Karte schließt nicht
        }
        card.addView(
            TextView(ctx).apply {
                text = "PadDeck"
                textSize = 20f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
            },
        )
        val inf = TextView(ctx).apply {
            textSize = 13f
            setTextColor(0xFFB8BEC9.toInt())
            setPadding(0, ctx.dp(4), 0, ctx.dp(12))
        }
        card.addView(inf)
        info = inf
        val l = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val sc = ScrollView(ctx).apply {
            isVerticalScrollBarEnabled = false
            addView(l)
        }
        card.addView(sc, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        scroll = sc
        list = l
        card.addView(
            TextView(ctx).apply {
                text = if (touch) {
                    tr("Antippen zum Auswählen, ◀ ▶ zum Ändern. Daneben tippen schließt.", "Tap to select, ◀ ▶ to change. Tap outside to close.")
                } else {
                    trk("▲▼ wählen   ◀▶ ändern   A ok   B schließen", "▲▼ select   ◀▶ change   A ok   B close")
                }
                textSize = 11f
                setTextColor(0xFF7E8594.toInt())
                setPadding(0, ctx.dp(10), 0, 0)
            },
        )
        dim.addView(card, FrameLayout.LayoutParams(minOf(ctx.dp(380), ctx.resources.displayMetrics.widthPixels - ctx.dp(48)), WRAP_CONTENT, Gravity.CENTER_VERTICAL or Gravity.START).apply {
            leftMargin = if (ctx.resources.displayMetrics.widthPixels < ctx.dp(440)) ctx.dp(24) else ctx.dp(32)
        })
        val lp = WindowManager.LayoutParams(
            MATCH_PARENT,
            MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        )
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        wm.addView(dim, lp)
        root = dim
        refresh()
        // Einblenden: Hintergrund faden, Karte von links hereingleiten
        dim.alpha = 0f
        dim.animate().alpha(1f).setDuration(200).start()
        card.translationX = -ctx.dp(60).toFloat()
        card.scaleX = 0.96f
        card.scaleY = 0.96f
        card.animate().translationX(0f).scaleX(1f).scaleY(1f).setDuration(260)
            .setInterpolator(android.view.animation.DecelerateInterpolator(2f)).start()
    }

    fun dismiss(wm: WindowManager) {
        root?.let {
            try {
                wm.removeView(it)
            } catch (_: Exception) {
            }
        }
        root = null
    }

    /** Taste im Menü. true = verbraucht. */
    fun onKey(code: Int, down: Boolean, repeat: Int): Boolean {
        if (!down) return true
        if (moving) {
            moveKey(code, repeat)
            return true
        }
        if (code != KeyEvent.KEYCODE_BUTTON_A && code != KeyEvent.KEYCODE_DPAD_CENTER && code != KeyEvent.KEYCODE_ENTER) askEnd = false
        when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                sel = (sel - 1 + count) % count
                SoundFx.move()
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                sel = (sel + 1) % count
                SoundFx.move()
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> items.getOrNull(sel)?.let { change(it, -1) }
            KeyEvent.KEYCODE_DPAD_RIGHT -> items.getOrNull(sel)?.let { change(it, +1) }
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> if (repeat == 0) {
                val it = items.getOrNull(sel)
                if (it != null) activate(it) else switchTo(sel - items.size)
            }
            KeyEvent.KEYCODE_BUTTON_B -> if (repeat == 0) onClose()
        }
        refresh()
        return true
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun startMove() {
        val r = root ?: return
        moving = true
        r.getChildAt(0)?.visibility = android.view.View.GONE
        r.setBackgroundColor(0x33000000)
        val hint = TextView(ctx).apply {
            text = trk("Mit dem Finger ziehen oder ▲▼◀▶   ·   L1/R1 Größe   ·   A fertig", "Drag with your finger or ▲▼◀▶   ·   L1/R1 size   ·   A done")
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(ctx.dp(18), ctx.dp(10), ctx.dp(18), ctx.dp(10))
            background = GradientDrawable().apply {
                cornerRadius = ctx.dp(20).toFloat()
                setColor(0xE61A1C22.toInt())
            }
            setOnClickListener { endMove() }
        }
        r.addView(hint, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER))
        moveHint = hint
        var lx = 0f
        var ly = 0f
        r.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                android.view.MotionEvent.ACTION_MOVE -> {
                    TwitchPip.move(ctx, e.rawX - lx, e.rawY - ly)
                    gm.updatePip()
                }
            }
            lx = e.rawX
            ly = e.rawY
            true
        }
    }

    private fun endMove() {
        val r = root ?: return
        moving = false
        moveHint?.let { r.removeView(it) }
        moveHint = null
        r.setOnTouchListener(null)
        r.setBackgroundColor(0x88000000.toInt())
        r.getChildAt(0)?.visibility = android.view.View.VISIBLE
        SoundFx.confirm()
        refresh()
    }

    private fun moveKey(code: Int, repeat: Int) {
        val s = ctx.dp(if (repeat > 0) 28 else 14).toFloat()
        when (code) {
            KeyEvent.KEYCODE_DPAD_LEFT -> TwitchPip.move(ctx, -s, 0f)
            KeyEvent.KEYCODE_DPAD_RIGHT -> TwitchPip.move(ctx, s, 0f)
            KeyEvent.KEYCODE_DPAD_UP -> TwitchPip.move(ctx, 0f, -s)
            KeyEvent.KEYCODE_DPAD_DOWN -> TwitchPip.move(ctx, 0f, s)
            KeyEvent.KEYCODE_BUTTON_L1 -> if (repeat == 0 && TwitchPip.size(ctx) > 0) TwitchPip.step(ctx, -1)
            KeyEvent.KEYCODE_BUTTON_R1 -> if (repeat == 0) TwitchPip.step(ctx, 1)
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> if (repeat == 0) endMove()
        }
        gm.updatePip()
    }

    private fun change(item: Item, d: Int) {
        when (item) {
            Item.TWITCH -> {
                if (!TwitchPip.step(ctx, d)) gm.notice(tr("Gerade ist niemand live", "Nobody is live right now"))
                gm.updatePip()
                SoundFx.move()
            }
            Item.TWCHANNEL -> {
                TwitchPip.nextChannel(ctx, d)
                gm.updatePip()
                SoundFx.move()
            }
            Item.TWVOLUME -> TwitchPip.stepVolume(ctx, d)
            Item.PROFILE -> {
                val n = (gm.activeSlot() + d + ProfileStore.MAX_SLOTS) % ProfileStore.MAX_SLOTS
                gm.setSlot(n)
                SoundFx.move()
            }
            Item.PLAYLIST -> {
                val n = Playlists.items.size
                if (n > 0) playlist = (playlist + d + n) % n
            }
            Item.MUSIC -> {
                Music.skip(d)
                later()
            }
            Item.VOLUME -> {
                val a = audio ?: return
                val max = a.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                val v = (a.getStreamVolume(AudioManager.STREAM_MUSIC) + d).coerceIn(0, max)
                try {
                    a.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
                } catch (_: Exception) {
                }
            }
            Item.BRIGHT -> {
                // Auto → 10 … 100 %
                val steps = listOf(-1, 10, 20, 30, 40, 50, 60, 70, 80, 90, 100)
                val i = steps.indexOf(gm.brightness()).let { if (it < 0) 0 else it }
                gm.setBrightness(steps[(i + d).coerceIn(0, steps.size - 1)])
                SoundFx.move()
            }
            Item.MAPPER, Item.DUAL, Item.HUD, Item.MIC, Item.VIDEO -> activate(item)
            else -> {}
        }
    }

    /** Die Musik-App braucht einen Moment, bis sie den neuen Titel meldet */
    private fun later() {
        for (ms in longArrayOf(250L, 900L)) list?.postDelayed({ refresh() }, ms)
    }

    private fun activate(item: Item) {
        SoundFx.confirm()
        when (item) {
            Item.MAPPING -> {
                onClose()
                gm.openMappingEditor()
            }
            Item.MAPPER -> gm.toggleMapping()
            Item.DUAL -> {
                onClose()
                gm.toggleDual()
            }
            Item.PROFILE -> change(item, +1)
            Item.PLAYLIST -> Playlists.items.getOrNull(playlist)?.let { p -> Playlists.playInGame(ctx, p) { later() } }
            Item.MUSIC -> {
                Music.toggle()
                later()
            }
            Item.VOLUME -> change(item, +1)
            Item.BRIGHT -> change(item, +1)
            Item.HUD -> gm.setHud(!gm.hudOn())
            Item.SHOT -> {
                onClose()
                gm.screenshot()
            }
            Item.TWITCH -> if (TwitchPip.channel == null) {
                change(item, 1)
            } else {
                TwitchPip.stop()
                gm.updatePip()
            }
            Item.TWCHANNEL, Item.TWVOLUME -> change(item, 1)
            Item.TWMOVE -> startMove()
            Item.LIVE -> when {
                !Live.on -> {
                    onClose()
                    gm.goLive()
                }
                askEnd -> {
                    onClose()
                    Live.stop()
                }
                else -> askEnd = true
            }
            Item.TITLE -> {
                onClose()
                gm.editStreamTitle()
            }
            Item.MIC -> Live.toggleMic()
            Item.VIDEO -> Live.toggleHidden(ctx, gm.inGameNow())
            Item.DISCORD -> {
                onClose()
                Discord.open(ctx)
            }
            Item.HOME -> {
                onClose()
                gm.goHome()
            }
        }
    }

    private fun switchTo(i: Int) {
        val pkg = recent.getOrNull(i)?.first ?: return
        SoundFx.confirm()
        onClose()
        gm.launchGame(pkg)
    }

    fun refresh() {
        val l = list ?: return
        info?.text = infoLine()
        l.removeAllViews()
        rowViews.clear()
        items.forEachIndexed { i, item ->
            val (title, value) = when (item) {
                Item.MAPPING -> tr("Mapping bearbeiten", "Edit mapping") to ""
                Item.MAPPER -> tr("Mapper in diesem Spiel", "Mapper in this game") to if (gm.mapperOn()) tr("An", "On") else tr("Aus", "Off")
                Item.DUAL -> tr("Touch und Controller gleichzeitig", "Touch and controller together") to if (gm.dualRunning()) tr("An", "On") else tr("Aus", "Off")
                Item.PROFILE -> tr("Profil", "Profile") to "◀  P${gm.activeSlot() + 1}  ▶"
                Item.MUSIC -> {
                    val t = Music.track
                    "♪  " + listOfNotNull(t?.title, t?.artist?.ifEmpty { null }).joinToString(" – ").let { if (it.length > 36) it.take(35) + "…" else it } to
                        if (Music.playing) "◀  ❚❚  ▶" else "◀  ▶❙  ▶"
                }
                Item.PLAYLIST -> {
                    val p = Playlists.items.getOrNull(playlist)
                    "Playlist" to if (p != null && Playlists.starting == p.key) {
                        tr("Startet …", "Starting …")
                    } else {
                        "◀  " + (p?.title?.ifEmpty { p.app }.orEmpty()).let { if (it.length > 22) it.take(21) + "…" else it } + "  ▶"
                    }
                }
                Item.VOLUME -> {
                    val a = audio
                    val pct = if (a == null) 0 else {
                        (a.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / a.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)).roundToInt()
                    }
                    tr("Lautstärke", "Volume") to "◀  $pct %  ▶"
                }
                Item.BRIGHT -> {
                    val b = gm.brightness()
                    tr("Helligkeit", "Brightness") to "◀  " + (if (b < 0) tr("Auto", "Auto") else "$b %") + "  ▶"
                }
                Item.HUD -> tr("Leistungs-Overlay", "Performance overlay") to if (gm.hudOn()) tr("An", "On") else tr("Aus", "Off")
                Item.SHOT -> tr("Screenshot", "Screenshot") to "📷"
                Item.TWITCH -> tr("Twitch-Fenster", "Twitch window") to "◀  ${TwitchPip.sizeName(ctx)}  ▶"
                Item.TWCHANNEL -> tr("Kanal", "Channel") to "◀  ${TwitchPip.channel?.name.orEmpty().take(16)}  ▶"
                Item.TWVOLUME -> tr("Twitch-Lautstärke", "Twitch volume") to "◀  ${TwitchPip.volume(ctx)} %  ▶"
                Item.TWMOVE -> tr("Fenster verschieben", "Move window") to "✥"
                Item.LIVE -> when {
                    !Live.on -> tr("Live auf Twitch gehen", "Go live on Twitch") to ""
                    askEnd -> (if (touch) tr("Nochmal tippen: Stream beenden", "Tap again: end stream") else trk("Nochmal A: Stream beenden", "Press A again: end stream")) to ""
                    else -> tr("Stream beenden", "End stream") to "🔴"
                }
                Item.TITLE -> tr("Stream-Titel ändern", "Change stream title") to "✎"
                Item.MIC -> tr("Mikrofon", "Microphone") to if (Live.micOn) tr("An", "On") else tr("Aus", "Off")
                Item.VIDEO -> tr("Bild im Stream", "Video in stream") to if (Live.hidden) tr("Aus (Pause)", "Off (break)") else tr("An", "On")
                Item.DISCORD -> tr("Discord öffnen", "Open Discord") to ""
                Item.HOME -> tr("Zurück zu PadDeck", "Back to PadDeck") to ""
            }
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(ctx.dp(14), ctx.dp(11), ctx.dp(14), ctx.dp(11))
                background = GradientDrawable().apply {
                    cornerRadius = ctx.dp(14).toFloat()
                    setColor(if (i == sel) (accent and 0x00FFFFFF) or 0x55000000 else 0x00000000)
                }
                setOnClickListener {
                    sel = i
                    activate(item)
                    refresh()
                }
            }
            row.addView(
                TextView(ctx).apply {
                    text = title
                    textSize = 16f
                    setTextColor(Color.WHITE)
                },
                LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f),
            )
            val sw = when (item) {
                Item.MAPPER -> gm.mapperOn()
                Item.DUAL -> gm.dualRunning()
                Item.HUD -> gm.hudOn()
                Item.MIC -> Live.micOn
                Item.VIDEO -> !Live.hidden
                else -> null
            }
            if (sw != null) {
                row.addView(PadToggleView(ctx, sw, accent))
            } else if (value.isNotEmpty()) {
                val arrows = value.startsWith("◀") && value.endsWith("▶")
                // Pfeile sind auch mit dem Finger bedienbar
                fun arrow(label: String, d: Int) {
                    row.addView(
                        TextView(ctx).apply {
                            text = label
                            textSize = 16f
                            gravity = Gravity.CENTER
                            setTextColor(if (i == sel) Color.WHITE else 0xFFB8BEC9.toInt())
                            contentDescription = if (d < 0) tr("Zurück", "Previous") else tr("Weiter", "Next")
                            setOnClickListener {
                                sel = i
                                askEnd = false
                                change(item, d)
                                refresh()
                            }
                        },
                        LinearLayout.LayoutParams(ctx.dp(40), MATCH_PARENT).apply {
                            // volle Zeilenhöhe als Tippfläche, ohne die Zeile höher zu machen
                            topMargin = -ctx.dp(11)
                            bottomMargin = -ctx.dp(11)
                        },
                    )
                }
                if (arrows) arrow("◀", -1)
                row.addView(
                    TextView(ctx).apply {
                        text = if (arrows) value.removePrefix("◀").removeSuffix("▶").trim() else value
                        textSize = 15f
                        setTextColor(if (i == sel) Color.WHITE else 0xFFB8BEC9.toInt())
                    },
                )
                if (arrows) arrow("▶", 1)
            }
            l.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = ctx.dp(2) })
            rowViews += row
        }
        if (recent.isNotEmpty()) {
            l.addView(
                TextView(ctx).apply {
                    text = tr("Schnell wechseln", "Quick switch")
                    textSize = 12f
                    setTextColor(0xFF7E8594.toInt())
                    setPadding(ctx.dp(14), ctx.dp(12), 0, ctx.dp(4))
                },
            )
            recent.forEachIndexed { j, (_, label) ->
                val i = items.size + j
                val row = TextView(ctx).apply {
                    text = "▶  $label"
                    textSize = 15f
                    setTextColor(Color.WHITE)
                    maxLines = 1
                    setPadding(ctx.dp(14), ctx.dp(9), ctx.dp(14), ctx.dp(9))
                    background = GradientDrawable().apply {
                        cornerRadius = ctx.dp(14).toFloat()
                        setColor(if (i == sel) (accent and 0x00FFFFFF) or 0x55000000 else 0x00000000)
                    }
                    setOnClickListener {
                        sel = i
                        switchTo(j)
                    }
                }
                l.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = ctx.dp(2) })
                rowViews += row
            }
        }
        // Auswahl sichtbar halten (kleine Bildschirme)
        scroll?.let { sc ->
            sc.post {
                val v = rowViews.getOrNull(sel) ?: return@post
                val top = v.top - ctx.dp(24)
                val bottom = v.bottom + ctx.dp(24) - sc.height
                when {
                    top < sc.scrollY -> sc.scrollTo(0, top.coerceAtLeast(0))
                    bottom > sc.scrollY -> sc.scrollTo(0, bottom)
                }
            }
        }
    }

    private fun infoLine(): String {
        val parts = mutableListOf<String>()
        DeviceStatus.battery(ctx)?.let { b ->
            parts += "🔋 ${b.percent} %" + (if (b.charging) " ⚡" else "") + "  ·  ${b.tempC.roundToInt()} °C"
            gm.currentGame()?.let { BatteryModel.text(ctx, it) }?.let { parts += tr("reicht $it", "lasts $it") }
        }
        parts += "🌡 " + DeviceStatus.thermalText(DeviceStatus.thermal(ctx))
        gm.sessionMs()?.let { parts += "⏱ " + DeviceStatus.duration(it) }
        return parts.joinToString("   ")
    }
}
