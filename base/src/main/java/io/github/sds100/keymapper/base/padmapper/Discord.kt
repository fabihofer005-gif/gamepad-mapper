package io.github.sds100.keymapper.base.padmapper

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.KeyEvent
import android.widget.Toast
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Öffnet Discord, auf Wunsch direkt in einem Kanal. PadDeck liest nichts aus Discord und hat keine Anmeldung. */
object Discord {
    const val PKG = "com.discord"
    private val LINK = Regex(
        "https://(?:(?:ptb\\.|canary\\.|www\\.)?discord(?:app)?\\.com/(?:channels/(?:\\d{5,25}|@me)(?:/\\d{5,25})?|invite/[A-Za-z0-9-]{2,40})|discord\\.gg/[A-Za-z0-9-]{2,40})",
    )

    var link by mutableStateOf("")
        private set

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("library", Context.MODE_PRIVATE)

    fun init(ctx: Context) {
        link = LINK.find(prefs(ctx).getString("discord_link", "").orEmpty())?.value.orEmpty()
    }

    fun set(ctx: Context, text: String): Boolean {
        val l = LINK.find(text)?.value
        if (l == null && text.isNotEmpty()) return false
        link = l.orEmpty()
        prefs(ctx).edit().putString("discord_link", link).apply()
        return true
    }

    fun installed(ctx: Context) = ctx.packageManager.getLaunchIntentForPackage(PKG) != null

    fun open(ctx: Context) {
        val c = ctx.applicationContext
        val list = listOfNotNull(
            link.takeIf { it.isNotEmpty() }?.let { Intent(Intent.ACTION_VIEW, Uri.parse(it)).setPackage(PKG) },
            c.packageManager.getLaunchIntentForPackage(PKG),
        )
        for (i in list) {
            try {
                c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: Exception) {
            }
        }
        Toast.makeText(c, tr("Discord ist nicht installiert", "Discord is not installed"), Toast.LENGTH_LONG).show()
    }
}

class DiscordPanel : Panel() {
    private var ctx: Context? = null

    private fun paste() {
        val c = ctx ?: return
        val text = try {
            c.getSystemService(ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.coerceToText(c)?.toString().orEmpty()
        } catch (_: Exception) {
            ""
        }
        if (text.isNotEmpty() && Discord.set(c, text)) {
            SoundFx.confirm()
        } else {
            Toast.makeText(c, tr("Kein Discord-Link in der Zwischenablage", "No Discord link in the clipboard"), Toast.LENGTH_LONG).show()
        }
    }

    override fun key(code: Int, repeat: Int): Boolean {
        if (repeat > 0) return true
        when (code) {
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> ctx?.let { Discord.open(it) }
            KeyEvent.KEYCODE_BUTTON_X -> paste()
            KeyEvent.KEYCODE_BUTTON_Y -> ctx?.let { Discord.set(it, "") }
            else -> return false
        }
        return true
    }

    @Composable
    override fun Content(accent: Color) {
        ctx = LocalContext.current
        PanelCard("Discord", trk("A Öffnen   X Link einfügen   Y Link entfernen   B Schließen", "A Open   X Paste link   Y Remove link   B Close"), maxWidth = 620.dp) {
            Text(
                (if (Discord.link.isEmpty()) tr("Noch kein Kanal gewählt – der Knopf öffnet einfach Discord.", "No channel chosen yet – the button simply opens Discord.") else tr("Öffnet: ", "Opens: ") + Discord.link) +
                    "\n\n" + tr(
                        "Kanal festlegen: In Discord lange auf den Sprachkanal drücken → „Link kopieren“, dann hier einfügen. Ein Einladungslink geht auch.\n\nWeiterreden im Spiel: In Discord unter Einstellungen → Sprache & Video das Overlay einschalten. Sobald du im Sprachkanal bist, schwebt eine kleine Blase über dem Spiel.",
                        "Set a channel: long-press the voice channel in Discord → \"Copy link\", then paste it here. An invite link works too.\n\nKeep talking in game: turn on the overlay in Discord under Settings → Voice & Video. Once you're in a voice channel, a small bubble floats over your game.",
                    ),
                color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp, lineHeight = 21.sp,
            )
            PanelButtons {
                PanelButton(tr("Öffnen", "Open"), true) { ctx?.let { Discord.open(it) } }
                PanelButton(tr("Link einfügen", "Paste link"), false) { paste() }
                if (Discord.link.isNotEmpty()) PanelButton(tr("Entfernen", "Remove"), false) { ctx?.let { Discord.set(it, "") } }
            }
        }
    }
}
