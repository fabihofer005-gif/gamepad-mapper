package io.github.sds100.keymapper.base.padmapper

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Welche Ausgabe von PadDeck läuft: GitHub, F-Droid oder Google Play (erkennbar an der Kennung) */
object Edition {
    const val PRIVACY = "https://github.com/fabihofer005-gif/gamepad-mapper/blob/main/docs/PRIVACY.md"

    fun play(ctx: Context) = ctx.packageName == "at.osirislabs.paddeck"

    fun openPrivacy(ctx: Context) {
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }
}

/**
 * Zustimmung zur Bedienungshilfe, wie Google Play sie verlangt: eigene Seite in der App, vor den Android-Einstellungen,
 * mit klarer Zustimmung oder Ablehnung. Ohne Zustimmung werden die Einstellungen nicht geöffnet.
 */
object Consent {
    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("ui", Context.MODE_PRIVATE)

    fun given(ctx: Context) = prefs(ctx).getBoolean("acc_consent", false)

    fun give(ctx: Context) = prefs(ctx).edit().putBoolean("acc_consent", true).apply()

    /** Weg zum Schalter: beim ersten Mal über die Zustimmung */
    fun openAccessibility(ctx: Context) {
        if (given(ctx)) {
            openSettings(ctx)
        } else {
            ctx.startActivity(Intent(ctx, ConsentActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** Ab Android 13 direkt die Seite mit dem PadDeck-Schalter öffnen, sonst die Liste */
    fun openSettings(ctx: Context) {
        val list = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        val cn = ComponentName(ctx.packageName, "io.github.sds100.keymapper.system.accessibility.MyAccessibilityService")
        val direct = Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS").putExtra(Intent.EXTRA_COMPONENT_NAME, cn.flattenToString())
        for (i in if (Build.VERSION.SDK_INT >= 33) listOf(direct, list) else listOf(list)) {
            try {
                ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: Exception) {
            }
        }
    }
}

class ConsentActivity : ComponentActivity() {
    private fun agree() {
        Consent.give(this)
        Consent.openSettings(this)
        finish()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) agree()
            KeyEvent.KEYCODE_BUTTON_B -> if (event.action == KeyEvent.ACTION_UP) finish()
            else -> return super.dispatchKeyEvent(event)
        }
        return true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Lang.init(this)
        setContent {
            Box(Modifier.fillMaxSize().background(Color(0xFF0A0D14)).safeDrawingPadding(), contentAlignment = Alignment.Center) {
                Column(Modifier.widthIn(max = 640.dp).verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        tr("PadDeck nutzt die Bedienungshilfe", "PadDeck uses the accessibility service"),
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Body(
                        tr(
                            "PadDeck braucht Androids Bedienungshilfe (AccessibilityService API), um Spiele mit dem Controller steuerbar zu machen. Es ist kein Hilfsmittel für Menschen mit Behinderung.",
                            "PadDeck needs Android's accessibility service (AccessibilityService API) to let you control games with a controller. It is not a tool for people with disabilities.",
                        ),
                    )
                    Head(tr("Worauf PadDeck damit zugreift", "What PadDeck accesses with it"))
                    Body(
                        tr(
                            "• Tasten und Sticks deines Controllers, um daraus Berührungen im Spiel zu machen\n• Welche App gerade offen ist, um die passende Belegung zu laden und deine Spielzeit zu zählen\n• Bildschirmfotos, nur wenn du selbst eines auslöst",
                            "• Buttons and sticks of your controller, to turn them into touches in the game\n• Which app is open, to load the right mapping and count your playtime\n• Screenshots, only when you take one yourself",
                        ),
                    )
                    Head(tr("Was mit den Daten passiert", "What happens with this data"))
                    Body(
                        tr(
                            "Alles bleibt auf deinem Gerät. PadDeck sammelt, verkauft oder teilt nichts davon. Texte und Inhalte anderer Apps liest PadDeck nicht.",
                            "Everything stays on your device. PadDeck doesn't collect, sell or share any of it. PadDeck doesn't read text or content of other apps.",
                        ),
                    )
                    Body(
                        tr(
                            "Lehnst du ab, funktionieren Startseite, Store und Medien weiter, nur nicht die Controller-Steuerung in Spielen. Du kannst es jederzeit unter Einstellungen → Einrichtung nachholen oder in den Android-Einstellungen wieder abschalten.",
                            "If you decline, the home screen, store and media still work, only the controller mapping in games doesn't. You can turn it on later under Settings → Setup, or turn it off again in Android's settings at any time.",
                        ),
                    )
                    Text(
                        tr("Datenschutzerklärung", "Privacy policy"),
                        color = Color(0xFF8AB4FF),
                        fontSize = 15.sp,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier.clickable { Edition.openPrivacy(this@ConsentActivity) }.padding(vertical = 6.dp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Choice(tr("Zustimmen (A)", "Agree (A)"), true) { agree() }
                        Choice(tr("Ablehnen (B)", "Decline (B)"), false) { finish() }
                    }
                }
            }
        }
    }

    @Composable
    private fun Head(t: String) = Text(t, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium)

    @Composable
    private fun Body(t: String) = Text(t, color = Color.White.copy(alpha = 0.82f), fontSize = 15.sp, lineHeight = 22.sp)

    @Composable
    private fun Choice(t: String, main: Boolean, onClick: () -> Unit) {
        Text(
            t,
            color = if (main) Color.Black else Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(CircleShape)
                .background(if (main) Color.White else Color.White.copy(alpha = 0.16f))
                .clickable(onClick = onClick)
                .padding(horizontal = 24.dp, vertical = 13.dp),
        )
    }
}
