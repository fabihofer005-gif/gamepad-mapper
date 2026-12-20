package io.github.sds100.keymapper.base.padmapper

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.KeyEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder

/**
 * Vorlagen für Belegungen: ein paar allgemeine Grundlayouts (in der App) und
 * Vorlagen für bestimmte Spiele aus dem Repository (catalog/presets.json).
 * Eine Vorlage ist nur ein Startpunkt – Spiele ordnen ihre Knöpfe je nach Bildschirm
 * etwas anders an, deshalb wird nach dem Laden im Editor angepasst.
 */
class Preset(
    val id: String,
    val name: String,
    /** leer = allgemeine Vorlage für jedes Spiel */
    val pkg: String,
    val note: String,
    val author: String,
    val profile: JSONObject,
)

object Presets {
    private const val URL = "https://raw.githubusercontent.com/fabihofer005-gif/gamepad-mapper/main/catalog/presets.json"
    private const val FILE = "presets.json"
    private const val MAX_ELEMENTS = 60

    @Volatile
    private var remote: List<Preset> = emptyList()

    @Volatile
    private var loaded = false

    // ------------------------------------------------------------------ Allgemeine Vorlagen

    private fun btn(key: Int, x: Float, y: Float, size: Float = 0.08f, mode: BtnMode = BtnMode.HOLD) =
        Element(type = ElemType.BUTTON, x = x, y = y, size = size, key = key, mode = mode)

    private fun stick(x: Float, y: Float) = Element(type = ElemType.JOYSTICK, x = x, y = y, size = 0.12f, src = StickSrc.LEFT)

    private fun look(x: Float, y: Float, w: Float, h: Float) = Element(type = ElemType.CAMERA, x = x, y = y, w = w, h = h, src = StickSrc.RIGHT)

    private fun pack(elements: List<Element>, aimKey: Int = 0): JSONObject {
        val p = Profile("", "")
        p.elements.addAll(elements)
        p.right.aimKey = aimKey
        p.ownSens = true
        return p.toJson()
    }

    fun builtIn(): List<Preset> = listOf(
        Preset(
            "gen-shooter",
            tr("Shooter – Grundlayout", "Shooter – basic layout"),
            "",
            tr(
                "Laufen links, Umsehen rechts, R2 schießen, L2 zielen, A springen, B ducken, X nachladen, Y Waffe wechseln, R1/L1 Granaten.",
                "Move left, look right, R2 fire, L2 aim, A jump, B crouch, X reload, Y switch weapon, R1/L1 grenades.",
            ),
            "PadMapper",
            pack(
                listOf(
                    stick(0.17f, 0.70f),
                    look(0.68f, 0.42f, 0.50f, 0.62f),
                    btn(KeyEvent.KEYCODE_BUTTON_R2, 0.87f, 0.60f, 0.09f),
                    btn(KeyEvent.KEYCODE_BUTTON_L2, 0.94f, 0.42f),
                    btn(KeyEvent.KEYCODE_BUTTON_A, 0.93f, 0.78f),
                    btn(KeyEvent.KEYCODE_BUTTON_B, 0.86f, 0.90f),
                    btn(KeyEvent.KEYCODE_BUTTON_X, 0.79f, 0.76f, 0.07f),
                    btn(KeyEvent.KEYCODE_BUTTON_Y, 0.55f, 0.88f),
                    btn(KeyEvent.KEYCODE_BUTTON_R1, 0.80f, 0.40f, 0.07f),
                    btn(KeyEvent.KEYCODE_BUTTON_L1, 0.73f, 0.33f, 0.07f),
                ),
                aimKey = KeyEvent.KEYCODE_BUTTON_L2,
            ),
        ),
        Preset(
            "gen-moba",
            tr("MOBA – Grundlayout", "MOBA – basic layout"),
            "",
            tr(
                "Laufen links, A Standardangriff, X/Y/B Fähigkeiten mit Zielen über den rechten Stick, R1 Zauber, L1 zurückkehren.",
                "Move left, A basic attack, X/Y/B skills aimed with the right stick, R1 spell, L1 recall.",
            ),
            "PadMapper",
            pack(
                listOf(
                    stick(0.15f, 0.72f),
                    btn(KeyEvent.KEYCODE_BUTTON_A, 0.88f, 0.78f, 0.11f),
                    btn(KeyEvent.KEYCODE_BUTTON_X, 0.76f, 0.86f, mode = BtnMode.MOBA),
                    btn(KeyEvent.KEYCODE_BUTTON_Y, 0.78f, 0.66f, mode = BtnMode.MOBA),
                    btn(KeyEvent.KEYCODE_BUTTON_B, 0.88f, 0.56f, mode = BtnMode.MOBA),
                    btn(KeyEvent.KEYCODE_BUTTON_R1, 0.66f, 0.88f, 0.07f),
                    btn(KeyEvent.KEYCODE_BUTTON_L1, 0.56f, 0.90f, 0.06f),
                ),
            ),
        ),
        Preset(
            "gen-sticks",
            tr("Nur Sticks", "Sticks only"),
            "",
            tr("Laufen und Umsehen – die Knöpfe setzt du selbst.", "Move and look – you place the buttons yourself."),
            "PadMapper",
            pack(listOf(stick(0.18f, 0.70f), look(0.68f, 0.45f, 0.50f, 0.62f))),
        ),
    )

    // ------------------------------------------------------------------ Vorlagen aus dem Repository

    private fun parse(text: String): List<Preset> {
        val arr = JSONObject(text).optJSONArray("presets") ?: return emptyList()
        val out = ArrayList<Preset>()
        for (i in 0 until minOf(arr.length(), 500)) {
            val o = arr.optJSONObject(i) ?: continue
            val pkg = o.optString("pkg")
            if (!NetGuard.validPackage(pkg)) continue
            val prof = o.optJSONObject("profile") ?: continue
            val els = prof.optJSONArray("elements") ?: continue
            if (els.length() == 0 || els.length() > MAX_ELEMENTS) continue
            val en = Lang.en
            out += Preset(
                o.optString("id", "$pkg-$i").take(60),
                o.optString(if (en) "name_en" else "name_de", o.optString("name", pkg)).take(60),
                pkg,
                o.optString(if (en) "note_en" else "note_de", "").take(300),
                o.optString("author", "").take(40),
                prof,
            )
        }
        return out
    }

    private fun ensureLoaded(ctx: Context) {
        if (loaded) return
        loaded = true
        try {
            val f = File(ctx.filesDir, FILE)
            if (f.exists()) remote = parse(f.readText())
        } catch (_: Exception) {
        }
    }

    /** Höchstens alle 6 Stunden neu laden */
    suspend fun refresh(ctx: Context) = withContext(Dispatchers.IO) {
        ensureLoaded(ctx)
        val f = File(ctx.filesDir, FILE)
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < 6L * 3_600_000L) return@withContext
        try {
            val text = NetGuard.getText(URL, 1_000_000)
            remote = parse(text)
            f.writeText(text)
        } catch (_: Exception) {
        }
    }

    fun forGame(ctx: Context, pkg: String): List<Preset> {
        ensureLoaded(ctx)
        return remote.filter { it.pkg == pkg }
    }

    fun all(ctx: Context, pkg: String): List<Preset> = forGame(ctx, pkg) + builtIn()

    // ------------------------------------------------------------------ Anwenden

    private fun clean(o: JSONObject, i: Int): Element {
        val e = Element.fromJson(o)
        e.id = System.nanoTime() + i
        e.x = e.x.coerceIn(0f, 1f)
        e.y = e.y.coerceIn(0f, 1f)
        e.size = e.size.coerceIn(0.02f, 0.4f)
        e.w = e.w.coerceIn(0.05f, 1f)
        e.h = e.h.coerceIn(0.05f, 1f)
        e.aimR = e.aimR.coerceIn(0.02f, 0.5f)
        if (e.key !in 0..400) e.key = 0
        if (e.key2 !in 0..400) e.key2 = 0
        return e
    }

    /** Ersetzt die Belegung des aktiven Profils (legt es an, wenn es fehlt) */
    fun apply(ctx: Context, pkg: String, label: String, preset: Preset) {
        ProfileStore.init(ctx)
        val slot = ProfileStore.activeSlot(pkg)
        val p = ProfileStore.slot(pkg, slot) ?: Profile(
            if (slot == 0) label else "$label – " + tr("Profil", "Profile") + " ${slot + 1}",
            pkg,
            slot = slot,
        ).also { ProfileStore.profiles.add(it) }
        fill(p, preset)
        ProfileStore.save()
    }

    fun fill(p: Profile, preset: Preset) {
        val els = preset.profile.optJSONArray("elements") ?: JSONArray()
        p.elements.clear()
        for (i in 0 until minOf(els.length(), MAX_ELEMENTS)) {
            els.optJSONObject(i)?.let { p.elements += clean(it, i) }
        }
        p.left = StickSettings.fromJson(preset.profile.optJSONObject("left"))
        p.right = StickSettings.fromJson(preset.profile.optJSONObject("right"))
        p.ownSens = true
    }

    /** Erstes Mal in einem Spiel: passende Spiel-Vorlage gleich übernehmen */
    fun seedNew(ctx: Context, p: Profile): Boolean {
        val pre = forGame(ctx, p.pkg).firstOrNull() ?: return false
        fill(p, pre)
        return true
    }

    // ------------------------------------------------------------------ Teilen

    /** Kopiert die Belegung und öffnet das Formular „Vorlage einreichen“ auf GitHub */
    fun share(ctx: Context, pkg: String, label: String): Boolean {
        val p = ProfileStore.forPackage(pkg) ?: return false
        if (p.elements.isEmpty()) return false
        val prof = JSONObject()
            .put("elements", JSONArray().also { a -> p.elements.forEach { a.put(it.toJson().apply { remove("id") }) } })
            .put("left", p.left.toJson())
            .put("right", p.right.toJson())
        val dm = ctx.resources.displayMetrics
        val entry = JSONObject()
            .put("pkg", pkg)
            .put("name", label)
            .put("aspect", "%.2f".format(java.util.Locale.ROOT, maxOf(dm.widthPixels, dm.heightPixels).toFloat() / minOf(dm.widthPixels, dm.heightPixels)))
            .put("profile", prof)
        try {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("PadMapper preset", entry.toString(1)))
        } catch (_: Exception) {
            return false
        }
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        val url = NetGuard.ISSUES_NEW + "?template=preset.yml" +
            "&title=" + enc("Preset: $label") +
            "&game=" + enc("$label ($pkg)") +
            "&device=" + enc("${Build.MANUFACTURER} ${Build.MODEL}")
        if (!NetGuard.isLinkOk(url)) return true
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
        return true
    }
}
