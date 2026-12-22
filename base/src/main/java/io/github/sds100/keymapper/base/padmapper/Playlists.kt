package io.github.sds100.keymapper.base.padmapper

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder

/**
 * Playlists als Kacheln unter Medien → Musik. Ohne Anmeldung: In Spotify oder YouTube Music
 * auf „Teilen“ → PadDeck. Name und Bild kommen von der öffentlichen Link-Vorschau (oEmbed).
 */
object Playlists {
    const val SPOTIFY = "com.spotify.music"
    const val YT_MUSIC = "com.google.android.apps.youtube.music"

    /** kind: playlist, album, artist … bei Spotify; list bei YouTube; short = Kurzlink, noch nicht aufgelöst */
    data class Item(val pkg: String, val kind: String, val id: String, val title: String, val img: String = "") {
        val key get() = "$kind-$id"
        val web: String
            get() = when {
                pkg == YT_MUSIC -> "https://music.youtube.com/playlist?list=$id"
                kind == SHORT -> "https://spotify.link/$id"
                else -> "https://open.spotify.com/$kind/$id"
            }
        val uri get() = if (pkg == SPOTIFY && kind != SHORT) "spotify:$kind:$id" else web
        val app get() = if (pkg == SPOTIFY) "Spotify" else "YouTube Music"
    }

    private const val SHORT = "short"
    private const val MAX = 60
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Per „Teilen“ gespeichert */
    private var saved by mutableStateOf<List<Item>>(emptyList())

    /** Aus dem angemeldeten Spotify-Konto */
    private var account by mutableStateOf<List<Item>>(emptyList())
    val accountSize get() = account.size
    val items: List<Item> get() = saved + account.filter { a -> saved.none { it.key == a.key } }
    fun removable(i: Item) = saved.any { it.key == i.key }
    val covers = mutableStateMapOf<String, ImageBitmap>()

    /** Mit dem Controller markierte Kachel; -1 = oben beim Player, items.size = Hinzufügen */
    var focus by mutableIntStateOf(-1)

    /** Kacheln pro Reihe, von der Oberfläche gesetzt */
    var columns = 4

    /** Wird gerade gestartet */
    var starting by mutableStateOf<String?>(null)
        private set
    private var job: Job? = null
    private val busy = HashSet<String>()

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("music", Context.MODE_PRIVATE)
    private fun file(ctx: Context, i: Item) = File(File(ctx.filesDir, "playlists").apply { mkdirs() }, i.key + ".jpg")

    private val SPOTIFY_LINK = Regex("https://open\\.spotify\\.com/(?:intl-[a-zA-Z-]{2,8}/)?(?:embed/)?(playlist|album|artist|track|show)/([A-Za-z0-9]{10,40})")
    private val SPOTIFY_SHORT = Regex("https://spotify\\.link/([A-Za-z0-9_-]{4,40})")
    private val YOUTUBE_LINK = Regex("https://(?:music\\.|www\\.|m\\.)?youtube\\.com/[^\\s]*?[?&]list=([A-Za-z0-9_-]{2,80})")

    fun parse(text: String): Item? {
        SPOTIFY_LINK.find(text)?.let { return Item(SPOTIFY, it.groupValues[1], it.groupValues[2], "") }
        SPOTIFY_SHORT.find(text)?.let { return Item(SPOTIFY, SHORT, it.groupValues[1], "") }
        YOUTUBE_LINK.find(text)?.let { return Item(YT_MUSIC, "list", it.groupValues[1], "") }
        return null
    }

    fun load(ctx: Context) {
        saved = try {
            val a = JSONArray(prefs(ctx).getString("playlists", "[]"))
            (0 until a.length()).mapNotNull { n ->
                val o = a.getJSONObject(n)
                // Nur bekannte Adressen, auch aus einer Sicherung
                parse(o.optString("u"))?.copy(title = o.optString("t").take(120))
            }.distinctBy { it.key }.take(MAX)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun save(ctx: Context) {
        val a = JSONArray()
        saved.forEach { a.put(JSONObject().put("u", it.web).put("t", it.title)) }
        prefs(ctx).edit().putString("playlists", a.toString()).apply()
    }

    /** Link aus „Teilen“ oder der Zwischenablage; false = kein passender Link */
    fun add(ctx: Context, text: String, title: String = ""): Boolean {
        val c = ctx.applicationContext
        load(c)
        val i = parse(text)?.copy(title = title.trim().take(120)) ?: return false
        val old = saved.firstOrNull { it.key == i.key }
        saved = (listOf(old ?: i) + saved.filter { it.key != i.key }).take(MAX)
        save(c)
        fetch(c, old ?: i)
        return true
    }

    fun remove(ctx: Context, i: Item) {
        saved = saved.filter { it.key != i.key }
        if (items.none { it.key == i.key }) {
            covers.remove(i.key)
            file(ctx, i).delete()
        }
        save(ctx)
        focus = focus.coerceAtMost(items.size)
    }

    fun setAccount(ctx: Context, list: List<Item>) {
        val c = ctx.applicationContext
        // Bilder von Playlists, die es nicht mehr gibt, nicht liegen lassen
        val keep = (saved + list).map { it.key }.toSet()
        account.filter { it.key !in keep }.forEach {
            covers.remove(it.key)
            file(c, it).delete()
        }
        account = list
        prefs(c).edit().putString("account", JSONArray().apply { list.forEach { put(JSONObject().put("i", it.id).put("t", it.title)) } }.toString()).apply()
        focus = focus.coerceAtMost(items.size)
        list.forEach { if (covers[it.key] == null) fetch(c, it) }
    }

    /** Letzter Stand des Kontos, damit die Liste sofort (auch offline) da ist */
    fun loadAccount(ctx: Context) {
        Spotify.init(ctx.applicationContext)
        if (!Spotify.loggedIn || account.isNotEmpty()) return
        account = try {
            val a = JSONArray(prefs(ctx).getString("account", "[]"))
            (0 until a.length()).map { a.getJSONObject(it) }
                .filter { o -> o.optString("i").let { it.isNotEmpty() && it.all { c -> c.isLetterOrDigit() } } }
                .map { Item(SPOTIFY, "playlist", it.getString("i"), it.optString("t").take(120)) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Gespeicherte Bilder laden, fehlende nachholen */
    fun refresh(ctx: Context) {
        val c = ctx.applicationContext
        load(c)
        loadAccount(c)
        Spotify.load(c)
        items.forEach { if (covers[it.key] == null) fetch(c, it) }
    }

    private fun decode(b: ByteArray): ImageBitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(b, 0, b.size, o)
        val s = BitmapFactory.Options().apply { inSampleSize = (minOf(o.outWidth, o.outHeight) / 300).coerceAtLeast(1) }
        return BitmapFactory.decodeByteArray(b, 0, b.size, s)?.asImageBitmap()
    }

    private fun fetch(c: Context, start: Item) {
        if (!busy.add(start.key)) return
        scope.launch {
            try {
                var i = start
                val stored = withContext(Dispatchers.IO) {
                    try {
                        file(c, i).takeIf { it.exists() }?.readBytes()?.let { decode(it) }
                    } catch (_: Exception) {
                        null
                    }
                }
                if (stored != null) covers[i.key] = stored
                if (stored == null && i.img.isNotEmpty()) {
                    val img = withContext(Dispatchers.IO) {
                        try {
                            val b = NetGuard.getImage(i.img)
                            decode(b)?.also { file(c, i).writeBytes(b) }
                        } catch (_: Exception) {
                            null
                        }
                    }
                    if (img != null) covers[i.key] = img
                    return@launch
                }
                // Konto-Playlists bekommen Name und Bild vom Konto
                if (saved.none { it.key == i.key }) return@launch
                if (stored != null && i.title.isNotEmpty() && i.kind != SHORT) return@launch
                val o = withContext(Dispatchers.IO) {
                    try {
                        JSONObject(NetGuard.getText(preview(i), 200_000))
                    } catch (_: Exception) {
                        null
                    }
                } ?: return@launch
                // Kurzlink: die echte Adresse steht in der Vorschau
                val real = if (i.kind == SHORT) parse(o.optString("iframe_url")) ?: i else i
                val named = real.copy(title = o.optString("title").take(120).ifEmpty { i.title })
                saved = saved.map { if (it.key == i.key) named else it }.distinctBy { it.key }
                save(c)
                i = named
                if (stored == null) {
                    val url = o.optString("thumbnail_url")
                    val img = withContext(Dispatchers.IO) {
                        try {
                            val b = NetGuard.getImage(url)
                            decode(b)?.also { file(c, i).writeBytes(b) }
                        } catch (_: Exception) {
                            null
                        }
                    }
                    if (img != null) covers[i.key] = img
                }
            } finally {
                busy.remove(start.key)
            }
        }
    }

    private fun preview(i: Item): String =
        if (i.pkg == SPOTIFY) {
            NetGuard.SPOTIFY_PREVIEW + URLEncoder.encode(i.web, "UTF-8")
        } else {
            NetGuard.YOUTUBE_PREVIEW + URLEncoder.encode("https://www.youtube.com/playlist?list=${i.id}", "UTF-8")
        }

    /**
     * Erst unsichtbar über die laufende Musik-App. Reagiert sie nicht, wird die Playlist dort geöffnet
     * und PadDeck kommt zurück, sobald sie spielt.
     */
    fun play(ctx: Context, i: Item) {
        val c = ctx.applicationContext
        job?.cancel()
        starting = i.key
        job = scope.launch {
            try {
                val before = Music.track?.let { it.title + it.artist }
                suspend fun changed(ms: Long): Boolean {
                    val end = System.currentTimeMillis() + ms
                    while (System.currentTimeMillis() < end) {
                        delay(250)
                        val t = Music.track
                        if (Music.playing && t != null && t.pkg == i.pkg && t.title + t.artist != before) return true
                    }
                    return false
                }
                if (quiet(c, i) { changed(2500) }) return@launch
                if (!openIn(ctx, i)) {
                    Toast.makeText(c, tr("${i.app} ist nicht installiert", "${i.app} is not installed"), Toast.LENGTH_LONG).show()
                    return@launch
                }
                if (changed(8000)) {
                    delay(300)
                    try {
                        c.startActivity(Intent(c, PadHomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) {
                    }
                }
            } finally {
                if (starting == i.key) starting = null
            }
        }
    }

    /** Ohne die Musik-App zu öffnen: über das Konto, sonst über die laufende App */
    private suspend fun quiet(c: Context, i: Item, changed: suspend () -> Boolean): Boolean {
        if (i.pkg == SPOTIFY && i.kind != SHORT && Spotify.play(c, i.uri)) return true
        return Music.playUri(i.pkg, Uri.parse(i.uri)) && changed()
    }

    /** Im Spiel: nie eine andere App nach vorne holen */
    fun playInGame(ctx: Context, i: Item, done: () -> Unit) {
        val c = ctx.applicationContext
        job?.cancel()
        starting = i.key
        job = scope.launch {
            try {
                if (!quiet(c, i) { true }) {
                    Toast.makeText(c, tr("Spotify läuft nicht – einmal in PadDeck unter Medien starten", "Spotify isn't running – start it once in PadDeck under Media"), Toast.LENGTH_LONG).show()
                }
            } finally {
                if (starting == i.key) starting = null
                done()
            }
        }
    }

    private fun openIn(ctx: Context, i: Item): Boolean {
        // ":play" startet bei Spotify gleich die Wiedergabe
        val list = if (i.uri != i.web) listOf(i.uri + ":play", i.web) else listOf(i.web)
        for (u in list) {
            try {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).setPackage(i.pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: Exception) {
            }
        }
        return false
    }

    fun paste(ctx: Context) {
        val text = try {
            ctx.getSystemService(ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
        } catch (_: Exception) {
            ""
        }
        if (add(ctx, text)) {
            SoundFx.confirm()
            Panels.close()
        } else {
            Toast.makeText(ctx, tr("Kein Playlist-Link in der Zwischenablage", "No playlist link in the clipboard"), Toast.LENGTH_LONG).show()
        }
    }

    /** Steuerkreuz, A und Y, solange eine Kachel markiert ist */
    fun onKey(ctx: Context, code: Int): Boolean {
        if (focus < 0) {
            if (code != KeyEvent.KEYCODE_DPAD_DOWN) return false
            SoundFx.move()
            focus = 0
            return true
        }
        val at = focus.coerceIn(0, items.size)
        when (code) {
            KeyEvent.KEYCODE_DPAD_LEFT -> focus = (at - 1).coerceAtLeast(0)
            KeyEvent.KEYCODE_DPAD_RIGHT -> focus = (at + 1).coerceAtMost(items.size)
            KeyEvent.KEYCODE_DPAD_UP -> focus = if (at < columns) -1 else at - columns
            KeyEvent.KEYCODE_DPAD_DOWN -> focus = if (at / columns < items.size / columns) (at + columns).coerceAtMost(items.size) else at
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                SoundFx.confirm()
                val i = items.getOrNull(at)
                if (i == null) Panels.open(AddPlaylistPanel()) else play(ctx, i)
                return true
            }
            KeyEvent.KEYCODE_BUTTON_Y -> {
                items.getOrNull(at)?.takeIf { removable(it) }?.let {
                    SoundFx.confirm()
                    Panels.open(RemovePlaylistPanel(it))
                }
                return true
            }
            KeyEvent.KEYCODE_BUTTON_B -> focus = -1
            else -> return false
        }
        if (focus != at) SoundFx.move()
        return true
    }
}

/** Ziel für „Teilen“ aus der Musik-App: merkt sich die Playlist und ist sofort wieder weg */
class PlaylistShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Lang.init(this)
        val text = intent?.takeIf { it.action == Intent.ACTION_SEND }?.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty().take(4000)
        val title = (intent?.getStringExtra(Intent.EXTRA_TITLE) ?: intent?.getStringExtra(Intent.EXTRA_SUBJECT)).orEmpty()
        val ok = Playlists.add(this, text, title)
        Toast.makeText(
            applicationContext,
            if (ok) tr("In PadDeck gespeichert: Medien → Musik", "Saved in PadDeck: Media → Music") else tr("PadDeck kann nur Links von Spotify und YouTube-Playlists speichern", "PadDeck can only save Spotify links and YouTube playlists"),
            Toast.LENGTH_LONG,
        ).show()
        finish()
    }
}

private class AddPlaylistPanel : Panel() {
    private var ctx: Context? = null

    private fun open() {
        val c = ctx ?: return
        Panels.close()
        Music.openApp(c, null)
    }

    override fun key(code: Int, repeat: Int): Boolean {
        if (repeat > 0) return true
        when (code) {
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> open()
            KeyEvent.KEYCODE_BUTTON_X -> ctx?.let { Playlists.paste(it) }
            else -> return false
        }
        return true
    }

    @Composable
    override fun Content(accent: Color) {
        ctx = LocalContext.current
        PanelCard(tr("Playlist hinzufügen", "Add a playlist"), trk("A Musik-App öffnen   X Link einfügen   B Schließen", "A Open music app   X Paste link   B Close")) {
            Text(
                tr(
                    "1. In Spotify oder YouTube Music die Playlist öffnen\n2. Auf „Teilen“ tippen, dann „Mehr“\n3. PadDeck auswählen\n\nOder den Link der Playlist kopieren und hier einfügen. Alben, Künstler und Podcasts von Spotify gehen auch.",
                    "1. Open the playlist in Spotify or YouTube Music\n2. Tap \"Share\", then \"More\"\n3. Choose PadDeck\n\nOr copy the playlist link and paste it here. Spotify albums, artists and podcasts work too.",
                ),
                color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp, lineHeight = 22.sp,
            )
            PanelButtons {
                PanelButton(tr("Musik-App öffnen", "Open music app"), true) { open() }
                PanelButton(tr("Link einfügen", "Paste link"), false) { ctx?.let { Playlists.paste(it) } }
            }
        }
    }
}

private class RemovePlaylistPanel(private val item: Playlists.Item) : Panel() {
    private var ctx: Context? = null

    private fun remove() {
        SoundFx.confirm()
        ctx?.let { Playlists.remove(it, item) }
        Panels.close()
    }

    override fun key(code: Int, repeat: Int): Boolean {
        if (code != KeyEvent.KEYCODE_BUTTON_A && code != KeyEvent.KEYCODE_DPAD_CENTER && code != KeyEvent.KEYCODE_ENTER) return false
        if (repeat == 0) remove()
        return true
    }

    @Composable
    override fun Content(accent: Color) {
        ctx = LocalContext.current
        PanelCard(item.title.ifEmpty { item.app }, trk("A Entfernen   B Abbrechen", "A Remove   B Cancel")) {
            Text(
                tr("Aus PadDeck entfernen? In ${item.app} bleibt die Playlist erhalten.", "Remove from PadDeck? The playlist stays in ${item.app}."),
                color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp,
            )
            PanelButtons {
                PanelButton(tr("Entfernen", "Remove"), true) { remove() }
                PanelButton(tr("Abbrechen", "Cancel"), false) { Panels.close() }
            }
        }
    }
}

@Composable
fun PlaylistGrid(accent: Color) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) {
        Playlists.focus = -1
        Playlists.refresh(ctx)
    }
    val items = Playlists.items
    Column(Modifier.fillMaxWidth().padding(top = 26.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Playlists", color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp, modifier = Modifier.weight(1f))
            PanelButton(
                when {
                    Spotify.loading -> tr("Spotify lädt …", "Spotify loading …")
                    Spotify.loggedIn -> tr("Spotify verbunden", "Spotify connected")
                    else -> tr("Mit Spotify anmelden", "Sign in with Spotify")
                },
                false,
            ) { Panels.open(SpotifyPanel()) }
        }
        Spotify.error?.let { Text(it, color = Color(0xFFFF9A8A), fontSize = 13.sp, modifier = Modifier.padding(bottom = 12.dp)) }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cols = (maxWidth / 150.dp).toInt().coerceIn(2, 8)
            Playlists.columns = cols
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                (0..items.size).chunked(cols).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        row.forEach { n ->
                            val i = items.getOrNull(n)
                            val focused = !InputMode.touch && Playlists.focus == n
                            Box(Modifier.weight(1f)) {
                                if (i == null) {
                                    PlaylistTile(null, Icons.Rounded.Add, tr("Hinzufügen", "Add"), "", focused, accent, { Panels.open(AddPlaylistPanel()) }, {})
                                } else {
                                    val sub = if (Playlists.starting == i.key) tr("Startet …", "Starting …") else i.app
                                    PlaylistTile(Playlists.covers[i.key], Icons.Rounded.MusicNote, i.title.ifEmpty { "Playlist" }, sub, focused, accent, { Playlists.play(ctx, i) }, { if (Playlists.removable(i)) Panels.open(RemovePlaylistPanel(i)) })
                                }
                            }
                        }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistTile(img: ImageBitmap?, icon: ImageVector, title: String, sub: String, focused: Boolean, accent: Color, onClick: () -> Unit, onLong: () -> Unit) {
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(focused) { if (focused) view.bringIntoView() }
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(view).clip(shape).combinedClickable(onLongClick = onLong, onClick = onClick)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .background(Color.White.copy(alpha = 0.08f))
                .border(if (focused) 3.dp else 1.dp, if (focused) accent else Color.White.copy(alpha = 0.15f), shape),
            contentAlignment = Alignment.Center,
        ) {
            if (img != null) {
                Image(img, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().padding(if (focused) 3.dp else 0.dp).clip(shape))
            } else {
                Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(40.dp))
            }
        }
        Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp))
        Text(sub, color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 6.dp))
    }
}
