package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.InputDevice
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Fehler melden. Es wird nichts von allein verschickt: der Nutzer sieht den Text und sendet ihn selbst
 * im Browser (GitHub) oder über das Teilen-Menü ab.
 */
object BugReport {
    private const val MAX_TEXT = 1200
    private const val MAX_CRASH = 1800

    private fun crashFile(ctx: Context) = File(ctx.noBackupFilesDir, "last_crash.txt")

    /** Nur Fehlerart und Code-Stellen. Fehlertexte bleiben weg, weil darin persönliche Daten stehen könnten. */
    fun saveCrash(ctx: Context, error: Throwable) {
        try {
            val sb = StringBuilder()
            sb.append(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())).append('\n')
            var e: Throwable? = error
            var depth = 0
            while (e != null && depth < 3) {
                sb.append(if (depth == 0) "" else "Caused by: ").append(e.javaClass.name).append('\n')
                e.stackTrace.take(10).forEach { sb.append("  ").append(it).append('\n') }
                e = e.cause
                depth++
            }
            crashFile(ctx).writeText(sb.toString().take(MAX_CRASH))
        } catch (_: Throwable) {
        }
    }

    fun crash(ctx: Context): String? = try {
        crashFile(ctx).takeIf { it.exists() }?.readText()?.take(MAX_CRASH)?.ifBlank { null }
    } catch (_: Exception) {
        null
    }

    fun clearCrash(ctx: Context) {
        try {
            crashFile(ctx).delete()
        } catch (_: Exception) {
        }
    }

    private fun controller(): String = InputDevice.getDeviceIds().toList()
        .mapNotNull { InputDevice.getDevice(it) }
        .firstOrNull { it.sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD && !it.isVirtual }
        ?.name ?: "–"

    private fun device() = "${Build.MANUFACTURER} ${Build.MODEL}"

    private fun android() = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

    private fun version(ctx: Context) = UpdateCheck.currentNumber(ctx).let { if (it > 0) "km-$it" else UpdateCheck.versionName(ctx) }

    /** Zeile mit den Gerätedaten, so wie sie mitgeschickt werden */
    fun info(ctx: Context) = "${device()} · ${android()} · PadDeck ${version(ctx)} · ${controller()}"

    private fun body(topic: String, text: String, crash: String?): String =
        "[$topic]\n\n" + text.trim().take(MAX_TEXT) +
            (if (crash != null) "\n\n```\n${crash.trim()}\n```" else "")

    /** Vorausgefülltes Formular auf GitHub */
    fun url(ctx: Context, topic: String, text: String, crash: String?): String {
        // Punkte verschlüsseln, weil der Link-Filter ".." ablehnt
        fun enc(v: String) = URLEncoder.encode(v, "UTF-8").replace(".", "%2E")
        val title = text.trim().lineSequence().first().take(70)
        return NetGuard.ISSUES_NEW + "?template=bug_report.yml" +
            "&title=" + enc("[$topic] $title") +
            "&device=" + enc(device()) +
            "&android=" + enc(android()) +
            "&controller=" + enc(controller()) +
            "&version=" + enc(version(ctx)) +
            "&what=" + enc(body(topic, text, crash))
    }

    fun share(ctx: Context, topic: String, text: String, crash: String?) {
        try {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "PadDeck: $topic")
                .putExtra(Intent.EXTRA_TEXT, "PadDeck\n${info(ctx)}\n\n${body(topic, text, crash)}")
            ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }
}

@Composable
fun BugDialog(accent: Color, onUrl: (String) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val topics = listOf(
        tr("Steuerung im Spiel", "In-game controls"),
        "Controller",
        tr("Menü", "Launcher"),
        "Twitch",
        tr("Absturz", "Crash"),
        tr("Sonstiges", "Other"),
    )
    val crash = remember { BugReport.crash(ctx) }
    var topic by remember { mutableIntStateOf(if (crash != null) 4 else 0) }
    var text by remember { mutableStateOf("") }
    var addCrash by remember { mutableStateOf(crash != null) }
    val attached = if (addCrash) crash else null
    val ready = text.isNotBlank()
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.7f))
            .clickable(onClick = onClose)
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(16.dp)
                .widthIn(max = 560.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xFF15171C))
                .clickable(enabled = false) {}
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
        ) {
            Text(tr("Fehler melden", "Report a bug"), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                topics.forEachIndexed { i, t -> Pill(t, i == topic) { topic = i } }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(1200) },
                minLines = 3,
                maxLines = 6,
                placeholder = {
                    Text(
                        tr("Was ist passiert? In welchem Spiel?", "What happened? In which game?"),
                        color = Color.White.copy(alpha = 0.4f),
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = accent,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                    cursorColor = accent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            if (crash != null) {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { addCrash = !addCrash }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr("Letzten Absturz anhängen", "Attach last crash"), color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    PadToggle(addCrash, accent)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                tr("Wird angehängt: ", "Attached: ") + BugReport.info(ctx),
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 12.sp,
            )
            Text(
                tr(
                    "GitHub-Meldungen sind öffentlich und brauchen ein GitHub-Konto.",
                    "GitHub reports are public and need a GitHub account.",
                ),
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(16.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill(tr("Abbrechen", "Cancel"), false, onClick = onClose)
                Pill(tr("Teilen", "Share"), false, enabled = ready) {
                    BugReport.share(ctx, topics[topic], text, attached)
                }
                Pill(tr("Weiter zu GitHub", "Continue to GitHub"), true, enabled = ready) {
                    onUrl(BugReport.url(ctx, topics[topic], text, attached))
                    if (attached != null) BugReport.clearCrash(ctx)
                }
            }
        }
    }
}

@Composable
private fun Pill(text: String, active: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val a = if (enabled) 1f else 0.4f
    Box(
        Modifier
            .clip(CircleShape)
            .background(if (active) Color.White.copy(alpha = a) else Color.White.copy(alpha = 0.15f * a))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Text(
            text,
            color = if (active) Color(0xFF111111) else Color.White.copy(alpha = a),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}
