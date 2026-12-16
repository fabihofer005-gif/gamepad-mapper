package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.text.Html
import androidx.compose.runtime.mutableStateMapOf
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

    class Info(
        val version: String,
        val date: String,
        val text: String,
        val yt: String = "",
        val hero: String = "",
        /** Kurzbeschreibung, Entwickler, Downloads, Altersfreigabe, Erscheinungsdatum, Screenshots */
        val summary: String = "",
        val developer: String = "",
        val installs: String = "",
        val age: String = "",
        val released: String = "",
        val shots: List<String> = emptyList(),
    )

    private val YT_ID = Regex("^[A-Za-z0-9_-]{11}$")
    /** nur der eigene Trailer-Knopf des Spiels, nicht Videos ähnlicher Spiele */
    private val YT_IN_PAGE = Regex("data-trailer-url=\"https://www\\.youtube\\.com/embed/([A-Za-z0-9_-]{11})")

    /** YouTube-ID des Trailers (Play Store), falls bekannt */
    /** Großes Titelbild (Play-Store-Grafik) eines Spiels */
    fun botInfo(pkg: String): Info? = data.value[pkg]

    fun heroFor(pkg: String): String? = data.value[pkg]?.hero?.takeIf { it.isNotEmpty() }

    fun trailerFor(pkg: String): String? {
        val a = data.value[pkg]?.yt
        if (!a.isNullOrEmpty()) return a
        return local[pkg]?.yt?.takeIf { it.isNotEmpty() }
    }

    val data = mutableStateOf<Map<String, Info>>(emptyMap())

    private var lastLoad = 0L

    /** Selbst geholt (für Spiele, die nicht im Katalog sind): pkg -> Info */
    private val local = mutableStateMapOf<String, Info>()
    private val localAt = HashMap<String, Long>()
    private var localLoaded = false
    private val busy = HashSet<String>()

    // Desktop-Seite wie beim Bot (die Handy-Seite ist anders aufgebaut)
    private const val UA = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"
    private val WHATS_NEW = Regex("<div itemprop=\"description\">(.*?)</div>", RegexOption.DOT_MATCHES_ALL)
    private val UPDATED = Regex("Aktualisiert am</div><div[^>]*>([^<]{6,20})</div>")

    private fun localFile(ctx: Context) = File(ctx.filesDir, "game_updates_local.json")

    /** Info zum Spiel: zuerst vom Bot, sonst selbst geholt */
    fun infoFor(pkg: String): Info? {
        val bot = data.value[pkg]
        if (bot != null && bot.text.isNotBlank()) return bot
        return local[pkg]?.takeIf { it.text.isNotBlank() } ?: bot
    }

    /** Fehlt der Text, ihn einmal am Tag direkt von der Play-Store-Seite holen. */
    suspend fun ensure(ctx: Context, pkg: String) = withContext(Dispatchers.IO) {
        if (!NetGuard.validPackage(pkg)) return@withContext
        if (data.value[pkg]?.text?.isNotBlank() == true && !data.value[pkg]?.yt.isNullOrEmpty()) return@withContext
        loadLocal(ctx)
        val now = System.currentTimeMillis()
        // mit Text: einmal am Tag auffrischen; ohne Text (fehlgeschlagen): nach 1 Stunde nochmal
        val wait = if (local[pkg]?.text.isNullOrBlank()) 60 * 60 * 1000L else 24 * 60 * 60 * 1000L
        if (now - (localAt[pkg] ?: 0L) < wait) return@withContext
        synchronized(busy) { if (!busy.add(pkg)) return@withContext }
        try {
            val c = NetGuard.open("https://play.google.com/store/apps/details?id=$pkg&hl=de&gl=AT", UA)
            // In der EU leitet Google sonst auf die Cookie-Zustimmungsseite um (dort steht nichts)
            c.instanceFollowRedirects = false
            c.setRequestProperty("Cookie", "SOCS=CAI; CONSENT=YES+")
            c.setRequestProperty("Accept-Language", "de-AT,de;q=0.9")
            val page = try {
                if (c.responseCode != 200) throw IllegalStateException("HTTP ${c.responseCode}")
                c.inputStream.use { NetGuard.readBytes(it, NetGuard.MAX_DATA) }.toString(Charsets.UTF_8)
            } finally {
                c.disconnect()
            }
            val raw = WHATS_NEW.find(page)?.groupValues?.get(1) ?: ""
            val text = Html.fromHtml(raw, Html.FROM_HTML_MODE_LEGACY).toString()
                .replace(Regex("\\n{3,}"), "\n\n").trim().take(1000)
            val date = UPDATED.find(page)?.groupValues?.get(1)?.trim() ?: ""
            val yt = YT_IN_PAGE.find(page)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() } ?: ""
            local[pkg] = Info("", date, text, yt)
            localAt[pkg] = now
            saveLocal(ctx)
        } catch (_: Exception) {
            // z. B. nicht im Play Store: nicht ständig neu versuchen
            localAt[pkg] = now
        } finally {
            synchronized(busy) { busy.remove(pkg) }
        }
    }

    private fun loadLocal(ctx: Context) {
        if (localLoaded) return
        localLoaded = true
        try {
            val f = localFile(ctx)
            if (!f.exists()) return
            val o = JSONObject(f.readText())
            o.keys().forEach { pkg ->
                if (!NetGuard.validPackage(pkg)) return@forEach
                val e = o.optJSONObject(pkg) ?: return@forEach
                local[pkg] = Info(
                    "",
                    e.optString("date").take(20),
                    e.optString("text").take(1000),
                    e.optString("yt").takeIf { YT_ID.matches(it) } ?: "",
                )
                localAt[pkg] = e.optLong("at")
            }
        } catch (_: Exception) {
        }
    }

    private fun saveLocal(ctx: Context) {
        try {
            val o = JSONObject()
            local.forEach { (pkg, i) ->
                o.put(pkg, JSONObject().put("date", i.date).put("text", i.text).put("yt", i.yt).put("at", localAt[pkg] ?: 0L))
            }
            localFile(ctx).writeText(o.toString())
        } catch (_: Exception) {
        }
    }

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
                o.optString("yt").takeIf { YT_ID.matches(it) } ?: "",
                o.optString("hero").takeIf { it.isNotEmpty() && NetGuard.isImageOk(it) } ?: "",
                o.optString("sum").take(300),
                o.optString("dev").take(60),
                o.optString("inst").take(20),
                o.optString("age").take(30),
                o.optString("rel").take(20),
                o.optJSONArray("shots")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotEmpty() && NetGuard.isImageOk(it) }.take(4) } ?: emptyList(),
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
