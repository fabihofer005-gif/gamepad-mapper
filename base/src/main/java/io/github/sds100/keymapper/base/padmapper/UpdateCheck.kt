package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Schaut auf GitHub nach, ob es eine neuere PadDeck-Version gibt (Release "km-N").
 * Es werden nur Versionsnummer und Prüfsumme gelesen – heruntergeladen wird nichts von selbst (siehe [Updater]).
 */
object UpdateCheck {
    class Update(val number: Int, val date: String, val sha256: String = "") {
        val url get() = NetGuard.RELEASE_PREFIX + "download/km-$number/PadDeck.apk"
    }

    /** Neuere Version, falls vorhanden */
    val available = mutableStateOf<Update?>(null)

    /** Letzte erfolgreiche Prüfung. Die App läuft dank Bedienungshilfe dauerhaft weiter,
     *  darum wird beim Öffnen erneut geprüft, höchstens alle 10 Minuten. */
    private var lastCheck = 0L
    private var running = false

    /** Nummer dieser Version (aus "4.7.2-paddeck.53", früher "-padmapper.53"), 0 wenn unbekannt */
    fun currentNumber(ctx: Context): Int = try {
        val name = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
        Regex("pad(?:deck|mapper)\\.(\\d+)").find(name)?.groupValues?.get(1)?.toInt() ?: 0
    } catch (_: Exception) {
        0
    }

    suspend fun check(ctx: Context) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (running || now - lastCheck < 10 * 60 * 1000L) return@withContext
        running = true
        val current = currentNumber(ctx)
        if (current <= 0) {
            running = false
            return@withContext
        }
        try {
            val o = JSONObject(NetGuard.getText(NetGuard.LATEST_RELEASE_API, userAgent = "PadDeck"))
            val tag = o.optString("tag_name")
            val n = Regex("^km-(\\d+)$").find(tag)?.groupValues?.get(1)?.toIntOrNull() ?: return@withContext
            if (o.optBoolean("draft") || o.optBoolean("prerelease")) return@withContext
            if (n > current) {
                val date = o.optString("published_at").take(10)
                val files = o.optJSONArray("assets")
                val sha = (0 until (files?.length() ?: 0)).mapNotNull { files?.optJSONObject(it) }
                    .firstOrNull { it.optString("name") == "PadDeck.apk" }?.optString("digest").orEmpty()
                available.value = Update(n, date, sha.removePrefix("sha256:").takeIf { Regex("[0-9a-f]{64}").matches(it) }.orEmpty())
            }
            lastCheck = now
        } catch (_: Exception) {
            // nicht erreichbar: beim nächsten Öffnen nochmal versuchen
        } finally {
            running = false
        }
    }
}
