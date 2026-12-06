package at.osirislabs.padmapper

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.InputDevice
import android.view.inputmethod.InputMethodManager

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ProfileStore.init(this)
    }

    override fun onResume() {
        super.onResume()
        build()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) build() // z. B. nach dem Tastatur-Auswahldialog
    }

    private fun gamepadName(): String? = InputDevice.getDeviceIds().asSequence()
        .mapNotNull { InputDevice.getDevice(it) }
        .firstOrNull {
            (it.sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                (it.sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
        }?.name

    private fun imeEnabled(): Boolean {
        val imm = getSystemService(InputMethodManager::class.java) ?: return false
        return imm.enabledInputMethodList.any { it.packageName == packageName }
    }

    private fun imeSelected(): Boolean =
        Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.startsWith("$packageName/") == true

    private fun build(): Unit = setPage("PadMapper") {
        add(label("Controller-Tasten auf die Touch-Steuerung von Handyspielen legen", 14f, Ui.SUB), 4)

        val st = card()
        add(st, 16)
        val pad = gamepadName()
        st.add(statusRow("Controller", pad ?: "nicht gefunden", if (pad != null) Ui.OK else Ui.WARN, null))

        val acc = MapperService.instance != null
        st.add(statusRow("Bedienungshilfe", if (acc) "aktiv" else "einschalten ›", if (acc) Ui.OK else Ui.WARN) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })

        val imeOn = imeEnabled()
        val direct = Build.VERSION.SDK_INT >= 34 && Diag.directSticks(this@MainActivity)
        val auto = Build.VERSION.SDK_INT >= 30
        if (!direct) {
            val imeOk = if (auto) imeOn else imeSelected()
            st.add(statusRow(
                "Gamepad-Tastatur (Sticks)",
                when {
                    imeOk -> "bereit"
                    imeOn -> "auswählen ›"
                    else -> "einschalten ›"
                },
                if (imeOk) Ui.OK else Ui.WARN,
            ) {
                if (!imeOn) startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                else getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
            })
        } else {
            st.add(statusRow("Sticks", "direkt (keine Tastatur nötig)", Ui.OK, null))
        }

        if (!acc) {
            add(label(
                "Lässt sich die Bedienungshilfe nicht einschalten („Eingeschränkte Einstellung“)? " +
                    "Dann: App-Info öffnen → oben rechts ⋮ → „Eingeschränkte Einstellungen zulassen“.",
                13f, Ui.SUB,
            ), 10)
            add(btn("App-Info öffnen") {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }, 8)
        }
        if (!direct) add(label(
            if (auto) "Die Gamepad-Tastatur nur einschalten, nicht auswählen – sie wird im Spiel automatisch " +
                "aktiviert und danach wieder auf deine normale Tastatur zurückgestellt. Zum Tippen im Spiel: " +
                "🎮 lange drücken (Belegung aus = normale Tastatur)."
            else "Die Gamepad-Tastatur brauchst du nur für die Sticks. Zum Tippen wechselst du wieder auf deine normale Tastatur.",
            13f, Ui.SUB,
        ), 10)
        if (direct && imeSelected()) add(label(
            "Die PadMapper-Tastatur ist noch ausgewählt – stell wieder deine normale Tastatur ein, sie wird nicht mehr gebraucht.",
            13f, Ui.WARN,
        ), 10)

        add(label("Einstellungen", 18f, bold = true), 24)
        if (Build.VERSION.SDK_INT >= 34) {
            add(toggle("Sticks direkt (experimentell – stört Tippen)", Diag.directSticks(this@MainActivity)) {
                Diag.setDirectSticks(this@MainActivity, it)
                MapperService.instance?.settingsChanged()
                build()
            }, 4)
        }
        add(toggle("Diagnose im Spiel anzeigen", Diag.showDiag(this@MainActivity)) {
            Diag.setShowDiag(this@MainActivity, it)
            MapperService.instance?.settingsChanged()
        })

        add(label("Spiele", 18f, bold = true), 24)
        if (ProfileStore.profiles.isEmpty()) {
            add(label("Noch kein Spiel angelegt.", 14f, Ui.SUB), 6)
        } else {
            val list = card()
            add(list, 8)
            ProfileStore.profiles.forEachIndexed { i, p ->
                list.add(statusRow(p.name, "${p.elements.size} Belegungen ›", Ui.SUB) { openProfile(i) })
            }
        }
        add(btn("+ Spiel hinzufügen", primary = true) { pickApp() }, 12)
        add(btn("Tastentest") { startActivity(Intent(this@MainActivity, TestActivity::class.java)) }, 8)

        add(label(
            "So geht's:\n" +
                "1. Bedienungshilfe einschalten\n" +
                "2. Spiel hinzufügen und starten\n" +
                "3. Im Spiel auf den 🎮-Knopf am Rand tippen und Tasten platzieren\n" +
                "4. 🎮 lange drücken schaltet die Belegung an/aus",
            13f, Ui.SUB,
        ), 24)
    }

    private fun openProfile(i: Int) {
        startActivity(Intent(this, ProfileActivity::class.java).putExtra("idx", i))
    }

    @Suppress("DEPRECATION")
    private fun pickApp() {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(intent, 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }
            .filter { it.first != packageName && ProfileStore.forPackage(it.first) == null }
            .sortedBy { it.second.lowercase() }
        AlertDialog.Builder(this)
            .setTitle("Spiel auswählen")
            .setItems(apps.map { it.second }.toTypedArray()) { _, i ->
                ProfileStore.profiles.add(Profile(apps[i].second, apps[i].first))
                ProfileStore.save()
                openProfile(ProfileStore.profiles.size - 1)
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }
}
