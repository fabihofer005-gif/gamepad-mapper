package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Eine Schlagzeile oder ein Video im News-Reiter. */
class HubItem(
    val kind: String,
    val source: String,
    val title: String,
    val url: String,
    val image: String,
    val date: String,
)

/** Ein Spiel, das neu in den Store-Katalog gekommen ist (für die Glocke). */
class ReleaseItem(
    val pkg: String,
    val name: String,
    val icon: String,
    private val sectionDe: String,
    private val sectionEn: String,
    val date: String,
) {
    fun section() = tr(sectionDe, sectionEn)
}

/**
 * News-Reiter und Neuerscheinungen. Der News-Bot auf GitHub sammelt alle 6 Stunden
 * Schlagzeilen von Mobile-Gaming-Seiten und neue Videos von Mobile-Gaming-Creatorn.
 */
object NewsHub {
    private const val BASE = "https://raw.githubusercontent.com/fabihofer005-gif/gamepad-mapper/main/news/"

    val videos = mutableStateOf<List<HubItem>>(emptyList())
    val articles = mutableStateOf<List<HubItem>>(emptyList())
    val releases = mutableStateOf<List<ReleaseItem>>(emptyList())

    /** Vorschaubilder (Adresse -> Bild) */
    val images = mutableStateMapOf<String, ImageBitmap>()
    private val failed = HashSet<String>()
    private var lastFetch = 0L

    private fun cache(ctx: Context, name: String) = File(ctx.filesDir, "hub_$name")
    private fun imgDir(ctx: Context) = File(ctx.cacheDir, "hub_img").apply { mkdirs() }

    private fun get(url: String): String = NetGuard.getText(url)

    private fun parseItems(o: JSONObject, key: String): List<HubItem> {
        val arr = o.optJSONArray(key) ?: return emptyList()
        return (0 until arr.length()).map { i ->
            val x = arr.getJSONObject(i)
            HubItem(
                x.optString("kind"),
                x.optString("source"),
                x.optString("title"),
                x.optString("url"),
                x.optString("image"),
                x.optString("date"),
            )
        }
    }

    private fun applyFeed(raw: String) {
        val o = JSONObject(raw)
        // Nur Einträge mit erlaubtem Link übernehmen
        videos.value = parseItems(o, "videos").filter { NetGuard.isLinkOk(it.url) }.take(60)
        articles.value = parseItems(o, "articles").filter { NetGuard.isLinkOk(it.url) }.take(80)
    }

    private fun applyReleases(raw: String) {
        val arr = JSONObject(raw).optJSONArray("items") ?: return
        releases.value = (0 until arr.length()).mapNotNull { i ->
            val x = arr.getJSONObject(i)
            if (!NetGuard.validPackage(x.optString("pkg"))) return@mapNotNull null
            ReleaseItem(
                x.optString("pkg"),
                x.optString("name"),
                x.optString("icon"),
                x.optString("section_de"),
                x.optString("section_en"),
                x.optString("date"),
            )
        }
    }

    suspend fun refresh(ctx: Context) = withContext(Dispatchers.IO) {
        try {
            if (videos.value.isEmpty() && articles.value.isEmpty()) cache(ctx, "feed.json").takeIf { it.exists() }?.let { applyFeed(it.readText()) }
            if (releases.value.isEmpty()) cache(ctx, "releases.json").takeIf { it.exists() }?.let { applyReleases(it.readText()) }
        } catch (_: Exception) {
        }
        val now = System.currentTimeMillis()
        if (now - lastFetch < 15 * 60_000L) return@withContext
        try {
            val raw = get(BASE + "feed.json")
            applyFeed(raw)
            cache(ctx, "feed.json").writeText(raw)
            lastFetch = now
        } catch (_: Exception) {
        }
        try {
            val raw = get(BASE + "releases.json")
            applyReleases(raw)
            cache(ctx, "releases.json").writeText(raw)
        } catch (_: Exception) {
        }
    }

    /** Vorschaubilder laden (Speicher zuerst, dann Internet). */
    suspend fun loadImages(ctx: Context, urls: List<String>) = withContext(Dispatchers.IO) {
        val gate = Semaphore(4)
        coroutineScope {
            urls.filter { it.isNotEmpty() && it !in images && it !in failed }.distinct().map { u ->
                async {
                    gate.withPermit {
                        val img = loadImage(ctx, u)
                        if (img != null) images[u] = img else failed.add(u)
                    }
                }
            }.awaitAll()
        }
    }

    private fun loadImage(ctx: Context, url: String): ImageBitmap? {
        val f = File(imgDir(ctx), url.hashCode().toUInt().toString() + ".img")
        try {
            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.let { return it.asImageBitmap() }
        } catch (_: Exception) {
        }
        if (!NetGuard.isImageOk(url)) return null
        return try {
            val bytes = NetGuard.getImage(url, "Mozilla/5.0 (Linux; Android 14)")
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
            var sample = 1
            while (maxOf(opts.outWidth, opts.outHeight) / sample > 640) sample *= 2
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return null
            try {
                f.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }
            } catch (_: Exception) {
            }
            bmp.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }
}

/** "vor 3 Std." / "vor 2 Tagen" aus einem ISO-Datum. */
fun ago(iso: String): String {
    val t = try {
        java.time.Instant.parse(if (iso.length == 10) iso + "T00:00:00Z" else iso).toEpochMilli()
    } catch (_: Exception) {
        return ""
    }
    val min = ((System.currentTimeMillis() - t) / 60_000L).coerceAtLeast(0)
    return when {
        min < 60 -> tr("vor $min Min.", "${min}m ago")
        min < 60 * 24 -> tr("vor ${min / 60} Std.", "${min / 60}h ago")
        min < 2880 -> tr("vor 1 Tag", "1d ago")
        else -> tr("vor ${min / 1440} Tagen", "${min / 1440}d ago")
    }
}
