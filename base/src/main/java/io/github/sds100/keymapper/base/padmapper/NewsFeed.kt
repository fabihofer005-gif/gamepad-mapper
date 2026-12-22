package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class NewsItem(
    val id: String,
    val date: String,
    private val titleDe: String,
    private val textDe: String,
    private val titleEn: String,
    private val textEn: String,
    /** Optional: Link, der mit A / Tippen geöffnet wird (z. B. Update-Download) */
    val link: String? = null,
) {
    fun title() = tr(titleDe, titleEn.ifEmpty { titleDe })
    fun text() = tr(textDe, textEn.ifEmpty { textDe })
}

/** Neuigkeiten für die Glocke oben rechts (news/news.json auf GitHub). */
object NewsFeed {
    private const val REMOTE =
        "https://raw.githubusercontent.com/fabihofer005-gif/gamepad-mapper/main/news/news.json"

    val items = mutableStateOf<List<NewsItem>>(emptyList())
    /** Die App läuft dauerhaft: höchstens stündlich neu laden statt nur einmal pro Start */
    private var fetchedAt = 0L

    private fun cache(ctx: Context) = File(ctx.filesDir, "news.json")

    private fun parse(raw: String): List<NewsItem> = try {
        val arr = JSONObject(raw).getJSONArray("items")
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            NewsItem(
                o.optString("id"),
                o.optString("date"),
                o.optString("title_de"),
                o.optString("text_de"),
                o.optString("title_en"),
                o.optString("text_en"),
            )
        }
    } catch (_: Exception) {
        emptyList()
    }

    suspend fun refresh(ctx: Context) = withContext(Dispatchers.IO) {
        try {
            val f = cache(ctx)
            if (f.exists() && items.value.isEmpty()) items.value = parse(f.readText())
        } catch (_: Exception) {
        }
        if (System.currentTimeMillis() - fetchedAt < 3_600_000L) return@withContext
        try {
            val raw = NetGuard.getText(REMOTE)
            val list = parse(raw)
            if (list.isNotEmpty()) {
                items.value = list
                cache(ctx).writeText(raw)
                fetchedAt = System.currentTimeMillis()
            }
        } catch (_: Exception) {
        }
    }
}
