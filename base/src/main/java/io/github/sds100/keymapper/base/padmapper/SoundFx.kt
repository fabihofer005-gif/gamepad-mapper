package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * Eigene, im Code erzeugte Klänge (keine Audiodateien):
 * ein kurzer Startklang und knackige Klicks für das Menü.
 */
object SoundFx {
    private const val RATE = 44100

    private var startup: AudioTrack? = null
    private var move: AudioTrack? = null
    private var confirm: AudioTrack? = null
    private var back: AudioTrack? = null
    private var unlock: AudioTrack? = null
    private var ready = false

    /** Lautstärke 0..100 % */
    var volume = 80
        private set

    fun setVolume(ctx: Context, v: Int) {
        volume = v.coerceIn(0, 100)
        ctx.applicationContext.getSharedPreferences("library", Context.MODE_PRIVATE)
            .edit().putInt("volume", volume).apply()
        applyVolume()
    }

    @Synchronized
    fun init(ctx: Context) {
        volume = ctx.applicationContext.getSharedPreferences("library", Context.MODE_PRIVATE)
            .getInt("volume", 80)
        val p = ctx.applicationContext.getSharedPreferences("library", Context.MODE_PRIVATE)
        startupOn = p.getBoolean("sndStartup", true)
        clicksOn = p.getBoolean("sndClicks", true)
        if (ready) return
        try {
            startup = build(makeStartup())
            move = build(makeMove())
            confirm = build(makeTwoTone(330.0, 495.0))
            back = build(makeTwoTone(495.0, 330.0))
            unlock = build(makeUnlock())
            ready = true
        } catch (_: Exception) {
        }
        applyVolume()
    }

    private fun applyVolume() {
        val g = (volume / 100f).let { it * it } // gehörrichtiger Verlauf
        listOf(startup, move, confirm, back, unlock).forEach {
            try {
                it?.setVolume(g)
            } catch (_: Exception) {
            }
        }
    }

    /** Startklang bzw. Menü-Klicks einzeln an/aus (Einstellungen). */
    var startupOn = true
    var clicksOn = true

    fun setToggles(ctx: Context, startup: Boolean, clicks: Boolean) {
        startupOn = startup
        clicksOn = clicks
        ctx.applicationContext.getSharedPreferences("library", Context.MODE_PRIVATE).edit()
            .putBoolean("sndStartup", startup).putBoolean("sndClicks", clicks).apply()
    }

    fun startup() {
        if (startupOn) play(startup)
    }

    fun unlock() {
        if (startupOn) play(unlock)
    }

    fun move() {
        if (clicksOn) play(move)
    }

    fun confirm() {
        if (clicksOn) play(confirm)
    }

    fun back() {
        if (clicksOn) play(back)
    }

    private fun play(t: AudioTrack?) {
        t ?: return
        if (volume <= 0) return
        try {
            t.stop()
            t.reloadStaticData()
            t.play()
        } catch (_: Exception) {
        }
    }

    private fun build(samples: ShortArray): AudioTrack {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val fmt = AudioFormat.Builder()
            .setSampleRate(RATE)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val t = AudioTrack(attrs, fmt, samples.size * 2, AudioTrack.MODE_STATIC, AudioManager.AUDIO_SESSION_ID_GENERATE)
        t.write(samples, 0, samples.size)
        return t
    }

    /** Auf Spitzenwert normalisieren – keine Übersteuerung, kein Knacksen. */
    private fun toPcm(buf: DoubleArray, peak: Double): ShortArray {
        var mx = 1e-9
        for (v in buf) mx = maxOf(mx, kotlin.math.abs(v))
        val k = peak / mx
        val n = buf.size
        val fade = (RATE * 0.004).toInt() // 4 ms weich ein- und ausblenden
        val out = ShortArray(n)
        for (i in 0 until n) {
            var v = buf[i] * k
            if (i < fade) v *= i.toDouble() / fade
            if (i > n - fade) v *= (n - i).toDouble() / fade
            out[i] = (v * 32767).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun tw(f: Double, t: Double) = sin(2 * PI * f * t)

    /** Bassiger, kurzer Startklang: Rauschen saugt an, tiefer Einschlag, warmer Akkord (~1,4 s). */
    private fun makeStartup(): ShortArray {
        val dur = 1.45
        val n = (RATE * dur).toInt()
        val buf = DoubleArray(n)
        val hit = 0.32
        var lp = 0.0
        var seed = 987654321
        var subPhase = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            var v = 0.0
            // 1) Ansaugendes Rauschen bis zum Einschlag (Tiefpass öffnet sich)
            seed = seed * 1103515245 + 12345
            val noise = ((seed ushr 16) and 0x7FFF) / 16384.0 - 1.0
            if (t < hit + 0.05) {
                val k = 0.02 + 0.25 * (t / hit).coerceIn(0.0, 1.0)
                lp += k * (noise - lp)
                val env = if (t < hit) (t / hit).let { it * it * it } else exp(-(t - hit) / 0.012)
                v += 0.5 * env * lp
            }
            if (t >= hit) {
                val d = t - hit
                // 2) Tiefer Einschlag: Ton fällt von 120 auf 45 Hz
                val f = 45.0 + 75.0 * exp(-d / 0.06)
                subPhase += 2 * PI * f / RATE
                v += 1.0 * min(1.0, d / 0.002) * exp(-d / 0.32) * sin(subPhase)
                // Knackiger Anschlag
                v += 0.35 * exp(-d / 0.004) * noise
                // 3) Warmer Akkord (A-Moll add9), weich abklingend
                val chord = listOf(110.0, 164.81, 220.0, 246.94, 329.63)
                var c = 0.0
                for (cf in chord) c += tw(cf, t) + 0.3 * tw(cf * 2, t) + 0.1 * tw(cf * 3, t)
                v += 0.12 * min(1.0, d / 0.01) * exp(-d / 0.45) * c
                // Heller Funke oben drauf
                v += 0.06 * exp(-d / 0.18) * tw(1318.5, t)
            }
            buf[i] = v
        }
        addEcho(buf, 0.09, 0.2)
        return toPcm(buf, 0.92)
    }

    /** Kurzer, knackiger Klick mit etwas Druck. */
    private fun makeMove(): ShortArray {
        val n = (RATE * 0.045).toInt()
        val buf = DoubleArray(n)
        var seed = 12345
        var ph = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            seed = seed * 1103515245 + 12345
            val noise = ((seed ushr 16) and 0x7FFF) / 16384.0 - 1.0
            val f = 160.0 + 260.0 * exp(-t / 0.008)
            ph += 2 * PI * f / RATE
            buf[i] = 0.8 * exp(-t / 0.014) * sin(ph) + 0.35 * exp(-t / 0.0025) * tw(1900.0, t) + 0.12 * exp(-t / 0.0015) * noise
        }
        return toPcm(buf, 0.55)
    }

    /** Zwei kurze, warme Töne mit Bass (Bestätigen bzw. Zurück). */
    private fun makeTwoTone(f1: Double, f2: Double): ShortArray {
        val n = (RATE * 0.2).toInt()
        val buf = DoubleArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            var v = min(1.0, t / 0.002) * exp(-t / 0.04) * (tw(f1, t) + 0.5 * tw(f1 / 2, t) + 0.2 * tw(f1 * 2, t))
            if (t > 0.05) {
                val d = t - 0.05
                v += min(1.0, d / 0.002) * exp(-d / 0.07) * (tw(f2, t) + 0.5 * tw(f2 / 2, t) + 0.2 * tw(f2 * 2, t))
            }
            buf[i] = v
        }
        return toPcm(buf, 0.6)
    }

    /** Kurzer Freischalt-Klang, wenn die Einrichtung fertig ist. */
    private fun makeUnlock(): ShortArray {
        val n = (RATE * 0.6).toInt()
        val buf = DoubleArray(n)
        val notes = listOf(0.0 to 220.0, 0.06 to 329.63, 0.12 to 440.0, 0.18 to 659.25)
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            var v = 0.0
            for ((s0, f) in notes) {
                if (t < s0) continue
                val d = t - s0
                v += min(1.0, d / 0.003) * exp(-d / 0.18) * (tw(f, t) + 0.3 * tw(f / 2, t) + 0.15 * tw(2 * f, t))
            }
            buf[i] = v
        }
        addEcho(buf, 0.1, 0.2)
        return toPcm(buf, 0.75)
    }

    private fun addEcho(buf: DoubleArray, delaySec: Double, amount: Double) {
        val d = (delaySec * RATE).toInt()
        for (i in buf.size - 1 downTo d) buf[i] += amount * buf[i - d]
    }
}
