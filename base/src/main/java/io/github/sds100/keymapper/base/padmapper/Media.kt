package io.github.sds100.keymapper.base.padmapper

import android.accessibilityservice.AccessibilityService
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.view.Display
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Screenshots (wie der Create-Knopf der PS5): Bild über die Bedienungshilfe aufnehmen
 * (Android 11+), in Bilder/PadMapper speichern und in "Medien" zeigen.
 * PadMapper braucht dafür keine Speicher-Berechtigung – es sieht nur seine eigenen Bilder.
 */
object Media {
    class Shot(val uri: Uri, val pkg: String, val time: Long)

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("media", Context.MODE_PRIVATE)

    fun supported() = Build.VERSION.SDK_INT >= 30

    /** Screenshot aufnehmen; [done] mit true bei Erfolg (Hauptthread) */
    fun capture(svc: AccessibilityService, pkg: String?, done: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT < 30) {
            done(false)
            return
        }
        try {
            svc.takeScreenshot(
                Display.DEFAULT_DISPLAY,
                svc.mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                        Thread {
                            val ok = try {
                                val hw = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                                val bmp = hw?.copy(Bitmap.Config.ARGB_8888, false)
                                result.hardwareBuffer.close()
                                if (bmp == null) false else save(svc, bmp, pkg ?: "")
                            } catch (_: Exception) {
                                false
                            }
                            svc.mainExecutor.execute { done(ok) }
                        }.start()
                    }

                    override fun onFailure(errorCode: Int) {
                        done(false)
                    }
                },
            )
        } catch (_: Exception) {
            done(false)
        }
    }

    private fun save(ctx: Context, bmp: Bitmap, pkg: String): Boolean {
        val label = try {
            ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (_: Exception) {
            "PadDeck"
        }.replace(Regex("[^A-Za-z0-9 ._-]"), "").trim().ifEmpty { "PadDeck" }
        val name = label + " " + SimpleDateFormat("yyyy-MM-dd HH-mm-ss", Locale.US).format(Date()) + ".png"
        val cv = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= 29) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PadMapper")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val cr = ctx.contentResolver
        val uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: return false
        return try {
            cr.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: return false
            if (Build.VERSION.SDK_INT >= 29) {
                cr.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            }
            remember(ctx, Shot(uri, pkg, System.currentTimeMillis()))
            Trophies.bump(ctx, "shot")
            true
        } catch (_: Exception) {
            try {
                cr.delete(uri, null, null)
            } catch (_: Exception) {
            }
            false
        }
    }

    /** Selbst gezeichnetes Bild (Rückblick) in die Galerie legen; die Adresse lässt sich teilen */
    fun savePicture(ctx: Context, bmp: Bitmap, title: String): Uri? {
        val cr = ctx.contentResolver
        val cv = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, title + " " + SimpleDateFormat("yyyy-MM-dd HH-mm-ss", Locale.US).format(Date()) + ".png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= 29) put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PadMapper")
        }
        return try {
            val uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: return null
            cr.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            uri
        } catch (_: Exception) {
            null
        }
    }

    private fun remember(ctx: Context, s: Shot) {
        val arr = try {
            JSONArray(prefs(ctx).getString("shots", "[]"))
        } catch (_: Exception) {
            JSONArray()
        }
        arr.put(JSONObject().put("u", s.uri.toString()).put("p", s.pkg).put("t", s.time))
        val keep = JSONArray()
        for (i in maxOf(0, arr.length() - 500) until arr.length()) keep.put(arr.get(i))
        prefs(ctx).edit().putString("shots", keep.toString()).apply()
    }

    /** Eigene Screenshots, neueste zuerst (gelöschte fallen raus) */
    fun list(ctx: Context): List<Shot> {
        val arr = try {
            JSONArray(prefs(ctx).getString("shots", "[]"))
        } catch (_: Exception) {
            JSONArray()
        }
        val out = ArrayList<Shot>()
        for (i in arr.length() - 1 downTo 0) {
            val o = arr.optJSONObject(i) ?: continue
            out += Shot(Uri.parse(o.optString("u")), o.optString("p"), o.optLong("t"))
        }
        return out
    }

    fun forget(ctx: Context, uri: Uri) {
        val arr = try {
            JSONArray(prefs(ctx).getString("shots", "[]"))
        } catch (_: Exception) {
            return
        }
        val keep = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("u") != uri.toString()) keep.put(o)
        }
        prefs(ctx).edit().putString("shots", keep.toString()).apply()
    }

    /** Vorschaubild laden (verkleinert); null = Datei existiert nicht mehr */
    fun thumb(ctx: Context, s: Shot, maxSide: Int): ImageBitmap? = try {
        if (Build.VERSION.SDK_INT >= 29) {
            ctx.contentResolver.loadThumbnail(s.uri, android.util.Size(maxSide, maxSide), null).asImageBitmap()
        } else {
            ctx.contentResolver.openInputStream(s.uri)?.use { android.graphics.BitmapFactory.decodeStream(it) }?.asImageBitmap()
        }
    } catch (_: java.io.FileNotFoundException) {
        forget(ctx, s.uri)
        null
    } catch (_: Exception) {
        null
    }

    fun full(ctx: Context, s: Shot): ImageBitmap? = try {
        val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 }
        ctx.contentResolver.openInputStream(s.uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts) }?.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}
