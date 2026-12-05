package at.osirislabs.padmapper

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle

class ProfileActivity : Activity() {

    private var idx = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ProfileStore.init(this)
        idx = intent.getIntExtra("idx", -1)
    }

    override fun onResume() {
        super.onResume()
        val p = ProfileStore.profiles.getOrNull(idx)
        if (p == null) {
            finish()
            return
        }
        build(p)
    }

    private fun openStick(side: String) {
        startActivity(Intent(this, StickActivity::class.java).putExtra("idx", idx).putExtra("side", side))
    }

    private fun build(p: Profile) = setPage(p.name) {
        add(label(p.pkg, 13f, Ui.SUB), 2)

        add(btn("Spiel starten", primary = true) {
            packageManager.getLaunchIntentForPackage(p.pkg)?.let { startActivity(it) }
        }, 16)
        add(label(
            "Im Spiel erscheint am Rand der 🎮-Knopf:\n" +
                "• antippen → Editor: „+ Taste“, Kreis auf die Spieltaste ziehen, Taste am Controller drücken\n" +
                "• „+ L-Stick“ auf den Lauf-Joystick, „+ R-Stick“ über den Bereich zum Umsehen\n" +
                "• Taste antippen für mehr: Reihenfolge (B1, B2 …), kurz/lang drücken, MOBA-Zielen\n" +
                "• lange drücken → Belegung an/aus\n" +
                "Den Knopf kannst du an eine andere Stelle ziehen.",
            13f, Ui.SUB,
        ), 10)

        add(label("Sensi & Kurven", 18f, bold = true), 24)
        add(btn("Linker Stick einstellen") { openStick("L") }, 8)
        add(btn("Rechter Stick einstellen") { openStick("R") }, 8)

        add(label("Belegungen (${p.elements.size})", 18f, bold = true), 24)
        val c = card()
        add(c, 8)
        if (p.elements.isEmpty()) {
            c.add(label("Noch nichts belegt – starte das Spiel und tippe auf 🎮.", 14f, Ui.SUB), 8)
        } else {
            p.elements.forEach { c.add(label(describe(it), 14f), 6) }
        }

        add(btn("Profil löschen") {
            AlertDialog.Builder(this@ProfileActivity)
                .setTitle("Profil löschen?")
                .setMessage("Alle Belegungen für ${p.name} werden gelöscht.")
                .setPositiveButton("Löschen") { _, _ ->
                    ProfileStore.profiles.remove(p)
                    ProfileStore.save()
                    finish()
                }
                .setNegativeButton("Abbrechen", null)
                .show()
        }, 28)
    }
}
