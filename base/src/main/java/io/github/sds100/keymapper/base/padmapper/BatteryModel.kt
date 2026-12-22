package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.os.BatteryManager
import android.os.SystemClock
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Wie lange reicht der Akku noch in diesem Spiel?
 *
 * Gemessen wird die echte Ladung in mAh (Ladungszähler des Handys), nicht die groben Prozent. Der Zähler springt
 * in Stufen; deshalb zählt nur die Zeit von einer Stufe zur nächsten – so entsteht kein Rundungsfehler.
 * Die Vorhersage mischt zwei Dinge:
 *  - den gelernten Verbrauch dieses Spiels (die letzten rund 5 Spielstunden) und
 *  - den Verbrauch dieser Runde, wobei die letzten Minuten am meisten zählen (Helligkeit, Netz, Hitze).
 * Am Anfang einer Runde überwiegt das Gelernte, danach immer mehr die Messung.
 */
object BatteryModel {
    private const val HALF_LIFE_H = 10.0 / 60
    private const val PRIOR_H = 12.0 / 60
    private const val MEMORY_H = 5.0

    /** Unter dieser gelernten Zeit wird noch nichts angezeigt */
    private const val MIN_H = 8.0 / 60
    private const val ALL = "_all"

    private var pkg: String? = null
    private var lastQ = -1.0
    private var lastAt = 0L

    /** Erst ab der ersten Stufe messen: davor ist unbekannt, wie lange der Zähler schon stand */
    private var aligned = false

    // Verbrauch dieser Runde, ältere Werte verblassen
    private var sq = 0.0
    private var st = 0.0

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("battery", Context.MODE_PRIVATE)

    /** Ladung in mAh; ohne Ladungszähler ersatzweise Prozent (dann gröber) */
    fun charge(ctx: Context): Double? {
        val uah = try {
            ctx.getSystemService(BatteryManager::class.java)?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER) ?: 0L
        } catch (_: Exception) {
            0L
        }
        // Manche Geräte melden mAh statt µAh oder gar nichts
        if (uah > 100_000L) return uah / 1000.0
        return DeviceStatus.battery(ctx)?.percent?.toDouble()
    }

    /** Regelmäßig während des Spielens aufrufen; [game] = null, wenn gerade nicht gespielt wird */
    fun sample(ctx: Context, game: String?) {
        val now = SystemClock.elapsedRealtime()
        if (game != pkg) {
            pkg = game
            sq = 0.0
            st = 0.0
            restart()
        }
        if (game == null) return
        val plugged = DeviceStatus.plugged(ctx)
        val q = charge(ctx)
        // Am Ladekabel oder nach einer Lücke (Bildschirm aus, Handy im Schlaf) neu ansetzen
        if (plugged || q == null || (lastAt > 0 && now - lastSeen > 90_000L)) {
            restart()
            lastSeen = now
            return
        }
        lastSeen = now
        if (lastQ < 0) {
            lastQ = q
            lastAt = now
            return
        }
        if (q >= lastQ) {
            if (q > lastQ) restart()
            return
        }
        val dq = lastQ - q
        val dt = (now - lastAt) / 3_600_000.0
        lastQ = q
        lastAt = now
        if (!aligned) {
            aligned = true
            return
        }
        // Unmöglicher Sprung (Zähler neu abgeglichen): verwerfen
        if (dt <= 0 || dq / dt > maxRate(q)) return
        val fade = exp(-ln(2.0) * dt / HALF_LIFE_H)
        sq = sq * fade + dq
        st = st * fade + dt
        learn(ctx, game, dq, dt)
        learn(ctx, ALL, dq, dt)
    }

    private var lastSeen = 0L

    private fun restart() {
        lastQ = -1.0
        lastAt = 0L
        aligned = false
    }

    /** Kein Spiel leert den Akku in unter 45 Minuten; aus der aktuellen Ladung grob abgeschätzt */
    private fun maxRate(q: Double) = if (q <= 100.0) 135.0 else 8000.0

    private fun learn(ctx: Context, key: String, dq: Double, dt: Double) {
        val p = prefs(ctx)
        var q = p.getFloat("q_$key", 0f) + dq
        var t = p.getFloat("t_$key", 0f) + dt
        if (t > MEMORY_H) {
            q *= MEMORY_H / t
            t = MEMORY_H
        }
        p.edit().putFloat("q_$key", q.toFloat()).putFloat("t_$key", t.toFloat()).apply()
    }

    class Drain(val pkg: String, val percentPerHour: Float)

    /** Gelernter Verbrauch pro Spiel in Prozent des vollen Akkus, hungrigste zuerst */
    fun drains(ctx: Context): List<Drain> {
        val q = charge(ctx) ?: return emptyList()
        val pct = DeviceStatus.battery(ctx)?.percent?.coerceAtLeast(1) ?: return emptyList()
        // Volle Ladung aus dem jetzigen Stand hochgerechnet (im Prozent-Ersatz ist das einfach 100)
        val full = q / pct * 100
        val p = prefs(ctx)
        return p.all.keys.filter { it.startsWith("t_") && it != "t_$ALL" }.mapNotNull { k ->
            val pkg = k.removePrefix("t_")
            val t = p.getFloat(k, 0f)
            if (t < MIN_H || full <= 0) null else Drain(pkg, (p.getFloat("q_$pkg", 0f) / t / full * 100).toFloat())
        }.sortedByDescending { it.percentPerHour }
    }

    /** Geschätzte Restminuten für [game]; null = noch zu wenig gelernt oder am Ladekabel */
    fun minutes(ctx: Context, game: String): Int? {
        if (DeviceStatus.plugged(ctx)) return null
        val q = charge(ctx) ?: return null
        val p = prefs(ctx)
        val gq = p.getFloat("q_$game", 0f).toDouble()
        val gt = p.getFloat("t_$game", 0f).toDouble()
        val cq = if (game == pkg) sq else 0.0
        val ct = if (game == pkg) st else 0.0
        // Neues Spiel: Durchschnitt aller Spiele als Startwert, aber erst nach etwas echter Messung zeigen
        if (gt < MIN_H) return null
        val rate = (cq + PRIOR_H * (gq / gt)) / (ct + PRIOR_H)
        if (rate <= 0) return null
        // Die letzten 2 % nicht mitrechnen: davor schaltet das Handy ab
        val pct = DeviceStatus.battery(ctx)?.percent ?: return null
        val usable = q * ((pct - 2).coerceAtLeast(0) / pct.coerceAtLeast(1).toDouble())
        return (usable / rate * 60).roundToInt().coerceIn(0, 24 * 60)
    }

    /** "ca. 2 Std 40 Min" – auf 5 Minuten gerundet, unter einer halben Stunde genau */
    fun text(ctx: Context, game: String): String? {
        val m = minutes(ctx, game) ?: return null
        val r = if (m >= 30) (m / 5f).roundToInt() * 5 else m
        return tr("ca. ", "about ") + PlayTime.fmt(r * 60_000L)
    }
}
