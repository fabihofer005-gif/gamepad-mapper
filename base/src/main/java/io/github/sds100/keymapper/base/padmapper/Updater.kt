package io.github.sds100.keymapper.base.padmapper

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Update direkt aus der App: lädt die APK aus dem eigenen GitHub-Release, prüft Prüfsumme und Paketname
 * und übergibt sie an Androids Installation. Android selbst lässt nur Updates mit demselben Signaturschlüssel zu.
 */
object Updater {
    enum class State { IDLE, PERMISSION, LOADING, INSTALLING, ERROR }

    var state by mutableStateOf(State.IDLE)
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var message by mutableStateOf("")
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private const val MAX = 200L * 1024 * 1024

    private fun file(ctx: Context) = File(File(ctx.cacheDir, "update").apply { mkdirs() }, "PadDeck.apk")

    fun start(ctx: Context, u: UpdateCheck.Update) {
        if (state == State.LOADING || state == State.INSTALLING) return
        val app = ctx.applicationContext
        if (!app.packageManager.canRequestPackageInstalls()) {
            state = State.PERMISSION
            return
        }
        state = State.LOADING
        progress = 0f
        job = scope.launch {
            try {
                val f = withContext(Dispatchers.IO) { download(app, u) }
                state = State.INSTALLING
                withContext(Dispatchers.IO) { install(app, f) }
            } catch (e: CancellationException) {
                state = State.IDLE
                throw e
            } catch (e: Exception) {
                fail(if (e is SecurityException) e.message.orEmpty() else tr("Laden hat nicht geklappt – Internet prüfen", "Download failed – check your connection"))
            }
        }
    }

    fun cancel() {
        if (state == State.LOADING) job?.cancel()
        if (state != State.INSTALLING) state = State.IDLE
    }

    internal fun fail(text: String) {
        message = text
        state = State.ERROR
    }

    internal fun idle() {
        state = State.IDLE
    }

    /** Aus den Android-Einstellungen zurück: war die Erlaubnis der Grund fürs Warten, gleich weitermachen */
    fun onResume(ctx: Context) {
        if (state == State.PERMISSION && ctx.packageManager.canRequestPackageInstalls()) {
            state = State.IDLE
            UpdateCheck.available.value?.let { start(ctx, it) }
        }
    }

    fun openPermission(ctx: Context) {
        try {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: Exception) {
        }
    }

    private suspend fun download(ctx: Context, u: UpdateCheck.Update): File = withContext(Dispatchers.IO) {
        val out = file(ctx)
        val c = NetGuard.openRelease(u.url)
        val sha = MessageDigest.getInstance("SHA-256")
        try {
            val total = c.contentLengthLong
            if (c.responseCode != 200 || total > MAX) throw IllegalStateException()
            // Nach der Weiterleitung muss es weiter GitHub sein
            if (!NetGuard.isReleaseHost(c.url.toString())) throw IllegalStateException()
            c.inputStream.use { input ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    var got = 0L
                    while (true) {
                        ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        got += n
                        if (got > MAX) throw IllegalStateException()
                        o.write(buf, 0, n)
                        sha.update(buf, 0, n)
                        if (total > 0) progress = got.toFloat() / total
                    }
                    if (total > 0 && got != total) throw IllegalStateException()
                }
            }
        } finally {
            c.disconnect()
        }
        val sum = sha.digest().joinToString("") { "%02x".format(it) }
        if (u.sha256.isNotEmpty() && sum != u.sha256) {
            out.delete()
            throw SecurityException(tr("Datei beschädigt – bitte nochmal versuchen", "File damaged – please try again"))
        }
        val info = ctx.packageManager.getPackageArchiveInfo(out.absolutePath, 0)
        if (info?.packageName != ctx.packageName) {
            out.delete()
            throw SecurityException(tr("Das ist kein PadDeck-Update", "This is not a PadDeck update"))
        }
        out
    }

    private fun install(ctx: Context, f: File) {
        val pi = ctx.packageManager.packageInstaller
        // Reste abgebrochener Versuche aufräumen
        pi.mySessions.forEach {
            try {
                pi.abandonSession(it.sessionId)
            } catch (_: Exception) {
            }
        }
        val p = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        p.setAppPackageName(ctx.packageName)
        p.setSize(f.length())
        // Android 12+: hat PadDeck sich schon einmal selbst aktualisiert, entfällt die Rückfrage
        if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = pi.createSession(p)
        pi.openSession(id).use { s ->
            s.openWrite("PadDeck", 0, f.length()).use { o ->
                f.inputStream().use { it.copyTo(o) }
                s.fsync(o)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val cb = PendingIntent.getBroadcast(ctx, id, Intent(ctx, UpdateReceiver::class.java), flags)
            s.commit(cb.intentSender)
        }
    }
}

/** Rückmeldung von Androids Installation (nicht exportiert) */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val ask = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                try {
                    ctx.startActivity(ask!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {
                    Updater.fail(tr("Installation konnte nicht geöffnet werden", "Couldn't open the installer"))
                }
            }
            PackageInstaller.STATUS_SUCCESS -> Updater.idle()
            PackageInstaller.STATUS_FAILURE_ABORTED -> Updater.idle()
            PackageInstaller.STATUS_FAILURE_STORAGE -> Updater.fail(tr("Zu wenig Speicherplatz", "Not enough storage"))
            PackageInstaller.STATUS_FAILURE_BLOCKED -> Updater.fail(
                tr("Vom Handy blockiert – bei Samsung „Automatische Sperre“ ausschalten", "Blocked by the phone – on Samsung turn off \"Auto Blocker\""),
            )
            else -> Updater.fail(tr("Installation fehlgeschlagen", "Installation failed"))
        }
    }
}

class UpdatePanel(private val u: UpdateCheck.Update, private val ctx: Context, private val openUrl: (String) -> Unit) : Panel() {
    private fun go() {
        SoundFx.confirm()
        if (Updater.state == Updater.State.PERMISSION) Updater.openPermission(ctx) else Updater.start(ctx, u)
    }

    private fun browser() {
        SoundFx.confirm()
        Panels.close()
        openUrl(u.url)
    }

    override fun closed() = Updater.cancel()

    override fun key(code: Int, repeat: Int): Boolean {
        if (repeat > 0) return true
        when (code) {
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> go()
            KeyEvent.KEYCODE_BUTTON_X -> browser()
            else -> return false
        }
        return true
    }

    @Composable
    override fun Content(accent: Color) {
        val local = LocalContext.current
        val st = Updater.state
        PanelCard(
            tr("PadDeck-Update", "PadDeck update"),
            trk("A Installieren   X Im Browser laden   B Später", "A Install   X Download in browser   B Later"),
        ) {
            Text("KM-${UpdateCheck.currentNumber(local)}  →  KM-${u.number}" + if (u.test) tr("  (Test)", "  (test)") else "", color = accent, fontSize = 18.sp)
            Text(
                when (st) {
                    Updater.State.IDLE -> tr("Belegungen und Einstellungen bleiben erhalten.", "Your mappings and settings stay.")
                    Updater.State.PERMISSION -> tr(
                        "Einmalig nötig: Erlaube PadDeck auf der nächsten Seite, Apps zu installieren. Danach geht es von selbst weiter.",
                        "Needed once: allow PadDeck to install apps on the next page. It continues by itself afterwards.",
                    )
                    Updater.State.LOADING -> tr("Wird geladen … ${(Updater.progress * 100).toInt()} %", "Downloading … ${(Updater.progress * 100).toInt()} %")
                    Updater.State.INSTALLING -> tr("Wird installiert – PadDeck startet danach neu.", "Installing – PadDeck restarts afterwards.")
                    Updater.State.ERROR -> Updater.message
                },
                color = if (st == Updater.State.ERROR) Color(0xFFFFB74D) else Color.White.copy(alpha = 0.75f),
                fontSize = 14.sp,
                modifier = Modifier.padding(top = 8.dp),
            )
            if (st == Updater.State.LOADING || st == Updater.State.INSTALLING) {
                Box(
                    Modifier
                        .padding(top = 14.dp)
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.15f)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(if (st == Updater.State.INSTALLING) 1f else Updater.progress.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(accent),
                    )
                }
            } else {
                PanelButtons {
                    PanelButton(tr("Später", "Later"), false) { Panels.close() }
                    PanelButton(
                        when (st) {
                            Updater.State.PERMISSION -> tr("Erlauben", "Allow")
                            Updater.State.ERROR -> tr("Nochmal", "Try again")
                            else -> tr("Installieren", "Install")
                        },
                        true,
                    ) { go() }
                }
            }
        }
    }
}
