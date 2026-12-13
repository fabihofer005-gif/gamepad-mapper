package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock

/**
 * Spielzeit pro Spiel, wie bei einer Konsole. Gezählt wird nur, solange das Spiel im Vordergrund
 * und der Bildschirm an ist. Alles bleibt auf dem Handy (eigene Einstellungsdatei "playtime").
 */
object PlayTime {
    private var pkg: String? = null
    private var since = 0L

    /** Längste Zeit, die auf einmal gezählt wird (falls ein Ende verpasst wurde) */
    private const val MAX_STEP_MS = 30 * 60 * 1000L

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences("playtime", Context.MODE_PRIVATE)

    /** Spiel im Vordergrund (oder null = kein Spiel / Bildschirm aus) */
    fun onForeground(ctx: Context, game: String?) {
        flush(ctx)
        pkg = game
        since = SystemClock.elapsedRealtime()
        if (game != null) prefs(ctx).edit().putLong("l_$game", System.currentTimeMillis()).apply()
    }

    /** Laufende Sitzung zwischenspeichern (wird regelmäßig aufgerufen) */
    fun flush(ctx: Context) {
        val p = pkg ?: return
        val now = SystemClock.elapsedRealtime()
        val d = now - since
        since = now
        if (d <= 0) return
        val pr = prefs(ctx)
        pr.edit()
            .putLong("t_$p", pr.getLong("t_$p", 0L) + d.coerceAtMost(MAX_STEP_MS))
            .putLong("l_$p", System.currentTimeMillis())
            .apply()
    }

    fun totalMs(ctx: Context, game: String): Long = prefs(ctx).getLong("t_$game", 0L)

    fun lastPlayed(ctx: Context, game: String): Long = prefs(ctx).getLong("l_$game", 0L)

    /** "3 Std 12 Min gespielt · zuletzt gestern" */
    fun describe(ctx: Context, game: String): String {
        val total = totalMs(ctx, game)
        val last = lastPlayed(ctx, game)
        if (total < 60_000L) {
            return if (last > 0) tr("Gerade erst angefangen", "Just started") else tr("Noch nicht gespielt", "Not played yet")
        }
        val min = total / 60_000L
        val h = min / 60
        val m = min % 60
        val time = when {
            h == 0L -> "$m Min"
            m == 0L -> tr("$h Std", "$h h")
            else -> tr("$h Std $m Min", "$h h $m min")
        }
        return tr("$time gespielt", "$time played") + "  ·  " + tr("zuletzt ", "last ") + ago(last)
    }

    private fun ago(t: Long): String {
        if (t <= 0) return "–"
        val dayMs = 24 * 60 * 60 * 1000L
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        val today = cal.timeInMillis
        return when {
            t >= today -> tr("heute", "today")
            t >= today - dayMs -> tr("gestern", "yesterday")
            else -> {
                val days = ((today - t) / dayMs) + 1
                if (days < 30) tr("vor $days Tagen", "$days days ago") else java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(t))
            }
        }
    }
}
