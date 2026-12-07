package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import org.json.JSONObject

/**
 * Stick-Einstellungen für alle Spiele (Controller-Reiter):
 * Deadzone, Empfindlichkeit X/Y und Kurve – getrennt für linken und rechten Stick.
 */
object CtrlSettings {
    var left = StickSettings()
        private set
    var right = StickSettings(curve = CurveType.EXPO)
        private set
    private var loaded = false

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("controller", Context.MODE_PRIVATE)

    fun init(ctx: Context) {
        if (loaded) return
        loaded = true
        val p = prefs(ctx)
        try {
            p.getString("left", null)?.let { left = StickSettings.fromJson(JSONObject(it)) }
            p.getString("right", null)?.let { right = StickSettings.fromJson(JSONObject(it)) }
        } catch (_: Exception) {
        }
    }

    fun reload(ctx: Context) {
        loaded = false
        left = StickSettings()
        right = StickSettings(curve = CurveType.EXPO)
        init(ctx)
    }

    fun save(ctx: Context) {
        prefs(ctx).edit()
            .putString("left", left.toJson().toString())
            .putString("right", right.toJson().toString())
            .apply()
    }
}
