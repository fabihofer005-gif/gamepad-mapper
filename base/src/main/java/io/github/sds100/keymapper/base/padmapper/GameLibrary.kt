package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.SystemClock

/**
 * Welche Apps in der Spielereihe stehen.
 * Automatisch: alle installierten Apps, die Android als Spiel kennt.
 * Dazu kommen selbst hinzugefügte Apps; selbst entfernte werden ausgeblendet.
 */
object GameLibrary {
    private fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences("library", Context.MODE_PRIVATE)

    private fun set(ctx: Context, key: String): Set<String> =
        prefs(ctx).getStringSet(key, emptySet())?.toSet() ?: emptySet()

    fun add(ctx: Context, pkg: String) {
        prefs(ctx).edit()
            .putStringSet("added", set(ctx, "added") + pkg)
            .putStringSet("hidden", set(ctx, "hidden") - pkg)
            .apply()
    }

    fun remove(ctx: Context, pkg: String) {
        prefs(ctx).edit()
            .putStringSet("added", set(ctx, "added") - pkg)
            .putStringSet("hidden", set(ctx, "hidden") + pkg)
            .apply()
    }

    // ---------- Favoriten und Sammlungen ----------

    fun isFav(ctx: Context, pkg: String): Boolean = pkg in set(ctx, "fav")

    fun setFav(ctx: Context, pkg: String, on: Boolean) {
        val s = set(ctx, "fav")
        prefs(ctx).edit().putStringSet("fav", if (on) s + pkg else s - pkg).apply()
    }

    fun hasFavs(ctx: Context): Boolean = set(ctx, "fav").isNotEmpty()

    /** Controller-Tasten, die nicht belegt sind, nicht ans Spiel weitergeben (pro Spiel) */
    fun blockUnmapped(ctx: Context, pkg: String): Boolean = pkg in set(ctx, "block")

    fun setBlockUnmapped(ctx: Context, pkg: String, on: Boolean) {
        val s = set(ctx, "block")
        prefs(ctx).edit().putStringSet("block", if (on) s + pkg else s - pkg).apply()
    }

    /** PadMapper in diesem Spiel ganz aus: der Controller geht unverändert ans Spiel */
    fun mapperOff(ctx: Context, pkg: String): Boolean = pkg in set(ctx, "mapper_off")

    fun setMapperOff(ctx: Context, pkg: String, off: Boolean) {
        val s = set(ctx, "mapper_off")
        prefs(ctx).edit().putStringSet("mapper_off", if (off) s + pkg else s - pkg).apply()
    }

    // ---------- Wunschliste (Store) ----------

    /** Zum Neuzeichnen, wenn sich die Wunschliste ändert */
    val wishVersion = androidx.compose.runtime.mutableIntStateOf(0)

    fun wishes(ctx: Context): List<CatalogGame> = try {
        val a = org.json.JSONArray(prefs(ctx).getString("wishes", "[]"))
        (0 until a.length()).mapNotNull { i ->
            val o = a.getJSONObject(i)
            CatalogGame(o.getString("p"), o.optString("n"), o.optString("i"), o.optString("g")).takeIf { NetGuard.validPackage(it.pkg) }
        }
    } catch (_: Exception) {
        emptyList()
    }

    /** true = steht jetzt drauf */
    fun toggleWish(ctx: Context, g: CatalogGame): Boolean {
        val old = wishes(ctx)
        val on = old.none { it.pkg == g.pkg }
        val new = if (on) listOf(g) + old else old.filter { it.pkg != g.pkg }
        val a = org.json.JSONArray()
        new.take(60).forEach { a.put(org.json.JSONObject().put("p", it.pkg).put("n", it.name).put("i", it.icon).put("g", it.genre)) }
        prefs(ctx).edit().putString("wishes", a.toString()).apply()
        wishVersion.intValue++
        return on
    }

    fun collectionOf(ctx: Context, pkg: String): String? = prefs(ctx).getString("col_$pkg", null)

    fun setCollection(ctx: Context, pkg: String, name: String?) {
        val e = prefs(ctx).edit()
        val n = name?.trim()?.take(24)
        if (n.isNullOrEmpty()) e.remove("col_$pkg") else e.putString("col_$pkg", n)
        e.apply()
    }

    /** alle Sammlungsnamen, die gerade mindestens ein Spiel haben */
    fun collections(ctx: Context): List<String> =
        prefs(ctx).all.filterKeys { it.startsWith("col_") }.values.mapNotNull { it as? String }
            .distinct().sortedBy { it.lowercase() }

    fun isHidden(ctx: Context, pkg: String): Boolean = pkg in set(ctx, "hidden")

    fun isAdded(ctx: Context, pkg: String): Boolean = pkg in set(ctx, "added")

    @Suppress("DEPRECATION")
    fun isSystemGame(pm: PackageManager, pkg: String): Boolean = try {
        val ai = pm.getApplicationInfo(pkg, 0)
        ai.category == ApplicationInfo.CATEGORY_GAME || (ai.flags and ApplicationInfo.FLAG_IS_GAME) != 0
    } catch (_: Exception) {
        false
    }

    /** Für die Spielerkennung im Hintergrund. */
    fun isGame(ctx: Context, pkg: String): Boolean {
        if (isHidden(ctx, pkg)) return false
        return isAdded(ctx, pkg) || isSystemGame(ctx.packageManager, pkg)
    }

    /** Alle Apps mit Startsymbol (Paketnamen), ohne uns selbst. */
    fun launchablePackages(ctx: Context): List<String> {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return try {
            pm.queryIntentActivities(intent, 0)
                .map { it.activityInfo.packageName }
                .filter { it != ctx.packageName }
                .distinct()
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** Paketnamen der Spielereihe. */
    fun games(ctx: Context): List<String> {
        val pm = ctx.packageManager
        val added = set(ctx, "added")
        val hidden = set(ctx, "hidden")
        val withProfile = ProfileStore.profiles.filter { it.elements.isNotEmpty() }.map { it.pkg }.toSet()
        return launchablePackages(ctx).filter { pkg ->
            pkg !in hidden && (pkg in added || pkg in withProfile || isSystemGame(pm, pkg))
        }
    }

    // ---------- Diagnose-Anzeige im Spiel ----------

    /** PadMapper öffnen, wenn ein Controller verbunden wird */
    fun autoOpen(ctx: Context): Boolean = prefs(ctx).getBoolean("autoOpen", true)

    fun setAutoOpen(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("autoOpen", on).apply()
    }

    // ---------- Trailer im Store ----------
    fun trailerOn(ctx: Context): Boolean = prefs(ctx).getBoolean("trailer", true)
    fun trailerSound(ctx: Context): Boolean = prefs(ctx).getBoolean("trailerSound", true)
    fun trailerVolume(ctx: Context): Int = prefs(ctx).getInt("trailerVol", 60).coerceIn(0, 100)

    fun setTrailer(ctx: Context, on: Boolean, sound: Boolean, volume: Int) {
        prefs(ctx).edit().putBoolean("trailer", on).putBoolean("trailerSound", sound)
            .putInt("trailerVol", volume.coerceIn(0, 100)).apply()
    }

    /** Leistungs-Overlay im Spiel */
    fun hudEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean("hud", false)

    fun setHud(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("hud", on).apply()
    }

    fun diagEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean("diag", false)

    fun setDiag(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("diag", on).apply()
    }

    // ---------- "Steuerung" aus dem Startbildschirm ----------

    /** Beim nächsten Öffnen dieses Spiels gleich den Editor zeigen. */
    fun requestEditor(ctx: Context, pkg: String) {
        prefs(ctx).edit()
            .putString("editorPkg", pkg)
            .putLong("editorAt", SystemClock.elapsedRealtime())
            .apply()
    }

    fun consumeEditorRequest(ctx: Context, pkg: String): Boolean {
        val p = prefs(ctx)
        val want = p.getString("editorPkg", null) ?: return false
        val at = p.getLong("editorAt", 0L)
        p.edit().remove("editorPkg").apply()
        return want == pkg && SystemClock.elapsedRealtime() - at < 30_000
    }
}
