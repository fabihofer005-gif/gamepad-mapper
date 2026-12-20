package io.github.sds100.keymapper.base.padmapper

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import android.view.KeyEvent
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * PC-Spiele über DroidDeck (Open Source, GPL-3.0): PadMapper zeigt die Bibliothek
 * im Konsolen-Look und startet die Spiele über DroidDecks offizielle Frontend-Schnittstelle
 * (docs/frontend-integration.md im DroidDeck-Repository). DroidDeck selbst übernimmt Steam,
 * Proton und FEX – PadMapper liefert keine Spiele.
 *
 * Bibliothek: DroidDecks „Frontend-Dateien“ (Sync-Knopf auf der Spiele-Seite) legen pro Spiel
 * eine kleine Datei an, Dateiname = Spielname, Inhalt = DroidDeck-ID, Endung = Shop.
 */

class PcGame(val title: String, val id: String, val source: String, val docId: String)

object PcLibrary {
    private const val PREFS = "pc"
    private const val ACTIVITY = "com.droiddeck.launcher.FrontEndActivity"
    const val ACTION = "com.droiddeck.launcher.LAUNCH_GAME"
    const val RELEASES = "https://github.com/Droid-Deck/DroidDeck/releases"

    /** Offizieller Name zuerst, dann DroidDecks Varianten mit fremden Paketnamen */
    val PACKAGES = listOf("com.droiddeck.launcher", "com.tencent.ig", "com.antutu.benchmark.full", "com.ludashi.benchmark")

    private val SOURCES = mapOf(
        "steam" to "STEAM", "pcgame" to "STEAM", "droiddeck" to "STEAM",
        "epic" to "EPIC", "gog" to "GOG", "amazon" to "AMAZON", "xbox" to "XBOX",
        "ubisoft" to "UBISOFT", "ea" to "EA", "rockstar" to "ROCKSTAR",
        "battlenet" to "BATTLENET", "itch" to "ITCH", "gamejolt" to "GAMEJOLT",
    )

    private val SOURCE_LABEL = mapOf(
        "STEAM" to "Steam", "EPIC" to "Epic", "GOG" to "GOG", "AMAZON" to "Amazon", "XBOX" to "Xbox",
        "UBISOFT" to "Ubisoft", "EA" to "EA", "ROCKSTAR" to "Rockstar", "BATTLENET" to "Battle.net",
        "ITCH" to "itch.io", "GAMEJOLT" to "Game Jolt",
    )

    fun sourceLabel(s: String) = SOURCE_LABEL[s] ?: s

    var folder by mutableStateOf<String?>(null)
        private set
    var games by mutableStateOf<List<PcGame>>(emptyList())
        private set
    var scanning by mutableStateOf(false)
        private set

    /** Paket der installierten DroidDeck-Variante, null = nicht installiert */
    var droidDeck by mutableStateOf<String?>(null)
        private set

    val covers = mutableStateMapOf<String, ImageBitmap?>()

    var picker: (() -> Unit)? = null

    private var loaded = false

    fun init(ctx: Context) {
        folder = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("folder", null)
        refreshInstalled(ctx)
        if (loaded) return
        loaded = true
        try {
            val f = File(ctx.filesDir, "pc_games.json")
            if (f.exists()) {
                val a = JSONArray(f.readText())
                games = (0 until a.length()).map {
                    val o = a.getJSONObject(it)
                    PcGame(o.getString("t"), o.getString("i"), o.getString("s"), o.getString("d"))
                }
            }
        } catch (_: Exception) {
        }
    }

    /** Nur Pakete, die wirklich DroidDecks Frontend-Activity haben (z. B. nicht das echte PUBG) */
    fun refreshInstalled(ctx: Context) {
        val pm = ctx.packageManager
        droidDeck = PACKAGES.firstOrNull { p ->
            try {
                pm.getActivityInfo(ComponentName(p, ACTIVITY), 0)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun setFolder(ctx: Context, uri: Uri) {
        try {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {
        }
        folder = uri.toString()
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("folder", folder).apply()
    }

    suspend fun scan(ctx: Context) = withContext(Dispatchers.IO) {
        val f = folder ?: return@withContext
        if (scanning) return@withContext
        scanning = true
        try {
            val tree = Uri.parse(f)
            val rootId = DocumentsContract.getTreeDocumentId(tree)
            val out = ArrayList<PcGame>()
            val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, rootId)
            ctx.contentResolver.query(
                uri,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_SIZE),
                null, null, null,
            )?.use { c ->
                while (c.moveToNext() && out.size < 3000) {
                    val docId = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    if (name.startsWith(".")) continue
                    val dot = name.lastIndexOf('.')
                    if (dot <= 0) continue
                    val src = SOURCES[name.substring(dot + 1).lowercase()] ?: continue
                    if (!c.isNull(2) && c.getLong(2) > 200) continue
                    val id = readId(ctx, DocumentsContract.buildDocumentUriUsingTree(tree, docId)) ?: continue
                    out += PcGame(name.substring(0, dot).trim(), id, src, docId)
                }
            }
            val sorted = out.sortedBy { it.title.lowercase() }
            games = sorted
            val a = JSONArray()
            sorted.forEach { a.put(JSONObject().put("t", it.title).put("i", it.id).put("s", it.source).put("d", it.docId)) }
            try {
                File(ctx.filesDir, "pc_games.json").writeText(a.toString())
            } catch (_: Exception) {
            }
        } catch (_: Exception) {
        } finally {
            scanning = false
        }
    }

    /** Die Datei enthält nur die ID: Ziffern, bei manchen Shops auch Buchstaben */
    private fun readId(ctx: Context, uri: Uri): String? = try {
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { NetGuard.readBytes(it, 200) }
        bytes?.toString(Charsets.UTF_8)?.trim()?.takeIf { it.isNotEmpty() && it.length <= 120 && it.all { ch -> ch.isLetterOrDigit() || ch in "-_.:" } }
    } catch (_: Exception) {
        null
    }

    /** true = an DroidDeck übergeben */
    fun launch(ctx: Context, g: PcGame): Boolean {
        val i = Intent(ACTION)
            .putExtra("app_id", g.id)
            .putExtra("game_source", g.source)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        droidDeck?.let { i.component = ComponentName(it, ACTIVITY) }
        return try {
            ctx.startActivity(i)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openDroidDeck(ctx: Context): Boolean {
        val p = droidDeck ?: return false
        val i = ctx.packageManager.getLaunchIntentForPackage(p)
            ?: Intent().setComponent(ComponentName(p, ACTIVITY))
        return try {
            ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: Exception) {
            false
        }
    }

    // ------------------------------------------------------------------ Cover (Steam)

    private fun steamId(g: PcGame): String? =
        g.id.takeIf { g.source == "STEAM" && it.length in 1..10 && it.all(Char::isDigit) }

    private fun coverDir(ctx: Context) = File(ctx.cacheDir, "pc_covers").apply { mkdirs() }

    fun coverOf(g: PcGame): ImageBitmap? = covers[g.source + g.id]

    suspend fun loadCover(ctx: Context, g: PcGame) = withContext(Dispatchers.IO) {
        val key = g.source + g.id
        if (covers.containsKey(key)) return@withContext
        val id = steamId(g)
        if (id == null) {
            covers[key] = null
            return@withContext
        }
        val f = File(coverDir(ctx), "$id.jpg")
        val miss = File(coverDir(ctx), "$id.miss")
        try {
            if (f.exists()) {
                covers[key] = BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap()
                return@withContext
            }
            if (miss.exists() && System.currentTimeMillis() - miss.lastModified() < 7L * 86_400_000L) {
                covers[key] = null
                return@withContext
            }
        } catch (_: Exception) {
        }
        val urls = listOf(
            "${NetGuard.STEAM_ART_NEW}$id/library_600x900.jpg",
            "${NetGuard.STEAM_ART_OLD}$id/library_600x900.jpg",
        )
        for (url in urls) {
            try {
                val bytes = NetGuard.getImage(url)
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = 2 }) ?: continue
                try {
                    f.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it) }
                } catch (_: Exception) {
                }
                covers[key] = bmp.asImageBitmap()
                return@withContext
            } catch (_: Exception) {
            }
        }
        try {
            miss.writeText("")
        } catch (_: Exception) {
        }
        covers[key] = null
    }
}

// =====================================================================
//  Steuerung
// =====================================================================

var PC_COLS = 6

val PC_NAV = PcNav()

class PcNav {
    var sel by mutableIntStateOf(0)
    var msg by mutableStateOf<String?>(null)
    var rescan: (() -> Unit)? = null

    /** true = Taste verarbeitet; B, L1/R1, L2/R2 laufen im Hauptmenü weiter */
    fun onKey(ctx: Context, code: Int, pickFolder: () -> Unit, openUrl: (String) -> Unit): Boolean {
        val confirm = code == KeyEvent.KEYCODE_BUTTON_A || code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
        val nav = code in setOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN)
        if (PcLibrary.droidDeck == null) {
            if (confirm) {
                SoundFx.confirm()
                openUrl(PcLibrary.RELEASES)
                return true
            }
            if (code == KeyEvent.KEYCODE_BUTTON_START) {
                PcLibrary.refreshInstalled(ctx)
                SoundFx.move()
                return true
            }
            return nav || code == KeyEvent.KEYCODE_BUTTON_X || code == KeyEvent.KEYCODE_BUTTON_Y
        }
        val games = PcLibrary.games
        if (code == KeyEvent.KEYCODE_BUTTON_Y || (confirm && (PcLibrary.folder == null || games.isEmpty()))) {
            SoundFx.confirm()
            pickFolder()
            return true
        }
        if (code == KeyEvent.KEYCODE_BUTTON_X) {
            SoundFx.confirm()
            if (!PcLibrary.openDroidDeck(ctx)) msg = tr("DroidDeck ließ sich nicht öffnen", "Couldn't open DroidDeck")
            return true
        }
        if (code == KeyEvent.KEYCODE_BUTTON_START) {
            if (PcLibrary.folder != null) {
                SoundFx.confirm()
                msg = tr("Wird neu eingelesen …", "Rescanning …")
                rescan?.invoke()
            }
            return true
        }
        if (games.isEmpty()) return nav
        sel = sel.coerceIn(0, games.size - 1)
        when (code) {
            KeyEvent.KEYCODE_DPAD_LEFT -> if (sel % PC_COLS > 0) move(sel - 1) else Haptics.bump()
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (sel % PC_COLS < PC_COLS - 1 && sel < games.size - 1) move(sel + 1) else Haptics.bump()
            KeyEvent.KEYCODE_DPAD_UP -> if (sel >= PC_COLS) move(sel - PC_COLS) else Haptics.bump()
            KeyEvent.KEYCODE_DPAD_DOWN -> when {
                sel + PC_COLS < games.size -> move(sel + PC_COLS)
                sel / PC_COLS < (games.size - 1) / PC_COLS -> move(games.size - 1)
                else -> Haptics.bump()
            }
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                val g = games[sel]
                SoundFx.confirm()
                Haptics.launch()
                if (!PcLibrary.launch(ctx, g)) msg = tr("Start fehlgeschlagen", "Launch failed")
            }
            else -> return false
        }
        return true
    }

    private fun move(i: Int) {
        sel = i
        SoundFx.move()
    }
}

// =====================================================================
//  Oberfläche
// =====================================================================

private val SteamBlue = Color(0xFF1A9FFF)

@Composable
fun PcTab(nav: PcNav, accent: Color, onPickFolder: () -> Unit, onOpenUrl: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    DisposableEffect(Unit) {
        nav.rescan = { scope.launch { PcLibrary.scan(ctx) } }
        onDispose { nav.rescan = null }
    }
    LaunchedEffect(PcLibrary.folder) {
        PcLibrary.refreshInstalled(ctx)
        if (PcLibrary.folder != null) PcLibrary.scan(ctx)
    }
    when {
        PcLibrary.droidDeck == null -> PcEmpty(
            icon = { Icon(Icons.Rounded.Computer, contentDescription = null, tint = Color.White, modifier = Modifier.size(40.dp)) },
            title = tr("PC-Spiele mit DroidDeck", "PC games with DroidDeck"),
            text = tr(
                "DroidDeck bringt Steam und deine PC-Spiele aufs Handy (Open Source, kostenlos). PadMapper zeigt sie dann hier und startet sie direkt.\n\nBraucht einen Snapdragon mit Adreno 730 oder neuer, Android 9+ und am besten 12 GB RAM.",
                "DroidDeck brings Steam and your PC games to your phone (open source, free). PadMapper then shows them here and launches them directly.\n\nNeeds a Snapdragon with Adreno 730 or newer, Android 9+ and ideally 12 GB of RAM.",
            ),
            button = tr("A  DroidDeck auf GitHub holen", "A  Get DroidDeck on GitHub"),
            accent = accent,
            onClick = { onOpenUrl(PcLibrary.RELEASES) },
        )
        PcLibrary.folder == null || (PcLibrary.games.isEmpty() && !PcLibrary.scanning) -> PcEmpty(
            icon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = Color.White, modifier = Modifier.size(40.dp)) },
            title = if (PcLibrary.folder == null) tr("DroidDeck verbinden", "Connect DroidDeck") else tr("Keine Spiele gefunden", "No games found"),
            text = tr(
                "1. In DroidDeck auf der Spiele-Seite oben „Frontend files“ (Sync) antippen und einen Ordner wählen, z. B. „PadMapper PC“.\n2. Hier denselben Ordner wählen.\n\nDanach erscheinen alle installierten PC-Spiele mit Cover. Neue Spiele: in DroidDeck erneut syncen, hier Start drücken.",
                "1. In DroidDeck, tap \"Frontend files\" (sync) at the top of the Games page and pick a folder, e.g. \"PadMapper PC\".\n2. Pick the same folder here.\n\nAll installed PC games then show up with cover art. New games: sync again in DroidDeck, press Start here.",
            ),
            button = tr("A  Ordner wählen     X  DroidDeck öffnen", "A  Pick folder     X  Open DroidDeck"),
            accent = accent,
            onClick = onPickFolder,
        )
        PcLibrary.games.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(tr("Spiele werden eingelesen …", "Scanning games …"), color = Color.White.copy(alpha = 0.7f), fontSize = 18.sp)
        }
        else -> PcGrid(nav, accent)
    }
}

@Composable
private fun PcEmpty(icon: @Composable () -> Unit, title: String, text: String, button: String, accent: Color, onClick: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 620.dp).padding(bottom = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(SteamBlue.copy(alpha = 0.8f), accent.copy(alpha = 0.6f)))),
                contentAlignment = Alignment.Center,
            ) { icon() }
            Spacer(Modifier.height(16.dp))
            Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Text(text, color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(18.dp))
            Text(
                button,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(accent.copy(alpha = 0.85f))
                    .clickable(onClick = onClick)
                    .padding(horizontal = 22.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun PcGrid(nav: PcNav, accent: Color) {
    val ctx = LocalContext.current
    val games = PcLibrary.games
    val sel = nav.sel.coerceIn(0, games.size - 1)
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("PC-Spiele", "PC games"), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(12.dp))
            Text(
                tr("${games.size} Spiele · über DroidDeck", "${games.size} games · via DroidDeck"),
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 14.sp,
            )
            if (PcLibrary.scanning) {
                Spacer(Modifier.width(12.dp))
                Text(tr("liest ein …", "scanning …"), color = Color.White.copy(alpha = 0.45f), fontSize = 13.sp)
            }
        }
        games.getOrNull(sel)?.let { g ->
            Text(
                g.title + "  ·  " + PcLibrary.sourceLabel(g.source),
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        nav.msg?.let {
            LaunchedEffect(it) {
                kotlinx.coroutines.delay(3000)
                nav.msg = null
            }
            Text(it, color = WarnAmber, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        }
        Spacer(Modifier.height(10.dp))
        BoxWithConstraints(Modifier.fillMaxSize()) {
            PC_COLS = (maxWidth / 150.dp).toInt().coerceIn(3, 9)
            val state = rememberLazyGridState()
            LaunchedEffect(sel) {
                try {
                    state.animateScrollToItem(sel)
                } catch (_: Exception) {
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(PC_COLS),
                state = state,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(top = 6.dp, bottom = 70.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(games, key = { _, g -> g.source + g.id }) { i, g ->
                    LaunchedEffect(g.id) { PcLibrary.loadCover(ctx, g) }
                    val focused = i == sel
                    val sc by animateFloatAsState(if (focused) 1.06f else 1f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "pcCard")
                    val cover = PcLibrary.coverOf(g)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f / 3f)
                            .graphicsLayer {
                                scaleX = sc
                                scaleY = sc
                            }
                            .clip(RoundedCornerShape(14.dp))
                            .background(Brush.verticalGradient(listOf(Color(0xFF2A3F5A), Color(0xFF17202C))))
                            .border(if (focused) 2.dp else 0.dp, if (focused) Color.White else Color.Transparent, RoundedCornerShape(14.dp))
                            .clickable {
                                if (nav.sel == i) {
                                    if (!PcLibrary.launch(ctx, g)) nav.msg = tr("Start fehlgeschlagen", "Launch failed")
                                } else {
                                    nav.sel = i
                                }
                            },
                    ) {
                        if (cover != null) {
                            Image(cover, contentDescription = g.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        } else {
                            Text(
                                g.title,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.align(Alignment.Center).padding(10.dp),
                            )
                        }
                        Text(
                            PcLibrary.sourceLabel(g.source),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.Black.copy(alpha = 0.55f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}
