package io.github.sds100.keymapper.base.padmapper

import android.content.Context

/** Live-Diagnose: was kommt an, was wird getippt, was lehnt Android ab. */
object Diag {
    var lastKey = "–"
    var lastKeyUsed = false
    var keys = 0
    var motions = 0
    var imeMotions = 0
    var dispatched = 0
    var completed = 0
    var cancelled = 0
    var failed = 0
    var watchdog = 0
    var flushes = 0
    var refreshes = 0

    /** Belegte Finger-Nummern (von 10) und wie oft eine Taste darauf warten musste */
    var numbers = 0
    var waiting = 0
    var lastRejected = "–"
    var latency = 0L
    var fingers = 0
    var pkg = "–"
    var note = ""

    fun text(): String =
        "PadDeck-Diagnose\n" +
            "App: $pkg\n" +
            "Taste: $lastKey ${if (lastKeyUsed) "(belegt)" else "(nicht belegt)"} · Tasten $keys · Stick direkt $motions · Stick gesamt $imeMotions\n" +
            "Finger $fingers · gesendet $dispatched · ok $completed · abgebrochen $cancelled · " +
            "abgelehnt $failed · neu $watchdog · Abschluss $flushes · Antwort ⌀ $latency ms" +
            (if (note.isNotEmpty()) "\n$note" else "")

    // ---- Einstellungen ----
    private fun prefs(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)
    fun showDiag(c: Context) = prefs(c).getBoolean("diag", true)
    fun setShowDiag(c: Context, v: Boolean) = prefs(c).edit().putBoolean("diag", v).apply()
    // "Sticks direkt" bricht laufende Gesten bei jeder Stick-Bewegung ab -> standardmäßig AUS
    fun directSticks(c: Context) = prefs(c).getBoolean("direct2", false)
    fun setDirectSticks(c: Context, v: Boolean) = prefs(c).edit().putBoolean("direct2", v).apply()
}
