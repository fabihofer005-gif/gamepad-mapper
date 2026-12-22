package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue

/** Nach der eingestellten Zeit: Twitch und Musik aus, außerhalb eines Spiels auch den Bildschirm. */
object SleepTimer {
    val STEPS = listOf(0, 15, 30, 60, 90)
    var minutes by mutableIntStateOf(0)
        private set
    private var endAt by mutableLongStateOf(0L)

    /** Zählt hoch, wenn der Timer abläuft (die Oberfläche schließt dann den Twitch-Player) */
    var fired by mutableIntStateOf(0)
        private set

    private val main = Handler(Looper.getMainLooper())

    fun left(): Int = if (minutes == 0) 0 else ((endAt - SystemClock.elapsedRealtime()) / 60_000L + 1).toInt().coerceAtLeast(1)

    fun set(ctx: Context, min: Int) {
        val app = ctx.applicationContext
        main.removeCallbacksAndMessages(null)
        minutes = min
        if (min == 0) return
        endAt = SystemClock.elapsedRealtime() + min * 60_000L
        main.postDelayed({ finish(app) }, min * 60_000L)
    }

    private fun finish(ctx: Context) {
        minutes = 0
        fired++
        TwitchPip.stop()
        Ambient.stop()
        try {
            // Musik oder Video einer anderen App anhalten
            ctx.getSystemService(AudioManager::class.java)?.run {
                dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE))
                dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE))
            }
        } catch (_: Exception) {
        }
        val gm = GamepadMode.instance ?: return
        gm.updatePip()
        if (!gm.inGameNow()) main.postDelayed({ gm.lockScreen() }, 1200)
    }
}
