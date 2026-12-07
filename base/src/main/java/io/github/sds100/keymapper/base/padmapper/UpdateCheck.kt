package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Schaut auf GitHub nach, ob es eine neuere PadMapper-Version gibt (Release "km-N").
 * Es wird nur die Versionsnummer gelesen – heruntergeladen wird nichts von selbst.
 */
object UpdateCheck {
    class Update(val number: Int, val date: String) {
        val url get() = NetGuard.RELEASE_PREFIX + "download/km-$number/PadMapper.apk"
    }

    /** Neuere Version, falls vorhanden */
    val available = mutableStateOf<Update?>(null)

    /** Letzte erfolgreiche Prüfung. Die App läuft dank Bedienungshilfe dauerhaft weiter,
     *  darum wird beim Öffnen erneut geprüft, höchstens alle 10 Minuten. */
    private var lastCheck = 0L
    private var running = false

    /** Nummer dieser Version (aus "4.7.2-padmapper.53"), 0 wenn unbekannt */
    fun currentNumber(ctx: Context): Int = try {
        val name = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
        Regex("padmapper\\.(\\d+)").find(name)?.groupValues?.get(1)?.toInt() ?: 0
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
            val o = JSONObject(NetGuard.getText(NetGuard.LATEST_RELEASE_API, userAgent = "PadMapper"))
            val tag = o.optString("tag_name")
            val n = Regex("^km-(\\d+)$").find(tag)?.groupValues?.get(1)?.toIntOrNull() ?: return@withContext
            if (o.optBoolean("draft") || o.optBoolean("prerelease")) return@withContext
            if (n > current) {
                val date = o.optString("published_at").take(10)
                available.value = Update(n, date)
            }
            lastCheck = now
        } catch (_: Exception) {
            // nicht erreichbar: beim nächsten Öffnen nochmal versuchen
        } finally {
            running = false
        }
    }
}
