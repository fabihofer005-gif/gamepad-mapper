package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Schaut auf GitHub nach, ob es eine neuere PadDeck-Version gibt (Release "km-N").
 * Es werden nur Versionsnummer und Prüfsumme gelesen – heruntergeladen wird nichts von selbst (siehe [Updater]).
 */
object UpdateCheck {
    class Update(val number: Int, val date: String, val sha256: String = "", val test: Boolean = false) {
        val url get() = NetGuard.RELEASE_PREFIX + "download/km-$number/PadDeck.apk"
    }

    /** Neuere Version, falls vorhanden */
    val available = mutableStateOf<Update?>(null)

    /** Letzte erfolgreiche Prüfung. Die App läuft dank Bedienungshilfe dauerhaft weiter,
     *  darum wird beim Öffnen erneut geprüft, höchstens alle 10 Minuten. */
    private var lastCheck = 0L
    private var running = false

    /** Nur die Version von GitHub aktualisiert sich selbst. Aus einem Store (F-Droid) macht das der Store. */
    fun selfUpdate(ctx: Context) = ctx.packageName == "at.osirislabs.padmapper.km"

    fun versionName(ctx: Context): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"
    } catch (_: Exception) {
        "?"
    }

    /** Nummer dieser Version (aus "4.7.2-paddeck.53", früher "-padmapper.53"), 0 wenn unbekannt */
    fun currentNumber(ctx: Context): Int = try {
        val name = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
        Regex("pad(?:deck|mapper)\\.(\\d+)").find(name)?.groupValues?.get(1)?.toInt() ?: 0
    } catch (_: Exception) {
        0
    }

    /** Kanal: nur stabile Versionen (Standard) oder auch Testversionen (auf GitHub als „Pre-release“) */
    fun testChannel(ctx: Context) = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE).getBoolean("update_test", false)

    fun setTestChannel(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putBoolean("update_test", on).apply()
        available.value = null
        lastCheck = 0L
    }

    /** Die passende Veröffentlichung des Kanals */
    private fun newest(test: Boolean): JSONObject? {
        if (!test) return JSONObject(NetGuard.getText(NetGuard.LATEST_RELEASE_API, userAgent = "PadDeck")).takeIf { !it.optBoolean("prerelease") }
        val a = JSONArray(NetGuard.getText(NetGuard.TAGS_API, userAgent = "PadDeck"))
        val numbers = (0 until a.length()).mapNotNull {
            Regex("^refs/tags/km-(\\d{1,6})$").find(a.optJSONObject(it)?.optString("ref").orEmpty())?.groupValues?.get(1)?.toIntOrNull()
        }.sortedDescending()
        // Die allerneueste kann noch beim Hochladen sein, dann die davor
        for (n in numbers.take(3)) {
            val o = try {
                JSONObject(NetGuard.getText(NetGuard.RELEASE_TAG_API + "km-$n", userAgent = "PadDeck"))
            } catch (_: java.io.FileNotFoundException) {
                continue
            }
            if (!o.optBoolean("draft") && apk(o) != null) return o
        }
        return null
    }

    private fun number(o: JSONObject) = Regex("^km-(\\d+)$").find(o.optString("tag_name"))?.groupValues?.get(1)?.toIntOrNull() ?: 0

    private fun apk(o: JSONObject): JSONObject? {
        val files = o.optJSONArray("assets") ?: return null
        return (0 until files.length()).mapNotNull { files.optJSONObject(it) }.firstOrNull { it.optString("name") == "PadDeck.apk" }
    }

    suspend fun check(ctx: Context) = withContext(Dispatchers.IO) {
        if (!selfUpdate(ctx)) return@withContext
        val now = System.currentTimeMillis()
        if (running || now - lastCheck < 10 * 60 * 1000L) return@withContext
        running = true
        val current = currentNumber(ctx)
        if (current <= 0) {
            running = false
            return@withContext
        }
        try {
            val test = testChannel(ctx)
            val o = newest(test) ?: return@withContext
            val n = number(o)
            if (n <= 0 || o.optBoolean("draft")) return@withContext
            // Kanal während der Abfrage gewechselt: Ergebnis verwerfen
            if (test != testChannel(ctx)) return@withContext
            available.value = if (n > current) {
                val sha = apk(o)?.optString("digest").orEmpty().removePrefix("sha256:").takeIf { Regex("[0-9a-f]{64}").matches(it) }.orEmpty()
                Update(n, o.optString("published_at").take(10), sha, o.optBoolean("prerelease"))
            } else {
                null
            }
            lastCheck = now
        } catch (_: Exception) {
            // nicht erreichbar: beim nächsten Öffnen nochmal versuchen
        } finally {
            running = false
        }
    }
}
