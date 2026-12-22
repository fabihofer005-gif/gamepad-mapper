package io.github.sds100.keymapper.base.padmapper

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URI
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * Sicherheitsregeln für alles, was PadDeck aus dem Internet lädt oder öffnet:
 * - nur verschlüsselt (https)
 * - nur von bekannten Seiten
 * - mit Größenbegrenzung, damit eine manipulierte Datei die App nicht lahmlegen kann
 */
object NetGuard {
    /** Spielelisten und News kommen nur aus dem eigenen GitHub-Repository. */
    private const val DATA_PREFIX = "https://raw.githubusercontent.com/fabihofer005-gif/gamepad-mapper/"

    /** Dasselbe Repository nach der Umbenennung */
    private const val DATA_PREFIX_NEW = "https://raw.githubusercontent.com/fabihofer005-gif/PadDeck/"

    /** Eigene Releases (Update-Hinweis): nur dieses Repository */
    const val RELEASE_PREFIX = "https://github.com/fabihofer005-gif/gamepad-mapper/releases/"
    /** Neue Fehlermeldung (Issue-Formular) im PadDeck-Repo */
    const val ISSUES_NEW = "https://github.com/fabihofer005-gif/gamepad-mapper/issues/new"
    const val LATEST_RELEASE_API = "https://api.github.com/repos/fabihofer005-gif/gamepad-mapper/releases/latest"

    /** Alle Versionsnummern samt Testversionen (die Release-Liste selbst ist nicht nach Datum sortiert) */
    const val TAGS_API = "https://api.github.com/repos/fabihofer005-gif/gamepad-mapper/git/matching-refs/tags/km-"

    /** Eine bestimmte Version, dahinter „km-N“ */
    const val RELEASE_TAG_API = "https://api.github.com/repos/fabihofer005-gif/gamepad-mapper/releases/tags/"
    private val RELEASE_TAG = Regex("km-\\d{1,6}")

    /** Bilder: Google Play, YouTube und die Bild-Server der News-Seiten. */
    private val IMAGE_HOSTS = listOf(
        "googleusercontent.com", "ytimg.com", "gamerantimages.com", "futurecdn.net",
        "mobilegaminghub.com", "toucharcade.com", "gamingonphone.com", "wp.com",
        "static-cdn.jtvnw.net", "clips-media-assets.twitch.tv", "clips-media-assets2.twitch.tv",
        "scdn.co", "spotifycdn.com",
    )

    /** Links, die per Tippen geöffnet werden dürfen. */
    private val LINK_HOSTS = listOf(
        "youtube.com", "youtu.be", "play.google.com", "gamerant.com", "techradar.com",
        "mobilegaminghub.com", "toucharcade.com", "gamingonphone.com", "twitch.tv",
    )

    /** Play-Store-Seiten nur zum Auslesen der Bildadresse */
    private val PAGE_HOSTS = listOf("play.google.com")

    /** Öffentliche Link-Vorschau (Name und Bild) für gespeicherte Playlists, ohne Anmeldung */
    const val SPOTIFY_PREVIEW = "https://open.spotify.com/oembed?url="
    const val YOUTUBE_PREVIEW = "https://www.youtube.com/oembed?format=json&url="

    const val MAX_DATA = 3_000_000
    const val MAX_IMAGE = 5_000_000
    const val MAX_PAGE = 2_000_000

    private val PKG = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")

    fun validPackage(pkg: String) = pkg.length <= 200 && PKG.matches(pkg)

    private fun hostOk(url: String, hosts: List<String>): Boolean = try {
        val u = URI(url)
        val h = u.host?.lowercase() ?: ""
        u.scheme.equals("https", ignoreCase = true) && u.userInfo == null &&
            hosts.any { h == it || h.endsWith(".$it") }
    } catch (_: Exception) {
        false
    }

    /** Cover für die Emulator-Bibliothek (libretro-thumbnails auf GitHub) */
    private const val THUMBS_PREFIX = "https://raw.githubusercontent.com/libretro-thumbnails/"

    fun isImageOk(url: String) = hostOk(url, IMAGE_HOSTS) ||
        (url.startsWith(THUMBS_PREFIX) && !url.contains("..") && !url.contains('@'))
    fun isLinkOk(url: String) = hostOk(url, LINK_HOSTS) ||
        (url.startsWith(RELEASE_PREFIX) && !url.contains("..") && !url.contains('@')) ||
        (url.startsWith(ISSUES_NEW) && !url.contains("..") && !url.contains('@'))

    private fun allowed(url: String) =
        url.startsWith(DATA_PREFIX) || url.startsWith(DATA_PREFIX_NEW) || url == LATEST_RELEASE_API || url == TAGS_API ||
            (url.startsWith(RELEASE_TAG_API) && RELEASE_TAG.matches(url.removePrefix(RELEASE_TAG_API))) || isImageOk(url) || hostOk(url, PAGE_HOSTS) ||
            url.startsWith(SPOTIFY_PREVIEW) || url.startsWith(YOUTUBE_PREVIEW)

    /** Verbindung nur über https zu erlaubten Adressen (Weiterleitungen bleiben bei https). */
    fun open(url: String, userAgent: String? = null): HttpsURLConnection {
        require(allowed(url)) { "Adresse nicht erlaubt" }
        val c = URL(url).openConnection() as? HttpsURLConnection ?: throw IllegalArgumentException("kein https")
        c.connectTimeout = 6000
        c.readTimeout = 8000
        if (userAgent != null) c.setRequestProperty("User-Agent", userAgent)
        return c
    }

    private val RELEASE_HOSTS = setOf("github.com", "objects.githubusercontent.com", "release-assets.githubusercontent.com")

    fun isReleaseHost(url: String) = url.startsWith("https://") && URL(url).host in RELEASE_HOSTS

    /** Eigene APK aus dem eigenen GitHub-Release (GitHub leitet auf seinen Datei-Server weiter) */
    fun openRelease(url: String): HttpsURLConnection {
        require(url.startsWith(RELEASE_PREFIX + "download/") && !url.contains("..") && !url.contains('@')) { "Adresse nicht erlaubt" }
        val c = URL(url).openConnection() as? HttpsURLConnection ?: throw IllegalArgumentException("kein https")
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        return c
    }

    /** Twitch-Anmeldung und -API: Status und Antwort (auch bei Fehlern); Token gehen nur an diese zwei Adressen. */
    fun twitch(url: String, body: String? = null, auth: String? = null, clientId: String? = null, patchJson: Boolean = false): Pair<Int, String> {
        require(url.startsWith("https://id.twitch.tv/oauth2/") || url.startsWith("https://api.twitch.tv/helix/")) { "Adresse nicht erlaubt" }
        val c = URL(url).openConnection() as? HttpsURLConnection ?: throw IllegalArgumentException("kein https")
        try {
            c.connectTimeout = 8000
            c.readTimeout = 10000
            c.instanceFollowRedirects = false
            if (auth != null) c.setRequestProperty("Authorization", auth)
            if (clientId != null) c.setRequestProperty("Client-Id", clientId)
            if (body != null) {
                c.requestMethod = if (patchJson) "PATCH" else "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", if (patchJson) "application/json" else "application/x-www-form-urlencoded")
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            val s = c.responseCode
            val stream = if (s < 400) c.inputStream else c.errorStream
            return s to (stream?.use { readBytes(it, MAX_DATA) }?.toString(Charsets.UTF_8) ?: "")
        } finally {
            c.disconnect()
        }
    }

    /** Spotify-Anmeldung und -API: Status und Antwort; Token gehen nur an diese zwei Adressen. */
    fun spotify(url: String, method: String, body: String? = null, token: String? = null): Pair<Int, String> {
        val login = url == "https://accounts.spotify.com/api/token"
        require(login || url.startsWith("https://api.spotify.com/v1/me/")) { "Adresse nicht erlaubt" }
        val c = URL(url).openConnection() as? HttpsURLConnection ?: throw IllegalArgumentException("kein https")
        try {
            c.connectTimeout = 8000
            c.readTimeout = 10000
            c.instanceFollowRedirects = false
            c.requestMethod = method
            if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", if (login) "application/x-www-form-urlencoded" else "application/json")
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            val s = c.responseCode
            val stream = if (s < 400) c.inputStream else c.errorStream
            return s to (stream?.use { readBytes(it, MAX_DATA) }?.toString(Charsets.UTF_8) ?: "")
        } finally {
            c.disconnect()
        }
    }

    fun readBytes(input: InputStream, max: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > max) throw IllegalStateException("Datei zu groß")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    /** Datei herunterladen (Text), nur aus erlaubten Quellen und begrenzt groß. */
    fun getText(url: String, max: Int = MAX_DATA, userAgent: String? = null): String {
        if (url.startsWith(DATA_PREFIX)) {
            // Unter dem alten Namen nicht mehr da: beim neuen nachsehen
            return try {
                fetchText(url, max, userAgent)
            } catch (_: java.io.FileNotFoundException) {
                fetchText(DATA_PREFIX_NEW + url.removePrefix(DATA_PREFIX), max, userAgent)
            }
        }
        return fetchText(url, max, userAgent)
    }

    private fun fetchText(url: String, max: Int, userAgent: String?): String {
        val c = open(url, userAgent)
        try {
            return c.inputStream.use { readBytes(it, max) }.toString(Charsets.UTF_8)
        } finally {
            c.disconnect()
        }
    }

    /** Bild herunterladen, nur aus erlaubten Quellen und begrenzt groß. */
    fun getImage(url: String, userAgent: String? = null): ByteArray {
        require(isImageOk(url)) { "Bildquelle nicht erlaubt" }
        val c = open(url, userAgent)
        try {
            return c.inputStream.use { readBytes(it, MAX_IMAGE) }
        } finally {
            c.disconnect()
        }
    }
}
