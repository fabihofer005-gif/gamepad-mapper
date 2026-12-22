package io.github.sds100.keymapper.base.padmapper

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.lifecycleScope
import com.pedro.common.ConnectChecker
import com.pedro.encoder.input.sources.audio.AudioSource
import com.pedro.encoder.input.sources.audio.MicrophoneSource
import com.pedro.encoder.input.sources.audio.MixAudioSource
import com.pedro.encoder.input.sources.audio.SilenceAudioSource
import com.pedro.encoder.input.sources.video.ScreenSource
import com.pedro.library.generic.GenericStream
import com.pedro.library.util.BitrateAdapter
import kotlinx.coroutines.launch

/** Einstellungen → Twitch (dieselben Werte wie im Startfenster) */
object LivePrefs {
    /** Compose-Zustand, damit die Einstellungen sofort neu gezeichnet werden */
    private var ver by mutableIntStateOf(0)

    private fun p(ctx: Context) = ctx.getSharedPreferences("live", Context.MODE_PRIVATE)

    fun flag(ctx: Context, key: String): Boolean {
        @Suppress("UNUSED_EXPRESSION")
        ver
        return p(ctx).getBoolean(key, true)
    }

    fun toggle(ctx: Context, key: String) {
        p(ctx).edit().putBoolean(key, !p(ctx).getBoolean(key, true)).apply()
        ver++
    }

    fun quality(ctx: Context): Int {
        @Suppress("UNUSED_EXPRESSION")
        ver
        return p(ctx).getInt("quality", 0).coerceIn(0, Live.QUALITIES.size - 1)
    }

    /** Eigener Titel des Spiels, sonst der allgemeine (pkg leer), sonst ein Vorschlag */
    fun title(ctx: Context, pkg: String, label: String): String {
        @Suppress("UNUSED_EXPRESSION")
        ver
        fun auto(german: Boolean) = label.ifEmpty { "Mobile Gaming" } + if (german) " mit Controller am Handy" else " with a controller on mobile"
        // Früher wurde auch der Vorschlag gespeichert; der zählt nicht als eigener Titel
        val own = p(ctx).getString("title_$pkg", null)?.takeIf { it.isNotBlank() && it != auto(true) && it != auto(false) }
        return own ?: p(ctx).getString("title_", null)?.takeIf { it.isNotBlank() } ?: auto(!Lang.en)
    }

    fun setTitle(ctx: Context, pkg: String, t: String) {
        p(ctx).edit().apply { if (t.isBlank()) remove("title_$pkg") else putString("title_$pkg", t) }.apply()
        ver++
    }

    fun setQuality(ctx: Context, i: Int) {
        p(ctx).edit().putInt("quality", i).apply()
        ver++
    }

    /** Gefolgte Streamer in der Glocke melden, wenn sie live gehen */
    const val FOLLOW = "follow_live"
    const val MIC = "mic"
    const val TEST = "test"

    /** „Nicht stören“, solange gestreamt wird */
    const val DND = "dnd"

    /** Leistungs-Overlay, 🎮-Knopf und kurze Hinweise beim Streamen weglassen */
    const val CLEAN = "clean"

    /** Bild schwarz schalten, wenn man das Spiel verlässt */
    const val PRIVATE = "private"

    /** LIVE-Anzeige mit Zeit und Zuschauern; aus = nur ein Punkt */
    const val PILL = "pill"
}

/** Zustand der eigenen Twitch-Übertragung */
object Live {
    enum class State { OFF, CONNECTING, LIVE, RETRY }

    class Quality(val label: String, val w: Int, val h: Int, val fps: Int, val bitrate: Int)

    val QUALITIES = listOf(
        Quality("720p · 30 FPS", 1280, 720, 30, 3_000_000),
        Quality("720p · 60 FPS", 1280, 720, 60, 4_500_000),
        Quality("1080p · 30 FPS", 1920, 1080, 30, 4_500_000),
        Quality("1080p · 60 FPS", 1920, 1080, 60, 6_000_000),
    )

    var state by mutableStateOf(State.OFF)
        internal set
    var test = false
        internal set
    var viewers = -1
        internal set
    var micOn = true
        internal set
    internal var liveSince = 0L

    /** Bild von Hand verborgen (Schnellmenü) */
    var hidden = false
        private set

    /** Bild gerade schwarz – von Hand oder weil kein Spiel im Vordergrund ist */
    var black = false
        private set

    fun toggleHidden(ctx: Context, inGame: Boolean) {
        hidden = !hidden
        updateVideo(ctx, inGame)
    }

    fun updateVideo(ctx: Context, inGame: Boolean) {
        black = hidden || (!inGame && LivePrefs.flag(ctx, LivePrefs.PRIVATE))
        service?.applyVideo()
    }

    internal fun resetVideo(ctx: Context) {
        hidden = false
        // Beim Start liegt noch das Startfenster über dem Spiel
        black = LivePrefs.flag(ctx, LivePrefs.PRIVATE)
    }

    /** Übergabe an den Dienst nur im Speicher (Stream-Schlüssel nie in Intents oder Dateien) */
    internal class Job(val code: Int, val data: Intent, val key: String, val q: Quality, val test: Boolean, val mic: Boolean, val audio: Boolean)

    internal var job: Job? = null
    internal var service: LiveService? = null

    val on get() = state != State.OFF

    fun stop() {
        service?.end(tr("Stream beendet", "Stream ended"))
    }

    fun toggleMic() {
        micOn = !micOn
        service?.applyMic()
    }

    fun pill(full: Boolean): String {
        if (!full && state == State.LIVE) return "●" + (if (black) "  " + tr("Bild aus", "Video off") else "") + if (!micOn) "  " + tr("Mikro aus", "Mic off") else ""
        val sb = StringBuilder(if (test) "● TEST" else "● LIVE")
        when (state) {
            State.CONNECTING -> sb.append("  ").append(tr("verbindet …", "connecting …"))
            State.RETRY -> sb.append("  ").append(tr("verbindet neu …", "reconnecting …"))
            else -> {
                val s = ((SystemClock.elapsedRealtime() - liveSince) / 1000).coerceAtLeast(0)
                sb.append("  ").append(if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60))
                if (!test && viewers >= 0) sb.append("  👁 ").append(viewers)
            }
        }
        if (black) sb.append("  ").append(tr("Bild aus", "Video off"))
        if (!micOn) sb.append("  ").append(tr("Mikro aus", "Mic off"))
        return sb.toString()
    }
}

/** Überträgt Bildschirm, Spielton und Mikrofon an Twitch (Bibliothek: RootEncoder, Apache-2.0). */
class LiveService : Service(), ConnectChecker {
    companion object {
        private const val CHANNEL = "padmapper_live"
        private const val NOTE_ID = 7301

        /** Twitchs Standard-Server (wählt selbst den nächsten), verschlüsselt */
        private const val INGEST = "rtmps://ingest.global-contribute.live-video.net:443/app/"
    }

    private val handler = Handler(Looper.getMainLooper())
    private var stream: GenericStream? = null
    private var projection: MediaProjection? = null
    private var audio: AudioSource? = null
    private var key = ""
    private var ended = false
    private val adapter = BitrateAdapter { stream?.setVideoBitrateOnFly(it) }

    private val viewerTick = object : Runnable {
        override fun run() {
            if (ended) return
            if (Live.state == Live.State.LIVE && !Live.test) Twitch.ownViewers(this@LiveService) { Live.viewers = it }
            handler.postDelayed(this, 45_000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val job = Live.job
        Live.job = null
        if (job == null || stream != null) {
            if (stream == null) stopSelf()
            return START_NOT_STICKY
        }
        Live.service = this
        try {
            begin(job)
        } catch (e: Exception) {
            end(tr("Stream konnte nicht starten", "Stream couldn't start") + ": " + (e.message ?: e.javaClass.simpleName).replace(job.key, "…"))
        }
        return START_NOT_STICKY
    }

    private fun begin(job: Live.Job) {
        getSystemService(NotificationManager::class.java)
            ?.createNotificationChannel(NotificationChannel(CHANNEL, "Live-Stream", NotificationManager.IMPORTANCE_LOW))
        val note = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(io.github.sds100.keymapper.base.R.drawable.ic_paddeck_note)
            .setContentTitle(tr("PadDeck streamt auf Twitch", "PadDeck is streaming to Twitch"))
            .setOngoing(true)
            .build()
        var types = 0
        if (Build.VERSION.SDK_INT >= 29) types = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        if (Build.VERSION.SDK_INT >= 30 && job.audio) types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        ServiceCompat.startForeground(this, NOTE_ID, note, types)

        val mp = getSystemService(MediaProjectionManager::class.java).getMediaProjection(job.code, job.data)
            ?: throw IllegalStateException("MediaProjection")
        projection = mp
        // Nutzer beendet die Aufnahme über Android oder sperrt das Handy
        val stopped = object : MediaProjection.Callback() {
            override fun onStop() {
                handler.post { end(tr("Aufnahme von Android beendet", "Capture stopped by Android")) }
            }
        }
        key = job.key
        Live.test = job.test
        Live.micOn = job.mic
        Live.viewers = -1
        Live.resetVideo(this)
        Live.state = Live.State.CONNECTING
        val a: AudioSource = when {
            !job.audio -> SilenceAudioSource()
            Build.VERSION.SDK_INT >= 29 -> MixAudioSource(mp)
            else -> MicrophoneSource()
        }
        audio = a
        val s = GenericStream(this, this, ScreenSource(this, mp, stopped), a)
        stream = s
        // Bildschirmaufnahme liefert nur bei Änderungen Bilder – sonst steht der Stream still
        s.getGlInterface().setForceRender(true, 15)
        s.getStreamClient().setLogs(false)
        s.getStreamClient().setReTries(20)
        val q = job.q
        if (!s.prepareVideo(q.w, q.h, q.bitrate, q.fps, 2)) throw IllegalStateException("Video ${q.label}")
        if (!s.prepareAudio(48_000, true, 160_000)) throw IllegalStateException("Audio")
        adapter.setMaxBitrate(q.bitrate)
        s.startStream(INGEST + key + if (job.test) "?bandwidthtest=true" else "")
        applyMic()
        applyVideo()
        handler.postDelayed(viewerTick, 30_000L)
    }

    fun applyVideo() {
        val gl = stream?.getGlInterface() ?: return
        if (Live.black != gl.isVideoMuted()) if (Live.black) gl.muteVideo() else gl.unMuteVideo()
    }

    fun applyMic() {
        when (val a = audio) {
            is MixAudioSource -> if (Build.VERSION.SDK_INT >= 29) a.microphoneVolume = if (Live.micOn) 1f else 0f
            is MicrophoneSource -> if (Live.micOn) a.unMute() else a.mute()
            else -> {}
        }
    }

    fun end(msg: String) {
        if (ended) return
        ended = true
        handler.removeCallbacks(viewerTick)
        try {
            stream?.release()
        } catch (_: Exception) {
        }
        stream = null
        audio = null
        try {
            projection?.stop()
        } catch (_: Exception) {
        }
        projection = null
        key = ""
        Live.state = Live.State.OFF
        Live.service = null
        GamepadMode.instance?.notice(msg)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        end(tr("Stream beendet", "Stream ended"))
        super.onDestroy()
    }

    override fun onConnectionStarted(url: String) {}

    override fun onConnectionSuccess() {
        handler.post {
            if (ended) return@post
            if (Live.liveSince == 0L || Live.state == Live.State.CONNECTING) Live.liveSince = SystemClock.elapsedRealtime()
            val first = Live.state == Live.State.CONNECTING
            Live.state = Live.State.LIVE
            if (first) {
                GamepadMode.instance?.notice(
                    if (Live.test) tr("Testlauf läuft – niemand sieht ihn", "Test run active – nobody can see it") else tr("Du bist live!", "You're live!"),
                )
            }
        }
    }

    override fun onConnectionFailed(reason: String) {
        val r = if (key.isEmpty()) reason else reason.replace(key, "…")
        handler.post {
            if (ended) return@post
            if (stream?.getStreamClient()?.reTry(4000L, reason, null) == true) {
                // Noch nie verbunden: weiter „verbindet“ anzeigen
                if (Live.state == Live.State.LIVE) Live.state = Live.State.RETRY
            } else {
                end(tr("Verbindung zu Twitch verloren", "Lost connection to Twitch") + " (${r.take(80)})")
            }
        }
    }

    override fun onNewBitrate(bitrate: Long) {
        val s = stream ?: return
        adapter.adaptBitrate(bitrate, s.getStreamClient().hasCongestion())
    }

    override fun onDisconnect() {}

    override fun onAuthError() {
        handler.post { end(tr("Twitch hat den Stream abgelehnt", "Twitch rejected the stream")) }
    }

    override fun onAuthSuccess() {}
}

// =====================================================================
//  Startfenster über dem Spiel
// =====================================================================

class LiveActivity : ComponentActivity() {
    companion object {
        /** Kategorien, deren App-Name bei Twitch anders heißt */
        private val CATEGORY = mapOf("com.activision.callofduty.shooter" to "Call of Duty: Mobile")
    }

    private val prefs by lazy { getSharedPreferences("live", Context.MODE_PRIVATE) }
    private var pkg = ""
    private var label = ""

    private var title by mutableStateOf("")
    private var opened = ""

    /** Nur den Titel ändern, kein neuer Stream */
    private var titleOnly = false
    private var typing by mutableStateOf(false)
    private val rootFocus = FocusRequester()
    private val fieldFocus = FocusRequester()
    private var showKeys: () -> Unit = {}
    private var quality by mutableIntStateOf(0)
    private var mic by mutableStateOf(true)

    /** Erster Versuch ist absichtlich ein Testlauf: nichts geht aus Versehen öffentlich */
    private var test by mutableStateOf(true)
    private var busy by mutableStateOf(false)
    private var msg by mutableStateOf<String?>(null)
    private var sel by mutableIntStateOf(4)
    private var streamKey = ""

    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { askCapture() }

    private val askScreen = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val data = r.data
        if (r.resultCode == Activity.RESULT_OK && data != null) go(r.resultCode, data) else busy = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pkg = intent.getStringExtra("pkg") ?: ""
        label = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (_: Exception) {
            ""
        }
        titleOnly = intent.getBooleanExtra("title", false)
        title = LivePrefs.title(this, pkg, label)
        opened = title
        quality = prefs.getInt("quality", 0).coerceIn(0, Live.QUALITIES.size - 1)
        mic = prefs.getBoolean("mic", true)
        test = prefs.getBoolean("test", true)
        Twitch.init(this)
        val accent = UiPrefs.load(this).accentColor()
        setContent { Panel(accent) }
    }

    override fun onStop() {
        super.onStop()
        // Abgebrochen, gespeichert oder live gegangen: zurück im Spiel. pkg ist leer, wenn es aus den Einstellungen kam
        if (isFinishing && pkg.isNotEmpty()) GamepadMode.instance?.backToGame(pkg)
    }

    private fun openTwitch(url: String) {
        if (!NetGuard.isLinkOk(url)) return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }

    private fun micGranted() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun start() {
        if (busy || Live.on) return
        busy = true
        msg = null
        keepTitle()
        prefs.edit().putInt("quality", quality).putBoolean("mic", mic).putBoolean("test", test).apply()
        lifecycleScope.launch {
            val k = Twitch.streamKey(this@LiveActivity)
            if (k == null) {
                busy = false
                msg = Twitch.error ?: tr("Twitch hat keinen Stream-Schlüssel geliefert", "Twitch didn't return a stream key")
                return@launch
            }
            streamKey = k
            if (micGranted()) askCapture() else askMic.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun askCapture() {
        try {
            askScreen.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent())
        } catch (_: Exception) {
            busy = false
            msg = tr("Bildschirmaufnahme nicht möglich", "Screen capture isn't available")
        }
    }

    private fun go(code: Int, data: Intent) {
        lifecycleScope.launch {
            // Titel und Kategorie nur bei echten Streams ändern
            if (!test && !Twitch.setChannel(this@LiveActivity, title, CATEGORY[pkg] ?: label)) {
                GamepadMode.instance?.notice(tr("Titel/Kategorie konnten nicht gesetzt werden", "Couldn't set title/category"))
            }
            Live.job = Live.Job(code, data, streamKey, Live.QUALITIES[quality], test, mic, micGranted())
            streamKey = ""
            try {
                startForegroundService(Intent(this@LiveActivity, LiveService::class.java))
                finish()
            } catch (_: Exception) {
                Live.job = null
                busy = false
                msg = tr("Stream konnte nicht starten", "Stream couldn't start")
            }
        }
    }

    /** Nur der Titel: aus den Einstellungen oder während des Streams */
    private fun saveTitle() {
        if (busy) return
        keepTitle()
        if (!Live.on || Live.test) {
            finish()
            return
        }
        busy = true
        msg = null
        lifecycleScope.launch {
            // Leere Kategorie = die laufende bleibt
            val ok = Twitch.setChannel(this@LiveActivity, title.trim(), "")
            busy = false
            if (ok) {
                GamepadMode.instance?.notice(tr("Stream-Titel geändert", "Stream title changed"))
                finish()
            } else {
                msg = Twitch.error ?: tr("Twitch hat den Titel nicht angenommen", "Twitch didn't accept the title")
            }
        }
    }

    /** Nur selbst geschriebene Titel merken; leer = wieder der Vorschlag */
    private fun keepTitle() {
        title = title.trim()
        if (title == opened) return
        LivePrefs.setTitle(this, pkg, title)
        if (title.isEmpty()) title = LivePrefs.title(this, pkg, label)
        opened = title
    }

    private fun edit() {
        GamepadMode.instance?.keyboardForTyping()
        try {
            fieldFocus.requestFocus()
        } catch (_: Exception) {
        }
        showKeys()
    }

    private fun act(i: Int, d: Int) {
        if (busy) return
        when (i) {
            0 -> if (d == 0) edit()
            1 -> quality = (quality + (if (d < 0) Live.QUALITIES.size - 1 else 1)) % Live.QUALITIES.size
            2 -> mic = !mic
            3 -> test = !test
            4 -> if (d == 0) if (titleOnly) saveTitle() else start()
        }
    }

    private fun onKey(code: Int): Boolean {
        val confirm = code == KeyEvent.KEYCODE_BUTTON_A || code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
        if (code == KeyEvent.KEYCODE_BUTTON_B) {
            SoundFx.back()
            finish()
            return true
        }
        if (!Twitch.canStream && !titleOnly) {
            if (confirm) Twitch.login(this, stream = true) { openTwitch(it) }
            return confirm
        }
        // Im Textfeld gehören ◀ ▶ dem Cursor; ▲ ▼ verlassen es
        if (typing) {
            if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) return false
            if (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN) rootFocus.requestFocus()
        }
        when {
            confirm -> {
                SoundFx.confirm()
                act(sel, 0)
            }
            code == KeyEvent.KEYCODE_DPAD_UP -> {
                sel = if (titleOnly) 4 - sel else (sel + 4) % 5
                SoundFx.move()
            }
            code == KeyEvent.KEYCODE_DPAD_DOWN -> {
                sel = if (titleOnly) 4 - sel else (sel + 1) % 5
                SoundFx.move()
            }
            code == KeyEvent.KEYCODE_DPAD_LEFT -> act(sel, -1)
            code == KeyEvent.KEYCODE_DPAD_RIGHT -> act(sel, 1)
            else -> return false
        }
        return true
    }

    @Composable
    private fun Panel(accent: Color) {
        val focus = rootFocus
        val keys = LocalSoftwareKeyboardController.current
        showKeys = { keys?.show() }
        LaunchedEffect(Unit) {
            try {
                focus.requestFocus()
            } catch (_: Exception) {
            }
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .imePadding()
                .focusRequester(focus)
                .focusable()
                .onPreviewKeyEvent { ev -> ev.type == KeyEventType.KeyDown && onKey(ev.nativeKeyEvent.keyCode) },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .padding(20.dp)
                    .widthIn(max = 520.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF1A1C22))
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
            ) {
                Text(if (titleOnly) tr("Stream-Titel", "Stream title") else tr("Live auf Twitch", "Go live on Twitch"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                if (titleOnly) {
                    Text(
                        when {
                            Live.on && !Live.test -> tr("Gilt sofort für den laufenden Stream.", "Applies to the running stream right away.")
                            pkg.isEmpty() -> tr("Gilt für alle Spiele ohne eigenen Titel. Leer lassen = PadDeck schlägt einen vor.", "Used for all games without their own title. Leave empty and PadDeck suggests one.")
                            else -> tr("Wird beim nächsten Stream verwendet.", "Used for your next stream.")
                        },
                        color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp,
                    )
                    TitleField(accent)
                    Entry(4, if (busy) tr("Einen Moment …", "One moment …") else tr("Speichern", "Save"), "", accent, big = true)
                    msg?.let { Text(it, color = WarnAmber, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp)) }
                    if (InputMode.touch) CancelText()
                    return@Column
                }
                if (!Twitch.canStream) {
                    LoginPart(accent)
                    return@Column
                }
                Text(
                    Twitch.user + "  ·  " + tr(
                        "Zuschauer sehen alles auf dem Bildschirm, auch Benachrichtigungen.",
                        "Viewers see everything on your screen, including notifications.",
                    ),
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 13.sp,
                )
                if (Build.VERSION.SDK_INT >= 34) {
                    Text(
                        tr(
                            "Tipp: Wähle gleich „Eine einzelne App“ und dein Spiel. Dann sind Benachrichtigungen und PadDeck-Einblendungen nicht im Stream.",
                            "Tip: choose \"A single app\" and your game in the next step. Notifications and PadDeck overlays then stay out of the stream.",
                        ),
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                TitleField(accent)
                if (test) {
                    Text(
                        tr("Beim Testlauf bleibt der Titel auf Twitch unverändert.", "A test run doesn't change the title on Twitch."),
                        color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 4.dp),
                    )
                }
                Entry(1, tr("Qualität", "Quality"), "◀  " + Live.QUALITIES[quality].label + "  ▶", accent)
                Entry(2, tr("Mikrofon", "Microphone"), "", accent, sw = mic)
                Entry(3, tr("Testlauf (niemand sieht zu)", "Test run (nobody can watch)"), "", accent, sw = test)
                Entry(
                    4,
                    when {
                        busy -> tr("Einen Moment …", "One moment …")
                        test -> tr("Testlauf starten", "Start test run")
                        else -> tr("Jetzt live gehen", "Go live now")
                    },
                    "", accent, big = true,
                )
                msg?.let { Text(it, color = WarnAmber, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp)) }
                if (InputMode.touch) {
                    CancelText()
                } else {
                    Text(
                        trk("▲▼ wählen   ◀▶ ändern   A ok   B abbrechen", "▲▼ select   ◀▶ change   A ok   B cancel"),
                        color = Color.White.copy(alpha = 0.4f),
                        fontSize = 11.sp,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        }
    }

    @Composable
    private fun CancelText() {
        Text(
            tr("Abbrechen", "Cancel"),
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 15.sp,
            modifier = Modifier.padding(top = 10.dp).clickable { finish() }.padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }

    @Composable
    private fun TitleField(accent: Color) {
        val keys = LocalSoftwareKeyboardController.current
        val on = sel == 0 && !InputMode.touch
        OutlinedTextField(
            value = title,
            onValueChange = { title = it.replace('\n', ' ').take(140) },
            enabled = !busy,
            label = { Text(tr("Titel", "Title") + "  ${title.length}/140") },
            maxLines = 3,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                keys?.hide()
                rootFocus.requestFocus()
                sel = 4
            }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                disabledTextColor = Color.White.copy(alpha = 0.6f),
                focusedBorderColor = accent,
                unfocusedBorderColor = Color.White.copy(alpha = if (on) 0.9f else 0.3f),
                focusedLabelColor = Color.White.copy(alpha = 0.8f),
                unfocusedLabelColor = Color.White.copy(alpha = 0.6f),
                cursorColor = Color.White,
            ),
            modifier = Modifier
                .padding(top = 6.dp)
                .fillMaxWidth()
                .focusRequester(fieldFocus)
                .onFocusChanged {
                    if (it.isFocused && !typing) {
                        sel = 0
                        GamepadMode.instance?.keyboardForTyping()
                    }
                    typing = it.isFocused
                },
        )
    }

    @Composable
    private fun LoginPart(accent: Color) {
        val code = Twitch.code
        Text(
            if (code == null) {
                tr(
                    "Zum Streamen braucht PadDeck einmal zusätzliche Rechte: deinen Stream-Schlüssel lesen sowie Titel und Kategorie ändern.",
                    "To stream, PadDeck needs extra permissions once: read your stream key and change title and category.",
                )
            } else {
                tr(
                    "Bestätige auf der Twitch-Seite und komm hierher zurück. Oder gib den Code auf twitch.tv/activate ein:",
                    "Confirm on the Twitch page and come back here. Or enter the code at twitch.tv/activate:",
                )
            },
            color = Color.White.copy(alpha = 0.72f),
            fontSize = 14.sp,
        )
        if (code != null) {
            Text(code, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp, modifier = Modifier.padding(top = 10.dp))
        }
        Twitch.error?.let { Text(it, color = WarnAmber, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp)) }
        Text(
            if (code == null) trk("A  Mit Twitch verbinden", "A  Connect with Twitch") else trk("A  Twitch-Seite öffnen", "A  Open Twitch page"),
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .padding(top = 16.dp)
                .clip(RoundedCornerShape(50))
                .background(accent.copy(alpha = 0.45f))
                .clickable { Twitch.login(this@LiveActivity, stream = true) { openTwitch(it) } }
                .padding(horizontal = 22.dp, vertical = 10.dp),
        )
    }

    @Composable
    private fun Entry(i: Int, name: String, value: String, accent: Color, big: Boolean = false, sw: Boolean? = null) {
        val on = sel == i
        val shape = RoundedCornerShape(12.dp)
        Row(
            Modifier
                .padding(top = if (big) 12.dp else 4.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(if (big) Color(0xFF9146FF).copy(alpha = 0.85f) else if (on) accent.copy(alpha = 0.25f) else Color.Transparent)
                .border(1.5.dp, if (on) Color.White.copy(alpha = 0.8f) else Color.Transparent, shape)
                .clickable {
                    sel = i
                    SoundFx.confirm()
                    act(i, 0)
                }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(name, color = Color.White, fontSize = 16.sp, fontWeight = if (big) FontWeight.SemiBold else FontWeight.Normal)
            Text(
                value,
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier.weight(1f).padding(start = 12.dp),
            )
            if (sw != null) PadToggle(sw, accent)
        }
    }
}
