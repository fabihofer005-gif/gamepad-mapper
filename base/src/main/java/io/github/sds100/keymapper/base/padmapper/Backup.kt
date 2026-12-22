package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/**
 * Sichern und Laden aller PadDeck-Einstellungen (Belegungen, Stick-Einstellungen,
 * Spielereihe, Aussehen) als eine JSON-Datei.
 */
object Backup {
    private val FILES = listOf("profiles", "controller", "library", "music")

    fun export(ctx: Context, uri: Uri): Boolean = try {
        ProfileStore.save()
        CtrlSettings.save(ctx)
        val root = JSONObject().put("app", "PadDeck").put("version", 1)
        for (name in FILES) {
            val o = JSONObject()
            for ((k, v) in ctx.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE).all) {
                val e = JSONObject()
                when (v) {
                    is String -> e.put("t", "s").put("v", v)
                    is Int -> e.put("t", "i").put("v", v)
                    is Long -> e.put("t", "l").put("v", v)
                    is Float -> e.put("t", "f").put("v", v.toDouble())
                    is Boolean -> e.put("t", "b").put("v", v)
                    is Set<*> -> e.put("t", "set").put("v", JSONArray(v.map { it.toString() }))
                    else -> continue
                }
                o.put(k, e)
            }
            root.put(name, o)
        }
        ctx.contentResolver.openOutputStream(uri)?.use { it.write(root.toString(1).toByteArray()) } != null
    } catch (_: Exception) {
        false
    }

    fun import(ctx: Context, uri: Uri): Boolean = try {
        val raw = ctx.contentResolver.openInputStream(uri)?.use { NetGuard.readBytes(it, 5_000_000).toString(Charsets.UTF_8) }
            ?: throw IllegalStateException()
        val root = JSONObject(raw)
        // Sicherungen von früher heißen noch „PadMapper“
        if (root.optString("app") !in setOf("PadDeck", "PadMapper")) throw IllegalStateException()
        for (name in FILES) {
            val o = root.optJSONObject(name) ?: continue
            val ed = ctx.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
            for (k in o.keys()) {
                val e = o.getJSONObject(k)
                when (e.optString("t")) {
                    "s" -> ed.putString(k, e.getString("v"))
                    "i" -> ed.putInt(k, e.getInt("v"))
                    "l" -> ed.putLong(k, e.getLong("v"))
                    "f" -> ed.putFloat(k, e.getDouble("v").toFloat())
                    "b" -> ed.putBoolean(k, e.getBoolean("v"))
                    "set" -> {
                        val a = e.getJSONArray("v")
                        ed.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet())
                    }
                }
            }
            ed.commit()
        }
        // erst die globalen Werte, dann die Profile (alte Sicherungen übernehmen daraus ihre Sensi)
        CtrlSettings.reload(ctx)
        ProfileStore.reload(ctx)
        true
    } catch (_: Exception) {
        false
    }
}
