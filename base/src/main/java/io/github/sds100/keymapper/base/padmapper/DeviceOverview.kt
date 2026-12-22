package io.github.sds100.keymapper.base.padmapper

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import android.os.storage.StorageManager
import android.view.Display
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Größe der Spiele: genau mit Nutzungsdatenzugriff, sonst nur die App-Dateien */
object GameSizes {
    class Entry(val pkg: String, val label: String, val icon: ImageBitmap, val size: Long, val exact: Boolean, val last: Long)

    /** Genaue Größen gibt Android nur mit dem Recht "Nutzungsdatenzugriff" heraus */
    fun access(ctx: Context): Boolean = try {
        @Suppress("DEPRECATION")
        ctx.getSystemService(AppOpsManager::class.java)
            .checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) == AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) {
        false
    }

    /** Größte zuerst; dauert etwas, nicht auf dem Hauptthread aufrufen */
    fun load(ctx: Context): List<Entry> {
        val pm = ctx.packageManager
        val allowed = access(ctx)
        val stats = ctx.getSystemService(StorageStatsManager::class.java)
        return GameLibrary.games(ctx).mapNotNull { pkg ->
            try {
                val ai = pm.getApplicationInfo(pkg, 0)
                val exact = try {
                    if (!allowed) null else stats.queryStatsForPackage(StorageManager.UUID_DEFAULT, pkg, Process.myUserHandle()).let { it.appBytes + it.dataBytes }
                } catch (_: Exception) {
                    null
                }
                val apk = (listOf(ai.sourceDir) + (ai.splitSourceDirs?.toList() ?: emptyList())).sumOf { File(it).length() }
                Entry(pkg, pm.getApplicationLabel(ai).toString(), pm.getApplicationIcon(ai).toBitmap(128, 128).asImageBitmap(), exact ?: apk, exact != null, PlayTime.lastPlayed(ctx, pkg))
            } catch (_: Exception) {
                null
            }
        }.sortedByDescending { it.size }
    }

    fun fmt(b: Long) = if (b >= 1_000_000_000L) String.format(if (Lang.en) Locale.ENGLISH else Locale.GERMAN, "%.1f GB", b / 1e9) else "${b / 1_000_000L} MB"
}

private class Live2s(
    val battery: DeviceStatus.Battery?,
    val watts: Float?,
    val cycles: Int,
    val ramFree: Long,
    val ramTotal: Long,
    val thermal: Int,
    val net: String,
    val ping: String,
)

private fun read(ctx: Context): Live2s {
    val i = try {
        ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    } catch (_: Exception) {
        null
    }
    // Strom: je nach Hersteller in µA oder mA, das Vorzeichen ist auch nicht einheitlich
    val raw = try {
        ctx.getSystemService(BatteryManager::class.java)?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
    } catch (_: Exception) {
        0
    }
    val ma = if (raw == Int.MIN_VALUE || raw == 0) null else abs(raw).let { if (it > 20_000) it / 1000f else it.toFloat() }
    val mv = i?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
    val m = ActivityManager.MemoryInfo()
    try {
        ctx.getSystemService(ActivityManager::class.java)?.getMemoryInfo(m)
    } catch (_: Exception) {
    }
    DeviceStatus.refreshPing()
    return Live2s(
        battery = DeviceStatus.battery(ctx),
        watts = if (ma != null && mv > 1000) ma * mv / 1_000_000f else null,
        cycles = if (Build.VERSION.SDK_INT >= 34) i?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, 0) ?: 0 else 0,
        ramFree = m.availMem,
        ramTotal = m.totalMem,
        thermal = DeviceStatus.thermal(ctx),
        net = DeviceStatus.network(ctx),
        ping = DeviceStatus.pingText(),
    )
}

private fun storage(): Pair<Long, Long> = try {
    val s = StatFs(Environment.getDataDirectory().path)
    s.availableBytes to s.totalBytes
} catch (_: Exception) {
    0L to 0L
}

private fun phone(ctx: Context): List<Pair<String, String>> {
    val d = ctx.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
    val mode = d?.mode
    val max = d?.supportedModes?.maxOfOrNull { it.refreshRate }?.roundToInt() ?: 0
    val up = SystemClock.elapsedRealtime()
    return listOfNotNull(
        tr("Modell", "Model") to "${Build.MANUFACTURER.replaceFirstChar { it.uppercaseChar() }} ${Build.MODEL}",
        if (Build.VERSION.SDK_INT >= 31 && Build.SOC_MODEL != Build.UNKNOWN) tr("Chip", "Chip") to "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" else null,
        "Android" to Build.VERSION.RELEASE + tr(" · Sicherheitsstand ", " · security patch ") + Build.VERSION.SECURITY_PATCH,
        if (mode != null) tr("Bildschirm", "Display") to "${mode.physicalWidth} × ${mode.physicalHeight} · ${mode.refreshRate.roundToInt()} Hz" + (if (max > 0) tr(" (bis $max)", " (up to $max)") else "") else null,
        tr("Läuft seit", "Running for") to if (up >= 86_400_000L) tr("${up / 86_400_000L} Tagen", "${up / 86_400_000L} days") else PlayTime.fmt(up),
    )
}

/** Geräte-Übersicht in den Einstellungen: Live-Werte, Speicher, Verbrauch pro Spiel, Handydaten */
@Composable
fun DeviceOverview(accent: Color) {
    val ctx = LocalContext.current
    var live by remember { mutableStateOf<Live2s?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            if (PadHomeVisible.now) live = withContext(Dispatchers.IO) { read(ctx) }
            delay(2000)
        }
    }
    val access = GameSizes.access(ctx)
    val games by produceState<List<GameSizes.Entry>?>(null, access) { value = withContext(Dispatchers.IO) { GameSizes.load(ctx) } }
    val disk = remember { storage() }
    val info = remember(Lang.en) { phone(ctx) }
    val drain = remember { BatteryModel.drains(ctx) }

    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 14.dp)) {
        val wide = maxWidth > 620.dp
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val l = live
            val b = l?.battery
            val tiles: List<@Composable (Modifier) -> Unit> = listOf(
                { m ->
                    Tile(
                        m, Icons.Rounded.BatteryStd, tr("Akku", "Battery"), b?.let { "${it.percent} %" } ?: "–",
                        l?.watts?.takeIf { it > 0.05f }?.let { w ->
                            val s = String.format(if (Lang.en) Locale.ENGLISH else Locale.GERMAN, "%.1f W", w)
                            if (b?.charging == true) tr("lädt mit $s", "charging at $s") else tr("braucht $s", "using $s")
                        } ?: "",
                        (b?.percent ?: 0) / 100f, if ((b?.percent ?: 100) <= 15) WARN else accent,
                    )
                },
                { m ->
                    val t = b?.tempC ?: 0f
                    Tile(
                        m, Icons.Rounded.DeviceThermostat, tr("Temperatur", "Temperature"), if (t > 0f) "${t.roundToInt()} °C" else "–",
                        DeviceStatus.thermalText(l?.thermal ?: 0), ((t - 20f) / 30f).coerceIn(0f, 1f),
                        if (t >= 42f || (l?.thermal ?: 0) >= 3) WARN else accent,
                    )
                },
                { m ->
                    val used = if (l != null && l.ramTotal > 0) 1f - l.ramFree.toFloat() / l.ramTotal else 0f
                    Tile(
                        m, Icons.Rounded.Memory, tr("Arbeitsspeicher", "Memory"), if (l != null) GameSizes.fmt(l.ramFree) else "–",
                        if (l != null) tr("frei von ${GameSizes.fmt(l.ramTotal)}", "free of ${GameSizes.fmt(l.ramTotal)}") else "", used, accent,
                    )
                },
                { m -> Tile(m, Icons.Rounded.Wifi, tr("Netz", "Network"), l?.net ?: "–", l?.ping ?: "", null, accent) },
            )
            tiles.chunked(if (wide) 4 else 2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { row.forEach { it(Modifier.weight(1f)) } }
            }

            val left: @Composable (Modifier) -> Unit = { m -> StorageCard(m, disk, games, accent) }
            val right: @Composable (Modifier) -> Unit = { m -> DrainCard(m, drain, l?.cycles ?: 0, accent) }
            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    left(Modifier.weight(1f))
                    right(Modifier.weight(1f))
                }
            } else {
                left(Modifier.fillMaxWidth())
                right(Modifier.fillMaxWidth())
            }

            Card(Modifier.fillMaxWidth(), tr("Dein Handy", "Your phone")) {
                info.forEach { (k, v) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Text(k, color = Color.White.copy(alpha = 0.55f), fontSize = 14.sp, modifier = Modifier.width(120.dp))
                        Text(v, color = Color.White.copy(alpha = 0.92f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

private val WARN = Color(0xFFFFB74D)

@Composable
private fun Card(modifier: Modifier, title: String, content: @Composable () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .padding(16.dp),
    ) {
        Text(title, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun Tile(modifier: Modifier, icon: ImageVector, name: String, big: String, small: String, bar: Float?, color: Color) {
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text(name, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(big, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(top = 6.dp))
        Text(small, color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp, minLines = 1, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Bar(bar ?: 0f, color, Modifier.padding(top = 10.dp), visible = bar != null)
    }
}

@Composable
private fun Bar(v: Float, color: Color, modifier: Modifier = Modifier, visible: Boolean = true) {
    Box(
        modifier
            .fillMaxWidth()
            .height(5.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = if (visible) 0.14f else 0f)),
    ) {
        if (visible) Box(Modifier.fillMaxWidth(v.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(color))
    }
}

@Composable
private fun StorageCard(modifier: Modifier, disk: Pair<Long, Long>, games: List<GameSizes.Entry>?, accent: Color) {
    val (free, total) = disk
    val sum = games?.sumOf { it.size } ?: 0L
    val other = (total - free - sum).coerceAtLeast(0L)
    val gameColor = if (accent == Color.White) Color(0xFF5AA9FF) else accent
    val otherColor = Color.White.copy(alpha = 0.45f)
    Card(modifier, tr("Speicher · ${GameSizes.fmt(free)} frei", "Storage · ${GameSizes.fmt(free)} free")) {
        if (total > 0) {
            Row(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))) {
                if (sum > 0) Box(Modifier.weight(sum.toFloat() / total).fillMaxHeight().background(gameColor))
                if (other > 0) Box(Modifier.weight(other.toFloat() / total).fillMaxHeight().background(otherColor))
                if (free > 0) Spacer(Modifier.weight(free.toFloat() / total))
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Legend(gameColor, tr("Spiele ", "Games ") + if (games == null) "…" else (if (games.all { it.exact }) "" else tr("mind. ", "min. ")) + GameSizes.fmt(sum))
                Legend(otherColor, tr("Rest ", "Other ") + GameSizes.fmt(other))
            }
        }
        games?.take(3)?.forEach { g ->
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(g.icon, contentDescription = null, modifier = Modifier.size(26.dp).clip(RoundedCornerShape(7.dp)))
                Spacer(Modifier.width(10.dp))
                Text(g.label, color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(GameSizes.fmt(g.size), color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
            }
        }
        if (games != null && games.any { !it.exact }) {
            Text(
                tr("Genaue Größen: „Spiele aufräumen“ öffnen und Zugriff erlauben.", "Exact sizes: open \"Clean up games\" and allow access."),
                color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun Legend(c: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(c))
        Spacer(Modifier.width(6.dp))
        Text(text, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun DrainCard(modifier: Modifier, list: List<BatteryModel.Drain>, cycles: Int, accent: Color) {
    val ctx = LocalContext.current
    Card(modifier, tr("Akkuverbrauch pro Spiel", "Battery use per game")) {
        if (list.isEmpty()) {
            Text(
                tr("Noch keine Messung. Spiel rund 10 Minuten ohne Ladekabel, dann steht hier, was jedes Spiel braucht.", "Nothing measured yet. Play for about 10 minutes without the charger and you'll see what each game uses."),
                color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp,
            )
        } else {
            val top = list.maxOf { it.percentPerHour }.coerceAtLeast(1f)
            list.take(4).forEach { d ->
                val label = remember(d.pkg) {
                    try {
                        ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(d.pkg, 0)).toString()
                    } catch (_: Exception) {
                        d.pkg
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    Text(label, color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(tr("${d.percentPerHour.roundToInt()} % pro Std", "${d.percentPerHour.roundToInt()} % per h"), color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                }
                Bar(d.percentPerHour / top, accent, Modifier.padding(top = 5.dp, bottom = 11.dp))
            }
        }
        if (cycles > 0) Text(tr("Ladezyklen bisher: $cycles", "Charge cycles so far: $cycles"), color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
    }
}
