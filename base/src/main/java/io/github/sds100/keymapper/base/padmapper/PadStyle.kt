package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.view.InputDevice
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/** Tastennamen passend zum Controller: A B X Y mit L1/R1, Xbox (LB/RB) oder PlayStation (✕ ○ □ △). */
object PadStyle {
    const val AUTO = 0
    const val STANDARD = 1
    const val XBOX = 2
    const val PLAYSTATION = 3

    /** Auswahl in den Einstellungen */
    var choice by mutableIntStateOf(AUTO)
        private set

    /** Am angeschlossenen Controller erkannt */
    private var found by mutableIntStateOf(STANDARD)

    val current: Int get() = if (choice == AUTO) found else choice

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("library", Context.MODE_PRIVATE)

    fun set(ctx: Context, c: Int) {
        choice = c
        prefs(ctx).edit().putInt("pad_style", c).apply()
    }

    fun refresh(ctx: Context) {
        choice = prefs(ctx).getInt("pad_style", AUTO).coerceIn(AUTO, PLAYSTATION)
        val pad = InputDevice.getDeviceIds().toList().mapNotNull { InputDevice.getDevice(it) }
            .firstOrNull { !it.isVirtual && it.sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD }
            ?: return // abgesteckt: zuletzt erkannte Beschriftung behalten
        val name = pad.name.lowercase()
        found = when {
            "razer" in name || "kishi" in name -> STANDARD
            pad.vendorId == 0x054C -> PLAYSTATION
            pad.vendorId == 0x045E -> XBOX
            else -> STANDARD
        }
    }

    // "z. B." ist keine Taste
    private val TOKEN = Regex("(?<!z\\. )(?<![\\p{L}\\p{N}])(A|B|X|Y|L1|R1|L2|R2)(?![\\p{L}\\p{N}'’])")
    private val XBOX_NAMES = mapOf("L1" to "LB", "R1" to "RB", "L2" to "LT", "R2" to "RT")
    private val PS_NAMES = mapOf("A" to "✕", "B" to "○", "X" to "□", "Y" to "△")

    /** Tastennamen in einem Hinweis (geschrieben mit A B X Y L1 R1 L2 R2) austauschen */
    fun text(raw: String): String {
        val s = if (InputMode.touch) InputMode.clean(raw) else raw
        val names = when (current) {
            XBOX -> XBOX_NAMES
            PLAYSTATION -> PS_NAMES
            else -> return s
        }
        return TOKEN.replace(s) { names[it.value] ?: it.value }
    }

    private val SHOWN = Regex("(?<!z\\. )(?<![\\p{L}\\p{N}])(A|B|X|Y|✕|○|□|△|L1|R1|L2|R2|LB|RB|LT|RT)(?![\\p{L}\\p{N}'’])")
    private val COLORS = mapOf(
        "✕" to Color(0xFF8FB4FF), "○" to Color(0xFFFF8A8A), "□" to Color(0xFFF3A6DA), "△" to Color(0xFF7FE3BC),
        "A" to Color(0xFF93DC85), "B" to Color(0xFFF58B80), "X" to Color(0xFF82B4F7), "Y" to Color(0xFFF3D36B),
    )

    /** Hinweiszeile mit hervorgehobenen Tasten; Farben nur bei Xbox und PlayStation */
    fun hint(s: String): AnnotatedString = buildAnnotatedString {
        var at = 0
        for (m in SHOWN.findAll(s)) {
            append(s.substring(at, m.range.first))
            val c = if (current == STANDARD) Color.White else COLORS[m.value] ?: Color.White
            withStyle(SpanStyle(color = c, fontWeight = FontWeight.Bold)) { append(m.value) }
            at = m.range.last + 1
        }
        append(s.substring(at))
    }
}

/** Wie [tr], für Texte mit Tastennamen: zeigt sie so an, wie sie auf dem Controller stehen */
fun trk(de: String, en: String): String = PadStyle.text(tr(de, en))
