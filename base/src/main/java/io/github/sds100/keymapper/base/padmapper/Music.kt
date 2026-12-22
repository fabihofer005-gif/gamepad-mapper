package io.github.sds100.keymapper.base.padmapper

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.KeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.delay

/**
 * Android zeigt laufende Musik nur Apps mit Benachrichtigungszugriff. Dieser Dienst liest nichts:
 * im Manifest sind alle Benachrichtigungsarten abgeschaltet (ab Android 12), und hier wird keine verarbeitet.
 */
class MusicAccess : NotificationListenerService()

/** Steuert die Musik, die gerade in einer anderen App läuft (Spotify, YouTube Music …) */
object Music {
    class Track(val title: String, val artist: String, val art: ImageBitmap?, val duration: Long, val pkg: String, val app: String)

    var track by mutableStateOf<Track?>(null)
        private set
    var playing by mutableStateOf(false)
        private set

    /** Als Nächstes (nicht jede App verrät das) */
    var queue by mutableStateOf<List<MediaSession.QueueItem>>(emptyList())
        private set

    private var manager: MediaSessionManager? = null
    private var ctl: MediaController? = null
    private var app: Context? = null
    private val main = Handler(Looper.getMainLooper())

    private fun component(ctx: Context) = ComponentName(ctx.packageName, "io.github.sds100.keymapper.base.padmapper.MusicAccess")

    fun allowed(ctx: Context): Boolean = try {
        Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners").orEmpty()
            .split(':').any { ComponentName.unflattenFromString(it) == component(ctx) }
    } catch (_: Exception) {
        false
    }

    /** Mehrmals aufrufbar; verbindet sich, sobald die Freigabe da ist */
    fun init(ctx: Context) {
        val c = ctx.applicationContext
        app = c
        if (manager != null) {
            // Freigabe wieder entzogen
            if (!allowed(c)) release() else refresh()
            return
        }
        if (!allowed(c)) return
        try {
            val m = c.getSystemService(MediaSessionManager::class.java) ?: return
            m.addOnActiveSessionsChangedListener(listener, component(c), main)
            manager = m
            pick(m.getActiveSessions(component(c)))
        } catch (_: SecurityException) {
        }
    }

    private fun release() {
        manager?.removeOnActiveSessionsChangedListener(listener)
        manager = null
        attach(null)
    }

    private fun refresh() {
        val c = app ?: return
        try {
            pick(manager?.getActiveSessions(component(c)))
        } catch (_: SecurityException) {
            release()
        }
    }

    private val listener = MediaSessionManager.OnActiveSessionsChangedListener { pick(it) }

    private fun pick(all: List<MediaController>?) {
        val list = all.orEmpty().filter { it.packageName != app?.packageName }
        val best = list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: list.firstOrNull { it.sessionToken == ctl?.sessionToken }
            ?: list.firstOrNull { it.metadata != null }
        if (best?.sessionToken != ctl?.sessionToken) attach(best) else update()
    }

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = update()
        override fun onMetadataChanged(metadata: MediaMetadata?) = update()
        override fun onQueueChanged(q: MutableList<MediaSession.QueueItem>?) = update()
        override fun onSessionDestroyed() {
            attach(null)
            refresh()
        }
    }

    private fun attach(c: MediaController?) {
        ctl?.unregisterCallback(callback)
        ctl = c
        c?.registerCallback(callback, main)
        update()
    }

    private fun update() {
        val c = ctl
        val md = c?.metadata
        playing = c?.playbackState?.state.let { it == PlaybackState.STATE_PLAYING || it == PlaybackState.STATE_BUFFERING }
        // Eigene Menümusik weglassen, solange richtige Musik läuft
        Ambient.otherMusic(playing)
        if (c == null || md == null) {
            track = null
            queue = emptyList()
            return
        }
        fun text(vararg keys: String) = keys.firstNotNullOfOrNull { md.getString(it)?.takeIf { s -> s.isNotBlank() } }.orEmpty()
        val bmp = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val name = try {
            app!!.packageManager.run { getApplicationLabel(getApplicationInfo(c.packageName, 0)).toString() }
        } catch (_: Exception) {
            tr("App", "app")
        }
        track = Track(
            text(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE).ifEmpty { tr("Unbekannter Titel", "Unknown title") },
            text(MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
            bmp?.asImageBitmap(),
            md.getLong(MediaMetadata.METADATA_KEY_DURATION).coerceAtLeast(0L),
            c.packageName, name,
        )
        val active = c.playbackState?.activeQueueItemId ?: -1L
        val q = c.queue.orEmpty()
        val at = q.indexOfFirst { it.queueId == active }
        queue = if (at >= 0) q.drop(at + 1).take(12) else emptyList()
    }

    /** Aktuelle Stelle im Titel in ms, zwischen zwei Meldungen hochgerechnet */
    fun position(): Long {
        val s = ctl?.playbackState ?: return 0L
        val run = if (s.state == PlaybackState.STATE_PLAYING) ((SystemClock.elapsedRealtime() - s.lastPositionUpdateTime) * s.playbackSpeed).toLong() else 0L
        return (s.position + run).coerceIn(0L, (track?.duration ?: 0L).coerceAtLeast(0L))
    }

    fun toggle() {
        val t = ctl?.transportControls ?: return resume()
        if (playing) t.pause() else t.play()
    }

    /** Playlist unsichtbar in der laufenden Musik-App starten; false = sie bietet das nicht an */
    fun playUri(pkg: String, uri: android.net.Uri): Boolean {
        val c = ctl?.takeIf { it.packageName == pkg } ?: return false
        if ((c.playbackState?.actions ?: 0L) and PlaybackState.ACTION_PLAY_FROM_URI == 0L) return false
        c.transportControls.playFromUri(uri, null)
        return true
    }

    /** Kein Player offen: Android weckt den zuletzt benutzten */
    fun resume() {
        val a = app?.getSystemService(AudioManager::class.java) ?: return
        a.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))
        a.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY))
    }

    fun skip(d: Int) {
        val t = ctl?.transportControls ?: return
        if (d > 0) t.skipToNext() else t.skipToPrevious()
    }

    fun seek(ms: Long) {
        ctl?.transportControls?.seekTo(ms)
    }

    fun jump(i: MediaSession.QueueItem) {
        ctl?.transportControls?.skipToQueueItem(i.queueId)
    }

    fun openAccess(ctx: Context) {
        val list = ArrayList<Intent>()
        if (Build.VERSION.SDK_INT >= 30) {
            list += Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component(ctx).flattenToString())
        }
        list += Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        for (i in list) {
            try {
                ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (_: Exception) {
            }
        }
    }

    private val APPS = listOf(
        "com.spotify.music", "com.google.android.apps.youtube.music", "com.amazon.mp3", "deezer.android.app",
        "com.apple.android.music", "com.aspiro.tidal", "com.soundcloud.android", "com.sec.android.app.music",
    )

    class PlayerApp(val pkg: String, val label: String, val icon: ImageBitmap)

    fun apps(ctx: Context): List<PlayerApp> = APPS.mapNotNull { p ->
        try {
            val pm = ctx.packageManager
            if (pm.getLaunchIntentForPackage(p) == null) return@mapNotNull null
            PlayerApp(p, pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString(), pm.getApplicationIcon(p).toBitmap(128, 128).asImageBitmap())
        } catch (_: Exception) {
            null
        }
    }

    fun openApp(ctx: Context, pkg: String?) {
        val p = pkg ?: track?.pkg ?: apps(ctx).firstOrNull()?.pkg ?: return
        try {
            ctx.packageManager.getLaunchIntentForPackage(p)?.let { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        } catch (_: Exception) {
        }
    }

    /** Tasten im Musik-Reiter; true = verarbeitet */
    fun onKey(ctx: Context, code: Int): Boolean {
        if (code == KeyEvent.KEYCODE_BUTTON_START && allowed(ctx)) {
            SoundFx.confirm()
            Panels.open(SpotifyPanel())
            return true
        }
        if (allowed(ctx) && Playlists.onKey(ctx, code)) return true
        when (code) {
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                SoundFx.confirm()
                if (!allowed(ctx)) openAccess(ctx) else toggle()
            }
            KeyEvent.KEYCODE_BUTTON_X -> {
                SoundFx.confirm()
                openApp(ctx, null)
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                SoundFx.move()
                skip(if (code == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1)
            }
            else -> return false
        }
        return true
    }
}

private fun clock(ms: Long): String = "%d:%02d".format(ms / 60_000, ms / 1000 % 60)

@Composable
private fun RoundButton(icon: ImageVector, label: String, size: Dp, main: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (main) accent else Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = if (main) inkOn(accent) else Color.White, modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
private fun Controls(accent: Color, big: Dp, small: Dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(Icons.Rounded.SkipPrevious, tr("Zurück", "Previous"), small, false, accent) { Music.skip(-1) }
        RoundButton(if (Music.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tr("Abspielen", "Play"), big, true, accent) { Music.toggle() }
        RoundButton(Icons.Rounded.SkipNext, tr("Weiter", "Next"), small, false, accent) { Music.skip(1) }
    }
}

@Composable
private fun Cover(t: Music.Track?, size: Dp, corner: Dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(corner)).background(Color.White.copy(alpha = 0.08f)),
        contentAlignment = Alignment.Center,
    ) {
        val a = t?.art
        if (a != null) {
            Image(a, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.White.copy(alpha = 0.4f), modifier = Modifier.size(size * 0.4f))
        }
    }
}

/** Schmale Leiste fürs Kontrollzentrum */
@Composable
fun MusicStrip(accent: Color) {
    val t = Music.track ?: return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(t, 50.dp, 10.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(t.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(t.artist.ifEmpty { t.app }, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!InputMode.touch) {
            Text(PadStyle.hint(trk("Y Pause   L1/R1 Titel", "Y Pause   L1/R1 Track")), color = Color.White.copy(alpha = 0.45f), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 14.dp))
        }
        Controls(accent, 44.dp, 40.dp)
    }
}

@Composable
fun MusicTab(accent: Color) {
    val ctx = LocalContext.current
    // Nach dem Erlauben in den Android-Einstellungen von selbst weitermachen
    var ok by remember { mutableStateOf(Music.allowed(ctx)) }
    LaunchedEffect(Unit) {
        while (true) {
            ok = Music.allowed(ctx)
            if (Music.track == null || !ok) Music.init(ctx)
            delay(1500)
        }
    }
    val apps = remember { Music.apps(ctx) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 10.dp, bottom = 90.dp)) {
        if (!ok) {
            Column(Modifier.widthIn(max = 640.dp)) {
                Text(tr("Musik steuern, ohne das Spiel zu verlassen", "Control your music without leaving the game"), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Medium)
                Text(
                    tr(
                        "Spotify, YouTube Music und andere: Titel wechseln und pausieren – hier, im Kontrollzentrum und im Spiel über die Home-Taste.\n\nAndroid verlangt dafür einmal den „Benachrichtigungszugriff“. PadDeck liest deine Benachrichtigungen nicht: Es braucht den Zugriff nur, um zu sehen, welche Musik läuft.",
                        "Spotify, YouTube Music and others: skip and pause – here, in the control centre and in game via the Home button.\n\nAndroid needs you to allow \"notification access\" once. PadDeck doesn't read your notifications: it only needs the access to see which music is playing.",
                    ),
                    color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(vertical = 14.dp),
                )
                PanelButton(tr("Zugriff erlauben", "Allow access"), true) { Music.openAccess(ctx) }
            }
        } else {
            val t = Music.track
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val c = if (maxWidth > 760.dp) 250.dp else 170.dp
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Cover(t, c, 24.dp)
                    Spacer(Modifier.width(28.dp))
                    Column(Modifier.weight(1f).widthIn(max = 560.dp)) {
                        if (t == null) {
                            Text(tr("Gerade läuft nichts", "Nothing is playing"), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Medium)
                            Text(tr("Weiterhören oder unten eine Musik-App öffnen.", "Resume or open a music app below."), color = Color.White.copy(alpha = 0.6f), fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
                            PanelButton(tr("▶  Weiterhören", "▶  Resume"), true) { Music.resume() }
                        } else {
                            Text(t.app, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
                            Text(t.title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                            Text(t.artist, color = Color.White.copy(alpha = 0.75f), fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                            if (t.duration > 0) Progress(t, accent) else Spacer(Modifier.height(18.dp))
                            Controls(accent, 60.dp, 50.dp)
                        }
                    }
                }
            }
            PlaylistGrid(accent)
            if (Music.queue.isNotEmpty()) {
                Text(tr("Als Nächstes", "Up next"), color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp, modifier = Modifier.padding(top = 26.dp, bottom = 6.dp))
                Music.queue.take(6).forEach { q ->
                    Row(Modifier.widthIn(max = 700.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { Music.jump(q) }.padding(horizontal = 8.dp, vertical = 10.dp)) {
                        Text(q.description.title?.toString().orEmpty(), color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(q.description.subtitle?.toString().orEmpty(), color = Color.White.copy(alpha = 0.55f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(0.7f))
                    }
                }
            }
        }
        if (apps.isNotEmpty()) {
            Text(tr("Musik-Apps", "Music apps"), color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp, modifier = Modifier.padding(top = 26.dp, bottom = 10.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                apps.forEach { a ->
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.09f))
                            .clickable { Music.openApp(ctx, a.pkg) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(a.icon, contentDescription = null, modifier = Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)))
                        Spacer(Modifier.width(10.dp))
                        Text(a.label, color = Color.White, fontSize = 15.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun Progress(t: Music.Track, accent: Color) {
    var pos by remember(t) { mutableLongStateOf(Music.position()) }
    var drag by remember { mutableFloatStateOf(-1f) }
    LaunchedEffect(t, Music.playing) {
        while (true) {
            pos = Music.position()
            delay(500)
        }
    }
    Slider(
        value = if (drag >= 0f) drag else (pos.toFloat() / t.duration).coerceIn(0f, 1f),
        onValueChange = { drag = it },
        onValueChangeFinished = {
            if (drag >= 0f) Music.seek((drag * t.duration).toLong())
            drag = -1f
        },
        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = accent, inactiveTrackColor = Color.White.copy(alpha = 0.2f)),
        modifier = Modifier.padding(top = 8.dp),
    )
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(clock(if (drag >= 0f) (drag * t.duration).toLong() else pos), color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
        Text(clock(t.duration), color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
    }
}
