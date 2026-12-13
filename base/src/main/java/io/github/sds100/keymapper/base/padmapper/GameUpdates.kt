package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * "Was ist neu" pro Spiel (aus dem Play Store, vom Bot gesammelt: catalog/updates.json)
 * und passende Artikel aus den News.
 */
object GameUpdates {
    private const val REMOTE =
        "https://raw.githubusercontent.com/fabihofer005-gif/gamepad-mapper/main/catalog/updates.json"

    class Info(val version: String, val date: String, val text: String)

    val data = mutableStateOf<Map<String, Info>>(emptyMap())

    private var lastLoad = 0L

    private fun cacheFile(ctx: Context) = File(ctx.filesDir, "game_updates.json")

    private fun parse(raw: String): Map<String, Info> = try {
        val g = JSONObject(raw).optJSONObject("games") ?: JSONObject()
        val out = HashMap<String, Info>()
        g.keys().forEach { pkg ->
            if (!NetGuard.validPackage(pkg)) return@forEach
            val o = g.optJSONObject(pkg) ?: return@forEach
            out[pkg] = Info(
                o.optString("v").take(40),
                o.optString("date").take(10),
                o.optString("text").take(1000),
            )
        }
        out
    } catch (_: Exception) {
        emptyMap()
    }

    suspend fun refresh(ctx: Context) = withContext(Dispatchers.IO) {
        if (data.value.isEmpty()) {
            try {
                val f = cacheFile(ctx)
                if (f.exists()) data.value = parse(f.readText())
            } catch (_: Exception) {
            }
        }
        val now = System.currentTimeMillis()
        if (now - lastLoad < 60 * 60 * 1000L) return@withContext
        try {
            val raw = NetGuard.getText(REMOTE)
            val p = parse(raw)
            if (p.isNotEmpty()) {
                data.value = p
                cacheFile(ctx).writeText(raw)
                lastLoad = now
            }
        } catch (_: Exception) {
        }
    }

    /** Kurzname zum Suchen in den News: "Call of Duty®: Mobile" -> "call of duty" */
    private fun searchName(label: String): String? {
        val base = label.replace(Regex("[®™©]"), "")
            .substringBefore(':')
            .substringBefore(" - ")
            .substringBefore(" – ")
            .trim()
            .lowercase()
        return base.takeIf { it.length >= 4 }
    }

    /** Die neuesten News-Artikel und Videos, in deren Titel das Spiel vorkommt */
    fun newsFor(label: String, max: Int = 3): List<HubItem> {
        val n = searchName(label) ?: return emptyList()
        return (NewsHub.articles.value + NewsHub.videos.value)
            .filter { it.title.lowercase().contains(n) }
            .sortedByDescending { it.date }
            .take(max)
    }
}
