package io.github.sds100.keymapper.base.padmapper

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh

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

    @Synchronized
    fun init() {
        if (ready) return
        try {
            startup = build(makeStartup())
            move = build(makeMove())
            confirm = build(makeTwoTone(1046.5, 1568.0))
            back = build(makeTwoTone(1568.0, 1046.5))
            unlock = build(makeUnlock())
            ready = true
        } catch (_: Exception) {
        }
    }

    fun startup() = play(startup)
    fun move() = play(move)
    fun confirm() = play(confirm)
    fun back() = play(back)
    fun unlock() = play(unlock)

    private fun play(t: AudioTrack?) {
        t ?: return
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

    private fun toPcm(buf: DoubleArray, gain: Double): ShortArray {
        val out = ShortArray(buf.size)
        for (i in buf.indices) {
            val v = tanh(buf[i] * gain) // weiche Begrenzung, nie übersteuert
            out[i] = (v * 32767 * 0.9).toInt().toShort()
        }
        return out
    }

    private fun tw(f: Double, t: Double) = sin(2 * PI * f * t)

    /** Weicher, aufsteigender Startklang (~2 s) mit leichtem Hall. */
    private fun makeStartup(): ShortArray {
        val dur = 2.2
        val n = (RATE * dur).toInt()
        val buf = DoubleArray(n)
        // Glockentöne: G4, D5, G5, D6 – kurz nacheinander
        val notes = listOf(0.00 to 392.0, 0.10 to 587.33, 0.20 to 783.99, 0.34 to 1174.66)
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            var v = 0.0
            for ((start, f) in notes) {
                if (t < start) continue
                val d = t - start
                val env = min(1.0, d / 0.008) * exp(-d / 0.6)
                v += 0.2 * env * (tw(f, t) + 0.22 * tw(2 * f, t) + 0.06 * tw(3 * f, t))
            }
            // Warmer Klangteppich darunter (schwillt an und klingt aus)
            val padEnv = if (t < 0.45) (t / 0.45) * (t / 0.45) else exp(-(t - 0.45) / 0.8)
            v += 0.11 * padEnv * (tw(196.0, t) + tw(196.0 * 1.004, t) + 0.7 * tw(293.66, t))
            // Feines Glitzern
            if (t > 0.3) {
                val sEnv = exp(-(t - 0.3) / 0.5) * (0.5 + 0.5 * sin(2 * PI * 7 * t))
                v += 0.03 * sEnv * tw(2349.3, t)
            }
            // Ausblenden am Ende
            if (t > dur - 0.35) v *= (dur - t) / 0.35
            buf[i] = v
        }
        addEcho(buf, 0.13, 0.28)
        addEcho(buf, 0.21, 0.18)
        return toPcm(buf, 1.1)
    }

    /** Ganz kurzer, heller Klick beim Bewegen der Auswahl. */
    private fun makeMove(): ShortArray {
        val n = (RATE * 0.035).toInt()
        val buf = DoubleArray(n)
        var seed = 12345
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            seed = seed * 1103515245 + 12345
            val noise = ((seed ushr 16) and 0x7FFF) / 16384.0 - 1.0
            buf[i] = 0.35 * exp(-t / 0.006) * tw(2300.0, t) + 0.08 * exp(-t / 0.0015) * noise
        }
        return toPcm(buf, 1.0)
    }

    /** Zwei schnelle Töne (Bestätigen bzw. Zurück). */
    private fun makeTwoTone(f1: Double, f2: Double): ShortArray {
        val n = (RATE * 0.16).toInt()
        val buf = DoubleArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            var v = 0.3 * min(1.0, t / 0.002) * exp(-t / 0.035) * tw(f1, t)
            if (t > 0.045) {
                val d = t - 0.045
                v += 0.3 * min(1.0, d / 0.002) * exp(-d / 0.05) * tw(f2, t)
            }
            buf[i] = v
        }
        return toPcm(buf, 1.0)
    }

    /** Kleines Arpeggio, wenn die Einrichtung fertig ist. */
    private fun makeUnlock(): ShortArray {
        val n = (RATE * 0.7).toInt()
        val buf = DoubleArray(n)
        val notes = listOf(0.0 to 783.99, 0.07 to 987.77, 0.14 to 1174.66, 0.21 to 1567.98)
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            var v = 0.0
            for ((s, f) in notes) {
                if (t < s) continue
                val d = t - s
                v += 0.2 * min(1.0, d / 0.004) * exp(-d / 0.22) * (tw(f, t) + 0.2 * tw(2 * f, t))
            }
            buf[i] = v
        }
        addEcho(buf, 0.11, 0.25)
        return toPcm(buf, 1.0)
    }

    private fun addEcho(buf: DoubleArray, delaySec: Double, amount: Double) {
        val d = (delaySec * RATE).toInt()
        for (i in buf.size - 1 downTo d) buf[i] += amount * buf[i - d]
    }
}
