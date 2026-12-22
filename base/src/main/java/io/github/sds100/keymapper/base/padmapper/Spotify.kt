package io.github.sds100.keymapper.base.padmapper

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Base64
import android.view.KeyEvent
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Spotify-Konto: eigene Playlists lesen und starten. Anmeldung im Browser (PKCE, ohne Client-Secret);
 * PadDeck sieht nie ein Passwort. Spotify erlaubt privaten Apps nur wenige Nutzer pro Client-ID,
 * deshalb trägt jeder seine eigene ein.
 */
object Spotify {
    const val REDIRECT = "paddeck-spotify://callback"
    const val DASHBOARD = "https://developer.spotify.com/dashboard"
    private const val TOKEN = "https://accounts.spotify.com/api/token"
    private const val API = "https://api.spotify.com/v1/"
    private const val SCOPES = "playlist-read-private playlist-read-collaborative user-read-playback-state user-modify-playback-state"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val lock = Mutex()

    var clientId by mutableStateOf("")
        private set
    var loggedIn by mutableStateOf(false)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var access = ""
    private var refresh = ""
    private var until = 0L
    private var verifier = ""
    private var state = ""
    private var loadedAt = 0L
    private var inited = false

    /** Nicht im Cloud-Backup und nicht in der Sicherungsdatei */
    private fun file(ctx: Context) = File(ctx.applicationContext.noBackupFilesDir, "spotify.json")

    fun init(ctx: Context) {
        if (inited) return
        inited = true
        try {
            val f = file(ctx)
            if (!f.exists()) return
            val o = JSONObject(f.readText())
            clientId = o.optString("c")
            refresh = o.optString("r")
            verifier = o.optString("v")
            state = o.optString("s")
            loggedIn = refresh.isNotEmpty()
        } catch (_: Exception) {
        }
    }

    private fun save(ctx: Context) {
        try {
            file(ctx).writeText(JSONObject().put("c", clientId).put("r", refresh).put("v", verifier).put("s", state).toString())
        } catch (_: Exception) {
        }
    }

    private val ID = Regex("(?<![0-9a-fA-F])[0-9a-fA-F]{32}(?![0-9a-fA-F])")

    fun setClientId(ctx: Context, text: String): Boolean {
        val id = ID.find(text)?.value ?: return false
        if (id != clientId) logout(ctx)
        clientId = id
        error = null
        save(ctx)
        return true
    }

    fun forgetClientId(ctx: Context) {
        logout(ctx)
        clientId = ""
        save(ctx)
    }

    private fun random(n: Int): String {
        val b = ByteArray(n).also { SecureRandom().nextBytes(it) }
        return Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun form(vararg p: Pair<String, String>) = p.joinToString("&") { it.first + "=" + enc(it.second) }

    fun login(ctx: Context) {
        if (clientId.isEmpty()) return
        error = null
        verifier = random(64)
        state = random(16)
        save(ctx)
        val hash = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        val challenge = Base64.encodeToString(hash, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        browse(
            ctx,
            "https://accounts.spotify.com/authorize?" + form(
                "client_id" to clientId, "response_type" to "code", "redirect_uri" to REDIRECT, "state" to state,
                "scope" to SCOPES, "code_challenge_method" to "S256", "code_challenge" to challenge,
            ),
        )
    }

    fun browse(ctx: Context, url: String) {
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            error = tr("Kein Browser gefunden", "No browser found")
        }
    }

    /** Rückkehr aus dem Browser */
    fun callback(ctx: Context, uri: Uri) {
        val app = ctx.applicationContext
        init(app)
        // Nur die Antwort auf die eigene, gerade gestartete Anmeldung annehmen
        if (state.isEmpty() || verifier.isEmpty() || uri.getQueryParameter("state") != state) return
        val code = uri.getQueryParameter("code")
        val v = verifier
        state = ""
        verifier = ""
        save(app)
        if (code == null) {
            error = tr("Anmeldung abgebrochen", "Sign-in cancelled")
            return
        }
        loading = true
        scope.launch {
            try {
                val (s, t) = post("grant_type" to "authorization_code", "code" to code, "redirect_uri" to REDIRECT, "client_id" to clientId, "code_verifier" to v)
                if (s != 200) {
                    error = tr("Spotify hat die Anmeldung abgelehnt ($s)", "Spotify rejected the sign-in ($s)")
                    return@launch
                }
                take(app, JSONObject(t))
                loggedIn = true
                loadedAt = 0L
                SoundFx.confirm()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = offline()
            } finally {
                loading = false
            }
            if (loggedIn) load(app)
        }
    }

    private fun offline() = tr("Keine Verbindung zu Spotify", "No connection to Spotify")

    private suspend fun post(vararg p: Pair<String, String>) =
        withContext(Dispatchers.IO) { NetGuard.spotify(TOKEN, "POST", form(*p)) }

    private fun take(ctx: Context, o: JSONObject) {
        access = o.getString("access_token")
        refresh = o.optString("refresh_token").ifEmpty { refresh }
        until = SystemClock.elapsedRealtime() + (o.optLong("expires_in", 3600L) - 60L) * 1000L
        save(ctx)
    }

    fun logout(ctx: Context) {
        access = ""
        refresh = ""
        until = 0L
        loadedAt = 0L
        loggedIn = false
        error = null
        Playlists.setAccount(ctx, emptyList())
        save(ctx)
    }

    private suspend fun token(ctx: Context, stale: String? = null): String? = lock.withLock {
        if (access.isNotEmpty() && access != stale && SystemClock.elapsedRealtime() < until) return@withLock access
        if (refresh.isEmpty()) return@withLock null
        val (s, t) = post("grant_type" to "refresh_token", "refresh_token" to refresh, "client_id" to clientId)
        if (s == 200) {
            take(ctx, JSONObject(t))
            return@withLock access
        }
        // Spotify-Anmeldungen gelten höchstens 6 Monate
        if (s == 400 || s == 401) {
            logout(ctx)
            error = tr("Anmeldung abgelaufen – bitte neu anmelden", "Sign-in expired – please sign in again")
        }
        null
    }

    private suspend fun api(ctx: Context, path: String, method: String = "GET", body: String? = null): Pair<Int, String> {
        var used = token(ctx) ?: return 401 to ""
        var r = withContext(Dispatchers.IO) { NetGuard.spotify(API + path, method, body, used) }
        if (r.first == 401) {
            used = token(ctx, used) ?: return r
            r = withContext(Dispatchers.IO) { NetGuard.spotify(API + path, method, body, used) }
        }
        return r
    }

    /** Eigene und gefolgte Playlists holen; höchstens alle 5 Minuten, außer force */
    fun load(ctx: Context, force: Boolean = false) {
        val app = ctx.applicationContext
        init(app)
        if (!loggedIn || loading) return
        if (!force && loadedAt > 0 && SystemClock.elapsedRealtime() - loadedAt < 300_000L) return
        loading = true
        scope.launch {
            try {
                val list = ArrayList<Playlists.Item>()
                var offset = 0
                while (offset < 200) {
                    val (s, t) = api(app, "me/playlists?limit=50&offset=$offset")
                    if (s != 200) {
                        if (loggedIn) {
                            error = when (s) {
                                403 -> tr("Spotify verweigert den Zugriff. Der Besitzer der Client-ID braucht Premium, andere Konten müssen im Dashboard unter „User Management“ stehen.", "Spotify denies access. The owner of the Client ID needs Premium, other accounts must be listed in the dashboard under \"User Management\".")
                                429 -> tr("Spotify bremst gerade – später nochmal versuchen", "Spotify is rate limiting – try again later")
                                else -> tr("Playlists konnten nicht geladen werden ($s)", "Couldn't load your playlists ($s)")
                            }
                        }
                        return@launch
                    }
                    val o = JSONObject(t)
                    val a = o.getJSONArray("items")
                    for (n in 0 until a.length()) {
                        val p = a.optJSONObject(n) ?: continue
                        val id = p.optString("uri").removePrefix("spotify:playlist:")
                        if (id.isEmpty() || !id.all { it.isLetterOrDigit() }) continue
                        // Das kleinste Bild, das für eine Kachel reicht
                        val imgs = p.optJSONArray("images")
                        val urls = if (imgs == null) emptyList() else (0 until imgs.length()).mapNotNull { imgs.optJSONObject(it) }
                        val img = (urls.lastOrNull { it.optInt("width") >= 300 } ?: urls.firstOrNull())?.optString("url").orEmpty()
                        list += Playlists.Item(Playlists.SPOTIFY, "playlist", id, p.optString("name").take(120), img)
                    }
                    if (o.isNull("next") || a.length() == 0) break
                    offset += a.length()
                }
                error = null
                loadedAt = SystemClock.elapsedRealtime()
                Playlists.setAccount(app, list)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = offline()
            } finally {
                loading = false
            }
        }
    }

    /** Auf dem gerade aktiven Gerät starten, sonst auf diesem Handy; false = Spotify muss erst geöffnet werden */
    suspend fun play(ctx: Context, uri: String): Boolean {
        val app = ctx.applicationContext
        init(app)
        if (!loggedIn) return false
        return try {
            val (s, t) = api(app, "me/player/devices")
            if (s != 200) return false
            val a = JSONObject(t).optJSONArray("devices") ?: return false
            val all = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { !it.optBoolean("is_restricted") && !it.isNull("id") }
            val own = setOf(Build.MODEL, Settings.Global.getString(app.contentResolver, "device_name")).filterNotNull().map { it.lowercase() }
            val phones = all.filter { it.optString("type").lowercase() in setOf("smartphone", "tablet") }
            val d = all.firstOrNull { it.optBoolean("is_active") }
                ?: phones.firstOrNull { it.optString("name").lowercase() in own }
                ?: phones.singleOrNull()
                ?: return false
            val body = JSONObject()
            if (uri.startsWith("spotify:track:")) body.put("uris", org.json.JSONArray().put(uri)) else body.put("context_uri", uri)
            api(app, "me/player/play?device_id=" + enc(d.getString("id")), "PUT", body.toString()).first in 200..204
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }
}

/** Nimmt die Antwort der Spotify-Anmeldung aus dem Browser an und kehrt zu PadDeck zurück */
class SpotifyLoginActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Lang.init(this)
        intent?.data?.takeIf { it.scheme == "paddeck-spotify" && it.host == "callback" }?.let { Spotify.callback(this, it) }
        startActivity(Intent(this, PadHomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
}

/** Anmelden, abmelden und einmalige Einrichtung */
class SpotifyPanel : Panel() {
    private var ctx: Context? = null
    private var sel by mutableIntStateOf(0)

    private fun actions(): List<Pair<String, () -> Unit>> {
        val c = ctx ?: return emptyList()
        return when {
            Spotify.loggedIn -> listOf(
                tr("Aktualisieren", "Refresh") to { Spotify.load(c, true) },
                tr("Abmelden", "Sign out") to {
                    Spotify.logout(c)
                    sel = 0
                },
            )
            Spotify.clientId.isNotEmpty() -> listOf(
                tr("Anmelden", "Sign in") to { Spotify.login(c) },
                tr("Andere Client-ID", "Different Client ID") to {
                    Spotify.forgetClientId(c)
                    sel = 0
                },
            )
            else -> listOf(
                tr("Spotify-Seite öffnen", "Open Spotify page") to { Spotify.browse(c, Spotify.DASHBOARD) },
                tr("Adresse kopieren", "Copy address") to {
                    c.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("PadDeck", Spotify.REDIRECT))
                    Toast.makeText(c, tr("Kopiert: ", "Copied: ") + Spotify.REDIRECT, Toast.LENGTH_SHORT).show()
                },
                tr("Client-ID einfügen", "Paste Client ID") to { paste(c) },
            )
        }
    }

    private fun paste(c: Context) {
        val text = try {
            c.getSystemService(ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.coerceToText(c)?.toString().orEmpty()
        } catch (_: Exception) {
            ""
        }
        if (Spotify.setClientId(c, text)) {
            sel = 0
        } else {
            Toast.makeText(c, tr("Keine Client-ID in der Zwischenablage (32 Zeichen)", "No Client ID in the clipboard (32 characters)"), Toast.LENGTH_LONG).show()
        }
    }

    override fun key(code: Int, repeat: Int): Boolean {
        val list = actions()
        when (code) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                val to = (sel + if (code == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1).coerceIn(0, (list.size - 1).coerceAtLeast(0))
                if (to != sel) SoundFx.move()
                sel = to
            }
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> if (repeat == 0) {
                SoundFx.confirm()
                list.getOrNull(sel)?.second?.invoke()
            }
            else -> return false
        }
        return true
    }

    @Composable
    override fun Content(accent: Color) {
        ctx = LocalContext.current
        PanelCard("Spotify", trk("◀▶ Wählen   A OK   B Schließen", "◀▶ Select   A OK   B Close"), maxWidth = 620.dp) {
            val text = when {
                Spotify.loggedIn && Spotify.loading -> tr("Playlists werden geladen …", "Loading playlists …")
                Spotify.loggedIn -> tr("Verbunden. ${Playlists.accountSize} Playlists aus deinem Konto.", "Connected. ${Playlists.accountSize} playlists from your account.")
                Spotify.loading -> tr("Anmeldung läuft …", "Signing in …")
                Spotify.clientId.isNotEmpty() -> tr(
                    "Du meldest dich im Browser direkt bei Spotify an. PadDeck sieht dein Passwort nicht und darf nur deine Playlists lesen und die Wiedergabe steuern.",
                    "You sign in at Spotify in your browser. PadDeck never sees your password and may only read your playlists and control playback.",
                )
                else -> tr(
                    "Einmal einrichten (Spotify Premium nötig). Spotify lässt pro Client-ID nur wenige Nutzer zu, deshalb braucht jeder seine eigene:\n\n1. „Spotify-Seite öffnen“, anmelden, „Create app“\n2. Name und Beschreibung frei wählen, z. B. „Mein Deck“\n3. Bei „Redirect URIs“ eintragen und auf „Add“ tippen:\n    ${Spotify.REDIRECT}\n4. „Web API“ anhaken und speichern\n5. Die „Client ID“ kopieren und hier einfügen\n\nDas „Client Secret“ braucht PadDeck nicht – gib es niemandem.",
                    "One-time setup (needs Spotify Premium). Spotify allows only a few users per Client ID, so everyone needs their own:\n\n1. \"Open Spotify page\", sign in, \"Create app\"\n2. Choose any name and description, e.g. \"My deck\"\n3. Under \"Redirect URIs\" enter this and tap \"Add\":\n    ${Spotify.REDIRECT}\n4. Tick \"Web API\" and save\n5. Copy the \"Client ID\" and paste it here\n\nPadDeck doesn't need the \"Client Secret\" – don't share it with anyone.",
                )
            }
            Text(text, color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp, lineHeight = 22.sp)
            Spotify.error?.let { Text(it, color = Color(0xFFFF9A8A), fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp)) }
            Row(Modifier.padding(top = 16.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                actions().forEachIndexed { n, a ->
                    PanelButton(a.first, if (InputMode.touch) n == 0 else n == sel) {
                        sel = n
                        a.second()
                    }
                }
            }
        }
    }
}
