package io.github.sds100.keymapper.base.padmapper

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder

/**
 * Emulator-Bibliothek wie beim AYN Odin / ES-DE:
 * ROM-Ordner (einmal gewählt, ohne Speicher-Berechtigung) → Spiele nach Konsole →
 * Start direkt im passenden Emulator. Startbefehle wie in ES-DE (Open Source).
 * PadMapper liefert keine ROMs oder BIOS-Dateien.
 */

/** Wie ein Emulator ein Spiel bekommt */
class Emu(
    val name: String,
    /** Paket → Activity (".x" = relativ zum Paket) */
    val apps: List<Pair<String, String>>,
    val action: String? = null,
    val category: String? = null,
    /** Spiel als Daten-URI (content://…) */
    val dataSaf: Boolean = false,
    /** Spiel als Daten-URI mit echtem Dateipfad (file) */
    val dataPath: Boolean = false,
    /** Spiel als Extra (content://…) */
    val extraSaf: String? = null,
    /** Spiel als Extra mit echtem Dateipfad */
    val extraPath: String? = null,
    /** RetroArch-Kern */
    val core: String? = null,
    val clear: Boolean = false,
    val boolExtra: Pair<String, Boolean>? = null,
    /** Play-Store-Paket zum Nachinstallieren (null = nicht im Play Store) */
    val store: String? = null,
)

class EmuSystem(
    val id: String,
    val short: String,
    val name: String,
    val color: Color,
    val folders: List<String>,
    /** Endungen, die eindeutig zu dieser Konsole gehören (auch außerhalb des Konsolen-Ordners) */
    val uniqueExt: List<String>,
    /** Endungen, die im Konsolen-Ordner gelten */
    val ext: List<String>,
    /** libretro-thumbnails-Repo für Cover */
    val thumbs: String,
    val emus: List<Emu>,
)

class Rom(val system: String, val name: String, val docId: String, val title: String)

private val RA_APPS = listOf(
    "com.retroarch.aarch64" to "com.retroarch.browser.retroactivity.RetroActivityFuture",
    "com.retroarch" to "com.retroarch.browser.retroactivity.RetroActivityFuture",
    "com.retroarch.ra32" to "com.retroarch.browser.retroactivity.RetroActivityFuture",
)

private fun ra(core: String, label: String) = Emu("RetroArch ($label)", RA_APPS, action = Intent.ACTION_MAIN, core = core, store = "com.retroarch.aarch64")

private val DUCKSTATION = Emu(
    "DuckStation",
    listOf("com.github.stenzek.duckstation" to ".EmulationActivity"),
    extraSaf = "bootPath",
    clear = true,
    boolExtra = "resumeState" to false,
    store = "com.github.stenzek.duckstation",
)
private val NETHERSX2 = Emu(
    "NetherSX2 / AetherSX2",
    listOf("xyz.aethersx2.android" to ".EmulationActivity"),
    action = Intent.ACTION_MAIN,
    extraSaf = "bootPath",
    clear = true,
)
private val PPSSPP = Emu(
    "PPSSPP",
    listOf("org.ppsspp.ppssppgold" to "org.ppsspp.ppsspp.PpssppActivity", "org.ppsspp.ppsspp" to ".PpssppActivity"),
    action = Intent.ACTION_VIEW,
    category = Intent.CATEGORY_DEFAULT,
    dataSaf = true,
    store = "org.ppsspp.ppsspp",
)
private val DOLPHIN = Emu(
    "Dolphin",
    listOf("org.dolphinemu.dolphinemu" to ".ui.main.TvMainActivity"),
    action = Intent.ACTION_MAIN,
    category = "android.intent.category.LEANBACK_LAUNCHER",
    extraSaf = "AutoStartFile",
    store = "org.dolphinemu.dolphinemu",
)
private val MELONDS = Emu(
    "melonDS",
    listOf("me.magnum.melonds" to ".ui.emulator.EmulatorActivity"),
    action = "me.magnum.melonds.LAUNCH_ROM",
    extraSaf = "uri",
    store = "me.magnum.melonds",
)
private val DRASTIC = Emu(
    "DraStic",
    listOf("com.dsemu.drastic" to ".DraSticActivity"),
    dataSaf = true,
    clear = true,
    store = "com.dsemu.drastic",
)
private val AZAHAR = Emu(
    "Azahar / Lime3DS / Citra",
    listOf(
        "org.azahar_emu.azahar" to "org.citra.citra_emu.activities.EmulationActivity",
        "io.github.lime3ds.android" to ".activities.EmulationActivity",
        "org.citra.citra_emu" to ".activities.EmulationActivity",
    ),
    dataSaf = true,
    clear = true,
    // Play-Store-Version hat noch die alte Lime3DS-Paket-ID
    store = "io.github.lime3ds.android",
)
private val M64FZ = Emu(
    "Mupen64Plus FZ",
    listOf(
        "org.mupen64plusae.v3.fzurita.pro" to "paulscode.android.mupen64plusae.SplashActivity",
        "org.mupen64plusae.v3.fzurita" to "paulscode.android.mupen64plusae.SplashActivity",
    ),
    action = Intent.ACTION_VIEW,
    dataSaf = true,
    store = "org.mupen64plusae.v3.fzurita",
)
private val MYBOY = Emu(
    "My Boy!",
    listOf("com.fastemulator.gba" to ".EmulatorActivity"),
    action = Intent.ACTION_VIEW,
    dataSaf = true,
    store = "com.fastemulator.gba",
)
private val REDREAM = Emu(
    "Redream",
    listOf("io.recompiled.redream" to ".MainActivity"),
    action = Intent.ACTION_VIEW,
    dataSaf = true,
    store = "io.recompiled.redream",
)
private val FLYCAST = Emu(
    "Flycast",
    listOf("com.flycast.emulator" to "com.reicast.emulator.MainActivity"),
    action = Intent.ACTION_VIEW,
    dataPath = true,
    store = "com.flycast.emulator",
)

val EMU_SYSTEMS = listOf(
    EmuSystem(
        "psx", "PS1", "PlayStation", Color(0xFF8E9AAF), listOf("psx", "ps1", "playstation", "psone", "playstation 1"),
        listOf("pbp"), listOf("chd", "cue", "pbp", "m3u", "iso", "img", "ecm", "mds", "ccd", "bin", "7z", "zip"),
        "Sony_-_PlayStation", listOf(DUCKSTATION, ra("pcsx_rearmed", "PCSX ReARMed")),
    ),
    EmuSystem(
        "ps2", "PS2", "PlayStation 2", Color(0xFF3C5BB5), listOf("ps2", "playstation2", "playstation 2"),
        emptyList(), listOf("chd", "iso", "cso", "bin", "img", "gz", "m3u", "elf"),
        "Sony_-_PlayStation_2", listOf(NETHERSX2),
    ),
    EmuSystem(
        "psp", "PSP", "PlayStation Portable", Color(0xFF2A2A2A), listOf("psp", "playstation portable"),
        listOf("cso"), listOf("iso", "cso", "chd", "pbp", "elf"),
        "Sony_-_PlayStation_Portable", listOf(PPSSPP, ra("ppsspp", "PPSSPP")),
    ),
    EmuSystem(
        "n64", "N64", "Nintendo 64", Color(0xFF2E8B57), listOf("n64", "nintendo64", "nintendo 64"),
        listOf("n64", "z64", "v64"), listOf("n64", "z64", "v64", "zip", "7z"),
        "Nintendo_-_Nintendo_64", listOf(M64FZ, ra("mupen64plus_next_gles3", "Mupen64Plus")),
    ),
    EmuSystem(
        "nds", "DS", "Nintendo DS", Color(0xFF9AA4B2), listOf("nds", "ds", "nintendo ds"),
        listOf("nds"), listOf("nds", "zip", "7z"),
        "Nintendo_-_Nintendo_DS", listOf(MELONDS, DRASTIC, ra("melondsds", "melonDS")),
    ),
    EmuSystem(
        "n3ds", "3DS", "Nintendo 3DS", Color(0xFFD13B3B), listOf("n3ds", "3ds", "nintendo 3ds"),
        listOf("3ds", "cci", "cxi", "3dsx"), listOf("3ds", "cci", "cxi", "3dsx", "app"),
        "Nintendo_-_Nintendo_3DS", listOf(AZAHAR),
    ),
    EmuSystem(
        "gc", "GC", "GameCube", Color(0xFF5B4BB7), listOf("gc", "gamecube", "ngc"),
        listOf("gcz"), listOf("iso", "rvz", "gcz", "ciso", "gcm", "m3u"),
        "Nintendo_-_GameCube", listOf(DOLPHIN),
    ),
    EmuSystem(
        "wii", "Wii", "Wii", Color(0xFF6FA8DC), listOf("wii"),
        listOf("wbfs", "wad"), listOf("iso", "rvz", "wbfs", "wad", "ciso"),
        "Nintendo_-_Wii", listOf(DOLPHIN),
    ),
    EmuSystem(
        "gba", "GBA", "Game Boy Advance", Color(0xFF6A3FA0), listOf("gba", "gameboy advance", "game boy advance"),
        listOf("gba"), listOf("gba", "zip", "7z"),
        "Nintendo_-_Game_Boy_Advance", listOf(ra("mgba", "mGBA"), MYBOY),
    ),
    EmuSystem(
        "gbc", "GBC", "Game Boy Color", Color(0xFFC9A227), listOf("gbc", "gameboy color", "game boy color"),
        listOf("gbc"), listOf("gbc", "gb", "zip", "7z"),
        "Nintendo_-_Game_Boy_Color", listOf(ra("gambatte", "Gambatte")),
    ),
    EmuSystem(
        "gb", "GB", "Game Boy", Color(0xFF7D8F3A), listOf("gb", "gameboy", "game boy"),
        listOf("gb"), listOf("gb", "zip", "7z"),
        "Nintendo_-_Game_Boy", listOf(ra("gambatte", "Gambatte")),
    ),
    EmuSystem(
        "snes", "SNES", "Super Nintendo", Color(0xFF7B68C8), listOf("snes", "sfc", "super nintendo", "supernintendo"),
        listOf("sfc", "smc"), listOf("sfc", "smc", "zip", "7z"),
        "Nintendo_-_Super_Nintendo_Entertainment_System", listOf(ra("snes9x", "Snes9x")),
    ),
    EmuSystem(
        "nes", "NES", "NES", Color(0xFFB03A3A), listOf("nes", "famicom", "fc"),
        listOf("nes", "fds"), listOf("nes", "fds", "zip", "7z"),
        "Nintendo_-_Nintendo_Entertainment_System", listOf(ra("fceumm", "FCEUmm")),
    ),
    EmuSystem(
        "megadrive", "MD", "Mega Drive / Genesis", Color(0xFF1F3B73), listOf("megadrive", "genesis", "md", "mega drive"),
        listOf("md", "gen", "smd"), listOf("md", "gen", "smd", "bin", "zip", "7z"),
        "Sega_-_Mega_Drive_-_Genesis", listOf(ra("genesis_plus_gx", "Genesis Plus GX")),
    ),
    EmuSystem(
        "mastersystem", "SMS", "Master System", Color(0xFF345C9C), listOf("mastersystem", "sms", "master system"),
        listOf("sms"), listOf("sms", "zip", "7z"),
        "Sega_-_Master_System_-_Mark_III", listOf(ra("genesis_plus_gx", "Genesis Plus GX")),
    ),
    EmuSystem(
        "gamegear", "GG", "Game Gear", Color(0xFF3A3A3A), listOf("gamegear", "gg", "game gear"),
        listOf("gg"), listOf("gg", "zip", "7z"),
        "Sega_-_Game_Gear", listOf(ra("genesis_plus_gx", "Genesis Plus GX")),
    ),
    EmuSystem(
        "dreamcast", "DC", "Dreamcast", Color(0xFFE07A24), listOf("dreamcast", "dc"),
        listOf("gdi", "cdi"), listOf("chd", "gdi", "cdi", "m3u"),
        "Sega_-_Dreamcast", listOf(REDREAM, FLYCAST, ra("flycast", "Flycast")),
    ),
    EmuSystem(
        "saturn", "SAT", "Sega Saturn", Color(0xFF55606E), listOf("saturn", "sega saturn"),
        emptyList(), listOf("chd", "cue", "iso", "m3u", "ccd", "mds"),
        "Sega_-_Saturn", listOf(ra("yabasanshiro", "YabaSanshiro")),
    ),
    EmuSystem(
        "arcade", "ARC", "Arcade", Color(0xFFB8860B), listOf("arcade", "mame", "fbneo", "neogeo"),
        emptyList(), listOf("zip", "7z"),
        "MAME", listOf(ra("fbneo", "FinalBurn Neo"), ra("mame2003_plus", "MAME 2003-Plus")),
    ),
)

/** Alle Pakete, die PadMapper sehen muss (auch im Manifest unter <queries>) */
val EMU_PACKAGES: List<String> = EMU_SYSTEMS.flatMap { s -> s.emus.flatMap { e -> e.apps.map { it.first } } }.distinct()

object EmuLibrary {
    private const val PREFS = "emu"

    var folder by mutableStateOf<String?>(null)
        private set
    var roms by mutableStateOf<List<Rom>>(emptyList())
        private set
    var scanning by mutableStateOf(false)
        private set
    var installed by mutableStateOf<Set<String>>(emptySet())
        private set

    /** gewählter Emulator pro Konsole (Index in EmuSystem.emus) */
    val choice = mutableStateMapOf<String, Int>()
    val covers = mutableStateMapOf<String, ImageBitmap?>()
    var version by mutableIntStateOf(0)
        private set

    private var loaded = false

    /** Öffnet die Ordnerauswahl (von PadHomeActivity gesetzt) */
    var picker: (() -> Unit)? = null

    fun init(ctx: Context) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        folder = p.getString("folder", null)
        refreshInstalled(ctx)
        if (loaded) return
        loaded = true
        EMU_SYSTEMS.forEach { s -> choice[s.id] = p.getInt("emu_" + s.id, -1) }
        try {
            val f = File(ctx.filesDir, "emu_roms.json")
            if (f.exists()) {
                val a = JSONArray(f.readText())
                roms = (0 until a.length()).map {
                    val o = a.getJSONObject(it)
                    Rom(o.getString("s"), o.getString("n"), o.getString("d"), cleanTitle(o.getString("n")))
                }
            }
        } catch (_: Exception) {
        }
    }

    fun refreshInstalled(ctx: Context) {
        val pm = ctx.packageManager
        installed = EMU_PACKAGES.filter {
            try {
                pm.getPackageInfo(it, 0)
                true
            } catch (_: Exception) {
                false
            }
        }.toSet()
    }

    fun setFolder(ctx: Context, uri: Uri) {
        try {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {
        }
        folder = uri.toString()
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("folder", folder).apply()
    }

    fun systemsWithGames(): List<EmuSystem> {
        val ids = roms.map { it.system }.toSet()
        return EMU_SYSTEMS.filter { it.id in ids }
    }

    fun romsOf(system: String) = roms.filter { it.system == system }

    /** Emulator für eine Konsole: gewählter, sonst der erste installierte, sonst der erste */
    fun emuFor(s: EmuSystem): Emu {
        val c = choice[s.id] ?: -1
        if (c in s.emus.indices) return s.emus[c]
        return s.emus.firstOrNull { e -> e.apps.any { it.first in installed } } ?: s.emus.first()
    }

    fun isInstalled(e: Emu) = e.apps.any { it.first in installed }

    fun cycleEmu(ctx: Context, s: EmuSystem) {
        val cur = s.emus.indexOf(emuFor(s))
        val n = (cur + 1) % s.emus.size
        choice[s.id] = n
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("emu_" + s.id, n).apply()
    }

    // ------------------------------------------------------------------ Einlesen

    suspend fun scan(ctx: Context) = withContext(Dispatchers.IO) {
        val f = folder ?: return@withContext
        if (scanning) return@withContext
        scanning = true
        try {
            val tree = Uri.parse(f)
            val rootId = DocumentsContract.getTreeDocumentId(tree)
            val out = ArrayList<Rom>()
            walk(ctx, tree, rootId, emptyList(), 0, out)
            val sorted = out.sortedWith(compareBy({ it.system }, { it.title.lowercase() }))
            roms = sorted
            version++
            val a = JSONArray()
            sorted.forEach { a.put(JSONObject().put("s", it.system).put("n", it.name).put("d", it.docId)) }
            try {
                File(ctx.filesDir, "emu_roms.json").writeText(a.toString())
            } catch (_: Exception) {
            }
        } catch (_: Exception) {
        } finally {
            scanning = false
        }
    }

    private class Child(val id: String, val name: String, val dir: Boolean)

    private fun list(ctx: Context, tree: Uri, docId: String): List<Child> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        val res = ArrayList<Child>()
        ctx.contentResolver.query(
            uri,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1) ?: continue
                res += Child(id, name, c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR)
            }
        }
        return res
    }

    private fun systemForFolder(name: String): EmuSystem? {
        val n = name.lowercase().trim()
        return EMU_SYSTEMS.firstOrNull { s -> s.folders.any { it == n } }
    }

    private fun walk(ctx: Context, tree: Uri, docId: String, path: List<String>, depth: Int, out: MutableList<Rom>) {
        if (depth > 4 || out.size > 8000) return
        val kids = try {
            list(ctx, tree, docId)
        } catch (_: Exception) {
            return
        }
        // Konsole aus dem Ordnernamen (der tiefste passende Ordner zählt)
        val sys = path.asReversed().firstNotNullOfOrNull { systemForFolder(it) }
        val names = kids.filter { !it.dir }.map { it.name.lowercase() }.toSet()
        for (k in kids) {
            if (k.name.startsWith(".")) continue
            if (k.dir) {
                // Systemordner von Emulatoren auslassen
                val low = k.name.lowercase()
                if (low in setOf("bios", "saves", "states", "android", "cheats", "textures", "screenshots", "memcards")) continue
                walk(ctx, tree, k.id, path + k.name, depth + 1, out)
                continue
            }
            val dot = k.name.lastIndexOf('.')
            if (dot <= 0) continue
            val ext = k.name.substring(dot + 1).lowercase()
            val base = k.name.substring(0, dot)
            val s = when {
                sys != null && ext in sys.ext -> sys
                sys == null -> EMU_SYSTEMS.firstOrNull { ext in it.uniqueExt }
                else -> null
            } ?: continue
            // .bin neben .cue / Disc-Dateien neben .m3u nicht doppelt zeigen
            if (ext == "bin" && "${base.lowercase()}.cue" in names) continue
            if (ext in setOf("cue", "chd", "iso") && names.any { it.endsWith(".m3u") } &&
                Regex("\\(disc ?\\d", RegexOption.IGNORE_CASE).containsMatchIn(base)
            ) {
                continue
            }
            out += Rom(s.id, k.name, k.id, cleanTitle(k.name))
        }
    }

    /** "Crash Bandicoot (Europe) (En,Fr).chd" → "Crash Bandicoot" */
    fun cleanTitle(file: String): String {
        val dot = file.lastIndexOf('.')
        var t = if (dot > 0) file.substring(0, dot) else file
        t = t.replace(Regex("\\s*[\\(\\[][^\\)\\]]*[\\)\\]]"), "").replace('_', ' ').trim()
        return t.ifEmpty { file }
    }

    // ------------------------------------------------------------------ Starten

    private fun docUri(r: Rom): Uri? {
        val f = folder ?: return null
        return DocumentsContract.buildDocumentUriUsingTree(Uri.parse(f), r.docId)
    }

    /** "primary:ROMs/psx/x.chd" → "/storage/emulated/0/ROMs/psx/x.chd" */
    private fun realPath(r: Rom): String? {
        val i = r.docId.indexOf(':')
        if (i < 0) return null
        val vol = r.docId.substring(0, i)
        val rel = r.docId.substring(i + 1)
        return if (vol == "primary") "/storage/emulated/0/$rel" else "/storage/$vol/$rel"
    }

    /** true = gestartet, false = Emulator fehlt */
    fun launch(ctx: Context, r: Rom): Boolean {
        val s = EMU_SYSTEMS.firstOrNull { it.id == r.system } ?: return false
        val e = emuFor(s)
        val app = e.apps.firstOrNull { it.first in installed } ?: return false
        val pkg = app.first
        val cls = if (app.second.startsWith(".")) pkg + app.second else app.second
        val saf = docUri(r)
        val path = realPath(r)
        val i = Intent()
        i.component = ComponentName(pkg, cls)
        e.action?.let { i.action = it }
        e.category?.let { i.addCategory(it) }
        if (e.dataSaf && saf != null) i.data = saf
        if (e.dataPath && path != null) i.data = Uri.parse("file://$path")
        if (e.extraSaf != null && saf != null) i.putExtra(e.extraSaf, saf.toString())
        if (e.extraPath != null && path != null) i.putExtra(e.extraPath, path)
        e.boolExtra?.let { i.putExtra(it.first, it.second) }
        if (e.core != null) {
            if (path != null) i.putExtra("ROM", path)
            i.putExtra("LIBRETRO", "/data/data/$pkg/cores/${e.core}_libretro_android.so")
            i.putExtra("CONFIGFILE", "/storage/emulated/0/Android/data/$pkg/files/retroarch.cfg")
            i.putExtra("QUITFOCUS", "")
        }
        // Lesezugriff auf genau diese Datei weitergeben
        if (saf != null) {
            i.clipData = ClipData.newRawUri("rom", saf)
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (e.clear) i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return try {
            ctx.startActivity(i)
            Trophies.bump(ctx, "emu", r.system)
            true
        } catch (_: Exception) {
            // Ersatzweg: Emulator mit "Öffnen mit" ansprechen, sonst einfach öffnen
            try {
                val v = Intent(Intent.ACTION_VIEW).setDataAndType(saf, "*/*").setPackage(pkg)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                ctx.startActivity(v)
                true
            } catch (_: Exception) {
                try {
                    ctx.packageManager.getLaunchIntentForPackage(pkg)?.let {
                        ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        true
                    } ?: false
                } catch (_: Exception) {
                    false
                }
            }
        }
    }

    // ------------------------------------------------------------------ Cover

    private fun coverDir(ctx: Context) = File(ctx.cacheDir, "emu_covers").apply { mkdirs() }

    private fun coverKey(r: Rom) = (r.system + "/" + r.name).hashCode().toUInt().toString()

    /** Cover von libretro-thumbnails (GitHub), passend zum Dateinamen (No-Intro/Redump-Namen) */
    suspend fun loadCover(ctx: Context, r: Rom) = withContext(Dispatchers.IO) {
        val key = coverKey(r)
        if (covers.containsKey(key)) return@withContext
        val s = EMU_SYSTEMS.firstOrNull { it.id == r.system } ?: return@withContext
        val f = File(coverDir(ctx), "$key.img")
        val miss = File(coverDir(ctx), "$key.miss")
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
        val dot = r.name.lastIndexOf('.')
        val base = if (dot > 0) r.name.substring(0, dot) else r.name
        val candidates = listOf(base, base.replace(Regex("\\s*\\(Disc \\d+\\)", RegexOption.IGNORE_CASE), "")).distinct()
        for (c in candidates) {
            val safe = c.replace(Regex("[&*/:`<>?\\\\|\"]"), "_")
            val enc = URLEncoder.encode(safe, "UTF-8").replace("+", "%20")
            val url = "https://raw.githubusercontent.com/libretro-thumbnails/${s.thumbs}/master/Named_Boxarts/$enc.png"
            try {
                val bytes = NetGuard.getImage(url)
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                if (opts.outWidth <= 0) continue
                var sample = 1
                while (maxOf(opts.outWidth, opts.outHeight) / sample > 400) sample *= 2
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                    ?: continue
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

    fun coverOf(r: Rom): ImageBitmap? = covers[coverKey(r)]
}
