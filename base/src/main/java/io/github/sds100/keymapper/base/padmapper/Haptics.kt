package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.InputDevice

/**
 * Kurzes Rumpeln bei Menü-Aktionen.
 * Zuerst der Controller (falls Android seinen Motor anbietet), sonst das Handy –
 * im Kishi spürt man das Handy direkt in den Griffen.
 */
object Haptics {
    var on = true
        private set
    private var app: Context? = null
    private var cached: Vibrator? = null
    private var cachedAt = 0L

    fun init(ctx: Context) {
        app = ctx.applicationContext
        on = ctx.applicationContext.getSharedPreferences("library", Context.MODE_PRIVATE).getBoolean("haptics", true)
    }

    fun set(ctx: Context, v: Boolean) {
        on = v
        ctx.applicationContext.getSharedPreferences("library", Context.MODE_PRIVATE).edit().putBoolean("haptics", v).apply()
        if (v) tick()
    }

    private fun controllerVibrator(): Vibrator? {
        for (id in InputDevice.getDeviceIds()) {
            val d = InputDevice.getDevice(id) ?: continue
            if (d.sources and InputDevice.SOURCE_GAMEPAD != InputDevice.SOURCE_GAMEPAD) continue
            val v = try {
                if (Build.VERSION.SDK_INT >= 31) d.vibratorManager.defaultVibrator else @Suppress("DEPRECATION") d.vibrator
            } catch (_: Exception) {
                null
            }
            if (v != null && v.hasVibrator()) return v
        }
        return null
    }

    private fun vibrator(): Vibrator? {
        val now = System.currentTimeMillis()
        if (cached != null && now - cachedAt < 5_000) return cached
        val ctx = app ?: return null
        val v = controllerVibrator() ?: try {
            if (Build.VERSION.SDK_INT >= 31) {
                ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Exception) {
            null
        }
        cached = v
        cachedAt = now
        return v
    }

    private fun buzz(ms: Long, amp: Int) {
        if (!on) return
        try {
            val v = vibrator() ?: return
            if (!v.hasVibrator()) return
            v.vibrate(VibrationEffect.createOneShot(ms, if (v.hasAmplitudeControl()) amp else VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {
        }
    }

    /** ganz leicht: A gedrückt */
    fun tick() = buzz(18, 90)

    /** Reiter oben gewechselt (L1/R1) */
    fun tab() = buzz(22, 110)

    /** etwas deutlicher: Rand erreicht / B */
    fun bump() = buzz(28, 140)

    /** Spielstart */
    fun launch() {
        if (!on) return
        try {
            val v = vibrator() ?: return
            if (!v.hasVibrator()) return
            v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 30, 60, 70), intArrayOf(0, 120, 0, 220), -1))
        } catch (_: Exception) {
        }
    }
}
