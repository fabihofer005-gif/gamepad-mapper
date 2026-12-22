package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.SoundPool
import java.io.File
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

    // SoundPool spielt mehrere Klänge gleichzeitig – schnelle Klicks schneiden sich nicht mehr ab
    private var pool: SoundPool? = null
    private var startup = 0
    private var move = 0
    private var confirm = 0
    private var back = 0
    private var unlock = 0
    private val loaded = HashSet<Int>()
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
        tone = p.getInt("tone", 0)
        if (ready) return
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val sp = SoundPool.Builder().setMaxStreams(8).setAudioAttributes(attrs).build()
            sp.setOnLoadCompleteListener { _, id, status ->
                if (status == 0) {
                    synchronized(loaded) { loaded.add(id) }
                    // Startklang wurde angefordert, bevor er fertig geladen war
                    if (id == startup && pendingStartup) {
                        pendingStartup = false
                        play(startup)
                        Ambient.afterStartup()
                    }
                }
            }
            val dir = File(ctx.cacheDir, "pm_sounds").apply { mkdirs() }
            fun load(name: String, pcm: ShortArray): Int {
                val f = File(dir, "$name.wav")
                f.writeBytes(wav(pcm))
                return sp.load(f.absolutePath, 1)
            }
            startup = load("startup_v3", makeStartup())
            move = load("move_v4_$tone", makeMove())
            confirm = load("confirm_v4_$tone", makeTwoTone(1318.5, 1975.5))
            back = load("back_v4_$tone", makeTwoTone(1975.5, 1318.5))
            unlock = load("unlock_v3", makeUnlock())
            pool = sp
            ready = true
        } catch (_: Exception) {
        }
    }

    private fun applyVolume() {}

    /** Klangwelt der Klicks (siehe [Themes]) */
    private var tone = 0

    fun setTone(ctx: Context, t: Int) {
        ctx.applicationContext.getSharedPreferences("library", Context.MODE_PRIVATE).edit().putInt("tone", t).apply()
        if (t == tone && ready) return
        // Klänge neu berechnen dauert einen Moment – nicht auf dem Hauptthread
        Thread {
            synchronized(this) {
                val old = pool
                pool = null
                ready = false
                synchronized(loaded) { loaded.clear() }
                old?.release()
                init(ctx)
            }
        }.start()
    }

    /** Grundton der Klangwelt: Retro = Rechteckwelle wie an alten Konsolen, Neon = metallisch, Weich = nur Sinus */
    private fun voice(f: Double, t: Double): Double = when (tone) {
        Themes.TONE_RETRO -> if (tw(f / 2, t) >= 0) 0.5 else -0.5
        Themes.TONE_NEON -> sin(2 * PI * f / 2 * t + 2.2 * tw(f * 1.5, t))
        Themes.TONE_SOFT -> tw(f / 2, t)
        else -> tw(f, t) + 0.25 * tw(f * 2, t)
    }

    /** PCM in eine WAV-Datei verpacken (16 Bit, mono). */
    private fun wav(pcm: ShortArray): ByteArray {
        val data = pcm.size * 2
        val b = java.nio.ByteBuffer.allocate(44 + data).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + data).put("WAVE".toByteArray())
        b.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
        b.put("data".toByteArray()).putInt(data)
        for (v in pcm) b.putShort(v)
        return b.array()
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

    @Volatile
    private var pendingStartup = false

    fun startup() {
        if (!startupOn || volume <= 0) {
            Ambient.start(300L)
            return
        }
        if (synchronized(loaded) { startup in loaded }) {
            play(startup)
            Ambient.afterStartup()
        } else {
            pendingStartup = true
        }
    }

    fun unlock() {
        if (startupOn) play(unlock)
    }

    fun move() {
        if (clicksOn) play(move)
    }

    fun confirm() {
        Haptics.tick()
        if (clicksOn) play(confirm)
    }

    fun back() {
        Haptics.bump()
        if (clicksOn) play(back)
    }

    private fun play(id: Int, gain: Float = 1f) {
        val sp = pool ?: return
        if (volume <= 0 || id == 0) return
        if (!synchronized(loaded) { id in loaded }) return
        val v = ((volume / 100f).let { it * it } * gain).coerceIn(0f, 1f) // gehörrichtiger Verlauf
        try {
            sp.play(id, v, v, 1, 0, 1f)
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

    /** Heller, knackiger Klick (~30 ms): scharfer Anschlag + kurzer heller Ton. */
    private fun makeMove(): ShortArray {
        if (tone != Themes.TONE_CLASSIC) {
            val len = if (tone == Themes.TONE_SOFT) 0.05 else 0.035
            val b = DoubleArray((RATE * len).toInt()) { i ->
                val t = i.toDouble() / RATE
                min(1.0, t / 0.0015) * exp(-t / (len / 4)) * voice(if (tone == Themes.TONE_RETRO) 1760.0 else 1568.0, t)
            }
            return toPcm(b, if (tone == Themes.TONE_RETRO) 0.32 else 0.5)
        }
        val n = (RATE * 0.03).toInt()
        val buf = DoubleArray(n)
        var seed = 12345
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            seed = seed * 1103515245 + 12345
            val noise = ((seed ushr 16) and 0x7FFF) / 16384.0 - 1.0
            buf[i] = 0.9 * exp(-t / 0.0035) * tw(3400.0, t) +
                0.35 * exp(-t / 0.006) * tw(1700.0, t) +
                0.3 * exp(-t / 0.0009) * noise
        }
        return toPcm(buf, 0.6)
    }

    /** Zwei kurze, warme Töne mit Bass (Bestätigen bzw. Zurück). */
    private fun makeTwoTone(f1: Double, f2: Double): ShortArray {
        val n = (RATE * 0.16).toInt()
        val buf = DoubleArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            var v = min(1.0, t / 0.001) * exp(-t / 0.025) * voice(f1, t)
            if (t > 0.045) {
                val d = t - 0.045
                v += min(1.0, d / 0.001) * exp(-d / 0.045) * voice(f2, t)
            }
            buf[i] = v
        }
        return toPcm(buf, if (tone == Themes.TONE_RETRO) 0.36 else 0.6)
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
