package io.github.sds100.keymapper.base.padmapper

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager

/**
 * Spiel-Modus: solange ein Spiel läuft, „Nicht stören“ an und der Bildschirm bleibt an.
 * Beim Verlassen des Spiels wird alles wieder so, wie es vorher war.
 * Die feste Helligkeit im Spiel nutzt die vorhandene Einstellung „gameBright“.
 */
object GameMode {
    private const val PREFS = "library"

    private var awakeView: View? = null

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun enabled(ctx: Context) = prefs(ctx).getBoolean("gm_on", false)
    fun dnd(ctx: Context) = prefs(ctx).getBoolean("gm_dnd", true)
    fun awake(ctx: Context) = prefs(ctx).getBoolean("gm_awake", true)

    fun setEnabled(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("gm_on", on).apply()
    fun setDnd(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("gm_dnd", on).apply()
    fun setAwake(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("gm_awake", on).apply()

    /** -1 = automatisch, sonst 10..100 % (wird vom Dienst im Spiel angewendet) */
    fun brightness(ctx: Context) = prefs(ctx).getInt("gameBright", -1)
    fun setBrightness(ctx: Context, v: Int) = prefs(ctx).edit().putInt("gameBright", v).apply()

    private fun nm(ctx: Context) = ctx.getSystemService(NotificationManager::class.java)

    fun dndAllowed(ctx: Context) = try {
        nm(ctx)?.isNotificationPolicyAccessGranted == true
    } catch (_: Exception) {
        false
    }

    fun openDndPermission(ctx: Context) {
        try {
            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }

    /** Vom Dienst regelmäßig aufgerufen; playing = ein Spiel ist im Vordergrund und der Bildschirm an */
    fun update(ctx: Context, wm: WindowManager?, playing: Boolean, lp: () -> WindowManager.LayoutParams) {
        val on = playing && enabled(ctx)
        updateAwake(ctx, wm, on && awake(ctx), lp)
        updateDnd(ctx, (on && dnd(ctx)) || (Live.on && LivePrefs.flag(ctx, LivePrefs.DND)))
    }

    fun release(ctx: Context, wm: WindowManager?) {
        updateAwake(ctx, wm, false) { WindowManager.LayoutParams() }
        updateDnd(ctx, false)
    }

    private fun updateAwake(ctx: Context, wm: WindowManager?, want: Boolean, lp: () -> WindowManager.LayoutParams) {
        val w = wm ?: return
        val cur = awakeView
        if (want && cur == null) {
            val v = View(ctx)
            val p = lp()
            p.gravity = Gravity.TOP or Gravity.START
            p.flags = p.flags or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            try {
                w.addView(v, p)
                awakeView = v
            } catch (_: Exception) {
            }
        } else if (!want && cur != null) {
            awakeView = null
            try {
                w.removeView(cur)
            } catch (_: Exception) {
            }
        }
    }

    /** Merkt sich in den Einstellungen, ob PadMapper „Nicht stören“ eingeschaltet hat – auch nach einem Absturz */
    private fun updateDnd(ctx: Context, want: Boolean) {
        val p = prefs(ctx)
        val setByUs = p.getBoolean("gm_dnd_set", false)
        val nm = nm(ctx) ?: return
        if (!dndAllowed(ctx)) {
            if (setByUs) p.edit().putBoolean("gm_dnd_set", false).apply()
            return
        }
        try {
            if (want && !setByUs) {
                // Nur einschalten, wenn der Nutzer es nicht schon selbst anders eingestellt hat
                if (nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL) {
                    // Ab Android 15 gilt das nur für PadMappers eigene Regel, nicht für die des Nutzers:
                    // Benachrichtigungen auch nicht einblenden (sonst wären sie z. B. im Stream zu sehen)
                    if (android.os.Build.VERSION.SDK_INT >= 35) {
                        nm.setNotificationPolicy(
                            NotificationManager.Policy(
                                NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS or NotificationManager.Policy.PRIORITY_CATEGORY_MEDIA or
                                    NotificationManager.Policy.PRIORITY_CATEGORY_REPEAT_CALLERS,
                                NotificationManager.Policy.PRIORITY_SENDERS_ANY,
                                NotificationManager.Policy.PRIORITY_SENDERS_ANY,
                                NotificationManager.Policy.SUPPRESSED_EFFECT_PEEK or NotificationManager.Policy.SUPPRESSED_EFFECT_STATUS_BAR,
                            ),
                        )
                    }
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                    p.edit().putBoolean("gm_dnd_set", true).apply()
                }
            } else if (!want && setByUs) {
                if (nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_PRIORITY) {
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                }
                p.edit().putBoolean("gm_dnd_set", false).apply()
            }
        } catch (_: Exception) {
        }
    }
}
