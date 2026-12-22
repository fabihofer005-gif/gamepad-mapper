package io.github.sds100.keymapper.base.padmapper

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.os.storage.StorageManager
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/** Spiele nach Speicherplatz: große, lange nicht gespielte Spiele finden und deinstallieren (Android fragt nach) */
class CleanupPanel(private val ctx: Context) : Panel() {
    private class Row(val pkg: String, val label: String, val icon: ImageBitmap, val size: Long, val exact: Boolean, val last: Long)

    private var rows by mutableStateOf<List<Row>?>(null)
    private var sel by mutableIntStateOf(0)
    private var ver by mutableIntStateOf(0)
    private var allowed by mutableStateOf(access())

    /** Genaue Größen gibt Android nur mit dem Recht "Nutzungsdatenzugriff" heraus */
    private fun access(): Boolean = try {
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION")
        ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) == AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) {
        false
    }

    private fun load(): List<Row> {
        val pm = ctx.packageManager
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
                Row(pkg, pm.getApplicationLabel(ai).toString(), pm.getApplicationIcon(ai).toBitmap(128, 128).asImageBitmap(), exact ?: apk, exact != null, PlayTime.lastPlayed(ctx, pkg))
            } catch (_: Exception) {
                null
            }
        }.sortedByDescending { it.size }
    }

    private fun gb(b: Long) = if (b >= 1_000_000_000L) String.format(Locale.GERMAN, "%.1f GB", b / 1e9) else "${b / 1_000_000L} MB"

    private fun ago(t: Long): String {
        if (t <= 0) return tr("mit PadDeck noch nie gespielt", "never played with PadDeck")
        return when (val d = (System.currentTimeMillis() - t) / 86_400_000L) {
            0L -> tr("in den letzten 24 Stunden gespielt", "played in the last 24 hours")
            1L -> tr("gestern gespielt", "played yesterday")
            else -> tr("vor $d Tagen gespielt", "played $d days ago")
        }
    }

    private fun remove(i: Int) {
        val r = rows?.getOrNull(i) ?: return
        SoundFx.confirm()
        try {
            ctx.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${r.pkg}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }

    private fun ask() {
        SoundFx.confirm()
        for (i in listOf(
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${ctx.packageName}")),
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
        )) {
            try {
                ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: Exception) {
            }
        }
    }

    override fun resumed() {
        allowed = access()
        ver++
    }

    override fun key(code: Int, repeat: Int): Boolean {
        val n = rows?.size ?: 0
        when (code) {
            KeyEvent.KEYCODE_DPAD_UP -> if (sel > 0) {
                sel--
                SoundFx.move()
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> if (sel < n - 1) {
                sel++
                SoundFx.move()
            }
            KeyEvent.KEYCODE_BUTTON_X -> if (repeat == 0) remove(sel)
            KeyEvent.KEYCODE_BUTTON_Y -> if (repeat == 0 && !allowed) ask()
            else -> return false
        }
        return true
    }

    @Composable
    override fun Content(accent: Color) {
        LaunchedEffect(ver) {
            rows = withContext(Dispatchers.IO) { load() }
            sel = sel.coerceIn(0, ((rows?.size ?: 1) - 1).coerceAtLeast(0))
        }
        val st = rememberLazyListState()
        LaunchedEffect(sel) { st.animateScrollToItem((sel - 2).coerceAtLeast(0)) }
        val list = rows
        PanelCard(
            tr("Spiele aufräumen", "Clean up games"),
            if (allowed) trk("X Deinstallieren   ▲▼ wählen   B Schließen", "X Uninstall   ▲▼ select   B Close")
            else trk("X Deinstallieren   Y Genaue Größen   B Schließen", "X Uninstall   Y Exact sizes   B Close"),
            maxWidth = 640.dp,
        ) {
            if (!allowed) {
                Text(
                    tr(
                        "Ohne Freigabe zeigt Android nur die App selbst, nicht die Spieldaten. Tippe hier und erlaube PadDeck den Nutzungsdatenzugriff für genaue Größen.",
                        "Without access Android only shows the app itself, not its data. Tap here and allow usage access for PadDeck to see exact sizes.",
                    ),
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 13.sp,
                    modifier = Modifier.clickable { ask() }.padding(bottom = 12.dp),
                )
            }
            if (list == null) {
                Text(tr("Wird berechnet …", "Calculating …"), color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp)
            } else {
                Text(tr("Zusammen ", "Total ") + gb(list.sumOf { it.size }), color = accent, fontSize = 14.sp, modifier = Modifier.padding(bottom = 10.dp))
                LazyColumn(state = st, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.heightIn(max = 380.dp)) {
                    itemsIndexed(list, key = { _, r -> r.pkg }) { i, r ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = if (i == sel) 0.14f else 0.05f))
                                .border(1.5.dp, if (i == sel) Color.White.copy(alpha = 0.7f) else Color.Transparent, RoundedCornerShape(14.dp))
                                .clickable { sel = i }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Image(r.icon, contentDescription = null, modifier = Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(r.label, color = Color.White, fontSize = 15.sp, maxLines = 1)
                                Text(ago(r.last), color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp, maxLines = 1)
                            }
                            Text((if (r.exact) "" else tr("mind. ", "min. ")) + gb(r.size), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("✕", color = Color.White.copy(alpha = 0.6f), fontSize = 16.sp, modifier = Modifier.clickable { remove(i) }.padding(horizontal = 12.dp, vertical = 6.dp))
                        }
                    }
                }
            }
        }
    }
}
