package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import org.json.JSONObject
import java.util.Calendar

/**
 * Eigene Trophäen (wie auf der PS5). Google-Play-Erfolge kann PadMapper nicht auslesen,
 * daher vergibt PadMapper eigene – aus Spielzeit, Serien, Emulator und Screenshots.
 */
object Trophies {
    enum class Tier(val de: String, val en: String, val color: Color) {
        BRONZE("Bronze", "Bronze", Color(0xFFCD8A55)),
        SILVER("Silber", "Silver", Color(0xFFC9D2DC)),
        GOLD("Gold", "Gold", Color(0xFFFFCB4F)),
        PLATIN("Platin", "Platinum", Color(0xFF9FD8FF)),
    }

    class Def(
        val id: String,
        val tier: Tier,
        val de: String,
        val en: String,
        val descDe: String,
        val descEn: String,
        /** Fortschritt 0..1 */
        val progress: (Stats) -> Float,
    ) {
        val title get() = tr(de, en)
        val desc get() = tr(descDe, descEn)
    }

    class Stats(
        val totalMs: Long,
        val maxGameMs: Long,
        val games: Int,
        val longestSessionMs: Long,
        val streak: Int,
        val nightSession: Boolean,
        val weekendBoth: Boolean,
        val emuLaunches: Int,
        val emuSystems: Int,
        val screenshots: Int,
        val profiles: Int,
    )

    private const val H = 3_600_000L

    private fun frac(v: Long, goal: Long) = (v.toFloat() / goal).coerceIn(0f, 1f)
    private fun frac(v: Int, goal: Int) = (v.toFloat() / goal).coerceIn(0f, 1f)

    val ALL: List<Def> = listOf(
        Def("first", Tier.BRONZE, "Los geht's", "Let's go", "Spiele dein erstes Spiel mit PadMapper", "Play your first game with PadMapper") { frac(it.totalMs, 60_000L) },
        Def("h1", Tier.BRONZE, "Warmgespielt", "Warmed up", "1 Stunde Spielzeit insgesamt", "1 hour of total playtime") { frac(it.totalMs, H) },
        Def("h10", Tier.SILVER, "Dranbleiben", "Keep going", "10 Stunden Spielzeit insgesamt", "10 hours of total playtime") { frac(it.totalMs, 10 * H) },
        Def("h50", Tier.GOLD, "Handheld-Profi", "Handheld pro", "50 Stunden Spielzeit insgesamt", "50 hours of total playtime") { frac(it.totalMs, 50 * H) },
        Def("h100", Tier.GOLD, "Hundert Stunden", "Hundred hours", "100 Stunden Spielzeit insgesamt", "100 hours of total playtime") { frac(it.totalMs, 100 * H) },
        Def("fan", Tier.SILVER, "Lieblingsspiel", "Favourite game", "10 Stunden in einem einzigen Spiel", "10 hours in a single game") { frac(it.maxGameMs, 10 * H) },
        Def("marathon", Tier.SILVER, "Marathon", "Marathon", "Eine Sitzung von 2 Stunden am Stück", "One 2-hour session in a row") { frac(it.longestSessionMs, 2 * H) },
        Def("collector", Tier.BRONZE, "Sammler", "Collector", "5 verschiedene Spiele gespielt", "Played 5 different games") { frac(it.games, 5) },
        Def("explorer", Tier.SILVER, "Entdecker", "Explorer", "15 verschiedene Spiele gespielt", "Played 15 different games") { frac(it.games, 15) },
        Def("streak3", Tier.BRONZE, "Gewohnheit", "Habit", "3 Tage in Folge gespielt", "Played 3 days in a row") { frac(it.streak, 3) },
        Def("streak7", Tier.GOLD, "Eine ganze Woche", "A whole week", "7 Tage in Folge gespielt", "Played 7 days in a row") { frac(it.streak, 7) },
        Def("night", Tier.BRONZE, "Nachteule", "Night owl", "Zwischen 0 und 4 Uhr gespielt", "Played between midnight and 4 am") { if (it.nightSession) 1f else 0f },
        Def("weekend", Tier.BRONZE, "Wochenendzocker", "Weekend gamer", "Samstag und Sonntag gespielt", "Played on Saturday and Sunday") { if (it.weekendBoth) 1f else 0f },
        Def("retro", Tier.BRONZE, "Retro", "Retro", "Erstes Spiel im Emulator gestartet", "Launched your first emulator game") { frac(it.emuLaunches, 1) },
        Def("museum", Tier.SILVER, "Museum", "Museum", "Spiele von 3 Konsolen gestartet", "Launched games from 3 consoles") { frac(it.emuSystems, 3) },
        Def("photo", Tier.BRONZE, "Fotomodus", "Photo mode", "Ersten Screenshot gemacht", "Took your first screenshot") { frac(it.screenshots, 1) },
        Def("photo25", Tier.SILVER, "Fotograf", "Photographer", "25 Screenshots gemacht", "Took 25 screenshots") { frac(it.screenshots, 25) },
        Def("tuner", Tier.BRONZE, "Feinschliff", "Fine-tuner", "3 eigene Mapping-Profile angelegt", "Created 3 mapping profiles") { frac(it.profiles, 3) },
    )

    /** Platin: alle anderen Trophäen */
    val PLATIN = Def("platin", Tier.PLATIN, "PadMapper-Meister", "PadMapper master", "Alle anderen Trophäen freigeschaltet", "Unlocked every other trophy") { 0f }

    /** Neueste freigeschaltete Trophäe – für das Popup in PadMapper (Compose) */
    val popup = mutableStateOf<Def?>(null)

    /** Popup im Spiel (von GamepadMode gesetzt) */
    var overlay: ((Def) -> Unit)? = null

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("trophies", Context.MODE_PRIVATE)

    fun unlocked(ctx: Context): Map<String, Long> = try {
        val o = JSONObject(prefs(ctx).getString("unlocked", "{}") ?: "{}")
        o.keys().asSequence().associateWith { o.optLong(it) }
    } catch (_: Exception) {
        emptyMap()
    }

    fun count(ctx: Context, key: String) = prefs(ctx).getInt("c_$key", 0)

    fun bump(ctx: Context, key: String, extra: String? = null) {
        val p = prefs(ctx)
        val e = p.edit().putInt("c_$key", p.getInt("c_$key", 0) + 1)
        if (extra != null) {
            val set = (p.getStringSet("s_$key", emptySet()) ?: emptySet()) + extra
            e.putStringSet("s_$key", set)
        }
        e.apply()
        check(ctx)
    }

    fun stats(ctx: Context): Stats {
        val totals = PlayTime.totals(ctx)
        val sessions = PlayTime.sessions(ctx)
        val running = PlayTime.running()
        val cal = Calendar.getInstance()
        val night = sessions.any {
            cal.timeInMillis = it.start
            cal.get(Calendar.HOUR_OF_DAY) in 0..3
        } || (running != null && Calendar.getInstance().get(Calendar.HOUR_OF_DAY) in 0..3)
        // Wochenende: an einem Samstag und dem Sonntag direkt danach gespielt
        val days = PlayTime.daysPlayed(ctx)
        val fmt = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)
        val weekend = days.any { d ->
            try {
                val c = Calendar.getInstance()
                c.time = fmt.parse(d) ?: return@any false
                if (c.get(Calendar.DAY_OF_WEEK) != Calendar.SATURDAY) return@any false
                c.add(Calendar.DAY_OF_YEAR, 1)
                fmt.format(c.time) in days
            } catch (_: Exception) {
                false
            }
        }
        val p = prefs(ctx)
        return Stats(
            totalMs = totals.values.sum(),
            maxGameMs = totals.values.maxOrNull() ?: 0L,
            games = totals.count { it.value >= 60_000L },
            longestSessionMs = maxOf(sessions.maxOfOrNull { it.ms } ?: 0L, running?.second ?: 0L),
            streak = PlayTime.streak(ctx),
            nightSession = night,
            weekendBoth = weekend,
            emuLaunches = p.getInt("c_emu", 0),
            emuSystems = (p.getStringSet("s_emu", emptySet()) ?: emptySet()).size,
            screenshots = p.getInt("c_shot", 0),
            profiles = try {
                ProfileStore.init(ctx)
                ProfileStore.profiles.count { it.elements.isNotEmpty() }
            } catch (_: Exception) {
                0
            },
        )
    }

    /** Neue Trophäen freischalten und melden */
    @Synchronized
    fun check(ctx: Context) {
        val have = unlocked(ctx).toMutableMap()
        val st = stats(ctx)
        val fresh = ArrayList<Def>()
        for (d in ALL) {
            if (d.id !in have && d.progress(st) >= 1f) {
                have[d.id] = System.currentTimeMillis()
                fresh += d
            }
        }
        if (PLATIN.id !in have && ALL.all { it.id in have }) {
            have[PLATIN.id] = System.currentTimeMillis()
            fresh += PLATIN
        }
        if (fresh.isEmpty()) return
        val o = JSONObject()
        have.forEach { (k, v) -> o.put(k, v) }
        prefs(ctx).edit().putString("unlocked", o.toString()).apply()
        for (d in fresh) announce(d)
    }

    private fun announce(d: Def) {
        val ov = overlay
        if (ov != null && !PadHomeVisible.now) ov(d) else popup.value = d
    }

    fun all(): List<Def> = ALL + PLATIN
}
