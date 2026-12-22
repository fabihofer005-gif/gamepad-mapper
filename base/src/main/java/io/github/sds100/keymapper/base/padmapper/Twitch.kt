package io.github.sds100.keymapper.base.padmapper

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder

enum class TwKind { LIVE, CHANNEL, CLIP, VIDEO, ACTION }

/** Eine Kachel im Twitch-Bereich. id: Kanal-ID, Clip-ID, Video-ID oder Aktion */
class TwItem(
    val kind: TwKind,
    val id: String,
    val login: String,
    val name: String,
    val title: String = "",
    val sub: String = "",
    val image: String = "",
    val badge: String = "",
    val live: Boolean = false,
    /** Nur LIVE: Kennung des laufenden Streams (jeder neue Stream hat eine eigene) und Beginn (UTC) */
    val stream: String = "",
    val started: String = "",
) {
    /** Offizielle Adresse zum Öffnen in der Twitch-App */
    val link: String
        get() = when (kind) {
            TwKind.CLIP -> "https://clips.twitch.tv/$id"
            TwKind.VIDEO -> "https://www.twitch.tv/videos/$id"
            else -> "https://www.twitch.tv/$login"
        }
}

/** Unterseite: ein Kanal oder ein Suchergebnis */
class TwPage(val title: String, val channel: TwItem?) {
    var rows by mutableStateOf<List<Pair<String, List<TwItem>>>>(emptyList())
    var loading by mutableStateOf(true)
}

/**
 * Twitch: gefolgte Live-Streams anzeigen. Anmeldung über Twitchs Geräte-Code (offizieller Weg für Apps
 * ohne Server) – PadMapper sieht nie ein Passwort und fragt nur das Recht „gefolgte Kanäle lesen“ an.
 * Die Client-ID ist öffentlich; ein Client-Secret gibt es bei dieser Anmeldung nicht.
 */
object Twitch {
    private const val CLIENT_ID = "euota01ubahcku23mlyy4h6w1i48fu"
    private const val SCOPE = "user:read:follows"

    /** Zusätzlich zum Streamen – wird erst angefragt, wenn man live gehen will */
    private const val KEY_SCOPE = "channel:read:stream_key"
    private const val SCOPE_STREAM = "$SCOPE $KEY_SCOPE channel:manage:broadcast"
    private const val ID = "https://id.twitch.tv/oauth2/"
    private const val VALIDATE_MS = 3_600_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val tokenLock = Mutex()

    var loggedIn by mutableStateOf(false)
        private set

    /** Rechte zum Streamen vorhanden */
    var canStream by mutableStateOf(false)
        private set
    var user by mutableStateOf("")
        private set
    var streams by mutableStateOf<List<TwItem>>(emptyList())
        private set
    var channels by mutableStateOf<List<TwItem>>(emptyList())
        private set
    var popular by mutableStateOf<List<TwItem>>(emptyList())
        private set
    private var channelsAt = 0L

    /** null = noch nie geladen */
    var loadedOnce by mutableStateOf(false)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)

    /** Laufende Anmeldung: Code zum Eintippen und Adresse */
    var code by mutableStateOf<String?>(null)
        private set
    private var codeUrl: String? = null
    private var loginJob: Job? = null

    val images = mutableStateMapOf<String, ImageBitmap>()

    private var access = ""
    private var refresh = ""
    private var userId = ""
    private var validatedAt = 0L
    private var inited = false

    /** Nicht im Cloud-Backup: Anmeldung bleibt auf diesem Gerät */
    private fun file(ctx: Context) = File(ctx.noBackupFilesDir, "twitch.json")

    fun init(ctx: Context) {
        if (inited) return
        inited = true
        try {
            val f = file(ctx)
            if (!f.exists()) return
            val o = JSONObject(f.readText())
            access = o.optString("a")
            refresh = o.optString("r")
            userId = o.optString("id")
            user = o.optString("u")
            loggedIn = refresh.isNotEmpty()
            canStream = loggedIn && o.optBoolean("live")
        } catch (_: Exception) {
        }
    }

    private fun save(ctx: Context) {
        try {
            file(ctx).writeText(JSONObject().put("a", access).put("r", refresh).put("id", userId).put("u", user).put("live", canStream).toString())
        } catch (_: Exception) {
        }
    }

    private fun clear(ctx: Context) {
        access = ""
        refresh = ""
        userId = ""
        user = ""
        validatedAt = 0L
        loggedIn = false
        canStream = false
        loadedOnce = false
        streams = emptyList()
        channels = emptyList()
        popular = emptyList()
        channelsAt = 0L
        TWITCH_NAV.page = null
        TwitchPip.stop()
        images.clear()
        try {
            file(ctx).delete()
        } catch (_: Exception) {
        }
    }

    private fun form(vararg p: Pair<String, String>) =
        p.joinToString("&") { it.first + "=" + URLEncoder.encode(it.second, "UTF-8") }

    private suspend fun post(path: String, vararg p: Pair<String, String>) =
        withContext(Dispatchers.IO) { NetGuard.twitch(ID + path, body = form(*p)) }

    private fun offline() = tr("Keine Verbindung zu Twitch", "No connection to Twitch")

    // ------------------------------------------------------------------ Anmeldung

    fun login(ctx: Context, stream: Boolean = false, openUrl: (String) -> Unit) {
        if (code != null) {
            codeUrl?.let(openUrl)
            return
        }
        if (loginJob?.isActive == true) return
        error = null
        val app = ctx.applicationContext
        val scopes = if (stream) SCOPE_STREAM else SCOPE
        loginJob = scope.launch {
            try {
                val (st, text) = post("device", "client_id" to CLIENT_ID, "scopes" to scopes)
                if (st != 200) {
                    error = tr("Twitch hat die Anmeldung abgelehnt ($st)", "Twitch rejected the sign-in ($st)")
                    return@launch
                }
                val o = JSONObject(text)
                val device = o.getString("device_code")
                var interval = o.optLong("interval", 5L).coerceIn(2L, 30L)
                val end = SystemClock.elapsedRealtime() + o.optLong("expires_in", 1800L) * 1000L
                codeUrl = o.getString("verification_uri")
                code = o.getString("user_code")
                codeUrl?.let(openUrl)
                while (SystemClock.elapsedRealtime() < end) {
                    delay(interval * 1000L)
                    val (s, t) = try {
                        post(
                            "token",
                            "client_id" to CLIENT_ID, "scopes" to scopes, "device_code" to device,
                            "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
                        )
                    } catch (e: java.io.IOException) {
                        continue
                    }
                    if (s == 200) {
                        val r = JSONObject(t)
                        access = r.getString("access_token")
                        refresh = r.getString("refresh_token")
                        val granted = r.optJSONArray("scope")
                        canStream = granted != null && (0 until granted.length()).any { granted.optString(it) == KEY_SCOPE }
                        userId = ""
                        save(app)
                        validatedAt = 0L
                        loggedIn = true
                        code = null
                        SoundFx.confirm()
                        load(app)
                        return@launch
                    }
                    val msg = try {
                        JSONObject(t).optString("message")
                    } catch (_: Exception) {
                        ""
                    }
                    when {
                        s >= 500 || msg.contains("pending") -> {}
                        s == 429 || msg.contains("slow") -> interval += 5
                        else -> {
                            error = tr("Anmeldung nicht bestätigt – bitte nochmal versuchen", "Sign-in not confirmed – please try again")
                            return@launch
                        }
                    }
                }
                error = tr("Der Code ist abgelaufen – bitte nochmal versuchen", "The code expired – please try again")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                error = offline()
            } finally {
                code = null
                codeUrl = null
            }
        }
    }

    fun cancelLogin() {
        loginJob?.cancel()
        loginJob = null
    }

    fun logout(ctx: Context) {
        val old = access
        clear(ctx.applicationContext)
        scope.launch {
            try {
                post("revoke", "client_id" to CLIENT_ID, "token" to old)
            } catch (_: Exception) {
            }
        }
    }

    // ------------------------------------------------------------------ Token

    /** true = neues Token; bei endgültig ungültiger Anmeldung wird abgemeldet */
    private suspend fun renew(ctx: Context, used: String): Boolean = tokenLock.withLock {
        if (access != used) return@withLock access.isNotEmpty()
        val (s, t) = post("token", "client_id" to CLIENT_ID, "grant_type" to "refresh_token", "refresh_token" to refresh)
        if (s == 200) {
            val r = JSONObject(t)
            access = r.getString("access_token")
            refresh = r.optString("refresh_token", refresh)
            save(ctx)
            true
        } else {
            if (s == 400 || s == 401) {
                clear(ctx)
                error = tr("Anmeldung abgelaufen – bitte neu verbinden", "Sign-in expired – please connect again")
            }
            false
        }
    }

    /** Von Twitch verlangt: Token beim Start und danach stündlich prüfen */
    private suspend fun validate(ctx: Context): Boolean {
        if (validatedAt > 0 && userId.isNotEmpty() && SystemClock.elapsedRealtime() - validatedAt < VALIDATE_MS) return true
        repeat(2) { n ->
            val used = access
            val (s, t) = withContext(Dispatchers.IO) { NetGuard.twitch(ID + "validate", auth = "OAuth $used") }
            if (s == 200) {
                val o = JSONObject(t)
                userId = o.getString("user_id")
                user = o.optString("login")
                validatedAt = SystemClock.elapsedRealtime()
                save(ctx)
                return true
            }
            if (s != 401 || n > 0 || !renew(ctx, used)) return false
        }
        return false
    }

    private suspend fun api(ctx: Context, url: String, patch: String? = null): String? {
        repeat(2) { n ->
            val used = access
            val (s, t) = withContext(Dispatchers.IO) { NetGuard.twitch(url, patch, "Bearer $used", CLIENT_ID, patchJson = patch != null) }
            if (s == 200 || s == 204) return t
            if (s != 401 || n > 0 || !renew(ctx, used)) return null
        }
        return null
    }

    // ------------------------------------------------------------------ Selbst streamen

    /** Stream-Schlüssel frisch von Twitch holen; wird nirgends gespeichert */
    suspend fun streamKey(ctx: Context): String? {
        error = null
        val app = ctx.applicationContext
        return try {
            if (!validate(app)) return null
            api(app, "https://api.twitch.tv/helix/streams/key?broadcaster_id=$userId")
                ?.let { JSONObject(it).getJSONArray("data").getJSONObject(0).getString("stream_key") }
                ?.takeIf { it.isNotEmpty() && it.all { c -> c.isLetterOrDigit() || c == '_' || c == '-' } }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            error = offline()
            null
        }
    }

    private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    /** Titel und (wenn eindeutig gefunden) Kategorie des Kanals setzen */
    suspend fun setChannel(ctx: Context, title: String, game: String): Boolean {
        val app = ctx.applicationContext
        return try {
            val body = JSONObject().put("title", title.take(140))
            if (game.isNotBlank()) {
                val a = api(app, "https://api.twitch.tv/helix/search/categories?first=20&query=" + URLEncoder.encode(game, "UTF-8"))
                    ?.let { JSONObject(it).optJSONArray("data") }
                if (a != null) {
                    (0 until a.length()).map { a.getJSONObject(it) }
                        .firstOrNull { norm(it.optString("name")) == norm(game) }
                        ?.let { body.put("game_id", it.optString("id")) }
                }
            }
            api(app, "https://api.twitch.tv/helix/channels?broadcaster_id=$userId", body.toString()) != null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    fun ownViewers(ctx: Context, done: (Int) -> Unit) {
        val app = ctx.applicationContext
        scope.launch {
            try {
                if (!validate(app)) return@launch
                val a = api(app, "https://api.twitch.tv/helix/streams?user_id=$userId")?.let { JSONObject(it).optJSONArray("data") }
                a?.optJSONObject(0)?.let { done(it.optInt("viewer_count")) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    // ------------------------------------------------------------------ Streams

    fun refresh(ctx: Context) {
        scope.launch { load(ctx.applicationContext) }
    }

    suspend fun load(ctx: Context) {
        if (!loggedIn || loading) return
        loading = true
        try {
            val text = if (validate(ctx)) api(ctx, "https://api.twitch.tv/helix/streams/followed?first=100&user_id=$userId") else null
            if (text == null) {
                if (loggedIn) error = tr("Twitch antwortet gerade nicht", "Twitch isn't responding right now")
                return
            }
            streams = parseStreams(text)
            error = null
            loadedOnce = true
            if (images.size > 200) images.clear()
            val lang = if (Lang.en) "en" else "de"
            api(ctx, "https://api.twitch.tv/helix/streams?first=30&language=$lang")?.let { popular = parseStreams(it) }
            if (channelsAt == 0L || SystemClock.elapsedRealtime() - channelsAt > 600_000L) loadChannels(ctx)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            error = offline()
        } finally {
            loading = false
        }
    }

    /** Nur die gefolgten Live-Streams, ohne Ladeanzeige und Fehlermeldung (für die Glocke). true = geladen */
    suspend fun loadLive(ctx: Context): Boolean {
        if (!loggedIn || loading) return false
        return try {
            if (!validate(ctx)) return false
            streams = parseStreams(api(ctx, "https://api.twitch.tv/helix/streams/followed?first=100&user_id=$userId") ?: return false)
            true
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    private fun data(text: String?): List<JSONObject> {
        val a = text?.let { JSONObject(it).optJSONArray("data") } ?: return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
    }

    private fun parseStreams(text: String) = data(text).mapNotNull { o ->
        val login = o.optString("user_login")
        if (!LOGIN.matches(login)) return@mapNotNull null
        TwItem(
            TwKind.LIVE, o.optString("user_id"), login, o.optString("user_name", login),
            o.optString("title"), o.optString("game_name"),
            // Vorschaubild ändert sich laufend: alle 5 Minuten neu laden
            o.optString("thumbnail_url").replace("{width}", "440").replace("{height}", "248") + "?t=" + System.currentTimeMillis() / 300_000L,
            count(o.optInt("viewer_count")) + " " + tr("Zuschauer", "viewers"), live = true,
            stream = o.optString("id"), started = o.optString("started_at"),
        )
    }

    fun count(n: Int) = when {
        n >= 1_000_000 -> "%.1f M".format(n / 1_000_000f)
        n >= 10_000 -> "${n / 1000} K"
        n >= 1000 -> "%.1f K".format(n / 1000f)
        else -> "$n"
    }

    private suspend fun loadChannels(ctx: Context) {
        val list = ArrayList<JSONObject>()
        var after = ""
        for (page in 0 until 5) {
            val t = api(ctx, "https://api.twitch.tv/helix/channels/followed?first=100&user_id=$userId" + if (after.isEmpty()) "" else "&after=" + URLEncoder.encode(after, "UTF-8")) ?: return
            list += data(t)
            after = JSONObject(t).optJSONObject("pagination")?.optString("cursor").orEmpty()
            if (after.isEmpty()) break
        }
        val pics = HashMap<String, String>()
        list.map { it.optString("broadcaster_id") }.filter { ID_OK.matches(it) }.chunked(100).forEach { ids ->
            data(api(ctx, "https://api.twitch.tv/helix/users?" + ids.joinToString("&") { "id=$it" }))
                .forEach { pics[it.optString("id")] = it.optString("profile_image_url") }
        }
        channels = list.mapNotNull { o ->
            val id = o.optString("broadcaster_id")
            val login = o.optString("broadcaster_login")
            if (!ID_OK.matches(id) || !LOGIN.matches(login)) return@mapNotNull null
            TwItem(TwKind.CHANNEL, id, login, o.optString("broadcaster_name", login), image = pics[id].orEmpty())
        }
        channelsAt = SystemClock.elapsedRealtime()
    }

    private fun date(iso: String) = try {
        java.time.Instant.parse(iso).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yy"))
    } catch (_: Exception) {
        ""
    }

    private suspend fun clips(ctx: Context, id: String, range: String) =
        data(api(ctx, "https://api.twitch.tv/helix/clips?first=30&broadcaster_id=$id$range")).mapNotNull { o ->
            val cid = o.optString("id")
            if (!CLIP.matches(cid)) return@mapNotNull null
            val sec = o.optDouble("duration", 0.0).toInt()
            TwItem(
                TwKind.CLIP, cid, "", o.optString("title"),
                tr("von ", "by ") + o.optString("creator_name"),
                date(o.optString("created_at")) + "  ·  " + count(o.optInt("view_count")) + " " + tr("Aufrufe", "views"),
                o.optString("thumbnail_url"), "%d:%02d".format(sec / 60, sec % 60),
            )
        }

    private suspend fun videos(ctx: Context, id: String) =
        data(api(ctx, "https://api.twitch.tv/helix/videos?first=30&type=all&user_id=$id")).mapNotNull { o ->
            val vid = o.optString("id")
            if (!ID_OK.matches(vid)) return@mapNotNull null
            TwItem(
                TwKind.VIDEO, vid, "", o.optString("title"), "",
                date(o.optString("created_at")) + "  ·  " + count(o.optInt("view_count")) + " " + tr("Aufrufe", "views"),
                o.optString("thumbnail_url").replace("%{width}", "320").replace("%{height}", "180"),
                o.optString("duration").replace("h", "h ").replace("m", "m "),
            )
        }

    /** Kanalseite: Live-Stream, Clips und vergangene Streams */
    fun openChannel(ctx: Context, c: TwItem): TwPage {
        val app = ctx.applicationContext
        val p = TwPage(c.name, c)
        fill(p) {
            if (!validate(app)) return@fill
            val rows = ArrayList<Pair<String, List<TwItem>>>()
            fun add(t: String, l: List<TwItem>) {
                if (l.isEmpty()) return
                rows += t to l
                p.rows = rows.toList()
            }
            add(tr("Jetzt live", "Live now"), api(app, "https://api.twitch.tv/helix/streams?user_id=${c.id}")?.let { parseStreams(it) } ?: emptyList())
            val now = java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS)
            add(tr("Clips der letzten 30 Tage", "Clips from the last 30 days"), clips(app, c.id, "&started_at=${now.minusSeconds(30L * 86_400L)}&ended_at=$now"))
            add(tr("Vergangene Streams & Videos", "Past streams & videos"), videos(app, c.id))
            add(tr("Beliebteste Clips", "Top clips"), clips(app, c.id, ""))
        }
        return p
    }

    fun search(ctx: Context, q: String): TwPage {
        val app = ctx.applicationContext
        val p = TwPage(tr("Suche: ", "Search: ") + q, null)
        fill(p) {
            if (!validate(app)) return@fill
            val found = data(api(app, "https://api.twitch.tv/helix/search/channels?first=40&query=" + URLEncoder.encode(q, "UTF-8"))).mapNotNull { o ->
                val login = o.optString("broadcaster_login")
                val id = o.optString("id")
                if (!LOGIN.matches(login) || !ID_OK.matches(id)) return@mapNotNull null
                TwItem(TwKind.CHANNEL, id, login, o.optString("display_name", login), image = o.optString("thumbnail_url"), live = o.optBoolean("is_live"))
            }
            if (found.isNotEmpty()) p.rows = listOf(tr("Kanäle", "Channels") to found.sortedByDescending { it.live })
        }
        return p
    }

    private fun fill(p: TwPage, block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                error = offline()
            } finally {
                p.loading = false
            }
        }
    }

    /** Bild einer sichtbaren Kachel laden */
    suspend fun loadImage(url: String) {
        if (url.isEmpty() || images.containsKey(url)) return
        val bmp = withContext(Dispatchers.IO) {
            try {
                val b = NetGuard.getImage(url)
                BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap()
            } catch (_: Exception) {
                null
            }
        }
        if (bmp != null && loggedIn) images[url] = bmp
    }

    private val ID_OK = Regex("^[0-9]{1,20}$")
    val CLIP = Regex("^[A-Za-z0-9_-]{1,120}$")
    val LOGIN = Regex("^[A-Za-z0-9_]{1,30}$")
}

// =====================================================================
//  Player
// =====================================================================

/**
 * Offizieller Twitch-Player (und Chat) in einer WebView über der Oberfläche. Der Chat steht unter dem
 * Bild, wenn dort Platz ist (Fold innen), sonst auf Wunsch rechts daneben – nie über dem Video.
 */
class TwitchHost(private val act: Activity, private val onOpenLink: (String) -> Unit) {
    companion object {
        /** Was gerade läuft, null = nichts */
        var watching by mutableStateOf<TwItem?>(null)
            private set
        private var chat = true
    }

    private var web: WebView? = null

    private fun root(): FrameLayout? = act.findViewById(android.R.id.content)

    @SuppressLint("SetJavaScriptEnabled")
    fun open(item: TwItem) {
        val login = item.login
        val ok = when (item.kind) {
            TwKind.LIVE -> Twitch.LOGIN.matches(login)
            TwKind.VIDEO, TwKind.CLIP -> Twitch.CLIP.matches(item.id)
            else -> false
        }
        if (!ok) return
        val isLive = item.kind == TwKind.LIVE
        close(false)
        val r = root() ?: return
        val host = act.packageName
        val hint = when (item.kind) {
            TwKind.LIVE -> trk("A Pause · Y Chat · ☰ Im Spiel weiterschauen · X Twitch-App · B Zurück", "A Pause · Y Chat · ☰ Keep watching in game · X Twitch app · B Back")
            TwKind.VIDEO -> trk("A Pause · ◀▶ 30 s · L1/R1 5 min · X Twitch-App · B Zurück", "A Pause · ◀▶ 30 s · L1/R1 5 min · X Twitch app · B Back")
            else -> trk("A Pause · X Twitch-App · B Zurück", "A Pause · X Twitch app · B Back")
        }
        // Touch: feste Knopfleiste unter dem Bild (nie über dem Video), sonst nur ein Hinweistext
        val touch = InputMode.touch
        val bar = if (!touch) {
            hint
        } else {
            val skips = if (item.kind == TwKind.VIDEO) {
                "<a href='paddeck:${KeyEvent.KEYCODE_DPAD_LEFT}'>− 30 s</a><a href='paddeck:${KeyEvent.KEYCODE_DPAD_RIGHT}'>+ 30 s</a>"
            } else {
                ""
            }
            skips + InputMode.parse(hint).filter { it.first != KeyEvent.KEYCODE_BUTTON_A }
                .joinToString("") { (c, l) -> "<a href='paddeck:$c'>$l</a>" }
        }
        val barCss = if (!touch) {
            ""
        } else {
            """
            body{height:calc(100% - 58px) !important}
            #h{display:flex !important;position:fixed;left:0;right:0;bottom:0;height:58px;box-sizing:border-box;gap:10px;align-items:center;justify-content:center;overflow-x:auto;background:#0b0c10}
            #h a{flex:none;color:#fff;background:#3a3d45;border-radius:24px;padding:12px 20px;font-size:14px;text-decoration:none}
            """
        }
        val source = if (isLive) "channel:'$login'" else "video:'${item.id}'"
        val player = if (item.kind == TwKind.CLIP) {
            """
            var f=document.createElement('iframe');
            f.allow='autoplay; fullscreen';
            f.src='https://clips.twitch.tv/embed?clip=${item.id}&parent=$host&autoplay=true&muted=false';
            document.getElementById('p').appendChild(f);
            """
        } else {
            """
            pl=new Twitch.Player('p',{$source,width:'100%',height:'100%',parent:['$host'],autoplay:true,muted:false});
            pl.addEventListener(Twitch.Player.PLAYING,function(){started=true;});
            """
        }
        val html = """
            <!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
            <style>
            html,body{margin:0;width:100%;height:100%;background:#000;overflow:hidden;font-family:sans-serif}
            body{display:flex;flex-direction:row}
            #p{flex:1;min-width:0;min-height:0}
            #p iframe,#c iframe{width:100%;height:100%;border:0;display:block}
            #c{width:300px;display:none}
            #h{display:none;color:#999;font-size:12px;text-align:center;padding:7px}
            body.chat #c{display:block}
            @media (max-aspect-ratio:4/3){
              body{flex-direction:column;justify-content:center}
              #p{flex:none;width:100%;height:max(300px,56.25vw)}
              #c{width:100%;flex:1;min-height:0}
              #h{display:block}
            }
            $barCss
            </style></head>
            <body class="${if (chat && isLive) "chat" else ""}"><div id="p"></div><div id="c"></div><div id="h">$bar</div>
            <script src="https://player.twitch.tv/js/embed/v1.js"></script>
            <script>
            var started=false,pl=null;
            function loadChat(){
              var c=document.getElementById('c');
              if(document.body.className=='chat'&&!c.firstChild){
                var f=document.createElement('iframe');
                f.src='https://www.twitch.tv/embed/$login/chat?parent=$host&darkpopout';
                c.appendChild(f);
              }
            }
            function toggleChat(){document.body.className=document.body.className=='chat'?'':'chat';loadChat();return document.body.className;}
            function toggle(){
              if(!pl||!started)return 'tap';
              if(pl.isPaused())pl.play();else pl.pause();
              return 'ok';
            }
            function skip(d){if(pl&&started)pl.seek(Math.max(0,pl.getCurrentTime()+d));}
            $player
            loadChat();
            </script></body></html>
        """.trimIndent()
        val v = WebView(act).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            keepScreenOn = true
            settings.javaScriptEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!request.isForMainFrame) return false
                    val u = request.url.toString()
                    if (u.startsWith("paddeck:")) {
                        // Nur echte Fingertipps auf unsere Knöpfe
                        if (request.hasGesture()) u.removePrefix("paddeck:").toIntOrNull()?.let { c -> view.post { onKey(KeyEvent(KeyEvent.ACTION_DOWN, c)) } }
                        return true
                    }
                    if (NetGuard.isLinkOk(u)) onOpenLink(u)
                    return true
                }
            }
            loadDataWithBaseURL("https://$host/", html, "text/html", "utf-8", null)
        }
        r.addView(v, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        web = v
        watching = item
        Ambient.stop()
    }

    /** resumeMusic: Menümusik wieder einblenden (nicht, wenn PadMapper in den Hintergrund geht) */
    fun close(resumeMusic: Boolean) {
        val v = web ?: return
        web = null
        watching = null
        try {
            root()?.removeView(v)
            v.loadUrl("about:blank")
            v.destroy()
        } catch (_: Exception) {
        }
        if (resumeMusic) Ambient.start(200L)
    }

    /** Tasten, solange ein Stream läuft (die WebView kann sonst den Fokus haben). true = verarbeitet */
    fun onKey(e: KeyEvent): Boolean {
        val v = web ?: return false
        val code = e.keyCode
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN || code == KeyEvent.KEYCODE_VOLUME_MUTE) return false
        if (code == KeyEvent.KEYCODE_BUTTON_MODE) return false
        if (e.action != KeyEvent.ACTION_DOWN || e.repeatCount > 0) return true
        when (code) {
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                SoundFx.back()
                close(true)
            }
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER ->
                v.evaluateJavascript("toggle()") { if (it != "\"ok\"") tapPlayer(v) }
            KeyEvent.KEYCODE_BUTTON_Y -> if (watching?.kind == TwKind.LIVE) v.evaluateJavascript("toggleChat()") { chat = it == "\"chat\"" }
            KeyEvent.KEYCODE_BUTTON_START -> watching?.takeIf { it.kind == TwKind.LIVE }?.let {
                SoundFx.confirm()
                TwitchPip.start(act, it)
                close(true)
                GamepadMode.instance?.notice(it.name + ": " + tr("läuft weiter, sobald du ein Spiel startest", "keeps playing once you start a game"))
            }
            KeyEvent.KEYCODE_BUTTON_X -> watching?.let {
                SoundFx.confirm()
                onOpenLink(it.link)
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1 ->
                if (watching?.kind == TwKind.VIDEO) {
                    val d = when (code) {
                        KeyEvent.KEYCODE_DPAD_LEFT -> -30
                        KeyEvent.KEYCODE_DPAD_RIGHT -> 30
                        KeyEvent.KEYCODE_BUTTON_L1 -> -300
                        else -> 300
                    }
                    v.evaluateJavascript("skip($d)", null)
                }
        }
        return true
    }

    /** Stream wartet noch auf eine Berührung: Tipp in die Mitte des Players */
    private fun tapPlayer(v: WebView) {
        v.evaluateJavascript(
            "(function(){var b=document.getElementById('p').getBoundingClientRect();return (b.left+b.width/2)/innerWidth+';'+(b.top+b.height/2)/innerHeight;})()",
        ) { res ->
            if (web !== v) return@evaluateJavascript
            val p = res.trim('"').split(';').mapNotNull { it.toFloatOrNull() }
            if (p.size != 2) return@evaluateJavascript
            val t = SystemClock.uptimeMillis()
            for ((action, at) in listOf(MotionEvent.ACTION_DOWN to t, MotionEvent.ACTION_UP to t + 40)) {
                val m = MotionEvent.obtain(t, at, action, p[0] * v.width, p[1] * v.height, 0)
                v.dispatchTouchEvent(m)
                m.recycle()
            }
        }
    }
}

private val TwitchPurple = Color(0xFF9146FF)

@Composable
internal fun TwitchLogin(onOpenUrl: (String) -> Unit) {
    val ctx = LocalContext.current
    val code = Twitch.code
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 560.dp).verticalScroll(rememberScrollState()).padding(bottom = 60.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)).background(TwitchPurple),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.LiveTv, contentDescription = null, tint = Color.White, modifier = Modifier.size(38.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text(tr("Twitch verbinden", "Connect Twitch"), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Light)
            Spacer(Modifier.height(8.dp))
            Text(
                if (code == null) {
                    tr(
                        "Sieh, wer von deinen gefolgten Streamern live ist, und schau direkt hier zu. Du meldest dich bei Twitch an – PadDeck sieht dein Passwort nicht.",
                        "See which streamers you follow are live and watch them right here. You sign in on Twitch – PadDeck never sees your password.",
                    )
                } else {
                    tr(
                        "Bestätige die Anmeldung auf der Twitch-Seite und komm dann hierher zurück. Oder öffne twitch.tv/activate auf einem anderen Gerät und gib diesen Code ein:",
                        "Confirm the sign-in on the Twitch page, then come back here. Or open twitch.tv/activate on another device and enter this code:",
                    )
                },
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
            )
            if (code != null) {
                Spacer(Modifier.height(12.dp))
                Text(code, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = 5.sp)
            }
            Twitch.error?.let {
                Spacer(Modifier.height(10.dp))
                Text(it, color = WarnAmber, fontSize = 13.sp, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(16.dp))
            Text(
                if (code == null) trk("A  Mit Twitch verbinden", "A  Connect with Twitch") else trk("A  Twitch-Seite öffnen", "A  Open Twitch page"),
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(TwitchPurple)
                    .clickable {
                        SoundFx.confirm()
                        Twitch.login(ctx, openUrl = onOpenUrl)
                    }
                    .padding(horizontal = 26.dp, vertical = 11.dp),
            )
            if (code != null) {
                Text(
                    trk("X  Abbrechen", "X  Cancel"),
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 13.sp,
                    modifier = Modifier.clickable { Twitch.cancelLogin() }.padding(12.dp),
                )
            }
        }
    }
}
