package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.content.pm.ActivityInfo
import android.net.Uri
import androidx.compose.ui.graphics.Color
import java.io.File

/** Personalisierung der Oberfläche: Akzentfarbe, Hintergrund, Profil. */
data class UiPrefs(
    val accent: Int = 0,
    val bgStyle: Int = 0,
    val name: String = "",
    val hasAvatar: Boolean = false,
    val avatarVersion: Long = 0L,
    val lastNews: String = "",
    /** 0 = Querformat (Standard), 1 = Automatisch, 2 = Hochformat */
    val orientation: Int = 0,
    /** 0 = Sunset (Standard), 1 = Schwarzes Loch */
    val intro: Int = 0,
) {
    fun orientationFlag(): Int = when (orientation) {
        1 -> ActivityInfo.SCREEN_ORIENTATION_FULL_USER
        2 -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        else -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    fun accentColor(): Color = ACCENTS[accent.coerceIn(0, ACCENTS.size - 1)].second

    companion object {
        /** Name (de, en) und Farbe */
        val ACCENTS = listOf(
            Pair("Weiß" to "White", Color(0xFFFFFFFF)),
            Pair("Blau" to "Blue", Color(0xFF5AA9FF)),
            Pair("Grün" to "Green", Color(0xFF5BE3A1)),
            Pair("Lila" to "Purple", Color(0xFFB69CFF)),
            Pair("Orange" to "Orange", Color(0xFFFFA45C)),
            Pair("Pink" to "Pink", Color(0xFFFF7EB3)),
        )

        /** Hintergrund-Stile (de, en) */
        val INTROS = listOf(
            "Sunset" to "Sunset",
            "Schwarzes Loch" to "Black hole",
        )

        val ORIENTATIONS = listOf(
            "Querformat" to "Landscape",
            "Automatisch" to "Auto-rotate",
            "Hochformat" to "Portrait",
        )

        val BG_STYLES = listOf(
            "Wellen" to "Waves",
            "Lichtpunkte" to "Particles",
            "Ruhig" to "Calm",
            "Aus" to "Off",
        )

        private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("library", Context.MODE_PRIVATE)

        fun avatarFile(ctx: Context) = File(ctx.filesDir, "avatar.jpg")

        fun load(ctx: Context): UiPrefs {
            val p = prefs(ctx)
            val f = avatarFile(ctx)
            return UiPrefs(
                accent = p.getInt("accent", 0),
                bgStyle = p.getInt("bgStyle", 0),
                name = p.getString("name", "") ?: "",
                hasAvatar = f.exists(),
                avatarVersion = if (f.exists()) f.lastModified() else 0L,
                lastNews = p.getString("lastNews", "") ?: "",
                orientation = p.getInt("orientation", 0).coerceIn(0, 2),
                intro = p.getInt("intro", 0).coerceIn(0, 1),
            )
        }

        fun save(ctx: Context, u: UiPrefs) {
            prefs(ctx).edit()
                .putInt("accent", u.accent)
                .putInt("bgStyle", u.bgStyle)
                .putString("name", u.name)
                .putString("lastNews", u.lastNews)
                .putInt("orientation", u.orientation)
                .putInt("intro", u.intro)
                .apply()
        }

        /** Bild aus der Galerie als Profilbild übernehmen (verkleinert). */
        fun saveAvatar(ctx: Context, uri: Uri): Boolean = try {
            val src = ctx.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it) }
            if (src == null) {
                false
            } else {
                val side = minOf(src.width, src.height)
                val crop = android.graphics.Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
                val small = android.graphics.Bitmap.createScaledBitmap(crop, 256, 256, true)
                avatarFile(ctx).outputStream().use { small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
                true
            }
        } catch (_: Exception) {
            false
        }
    }
}
