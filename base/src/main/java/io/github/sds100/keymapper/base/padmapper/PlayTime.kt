package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Spielzeit pro Spiel, wie bei einer Konsole. Gezählt wird nur, solange das Spiel im Vordergrund
 * und der Bildschirm an ist. Alles bleibt auf dem Handy (eigene Einstellungsdatei "playtime").
 */
object PlayTime {
    private var pkg: String? = null
    private var since = 0L

    // laufende Sitzung (für "längste Session")
    private var sessionStartWall = 0L
    private var sessionMs = 0L

    private val dayFmt get() = SimpleDateFormat("yyyyMMdd", Locale.US)

    /** Längste Zeit, die auf einmal gezählt wird (falls ein Ende verpasst wurde) */
    private const val MAX_STEP_MS = 30 * 60 * 1000L

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences("playtime", Context.MODE_PRIVATE)

    /** Spiel im Vordergrund (oder null = kein Spiel / Bildschirm aus) */
    fun onForeground(ctx: Context, game: String?) {
        flush(ctx)
        if (game == pkg && game != null) return
        endSession(ctx)
        pkg = game
        since = SystemClock.elapsedRealtime()
        sessionStartWall = System.currentTimeMillis()
        sessionMs = 0L
        if (game != null) prefs(ctx).edit().putLong("l_$game", System.currentTimeMillis()).apply()
    }

    /** Laufende Sitzung zwischenspeichern (wird regelmäßig aufgerufen) */
    fun flush(ctx: Context) {
        val p = pkg ?: return
        val now = SystemClock.elapsedRealtime()
        val d = now - since
        since = now
        if (d <= 0) return
        val step = d.coerceAtMost(MAX_STEP_MS)
        sessionMs += step
        val pr = prefs(ctx)
        val dayKey = "d_" + dayFmt.format(java.util.Date()) + "|" + p
        pr.edit()
            .putLong("t_$p", pr.getLong("t_$p", 0L) + step)
            .putLong("l_$p", System.currentTimeMillis())
            .putLong(dayKey, pr.getLong(dayKey, 0L) + step)
            .apply()
    }

    /** Sitzung abschließen und für den Rückblick merken (ab 1 Minute) */
    private fun endSession(ctx: Context) {
        val p = pkg ?: return
        if (sessionMs < 60_000L) return
        val pr = prefs(ctx)
        val arr = try {
            JSONArray(pr.getString("sessions", "[]"))
        } catch (_: Exception) {
            JSONArray()
        }
        arr.put(JSONObject().put("p", p).put("t", sessionStartWall).put("ms", sessionMs))
        // nur die letzten 300 behalten
        val keep = JSONArray()
        val from = (arr.length() - 300).coerceAtLeast(0)
        for (i in from until arr.length()) keep.put(arr.get(i))
        val e = pr.edit().putString("sessions", keep.toString())
        // Tageswerte älter als 60 Tage aufräumen
        val cutoff = dayFmt.format(java.util.Date(System.currentTimeMillis() - 60L * 24 * 60 * 60 * 1000))
        pr.all.keys.filter { it.startsWith("d_") && it.substring(2, 10) < cutoff }.forEach { e.remove(it) }
        e.apply()
        sessionMs = 0L
    }

    // ================= Wochenrückblick =================

    class Week(
        /** 7 Tage, ältester zuerst: Kurzname des Wochentags und Spielzeit */
        val days: List<Pair<String, Long>>,
        val totalMs: Long,
        /** Spiele nach Spielzeit, meistgespielt zuerst */
        val games: List<Pair<String, Long>>,
        val longestPkg: String?,
        val longestMs: Long,
        val prevTotalMs: Long,
    )

    fun week(ctx: Context): Week {
        val pr = prefs(ctx)
        val all = pr.all
        val cal = Calendar.getInstance()
        val names = if (Lang.en) {
            listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        } else {
            listOf("So", "Mo", "Di", "Mi", "Do", "Fr", "Sa")
        }
        val dayKeys = ArrayList<String>()
        val labels = ArrayList<String>()
        cal.add(Calendar.DAY_OF_YEAR, -6)
        repeat(7) {
            dayKeys += dayFmt.format(cal.time)
            labels += names[cal.get(Calendar.DAY_OF_WEEK) - 1]
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        val prevKeys = ArrayList<String>()
        val c2 = Calendar.getInstance()
        c2.add(Calendar.DAY_OF_YEAR, -13)
        repeat(7) {
            prevKeys += dayFmt.format(c2.time)
            c2.add(Calendar.DAY_OF_YEAR, 1)
        }
        val perDay = LongArray(7)
        val perGame = HashMap<String, Long>()
        var prev = 0L
        for ((k, v) in all) {
            if (!k.startsWith("d_") || v !is Long) continue
            val day = k.substring(2, 10)
            val game = k.substringAfter('|')
            val i = dayKeys.indexOf(day)
            if (i >= 0) {
                perDay[i] += v
                perGame[game] = (perGame[game] ?: 0L) + v
            } else if (day in prevKeys) {
                prev += v
            }
        }
        // laufende, noch nicht gemerkte Sitzung mitzählen
        var longestPkg: String? = pkg?.takeIf { sessionMs > 0 }
        var longestMs = if (longestPkg != null) sessionMs else 0L
        val weekAgo = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        try {
            val arr = JSONArray(pr.getString("sessions", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                if (o.optLong("t") < weekAgo) continue
                val ms = o.optLong("ms")
                if (ms > longestMs) {
                    longestMs = ms
                    longestPkg = o.optString("p")
                }
            }
        } catch (_: Exception) {
        }
        return Week(
            days = labels.zip(perDay.toList()),
            totalMs = perDay.sum(),
            games = perGame.entries.sortedByDescending { it.value }.map { it.key to it.value },
            longestPkg = longestPkg,
            longestMs = longestMs,
            prevTotalMs = prev,
        )
    }

    /** "3 Std 12 Min" */
    fun fmt(ms: Long): String {
        val min = ms / 60_000L
        val h = min / 60
        val m = min % 60
        return when {
            h == 0L -> "$m Min"
            m == 0L -> tr("$h Std", "$h h")
            else -> tr("$h Std $m Min", "$h h $m min")
        }
    }

    /** zuletzt gespielte Spiele (neueste zuerst), ohne [except] */
    fun recent(ctx: Context, except: String?, max: Int): List<String> {
        val pr = prefs(ctx)
        return pr.all.entries
            .filter { it.key.startsWith("l_") && it.value is Long && (it.value as Long) > 0 }
            .map { it.key.removePrefix("l_") to it.value as Long }
            .filter { it.first != except && !GameLibrary.isHidden(ctx, it.first) }
            .sortedByDescending { it.second }
            .map { it.first }
            .take(max)
    }

    fun totalMs(ctx: Context, game: String): Long = prefs(ctx).getLong("t_$game", 0L)

    /** Gesamte Spielzeit pro Spiel (alle Spiele, die je gezählt wurden) */
    fun totals(ctx: Context): Map<String, Long> =
        prefs(ctx).all.filter { it.key.startsWith("t_") && it.value is Long }.mapKeys { it.key.removePrefix("t_") }.mapValues { it.value as Long }

    /** Sitzungen (älteste zuerst): Spiel, Start (Wanduhr), Dauer */
    class Session(val pkg: String, val start: Long, val ms: Long)

    fun sessions(ctx: Context, game: String? = null): List<Session> = try {
        val arr = JSONArray(prefs(ctx).getString("sessions", "[]"))
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val p = o.optString("p")
            if (game != null && p != game) null else Session(p, o.optLong("t"), o.optLong("ms"))
        }
    } catch (_: Exception) {
        emptyList()
    }

    /** Tage (yyyyMMdd), an denen gespielt wurde – die letzten 60 Tage */
    fun daysPlayed(ctx: Context, game: String? = null): Set<String> =
        prefs(ctx).all.keys.filter { it.startsWith("d_") && (game == null || it.endsWith("|$game")) }.map { it.substring(2, 10) }.toSet()

    /** Spielzeit pro Tag der letzten [n] Tage für ein Spiel (ältester zuerst) */
    fun lastDays(ctx: Context, game: String, n: Int): List<Long> {
        val pr = prefs(ctx)
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -(n - 1))
        return (0 until n).map {
            val v = pr.getLong("d_" + dayFmt.format(cal.time) + "|" + game, 0L)
            cal.add(Calendar.DAY_OF_YEAR, 1)
            v
        }
    }

    /** Spielzeit pro Spiel in einem Monat ("yyyyMM") */
    fun monthTotals(ctx: Context, ym: String): Map<String, Long> {
        val out = HashMap<String, Long>()
        for ((k, v) in prefs(ctx).all) {
            if (k.startsWith("d_$ym") && v is Long) k.substringAfter('|').let { out[it] = (out[it] ?: 0L) + v }
        }
        return out
    }

    /** Längste Serie aufeinanderfolgender Spieltage (bis heute) */
    fun streak(ctx: Context): Int {
        val days = daysPlayed(ctx)
        val cal = Calendar.getInstance()
        var n = 0
        // heute zählt mit, wenn schon gespielt; sonst ab gestern
        if (dayFmt.format(cal.time) !in days) cal.add(Calendar.DAY_OF_YEAR, -1)
        while (dayFmt.format(cal.time) in days) {
            n++
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        return n
    }

    /** Läuft gerade eine Sitzung: Spiel und bisherige Dauer */
    fun running(): Pair<String, Long>? = pkg?.let { it to sessionMs }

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


/** Ist der PadMapper-Startbildschirm gerade sichtbar? (gesetzt von PadHomeActivity) */
/** Ereignisse vom Dienst an die Oberfläche (Home-Taste im Menü → Kontrollzentrum) */
object PadHomeBus {
    val home = androidx.compose.runtime.mutableIntStateOf(0)
    val bell = androidx.compose.runtime.mutableStateOf(false)
}

object PadHomeVisible {
    @Volatile
    var now = false
}
