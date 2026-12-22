package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** Zusammenfassung einer Spielrunde: Dauer, Akku, höchste Temperatur, Screenshots. Bleibt nur im Speicher. */
object SessionStats {
    class Summary(val pkg: String, val label: String, val ms: Long, val battery: Int, val charged: Boolean, val maxTemp: Float, val shots: Int)

    /** Fertige Runde, die beim nächsten Blick auf PadDeck gezeigt wird */
    var ready by mutableStateOf<Summary?>(null)

    private var pkg: String? = null
    private var ms = 0L
    private var used = 0
    private var charged = false
    private var temp = 0f
    private var since = 0L
    private var endedAt = 0L

    // laufender Abschnitt
    private var partAt = 0L
    private var partPct = -1
    private var active = false

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("library", Context.MODE_PRIVATE)
    fun enabled(ctx: Context) = prefs(ctx).getBoolean("summary", true)
    fun setEnabled(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("summary", on).apply()
        if (!on) ready = null
    }

    /** Alle paar Sekunden mit dem laufenden Spiel aufrufen, null = kein Spiel oder Bildschirm aus */
    fun tick(ctx: Context, game: String?) {
        val now = System.currentTimeMillis()
        if (game != null) {
            val b = DeviceStatus.battery(ctx)
            // Kurz weg (Nachricht beantwortet) und wieder da: dieselbe Runde
            if (game != pkg || (!active && now - endedAt > 5 * 60_000L)) {
                pkg = game
                ms = 0L
                used = 0
                charged = false
                temp = 0f
                since = now
                active = false
            }
            if (!active) {
                active = true
                partAt = now
                partPct = b?.percent ?: -1
                ready = null
            }
            if (b != null) {
                temp = maxOf(temp, b.tempC)
                if (b.charging) charged = true
                if (partPct in 0..100) {
                    if (b.percent < partPct) used += partPct - b.percent
                    partPct = b.percent
                }
            }
            // höchstens 10 s pro Takt, damit eine verpasste Pause nicht mitzählt
            ms += (now - partAt).coerceIn(0L, 10_000L)
            partAt = now
            endedAt = now
        } else if (active) {
            active = false
            val p = pkg ?: return
            if (ms < 5 * 60_000L || !enabled(ctx)) return
            val label = try {
                ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(p, 0)).toString()
            } catch (_: Exception) {
                return
            }
            ready = Summary(p, label, ms, used, charged, temp, Media.list(ctx).count { it.pkg == p && it.time >= since })
        }
    }

    /** Beim Öffnen der Startseite: nur Runden zeigen, die gerade erst zu Ende sind */
    fun fresh(): Summary? = ready?.takeIf { System.currentTimeMillis() - endedAt < 15 * 60_000L }
}

@Composable
fun SessionCard(s: SessionStats.Summary, accent: Color, onClose: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xF015171C))
            .clickable(onClick = onClose)
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(tr("Gute Runde!", "Nice session!"), color = accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Text(s.label, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Value(PlayTime.fmt(s.ms), tr("gespielt", "played"))
            Value(if (s.charged) tr("geladen", "charged") else "${s.battery} %", tr("Akku", "battery"))
            if (s.maxTemp > 0f) Value("${s.maxTemp.roundToInt()} °C", tr("höchstens", "peak"))
            if (s.shots > 0) Value("${s.shots}", tr("Screenshots", "screenshots"))
        }
    }
}

@Composable
private fun Value(big: String, small: String) {
    Column {
        Text(big, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        Text(small, color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp, maxLines = 1)
    }
}
