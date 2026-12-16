package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

class CatalogGame(val pkg: String, val name: String, val icon: String = "", val genre: String = "", val score: Double = 0.0)

class CatalogSection(val de: String, val en: String, val games: List<CatalogGame>) {
    fun title(): String = tr(de, en)
}

/**
 * Spiele-Katalog für den Store-Reiter.
 * Die Liste liegt auf GitHub (catalog/games.json) und wird beim Start aktualisiert –
 * neue Spiele erscheinen so ohne App-Update. Die Bilder kommen von der jeweiligen Play-Store-Seite.
 */
object StoreCatalog {
    private const val REMOTE =
        "https://raw.githubusercontent.com/fabihofer005-gif/gamepad-mapper/main/catalog/games.json"
    private const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

    private val BUILTIN = """
{
  "version": 1,
  "sections": [
    {"de": "Shooter", "en": "Shooters", "games": [
      {"pkg": "com.activision.callofduty.shooter", "name": "Call of Duty: Mobile"},
      {"pkg": "com.axlebolt.standoff2", "name": "Standoff 2"},
      {"pkg": "com.criticalforceentertainment.criticalops", "name": "Critical Ops"},
      {"pkg": "com.madfingergames.legends", "name": "Shadowgun Legends"},
      {"pkg": "com.gameloft.android.ANMP.GloftM5HM", "name": "Modern Combat 5"}
    ]},
    {"de": "Battle Royale", "en": "Battle Royale", "games": [
      {"pkg": "com.tencent.ig", "name": "PUBG Mobile"},
      {"pkg": "com.dts.freefireth", "name": "Free Fire"},
      {"pkg": "com.dts.freefiremax", "name": "Free Fire MAX"},
      {"pkg": "com.miraclegames.farlight84", "name": "Farlight 84"},
      {"pkg": "com.netease.newspike", "name": "Blood Strike"}
    ]},
    {"de": "MOBA", "en": "MOBA", "games": [
      {"pkg": "com.mobile.legends", "name": "Mobile Legends: Bang Bang"},
      {"pkg": "com.riotgames.league.wildrift", "name": "League of Legends: Wild Rift"},
      {"pkg": "jp.pokemon.pokemonunite", "name": "Pokémon UNITE"},
      {"pkg": "com.levelinfinite.sgameGlobal", "name": "Honor of Kings"},
      {"pkg": "com.supercell.brawlstars", "name": "Brawl Stars"}
    ]},
    {"de": "Rennspiele", "en": "Racing", "games": [
      {"pkg": "com.gameloft.android.ANMP.GloftA9HM", "name": "Asphalt Legends"},
      {"pkg": "com.ea.games.r3_row", "name": "Real Racing 3"},
      {"pkg": "com.carxtech.carxdr2", "name": "CarX Drift Racing 2"},
      {"pkg": "com.naturalmotion.customstreetracer2", "name": "CSR 2"},
      {"pkg": "com.ea.game.nfs14_row", "name": "Need for Speed No Limits"}
    ]},
    {"de": "Sport", "en": "Sports", "games": [
      {"pkg": "com.ea.gp.fifamobile", "name": "EA SPORTS FC Mobile"},
      {"pkg": "jp.konami.pesam", "name": "eFootball"},
      {"pkg": "com.t2ksports.myteam", "name": "NBA 2K Mobile"},
      {"pkg": "com.Psyonix.RL2D", "name": "Rocket League Sideswipe"}
    ]},
    {"de": "Rollenspiele", "en": "Role-playing", "games": [
      {"pkg": "com.miHoYo.GenshinImpact", "name": "Genshin Impact"},
      {"pkg": "com.HoYoverse.hkrpgoversea", "name": "Honkai: Star Rail"},
      {"pkg": "com.HoYoverse.Nap", "name": "Zenless Zone Zero"},
      {"pkg": "com.kurogame.wutheringwaves.global", "name": "Wuthering Waves"},
      {"pkg": "com.blizzard.diablo.immortal", "name": "Diablo Immortal"},
      {"pkg": "com.pearlabyss.blackdesertm.gl", "name": "Black Desert Mobile"}
    ]},
    {"de": "Abenteuer", "en": "Adventure", "games": [
      {"pkg": "com.mojang.minecraftpe", "name": "Minecraft"},
      {"pkg": "com.roblox.client", "name": "Roblox"},
      {"pkg": "com.rockstargames.gtasa", "name": "GTA: San Andreas"},
      {"pkg": "com.playdigious.deadcells.mobile", "name": "Dead Cells"},
      {"pkg": "com.chucklefish.stardewvalley", "name": "Stardew Valley"}
    ]}
  ]
}
    """.trimIndent()

    val sections = mutableStateOf(parse(BUILTIN))

    /** Bilder der Spiele (Paketname -> Bild); die Oberfläche aktualisiert sich automatisch. */
    val icons = mutableStateMapOf<String, ImageBitmap>()
    private val failed = HashSet<String>()
    private var lastFetch = 0L

    private fun cacheFile(ctx: Context) = File(ctx.filesDir, "catalog.json")
    private fun iconDir(ctx: Context) = File(ctx.cacheDir, "store_icons").apply { mkdirs() }

    private fun parse(raw: String): List<CatalogSection> = try {
        val o = JSONObject(raw)
        val arr = o.getJSONArray("sections")
        (0 until minOf(arr.length(), 40)).map { i ->
            val s = arr.getJSONObject(i)
            val g = s.getJSONArray("games")
            CatalogSection(
                s.optString("de"),
                s.optString("en", s.optString("de")),
                (0 until g.length()).mapNotNull { j ->
                    val x = g.getJSONObject(j)
                    // Ungültige Paketnamen überspringen (Schutz für Dateinamen und Links)
                    if (!NetGuard.validPackage(x.optString("pkg"))) return@mapNotNull null
                    CatalogGame(
                        x.getString("pkg"),
                        x.optString("name", x.getString("pkg")),
                        x.optString("icon", ""),
                        x.optString("genre", ""),
                        x.optDouble("score", 0.0),
                    )
                },
            )
        }
    } catch (_: Exception) {
        emptyList()
    }

    /** Katalog aus dem Speicher laden und im Hintergrund von GitHub aktualisieren. */
    suspend fun refresh(ctx: Context) = withContext(Dispatchers.IO) {
        try {
            val f = cacheFile(ctx)
            if (f.exists()) {
                val p = parse(f.readText())
                if (p.isNotEmpty()) sections.value = p
            }
        } catch (_: Exception) {
        }
        if (System.currentTimeMillis() - lastFetch < 30 * 60_000L) return@withContext
        try {
            val raw = NetGuard.getText(REMOTE)
            val p = parse(raw)
            if (p.isNotEmpty()) {
                sections.value = p
                cacheFile(ctx).writeText(raw)
                lastFetch = System.currentTimeMillis()
            }
        } catch (_: Exception) {
        }
    }

    /** Fehlende Bilder laden (zuerst aus dem Speicher, sonst von der Play-Store-Seite). */
    suspend fun loadIcons(ctx: Context, games: List<CatalogGame>) = withContext(Dispatchers.IO) {
        val gate = Semaphore(4)
        coroutineScope {
            games.filter { it.pkg !in icons && it.pkg !in failed }.distinctBy { it.pkg }.map { g ->
                val pkg = g.pkg
                async {
                    gate.withPermit {
                        val img = loadIcon(ctx, pkg, g.icon)
                        if (img != null) icons[pkg] = img else failed.add(pkg)
                    }
                }
            }.awaitAll()
        }
    }

    private fun loadIcon(ctx: Context, pkg: String, knownUrl: String): ImageBitmap? {
        val file = File(iconDir(ctx), "$pkg.png")
        try {
            if (file.exists()) {
                BitmapFactory.decodeFile(file.absolutePath)?.let { return it.asImageBitmap() }
            }
        } catch (_: Exception) {
        }
        if (!NetGuard.validPackage(pkg)) return null
        val url = knownUrl.ifEmpty { null } ?: findIconUrl(pkg) ?: return null
        if (!NetGuard.isImageOk(url)) return null
        return try {
            val bytes = NetGuard.getImage(url, UA)
            // Größe prüfen und bei Bedarf verkleinert laden
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
            var sample = 1
            while (maxOf(opts.outWidth, opts.outHeight) / sample > 512) sample *= 2
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return null
            try {
                file.writeBytes(bytes)
            } catch (_: Exception) {
            }
            bmp.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

    /** Liest die Bildadresse (og:image) aus dem Kopf der Play-Store-Seite. */
    private fun findIconUrl(pkg: String): String? {
        return try {
            if (!NetGuard.validPackage(pkg)) return null
            val c = NetGuard.open("https://play.google.com/store/apps/details?id=$pkg&hl=de", UA)
            c.setRequestProperty("Accept-Language", "de")
            val re = Regex("property=\"og:image\"\\s+content=\"([^\"]+)\"")
            var found: String? = null
            BufferedReader(InputStreamReader(c.inputStream)).use { r ->
                var read = 0
                while (found == null && read < 400_000) {
                    val line = r.readLine() ?: break
                    read += line.length
                    found = re.find(line)?.groupValues?.get(1)
                }
            }
            c.disconnect()
            found?.let { u ->
                val base = u.substringBefore('=').ifEmpty { u }
                if (base.contains("googleusercontent")) "$base=s256" else u
            }
        } catch (_: Exception) {
            null
        }
    }

}
