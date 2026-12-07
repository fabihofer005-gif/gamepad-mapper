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

    private var checked = false

    /** Nummer dieser Version (aus "4.7.2-padmapper.53"), 0 wenn unbekannt */
    fun currentNumber(ctx: Context): Int = try {
        val name = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
        Regex("padmapper\\.(\\d+)").find(name)?.groupValues?.get(1)?.toInt() ?: 0
    } catch (_: Exception) {
        0
    }

    suspend fun check(ctx: Context) = withContext(Dispatchers.IO) {
        if (checked) return@withContext
        checked = true
        val current = currentNumber(ctx)
        if (current <= 0) return@withContext
        try {
            val o = JSONObject(NetGuard.getText(NetGuard.LATEST_RELEASE_API, userAgent = "PadMapper"))
            val tag = o.optString("tag_name")
            val n = Regex("^km-(\\d+)$").find(tag)?.groupValues?.get(1)?.toIntOrNull() ?: return@withContext
            if (o.optBoolean("draft") || o.optBoolean("prerelease")) return@withContext
            if (n > current) {
                val date = o.optString("published_at").take(10)
                available.value = Update(n, date)
            }
        } catch (_: Exception) {
            checked = false // beim nächsten Start nochmal versuchen
        }
    }
}
