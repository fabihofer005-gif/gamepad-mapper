package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.File

/** Eigene Bilder pro Spiel: Symbol (quadratisch) und Hintergrund. Liegen nur in der App. */
object CustomArt {
    private fun file(ctx: Context, pkg: String, hero: Boolean): File? =
        if (!NetGuard.validPackage(pkg)) null else File(File(ctx.filesDir, "art").apply { mkdirs() }, pkg + if (hero) "_hero.jpg" else "_icon.jpg")

    fun has(ctx: Context, pkg: String) = file(ctx, pkg, false)?.exists() == true || file(ctx, pkg, true)?.exists() == true

    fun load(ctx: Context, pkg: String, hero: Boolean): Bitmap? = try {
        file(ctx, pkg, hero)?.takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.absolutePath) }
    } catch (_: Exception) {
        null
    }

    fun save(ctx: Context, pkg: String, hero: Boolean, uri: Uri): Boolean = try {
        val max = if (hero) 1800 else 1024
        // Gleich verkleinert laden, damit große Fotos nicht den Speicher sprengen
        val src = if (android.os.Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val k = max.toFloat() / maxOf(info.size.width, info.size.height)
                if (k < 1f) d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
            }
        } else {
            ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 2 }) }
        }
        val f = file(ctx, pkg, hero)
        if (src == null || f == null) {
            false
        } else {
            val out = if (hero) {
                src
            } else {
                val s = minOf(src.width, src.height)
                Bitmap.createScaledBitmap(Bitmap.createBitmap(src, (src.width - s) / 2, (src.height - s) / 2, s, s), 384, 384, true)
            }
            f.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            HeroArt.forget(pkg)
            true
        }
    } catch (_: Exception) {
        false
    }

    fun reset(ctx: Context, pkg: String) {
        file(ctx, pkg, false)?.delete()
        file(ctx, pkg, true)?.delete()
        HeroArt.forget(pkg)
    }
}
