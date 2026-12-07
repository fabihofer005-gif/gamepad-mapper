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
) {
    fun title() = tr(titleDe, titleEn.ifEmpty { titleDe })
    fun text() = tr(textDe, textEn.ifEmpty { textDe })
}

/** Neuigkeiten für die Glocke oben rechts (news/news.json auf GitHub). */
object NewsFeed {
    private const val REMOTE =
        "https://raw.githubusercontent.com/fabihofer005-gif/gamepad-mapper/main/news/news.json"

    val items = mutableStateOf<List<NewsItem>>(emptyList())
    private var fetched = false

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
        if (fetched) return@withContext
        try {
            val c = URL(REMOTE).openConnection() as HttpURLConnection
            c.connectTimeout = 6000
            c.readTimeout = 8000
            val raw = c.inputStream.bufferedReader().use { it.readText() }
            c.disconnect()
            val list = parse(raw)
            if (list.isNotEmpty()) {
                items.value = list
                cache(ctx).writeText(raw)
                fetched = true
            }
        } catch (_: Exception) {
        }
    }
}
