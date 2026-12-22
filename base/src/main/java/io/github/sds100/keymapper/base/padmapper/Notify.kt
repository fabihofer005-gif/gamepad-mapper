package io.github.sds100.keymapper.base.padmapper

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.mutableStateOf
import androidx.core.app.NotificationCompat
import io.github.sds100.keymapper.base.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Einträge der Glocke: PadMapper-Update, eigene Meldungen, Updates installierter Spiele */
object Bell {
    /** Vom Nutzer entfernte Einträge. Eine neue Version hat eine neue Kennung und erscheint wieder. */
    private val gone = mutableStateOf<Set<String>?>(null)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("notify", Context.MODE_PRIVATE)

    fun removed(ctx: Context): Set<String> =
        gone.value ?: (prefs(ctx).getStringSet("gone", null)?.toSet() ?: emptySet()).also { gone.value = it }

    fun remove(ctx: Context, ids: Collection<String>) {
        val s = trim(removed(ctx) + ids)
        gone.value = s
        prefs(ctx).edit().putStringSet("gone", s).apply()
    }

    /** Schon angesehene Einträge; null = Glocke seit dieser Fassung noch nie geöffnet */
    private val read = mutableStateOf<Set<String>?>(null)

    fun seen(ctx: Context): Set<String>? =
        read.value ?: prefs(ctx).getStringSet("read", null)?.toSet()?.also { read.value = it }

    fun markSeen(ctx: Context, ids: Collection<String>) {
        val old = seen(ctx)
        if (old != null && old.containsAll(ids)) return
        val s = trim((old ?: emptySet()) + ids)
        read.value = s
        prefs(ctx).edit().putStringSet("read", s).apply()
    }

    /** Von Streams (viele kurzlebige Kennungen) nur die neuesten merken – die Nummern steigen mit der Zeit */
    private fun trim(s: Set<String>): Set<String> {
        val live = s.filter { it.startsWith(LIVE) }
        if (live.size <= 150) return s
        return s - live.sortedBy { it.removePrefix(LIVE).toLongOrNull() ?: 0L }.dropLast(100).toSet()
    }

    private const val LIVE = "tw-"

    /** Gefolgte Streamer, die gerade live sind; der zuletzt gestartete zuerst */
    fun live(ctx: Context): List<NewsItem> {
        if (!LivePrefs.flag(ctx, LivePrefs.FOLLOW)) return emptyList()
        val out = removed(ctx)
        return Twitch.streams.filter { it.stream.isNotEmpty() && LIVE + it.stream !in out }
            .sortedByDescending { it.started }
            .take(10)
            .map { s ->
                val at = clock(s.started)
                NewsItem(
                    LIVE + s.stream,
                    tr("Twitch · LIVE", "Twitch · LIVE") + if (at.isEmpty()) "" else tr(" seit $at", " since $at"),
                    "${s.name} ist live",
                    listOf(s.sub, s.title.take(140)).filter { it.isNotBlank() }.joinToString(" · "),
                    "${s.name} is live",
                    listOf(s.sub, s.title.take(140)).filter { it.isNotBlank() }.joinToString(" · "),
                    link = s.link,
                )
            }
    }

    private fun clock(utc: String): String = try {
        val f = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        f.parse(utc.take(19))?.let { SimpleDateFormat("HH:mm", Locale.GERMAN).format(it) }.orEmpty()
    } catch (_: Exception) {
        ""
    }

    private fun day(d: String): Long? = try {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(d.take(10))?.time
    } catch (_: Exception) {
        null
    }

    fun items(
        update: UpdateCheck.Update?,
        manual: List<NewsItem>,
        games: List<Pair<String, String>>,
        live: List<NewsItem> = emptyList(),
    ): List<NewsItem> =
        listOfNotNull(
            update?.let { u ->
                NewsItem(
                    "upd-km-${u.number}",
                    u.date,
                    "Update verfügbar: KM-${u.number}",
                    "Neue PadDeck-Version. Mit A oder Tippen direkt installieren.",
                    "Update available: KM-${u.number}",
                    "New PadDeck version. Press A or tap to install it right away.",
                    link = u.url,
                )
            },
        ) + live + (
            // Updates deiner installierten Spiele (letzte 30 Tage)
            manual + games.mapNotNull { (pkg, label) ->
                val i = GameUpdates.infoFor(pkg) ?: return@mapNotNull null
                val t = day(i.date) ?: return@mapNotNull null
                if ((System.currentTimeMillis() - t) / 86_400_000L > 30) return@mapNotNull null
                val ver = if (i.version.isNotBlank() && i.version.length <= 16) " · v${i.version}" else ""
                val txt = i.text.take(140).let { if (i.text.length > 140) "$it …" else it }
                NewsItem(
                    "gupd-$pkg-${i.version}",
                    i.date,
                    "Update: $label$ver",
                    txt.ifBlank { "Neue Version im Play Store." },
                    "Update: $label$ver",
                    txt.ifBlank { "New version on Google Play." },
                    link = "https://play.google.com/store/apps/details?id=$pkg",
                )
            }
            ).sortedByDescending { it.date }

    /** Neuigkeiten zu Spielen auf der Wunschliste (letzte 14 Tage, höchstens eine pro Spiel) */
    fun wishNews(wishes: List<CatalogGame>): List<NewsItem> = wishes.take(30).mapNotNull { w ->
        val n = GameUpdates.newsFor(w.name, 1).firstOrNull() ?: return@mapNotNull null
        val t = day(n.date) ?: return@mapNotNull null
        if ((System.currentTimeMillis() - t) / 86_400_000L > 14) return@mapNotNull null
        NewsItem(
            "wish-${w.pkg}-${n.url.hashCode().toUInt()}", n.date.take(10),
            "Wunschliste: ${w.name}", n.title + " (${n.source})", "Wishlist: ${w.name}", n.title + " (${n.source})", link = n.url,
        )
    }

    /** Spiel wurde seit dem Erscheinen des Updates noch nicht aktualisiert */
    fun pending(ctx: Context, pkg: String): Boolean {
        val t = day(GameUpdates.infoFor(pkg)?.date ?: return false) ?: return false
        return try {
            ctx.packageManager.getPackageInfo(pkg, 0).lastUpdateTime < t
        } catch (_: Exception) {
            false
        }
    }
}

/**
 * Android-Benachrichtigung, wenn in der Glocke etwas Neues steht. Geprüft wird alle paar Stunden,
 * solange die Bedienungshilfe läuft; nie mitten im Spiel und nur einmal pro Eintrag.
 */
object Notify {
    private const val CHANNEL = "padmapper_bell"
    private const val ID = 7300
    private const val EVERY = 3 * 3_600_000L
    private const val LIVE_CHANNEL = "padmapper_twitch"
    private const val LIVE_ID = 7301
    private const val LIVE_EVERY = 5 * 60_000L
    const val EXTRA_BELL = "bell"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var next = 0L
    private var busy = false

    private var nextLive = 0L
    private var busyLive = false

    /** Bereits bekannte Streams; null = erster Abruf, da wird nur gemerkt */
    private var knownLive: Set<String>? = null

    /** Streamer → letzte Meldung, damit ein kurzer Abbruch nicht gleich noch einmal meldet */
    private val toldAt = HashMap<String, Long>()

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("notify", Context.MODE_PRIVATE)
    fun enabled(ctx: Context) = prefs(ctx).getBoolean("on", false) && allowed(ctx)

    fun setEnabled(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("on", on).apply()
        // Beim Einschalten nur merken, was schon da ist – gemeldet wird erst, was danach kommt
        if (on) {
            prefs(ctx).edit().remove("seen").apply()
            next = 0L
            nextLive = 0L
            knownLive = null
        } else {
            cancel(ctx)
        }
    }

    fun needsPermission(ctx: Context) = Build.VERSION.SDK_INT >= 33 &&
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    fun allowed(ctx: Context) = try {
        !needsPermission(ctx) && ctx.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    } catch (_: Exception) {
        false
    }

    fun openSettings(ctx: Context) {
        try {
            ctx.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: Exception) {
        }
    }

    fun cancel(ctx: Context) {
        try {
            ctx.getSystemService(NotificationManager::class.java)?.run {
                cancel(ID)
                cancel(LIVE_ID)
            }
        } catch (_: Exception) {
        }
    }

    /** Vom Dienst regelmäßig aufgerufen */
    fun tick(ctx: Context, playing: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (!playing) tickLive(ctx.applicationContext, now)
        if (playing || busy || now < next || !enabled(ctx)) return
        busy = true
        val app = ctx.applicationContext
        scope.launch {
            try {
                check(app)
                next = SystemClock.elapsedRealtime() + EVERY
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                next = SystemClock.elapsedRealtime() + EVERY / 6
            } finally {
                busy = false
            }
        }
    }

    private fun tickLive(ctx: Context, now: Long) {
        if (busyLive || now < nextLive || !enabled(ctx) || !LivePrefs.flag(ctx, LivePrefs.FOLLOW)) return
        Twitch.init(ctx)
        if (!Twitch.loggedIn) return
        busyLive = true
        nextLive = now + LIVE_EVERY
        scope.launch {
            try {
                if (Twitch.loadLive(ctx)) checkLive(ctx)
            } finally {
                busyLive = false
            }
        }
    }

    private fun checkLive(ctx: Context) {
        val all = Bell.live(ctx)
        val known = knownLive
        knownLive = (known ?: emptySet()) + Twitch.streams.map { "tw-" + it.stream }
        if (known == null || PadHomeVisible.now) return
        val now = SystemClock.elapsedRealtime()
        val fresh = all.filter { n ->
            n.id !in known && (toldAt[n.link.orEmpty()]?.let { now - it > 3_600_000L } ?: true)
        }
        if (fresh.isEmpty()) return
        fresh.forEach { toldAt[it.link.orEmpty()] = now }
        show(ctx, fresh, live = true)
    }

    private suspend fun check(ctx: Context) {
        UpdateCheck.check(ctx)
        NewsFeed.refresh(ctx)
        GameUpdates.refresh(ctx)
        val games = withContext(Dispatchers.Default) {
            val pm = ctx.packageManager
            GameLibrary.games(ctx).mapNotNull { pkg ->
                try {
                    pkg to pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                } catch (_: Exception) {
                    null
                }
            }
        }
        val wishes = GameLibrary.wishes(ctx).filter { w -> games.none { it.first == w.pkg } }
        val all = Bell.items(UpdateCheck.available.value, NewsFeed.items.value + Bell.wishNews(wishes) + listOfNotNull(Recap.bell(ctx)), games + wishes.map { it.pkg to it.name })
        val done = games.filter { !Bell.pending(ctx, it.first) }.map { "gupd-${it.first}-" }
        val seen = prefs(ctx).getStringSet("seen", null)
        // Alte Kennungen behalten, damit nichts doppelt kommt, wenn eine Quelle kurz fehlt
        prefs(ctx).edit().putStringSet("seen", ((seen ?: emptySet()) + all.map { it.id }).toList().takeLast(400).toSet()).apply()
        if (seen == null || PadHomeVisible.now) return
        val fresh = all.filter { n -> n.id !in seen && n.id !in Bell.removed(ctx) && done.none { n.id.startsWith(it) } }
        if (fresh.isNotEmpty()) show(ctx, fresh)
    }

    private fun show(ctx: Context, items: List<NewsItem>, live: Boolean = false) {
        val channel = if (live) LIVE_CHANNEL else CHANNEL
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(
                channel,
                if (live) tr("Twitch: Streamer live", "Twitch: streamers live") else tr("Neuigkeiten & Updates", "News & updates"),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        val open = PendingIntent.getActivity(
            ctx, 1,
            Intent(ctx, PadHomeActivity::class.java).putExtra(EXTRA_BELL, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val b = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_padmapper_note)
            .setAutoCancel(true)
            .setContentIntent(open)
        if (items.size == 1) {
            b.setContentTitle(items[0].title()).setContentText(items[0].text())
                .setStyle(NotificationCompat.BigTextStyle().bigText(items[0].text()))
        } else {
            val style = NotificationCompat.InboxStyle()
            items.take(6).forEach { style.addLine(it.title()) }
            b.setContentTitle(
                if (live) {
                    tr("${items.size} Streamer sind live", "${items.size} streamers are live")
                } else {
                    tr("${items.size} Neuigkeiten", "${items.size} new updates")
                },
            )
                .setContentText(items.joinToString(", ") { it.title() })
                .setStyle(style)
        }
        try {
            nm.notify(if (live) LIVE_ID else ID, b.build())
        } catch (_: SecurityException) {
        }
    }
}
