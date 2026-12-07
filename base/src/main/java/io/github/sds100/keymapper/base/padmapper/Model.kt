package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.hypot
import kotlin.math.pow

enum class ElemType { BUTTON, JOYSTICK, CAMERA }
enum class BtnMode { TAP, HOLD, TURBO, MOBA }
enum class PressType { ANY, SHORT, LONG }
enum class StickSrc { LEFT, RIGHT, DPAD }
enum class CurveType { LINEAR, EXPO, SCURVE, CUSTOM }

inline fun <reified T : Enum<T>> enumOr(name: String?, def: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: def

/** Ein Element auf dem Bildschirm. Positionen als Anteil von Bildschirmbreite/-höhe (0..1). */
class Element(
    var id: Long = System.nanoTime(),
    var type: ElemType = ElemType.BUTTON,
    var x: Float = 0.5f,
    var y: Float = 0.5f,
    /** Taste: Durchmesser, Joystick: Radius – jeweils Anteil der kürzeren Bildschirmseite */
    var size: Float = 0.10f,
    /** Nur Kamera: Breite/Höhe des Bereichs als Anteil */
    var w: Float = 0.45f,
    var h: Float = 0.6f,
    var key: Int = 0,
    var mode: BtnMode = BtnMode.HOLD,
    var turboHz: Float = 10f,
    var src: StickSrc = StickSrc.LEFT,
    /** Immer / nur kurz drücken / nur lang halten */
    var press: PressType = PressType.ANY,
    /** 0 = normal, 1.. = Position in einer Reihenfolge (B1, B2, B3 …) */
    var seq: Int = 0,
    /** Haltezeit für "lang" in Millisekunden */
    var longMs: Int = 1000,
    /** MOBA: Zielweite (Anteil der kürzeren Bildschirmseite) und Ziel-Stick */
    var aimR: Float = 0.12f,
    var aimSrc: StickSrc = StickSrc.RIGHT,
    /** Kombi: zweite Taste, die gleichzeitig gehalten werden muss (0 = keine Kombi) */
    var key2: Int = 0,
    /** R-Stick: true = Finger darf über den ganzen Bildschirm wischen (setzt aber im Bereich auf) */
    var camFull: Boolean = false,
) {
    val isCombo get() = type == ElemType.BUTTON && key2 != 0

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("type", type.name)
        .put("x", x.toDouble()).put("y", y.toDouble()).put("size", size.toDouble())
        .put("w", w.toDouble()).put("h", h.toDouble())
        .put("key", key).put("mode", mode.name).put("turboHz", turboHz.toDouble()).put("src", src.name)
        .put("press", press.name).put("seq", seq).put("longMs", longMs)
        .put("aimR", aimR.toDouble()).put("aimSrc", aimSrc.name)
        .put("key2", key2)
        .put("camFull", camFull)

    companion object {
        fun fromJson(o: JSONObject) = Element(
            id = o.optLong("id", System.nanoTime()),
            type = enumOr(o.optString("type"), ElemType.BUTTON),
            x = o.optDouble("x", 0.5).toFloat(),
            y = o.optDouble("y", 0.5).toFloat(),
            size = o.optDouble("size", 0.1).toFloat(),
            w = o.optDouble("w", 0.45).toFloat(),
            h = o.optDouble("h", 0.6).toFloat(),
            key = o.optInt("key", 0),
            // "Tippen"/"Dauerfeuer" gibt es nicht mehr als Option – alte Profile werden zu "Halten"
            mode = enumOr(o.optString("mode"), BtnMode.HOLD).let { if (it == BtnMode.MOBA) it else BtnMode.HOLD },
            turboHz = o.optDouble("turboHz", 10.0).toFloat(),
            src = enumOr(o.optString("src"), StickSrc.LEFT),
            // "Kurz" gibt es nicht mehr als Option – ergibt sich automatisch
            press = enumOr(o.optString("press"), PressType.ANY).let { if (it == PressType.SHORT) PressType.ANY else it },
            seq = o.optInt("seq", 0),
            longMs = o.optInt("longMs", 1000),
            aimR = o.optDouble("aimR", 0.12).toFloat(),
            aimSrc = enumOr(o.optString("aimSrc"), StickSrc.RIGHT),
            key2 = o.optInt("key2", 0),
            camFull = o.optBoolean("camFull", false),
        )
    }
}

/** Empfindlichkeit, Deadzone, Kurve und Beschleunigung für einen Stick. */
class StickSettings(
    var sensX: Float = 1f,
    var sensY: Float = 1f,
    /** Kamera-Tempo (Grundgeschwindigkeit im Kamera-Modus) */
    var speed: Float = 1f,
    var dzIn: Float = 0.08f,
    var dzOut: Float = 0.95f,
    var curve: CurveType = CurveType.LINEAR,
    var expo: Float = 2f,
    /** Eigene Kurve: Ausgabe bei 25 %, 50 %, 75 % Ausschlag */
    var custom: FloatArray = floatArrayOf(0.15f, 0.4f, 0.7f),
    var invX: Boolean = false,
    var invY: Boolean = false,
    var accel: Boolean = false,
    var accelMax: Float = 2f,
    var accelTime: Float = 0.6f,
    var aimKey: Int = 0,
    /** Sensi beim Zielen: X (links/rechts) */
    var aimSens: Float = 0.5f,
    /** Sensi beim Zielen: Y (oben/unten) */
    var aimSensY: Float = 0.5f,
) {
    fun curveValue(n: Float): Float {
        val t = n.coerceIn(0f, 1f)
        return when (curve) {
            CurveType.LINEAR -> t
            CurveType.EXPO -> t.pow(expo)
            CurveType.SCURVE ->
                if (t < 0.5f) 0.5f * (2f * t).pow(expo) else 1f - 0.5f * (2f * (1f - t)).pow(expo)
            CurveType.CUSTOM -> {
                val ys = floatArrayOf(0f, custom[0], custom[1], custom[2], 1f)
                val f = t * 4f
                val i = f.toInt().coerceAtMost(3)
                ys[i] + (ys[i + 1] - ys[i]) * (f - i)
            }
        }
    }

    /** Ausgabe-Stärke (0..1) für einen rohen Stick-Ausschlag (0..1), inkl. Deadzones. */
    fun outMag(m: Float): Float {
        if (m <= dzIn) return 0f
        val n = ((m - dzIn) / (dzOut - dzIn).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
        return curveValue(n)
    }

    fun copy(): StickSettings = fromJson(toJson())

    /** Wendet Deadzone, Kurve und Achsen-Umkehr an. Sensi wird separat angewendet. */
    fun shape(x: Float, y: Float): FloatArray {
        val mag = hypot(x, y)
        if (mag <= 0.0001f) return floatArrayOf(0f, 0f)
        val s = outMag(mag.coerceAtMost(1f)) / mag
        return floatArrayOf(
            x * s * (if (invX) -1f else 1f),
            y * s * (if (invY) -1f else 1f),
        )
    }

    fun toJson(): JSONObject = JSONObject()
        .put("sensX", sensX.toDouble()).put("sensY", sensY.toDouble()).put("speed", speed.toDouble())
        .put("dzIn", dzIn.toDouble()).put("dzOut", dzOut.toDouble())
        .put("curve", curve.name).put("expo", expo.toDouble())
        .put("custom", JSONArray().put(custom[0].toDouble()).put(custom[1].toDouble()).put(custom[2].toDouble()))
        .put("invX", invX).put("invY", invY)
        .put("accel", accel).put("accelMax", accelMax.toDouble()).put("accelTime", accelTime.toDouble())
        .put("aimKey", aimKey).put("aimSens", aimSens.toDouble()).put("aimSensY", aimSensY.toDouble())

    companion object {
        fun fromJson(o: JSONObject?): StickSettings {
            val s = StickSettings()
            if (o == null) return s
            s.sensX = o.optDouble("sensX", 1.0).toFloat()
            s.sensY = o.optDouble("sensY", 1.0).toFloat()
            s.speed = o.optDouble("speed", 1.0).toFloat()
            s.dzIn = o.optDouble("dzIn", 0.08).toFloat()
            s.dzOut = o.optDouble("dzOut", 0.95).toFloat()
            s.curve = enumOr(o.optString("curve"), CurveType.LINEAR)
            s.expo = o.optDouble("expo", 2.0).toFloat()
            o.optJSONArray("custom")?.let { a ->
                if (a.length() == 3) s.custom = floatArrayOf(
                    a.optDouble(0, 0.15).toFloat(), a.optDouble(1, 0.4).toFloat(), a.optDouble(2, 0.7).toFloat()
                )
            }
            s.invX = o.optBoolean("invX", false)
            s.invY = o.optBoolean("invY", false)
            s.accel = o.optBoolean("accel", false)
            s.accelMax = o.optDouble("accelMax", 2.0).toFloat()
            s.accelTime = o.optDouble("accelTime", 0.6).toFloat()
            s.aimKey = o.optInt("aimKey", 0)
            s.aimSens = o.optDouble("aimSens", 0.5).toFloat()
            s.aimSensY = o.optDouble("aimSensY", s.aimSens.toDouble()).toFloat()
            return s
        }
    }
}

class Profile(
    var name: String,
    var pkg: String,
    val elements: MutableList<Element> = mutableListOf(),
    /** Platz 0..4 (= Profil 1..5) pro Spiel */
    var slot: Int = 0,
    var left: StickSettings = StickSettings(),
    var right: StickSettings = StickSettings(curve = CurveType.EXPO),
    /** true = Sensi/Zielhilfe gehören zu diesem Profil (seit KM-56); sonst einmalig aus den alten globalen Werten übernehmen */
    var ownSens: Boolean = false,
) {
    fun toJson(): JSONObject {
        val arr = JSONArray()
        elements.forEach { arr.put(it.toJson()) }
        return JSONObject().put("name", name).put("pkg", pkg).put("slot", slot).put("elements", arr)
            .put("left", left.toJson()).put("right", right.toJson()).put("ownSens", ownSens)
    }

    companion object {
        fun fromJson(o: JSONObject): Profile {
            val p = Profile(o.optString("name", "Profil"), o.optString("pkg", ""), slot = o.optInt("slot", 0).coerceIn(0, ProfileStore.MAX_SLOTS - 1))
            val arr = o.optJSONArray("elements")
            if (arr != null) for (i in 0 until arr.length()) p.elements.add(Element.fromJson(arr.getJSONObject(i)))
            p.left = StickSettings.fromJson(o.optJSONObject("left"))
            p.right = StickSettings.fromJson(o.optJSONObject("right"))
            p.ownSens = o.optBoolean("ownSens", false)
            return p
        }
    }
}

/** Speichert alle Profile. App und Dienste laufen im selben Prozess und teilen sich dieses Objekt. */
object ProfileStore {
    /** Höchstens so viele Profile pro Spiel */
    const val MAX_SLOTS = 5

    private var prefs: SharedPreferences? = null
    val profiles = mutableListOf<Profile>()

    /** Aktives Profil (Platz) pro Spiel */
    private val active = HashMap<String, Int>()
    var onChange: (() -> Unit)? = null

    /** Nach dem Laden einer Sicherung alles neu einlesen. */
    fun reload(ctx: Context) {
        prefs = null
        init(ctx)
        onChange?.invoke()
    }

    fun init(ctx: Context) {
        if (prefs != null) return
        val p = ctx.applicationContext.getSharedPreferences("profiles", Context.MODE_PRIVATE)
        prefs = p
        profiles.clear()
        active.clear()
        try {
            val a = JSONObject(p.getString("active", "{}") ?: "{}")
            for (k in a.keys()) active[k] = a.optInt(k, 0).coerceIn(0, MAX_SLOTS - 1)
        } catch (_: Exception) {
        }
        val raw = p.getString("data", null) ?: return
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) profiles.add(Profile.fromJson(arr.getJSONObject(i)))
        } catch (_: Exception) {
        }
        // Umstellung: Sensi war früher für alle Spiele gleich -> jedes Profil startet mit den bisherigen Werten
        val old = profiles.filter { !it.ownSens }
        if (old.isNotEmpty()) {
            CtrlSettings.init(ctx)
            old.forEach { adoptGlobalSens(it) }
            save()
        }
    }

    /** Sensi und Zielhilfe aus den (alten) globalen Werten übernehmen */
    fun adoptGlobalSens(p: Profile) {
        p.left = CtrlSettings.left.copy()
        p.right = CtrlSettings.right.copy()
        p.ownSens = true
    }

    fun save() {
        val arr = JSONArray()
        profiles.forEach { arr.put(it.toJson()) }
        val a = JSONObject()
        for ((k, v) in active) a.put(k, v)
        prefs?.edit()?.putString("data", arr.toString())?.putString("active", a.toString())?.apply()
        onChange?.invoke()
    }

    fun activeSlot(pkg: String): Int = active[pkg] ?: 0

    fun setActive(pkg: String, slot: Int) {
        active[pkg] = slot.coerceIn(0, MAX_SLOTS - 1)
    }

    /** Alle Profile eines Spiels (Plätze 0..4) */
    fun forGame(pkg: String): List<Profile> = profiles.filter { it.pkg == pkg }.sortedBy { it.slot }

    fun slot(pkg: String, slot: Int): Profile? = profiles.firstOrNull { it.pkg == pkg && it.slot == slot }

    /** Das gerade aktive Profil eines Spiels */
    fun forPackage(pkg: String?): Profile? = if (pkg == null) null else slot(pkg, activeSlot(pkg))
}
