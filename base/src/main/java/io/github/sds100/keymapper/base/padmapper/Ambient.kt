package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Leise Menümusik wie bei der PS5: nach dem Startklang klingt der Akkord als ruhige
 * Fläche weiter (18 s, nahtlose Schleife). Wird selbst erzeugt – keine Musikdateien.
 */
object Ambient {
    private const val RATE = 32000
    private const val LOOP_SEC = 18.0

    var on = true
        private set

    /** Lautstärke 0..100 % */
    var volume = 35
        private set

    private var track: AudioTrack? = null
    private var pcm: ShortArray? = null
    private val main = Handler(Looper.getMainLooper())
    private var cur = 0f
    private var target = 0f
    private var ducked = false
    private var wanted = false

    fun init(ctx: Context) {
        val p = ctx.applicationContext.getSharedPreferences("library", Context.MODE_PRIVATE)
        on = p.getBoolean("ambient", true)
        volume = p.getInt("ambientVol", 35)
        tone = p.getInt("tone", 0)
        // im Hintergrund vorbereiten, damit es nach dem Startklang sofort da ist
        if (pcm == null) Thread { synchronized(this) { if (pcm == null) pcm = make() } }.start()
    }

    fun set(ctx: Context, enabled: Boolean, vol: Int = volume) {
        on = enabled
        volume = vol.coerceIn(0, 100)
        ctx.applicationContext.getSharedPreferences("library", Context.MODE_PRIVATE).edit()
            .putBoolean("ambient", on).putInt("ambientVol", volume).apply()
        if (on && wanted) start(0) else if (!on) fadeTo(0f, 400) { pause() }
        if (on) fadeTo(level(), 300)
    }

    /** Klangwelt der Menümusik (siehe [Themes]) */
    private var tone = 0

    fun setTone(ctx: Context, t: Int) {
        if (t == tone) return
        tone = t
        fadeTo(0f, 350) {
            try {
                track?.release()
            } catch (_: Exception) {
            }
            track = null
            synchronized(this) { pcm = null }
            if (wanted) start(100L, 1800L)
        }
    }

    private fun level(): Float {
        if (!on || ducked || other) return 0f
        val master = (SoundFx.volume / 100f).let { it * it }
        val v = volume / 100f
        return (v * v * master * 0.6f).coerceIn(0f, 1f)
    }

    /**
     * Direkt am Startklang andocken: Die Fläche beginnt beim Einschlag mit genau dem Akkord
     * des Startklangs und wächst, während der Startklang abklingt – kein hörbarer Übergang.
     */
    fun afterStartup() {
        startupLinked = true
        start(300L, 2200L)
    }

    private var startupLinked = false

    /** Menü sichtbar – Musik (nach [delayMs]) weich einblenden */
    fun start(delayMs: Long, fadeMs: Long = 2600L) {
        wanted = true
        if (!on) return
        main.removeCallbacksAndMessages(null)
        main.postDelayed({
            Thread {
                val data = synchronized(this) { pcm ?: make().also { pcm = it } }
                main.post {
                    if (!wanted || !on) return@post
                    val t = track ?: build(data)?.also { track = it } ?: return@post
                    try {
                        if (t.playState != AudioTrack.PLAYSTATE_PLAYING) {
                            cur = 0f
                            t.setVolume(0f)
                            t.play()
                        }
                    } catch (_: Exception) {
                    }
                    fadeTo(level(), fadeMs, ease = true)
                }
            }.start()
        }, delayMs)
    }

    /** Menü verlassen (Spiel gestartet, App im Hintergrund) – ausblenden und anhalten */
    fun stop() {
        wanted = false
        main.removeCallbacksAndMessages(null)
        fadeTo(0f, 500) { pause() }
    }

    /** Spotify & Co. laufen: Menümusik schweigt so lange */
    private var other = false

    fun otherMusic(playing: Boolean) {
        if (other == playing) return
        other = playing
        if (wanted) fadeTo(level(), if (playing) 500 else 1800)
    }

    /** Trailer mit Ton läuft – Musik ganz leise */
    fun duck(d: Boolean) {
        if (ducked == d) return
        ducked = d
        fadeTo(level(), if (d) 400 else 1500)
    }

    private fun pause() {
        try {
            track?.pause()
        } catch (_: Exception) {
        }
    }

    private fun fadeTo(to: Float, ms: Long, ease: Boolean = false, done: (() -> Unit)? = null) {
        target = to
        val from = cur
        val start = System.currentTimeMillis()
        val step = object : Runnable {
            override fun run() {
                if (target != to) return // neuer Übergang hat übernommen
                val k = ((System.currentTimeMillis() - start).toFloat() / ms).coerceIn(0f, 1f)
                // Einblenden gegenläufig zum Abklingen: erst langsam, dann voll
                val e = if (ease) k * k * (3f - 2f * k) else k
                cur = from + (to - from) * e
                try {
                    track?.setVolume(cur)
                } catch (_: Exception) {
                }
                if (k < 1f) main.postDelayed(this, 30) else done?.invoke()
            }
        }
        main.post(step)
    }

    private fun build(data: ShortArray): AudioTrack? = try {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val fmt = AudioFormat.Builder()
            .setSampleRate(RATE)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .build()
        val t = AudioTrack(attrs, fmt, data.size * 2, AudioTrack.MODE_STATIC, AudioManager.AUDIO_SESSION_ID_GENERATE)
        t.write(data, 0, data.size)
        t.setLoopPoints(0, data.size / 2, -1)
        t
    } catch (_: Exception) {
        null
    }

    /** Frequenz so runden, dass sie genau in die Schleife passt (nahtlos, kein Knacksen) */
    private fun fit(f: Double) = (f * LOOP_SEC).roundToInt() / LOOP_SEC

    /**
     * Ruhige Akkordfläche: Am9 → Fmaj7 → Cmaj7 → G6, jeweils 4,5 s, weich überblendet.
     * Leicht verstimmte Stimmen links/rechts für Breite, dazu helle Glöckchen.
     */
    private fun make(): ShortArray {
        val n = (RATE * LOOP_SEC).toInt()
        val l = DoubleArray(n)
        val r = DoubleArray(n)
        // Erster Akkord = exakt der Akkord des Startklangs (A-Moll add9), damit er nahtlos weiterklingt
        val classic = listOf(
            listOf(110.0, 164.81, 220.0, 246.94, 329.63), // Am add9 (wie Startklang)
            listOf(87.31, 130.81, 164.81, 220.0, 329.63), // Fmaj7
            listOf(130.81, 196.0, 246.94, 329.63, 392.0), // Cmaj7
            listOf(98.0, 146.83, 246.94, 329.63, 293.66), // G6
        )
        val chords = when (tone) {
            Themes.TONE_NEON -> listOf(
                listOf(87.31, 174.61, 207.65, 261.63, 349.23), // Fm
                listOf(69.30, 138.59, 174.61, 207.65, 277.18), // Des
                listOf(103.83, 155.56, 207.65, 261.63, 311.13), // As
                listOf(77.78, 155.56, 196.0, 233.08, 311.13), // Es
            )
            Themes.TONE_SOFT -> listOf(
                listOf(73.42, 146.83, 220.0, 277.18, 369.99), // Dmaj7
                listOf(98.0, 146.83, 196.0, 246.94, 369.99), // Gmaj7
                listOf(82.41, 164.81, 246.94, 293.66, 392.0), // Em7
                listOf(110.0, 164.81, 220.0, 277.18, 329.63), // A
            )
            else -> classic
        }
        // Retro: die Fläche nur leise, dafür ein ruhiges Arpeggio obendrauf
        val padGain = if (tone == Themes.TONE_RETRO) 0.35 else 1.0
        val segN = n / chords.size
        // Fenster cos² über ±1 Segment (gemeinsame Tabelle) – Summe der Akkorde bleibt gleich laut
        val win = DoubleArray(2 * segN) { j -> cos(PI * (j - segN).toDouble() / (2 * segN)).let { it * it } }
        for ((ci, ch) in chords.withIndex()) {
            // Akkord ci hat seine Mitte bei ci * Segment → bei t = 0 klingt nur der Startakkord
            val center = ci * segN
            for ((vi, f0) in ch.withIndex()) {
                val amp = padGain * (if (vi == 0) 0.9 else 0.55 / (1 + vi * 0.15))
                val voices = listOf(fit(f0 - 0.25) to 1.0, fit(f0 + 0.25) to 1.0, fit(f0 * 2) to 0.18)
                for ((vf, va) in voices) {
                    val w = 2 * PI * vf / RATE
                    val isL = vf < f0 && va == 1.0
                    val isR = vf > f0 && va == 1.0 && vf < f0 * 1.5
                    for (j in 0 until 2 * segN) {
                        var i = center - segN + j
                        if (i < 0) i += n
                        if (i >= n) i -= n
                        val v = amp * va * win[j] * sin(w * i)
                        if (isL) {
                            l[i] += v
                        } else if (isR) {
                            r[i] += v
                        } else {
                            l[i] += v
                            r[i] += v
                        }
                    }
                }
            }
        }
        if (tone == Themes.TONE_RETRO || tone == Themes.TONE_NEON) {
            val steps = if (tone == Themes.TONE_RETRO) 12 else 8
            val stepN = segN / steps
            val order = intArrayOf(1, 2, 3, 4, 3, 2)
            for (ci in chords.indices) for (s in 0 until steps) {
                val f = if (tone == Themes.TONE_RETRO) fit(chords[ci][order[s % order.size]] * 2) else fit(chords[ci][0])
                val len = if (tone == Themes.TONE_RETRO) 0.55 else 0.5
                val pan = if (tone == Themes.TONE_NEON) 0.5 else if (s % 2 == 0) 0.38 else 0.62
                val s0 = ci * segN + s * stepN
                for (j in 0 until (RATE * len).toInt()) {
                    val d = j.toDouble() / RATE
                    val env = (d / 0.006).coerceAtMost(1.0) * exp(-d / (len / 4)) * (1 - d / len)
                    val x = 2 * PI * f * d
                    // weiche Dreieckswelle bzw. runder Bass
                    val v = if (tone == Themes.TONE_RETRO) 0.5 * env * (sin(x) - sin(3 * x) / 9 + sin(5 * x) / 25) else 0.8 * env * (sin(x) + 0.3 * sin(2 * x))
                    val i = (s0 + j) % n
                    l[i] += v * (1 - pan) * 2
                    r[i] += v * pan * 2
                }
            }
        }
        // Glöckchen (Nachklang läuft über den Schleifenrand weiter)
        val bells = when (tone) {
            Themes.TONE_RETRO -> emptyList()
            Themes.TONE_NEON -> listOf(3.4 to 523.25, 7.9 to 830.61, 12.4 to 622.25)
            Themes.TONE_SOFT -> listOf(2.0 to 739.99, 5.2 to 880.0, 7.4 to 987.77, 11.0 to 783.99, 13.1 to 1174.66, 16.4 to 880.0)
            else -> listOf(3.4 to 659.25, 7.9 to 880.0, 12.4 to 783.99, 16.6 to 987.77)
        }
        val bellN = (RATE * 6.0).toInt()
        for ((at, f0) in bells) {
            val w = 2 * PI * fit(f0) / RATE
            val pan = if (f0 > 800) 0.35 else 0.65
            val s0 = (at * RATE).toInt()
            for (j in 0 until bellN) {
                val i = (s0 + j) % n
                val d = j.toDouble() / RATE
                val env = (d / 0.02).coerceAtMost(1.0) * exp(-d / 1.6)
                val v = 0.22 * env * (sin(w * i) + 0.25 * sin(2.0 * w * i))
                l[i] += v * (1 - pan) * 2
                r[i] += v * pan * 2
            }
        }
        // langsames Atmen der Lautstärke (beginnt beim Maximum → passt zum Startklang)
        for (i in 0 until n) {
            val g = 0.85 + 0.15 * cos(2 * PI * i / n * 2)
            l[i] *= g
            r[i] *= g
        }
        var mx = 1e-9
        for (i in 0 until n) mx = maxOf(mx, kotlin.math.abs(l[i]), kotlin.math.abs(r[i]))
        val k = 0.7 / mx
        val out = ShortArray(n * 2)
        for (i in 0 until n) {
            out[2 * i] = (l[i] * k * 32767).toInt().coerceIn(-32767, 32767).toShort()
            out[2 * i + 1] = (r[i] * k * 32767).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }
}
