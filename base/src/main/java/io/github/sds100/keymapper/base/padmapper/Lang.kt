package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Sprache der PadMapper-Oberfläche (Deutsch/Englisch). */
object Lang {
    var en by mutableStateOf(false)

    fun init(ctx: Context) {
        // Noch nichts gewählt: Sprache des Handys (Deutsch, sonst Englisch)
        val saved = prefs(ctx).getString("lang", null)
        en = if (saved != null) saved == "en" else java.util.Locale.getDefault().language != "de"
    }

    fun set(ctx: Context, english: Boolean) {
        en = english
        prefs(ctx).edit().putString("lang", if (english) "en" else "de").apply()
    }

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("library", Context.MODE_PRIVATE)
}

fun tr(de: String, en: String): String = if (Lang.en) en else de
