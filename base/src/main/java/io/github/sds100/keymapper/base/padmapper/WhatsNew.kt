package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.view.KeyEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** „Was ist neu“ beim ersten Start nach einem Update. Neue Einträge oben mit der nächsthöheren Nummer anfügen. */
object WhatsNew {
    class Note(val level: Int, private val de: String, private val en: String, private val textDe: String, private val textEn: String) {
        val title get() = tr(de, en)
        val text get() = trk(textDe, textEn)
    }

    private val NOTES = listOf(
        Note(14, "Touch und Controller gleichzeitig (experimentell)", "Touch and controller together (experimental)", "Den Bildschirm berühren, während der Stick läuft, ohne dass die Figur stehen bleibt. Pro Spiel einschalten: X auf dem Spiel.", "Touch the screen while using the stick without your character stopping. Turn it on per game: press X on the game."),
        Note(13, "Eigene Menü-Taste", "Your own menu button", "Eine Taste oder Kombi (z. B. Select + X) öffnet das Menü in der App und im Spiel: Controller → Menü-Taste.", "One button or combo (e.g. Select + X) opens the menu in the app and in games: Controller → Menu button."),
        Note(13, "Discord im Menü", "Discord in the menu", "Mit einem Druck in deinen Sprachkanal, auch aus dem Spiel. Kanal festlegen: Einstellungen → Discord.", "Jump into your voice channel with one press, even from a game. Set the channel: Settings → Discord."),
        Note(12, "Stabil oder Test", "Stable or test", "Du bekommst jetzt nur noch geprüfte Versionen. Wer Neues zuerst ausprobieren will: Einstellungen → Sonstiges → Testversionen.", "You now only get checked versions. Want new things first? Settings → Other → Test versions."),
        Note(11, "Stabiler beim Zielen", "Steadier aiming", "Viele Tasten nacheinander werfen dich nicht mehr aus dem Zielfernrohr, und die Figur bleibt seltener stehen.", "Pressing many buttons in a row no longer kicks you out of the scope, and your character stops far less often."),
        Note(10, "Neues Tutorial", "New tutorial", "Führt dich in einer Minute durch die ganze App: Einstellungen → Einrichtung → Tutorial starten.", "Shows you around the whole app in a minute: Settings → Setup → Start tutorial."),
        Note(9, "Menü per Touch", "Menu by touch", "Oben rechts auf Akku und Uhr tippen öffnet das Kontrollzentrum – dasselbe wie die Home-Taste am Controller.", "Tap the battery and clock at the top right to open the control center – same as the Home button on your controller."),
        Note(8, "🎮-Knopf öffnet das Menü", "🎮 button opens the menu", "Im Spiel kommt beim Antippen jetzt das Schnellmenü, ganz per Finger bedienbar. Das Mapping ist der erste Punkt darin.", "In game, tapping it now opens the quick menu, fully usable by touch. The mapping is its first entry."),
        Note(7, "Spotify-Anmeldung", "Spotify sign-in", "Alle deine Playlists unter Medien → Musik und im Spiel über die Home-Taste. Braucht Premium und eine kurze einmalige Einrichtung.", "All your playlists under Media → Music and in game via the Home button. Needs Premium and a short one-time setup."),
        Note(6, "Deine Playlists", "Your playlists", "In Spotify oder YouTube Music auf „Teilen“ tippen und PadDeck wählen: Die Playlist liegt dann mit Bild unter Medien → Musik.", "Tap \"Share\" in Spotify or YouTube Music and choose PadDeck: the playlist shows up with its cover under Media → Music."),
        Note(5, "Musik steuern", "Control your music", "Spotify, YouTube Music und Co. unter Medien → Musik, im Kontrollzentrum und im Spiel über die Home-Taste.", "Spotify, YouTube Music and more under Media → Music, in the control centre and in game via the Home button."),
        Note(5, "Geräte-Übersicht", "Device overview", "Akku, Temperatur, Speicher und Verbrauch pro Spiel: Einstellungen → Gerät.", "Battery, temperature, storage and battery use per game: Settings → Device."),
        Note(4, "Touch-Bedienung", "Touch controls", "Mit dem Finger erscheinen richtige Knöpfe statt der Tastenhinweise, mit dem Controller wieder die Tasten. Fest einstellen: Einstellungen → Bedienung.", "Use your finger and you get real buttons instead of key hints; use the controller and the hints return. To fix one: Settings → Controls."),
        Note(3, "Themes", "Themes", "Neon, Retro, Minimal, Wald und Sonnenuntergang: Farben, Hintergrund, Klicks und Musik passen zusammen. Einstellungen → Aussehen.", "Neon, Retro, Minimal, Forest and Sunset: matching colours, background, clicks and music. Settings → Appearance."),
        Note(3, "Monatsrückblick", "Monthly recap", "Dein Monat als Bild zum Teilen: Profil öffnen und Y drücken.", "Your month as a picture to share: open your profile and press Y."),
        Note(3, "Was soll ich spielen?", "What should I play?", "Linken Stick drücken (L3) und überraschen lassen.", "Press the left stick (L3) and be surprised."),
        Note(3, "Wunschliste", "Wishlist", "Im Store Y drücken. Neuigkeiten zu diesen Spielen landen in der Glocke.", "Press Y in the store. News about these games shows up in the bell."),
        Note(3, "Eigene Bilder", "Your own images", "Symbol und Hintergrund pro Spiel selbst wählen: X auf dem Spiel.", "Pick the icon and background for each game: press X on the game."),
        Note(3, "Spiele aufräumen und Schlaf-Timer", "Clean up games and sleep timer", "Speicherfresser finden unter Gerät, Twitch und Musik automatisch ausschalten unter Töne.", "Find storage hogs under Device, stop Twitch and music automatically under Sounds."),
        Note(2, "Controller-Tastatur", "Controller keyboard", "Tippen mit beiden Sticks und L2/R2, mit Wortvorschlägen – in jeder App. Einmal aktivieren: Einstellungen → Einrichtung.", "Type with both sticks and L2/R2, with word suggestions – in any app. Enable once: Settings → Setup."),
        Note(2, "Suche über alles", "Search everything", "Rechten Stick drücken (R3) oder auf die Lupe tippen: Spiele, Store, ROMs und Einstellungen.", "Press the right stick (R3) or tap the magnifier: games, store, ROMs and settings."),
        Note(1, "Updates direkt in der App", "Updates inside the app", "Neue Versionen lädt und installiert PadDeck jetzt selbst – aus der Glocke oder den Einstellungen.", "PadDeck now downloads and installs new versions itself – from the bell or the settings."),
        Note(1, "Akku-Restzeit pro Spiel", "Battery time per game", "PadDeck lernt, wie viel Strom jedes Spiel braucht, und zeigt, wie lange der Akku noch reicht.", "PadDeck learns how much power each game needs and shows how long the battery will last."),
        Note(1, "Zusammenfassung nach dem Spielen", "Summary after playing", "Spielzeit, Akku, Temperatur und Screenshots auf einen Blick. Abschaltbar unter Einstellungen → Spiel-Modus.", "Playtime, battery, temperature and screenshots at a glance. Can be turned off in Settings → Game mode."),
        Note(1, "Automatische Sicherung", "Automatic backup", "Einstellungen → Sichern: einmal pro Woche in einen Ordner deiner Wahl.", "Settings → Backup: once a week to a folder of your choice."),
    )

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("ui", Context.MODE_PRIVATE)

    /** Neues seit dem letzten Mal; bei der allerersten Installation nichts */
    fun pending(ctx: Context): List<Note> {
        val newest = NOTES.maxOf { it.level }
        val seen = prefs(ctx).getInt("whatsnew", if (Tour.done(ctx)) 0 else newest)
        return all(ctx).filter { it.level > seen }.sortedByDescending { it.level }
    }

    fun markSeen(ctx: Context) = prefs(ctx).edit().putInt("whatsnew", NOTES.maxOf { it.level }).apply()

    /** In der Play-Version ohne Einträge zu Dingen, die es dort nicht gibt (Testversionen, Touch + Controller) */
    fun all(ctx: Context) = NOTES.filter { !Edition.play(ctx) || (it.level != 12 && it.level != 14) }.sortedByDescending { it.level }
}

class WhatsNewPanel(private val notes: List<WhatsNew.Note>) : Panel() {
    private var at by mutableIntStateOf(0)

    override fun key(code: Int, repeat: Int): Boolean {
        when (code) {
            KeyEvent.KEYCODE_DPAD_DOWN -> at = (at + 1).coerceAtMost(notes.size - 1)
            KeyEvent.KEYCODE_DPAD_UP -> at = (at - 1).coerceAtLeast(0)
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                SoundFx.confirm()
                Panels.close()
            }
            else -> return false
        }
        return true
    }

    @Composable
    override fun Content(accent: Color) {
        val st = rememberLazyListState()
        LaunchedEffect(at) { st.animateScrollToItem(at) }
        PanelCard(tr("Neu in PadDeck", "New in PadDeck"), trk("A Alles klar   ▲▼ blättern", "A Got it   ▲▼ scroll")) {
            LazyColumn(state = st, verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.heightIn(max = 340.dp)) {
                items(notes) { n ->
                    Column {
                        Text(n.title, color = accent, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        Text(n.text, color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
            PanelButtons { PanelButton(tr("Alles klar", "Got it"), true) { Panels.close() } }
        }
    }
}
