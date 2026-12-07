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

    /** Mausmodus (L3+R3): Zeiger-Geschwindigkeit, 0,2 … 3,0 (1,0 = normal) */
    var mouseSpeed = 1f

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("controller", Context.MODE_PRIVATE)

    fun init(ctx: Context) {
        if (loaded) return
        loaded = true
        val p = prefs(ctx)
        try {
            p.getString("left", null)?.let { left = StickSettings.fromJson(JSONObject(it)) }
            p.getString("right", null)?.let { right = StickSettings.fromJson(JSONObject(it)) }
            mouseSpeed = p.getFloat("mouse", 1f).coerceIn(0.2f, 3f)
        } catch (_: Exception) {
        }
    }

    fun reload(ctx: Context) {
        loaded = false
        left = StickSettings()
        right = StickSettings(curve = CurveType.EXPO)
        mouseSpeed = 1f
        init(ctx)
    }

    fun save(ctx: Context) {
        prefs(ctx).edit()
            .putString("left", left.toJson().toString())
            .putString("right", right.toJson().toString())
            .putFloat("mouse", mouseSpeed)
            .apply()
    }
}
