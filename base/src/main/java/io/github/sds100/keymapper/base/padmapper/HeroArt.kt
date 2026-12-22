package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Große Titelbilder der Spiele (Play-Store-Grafik) für den Hintergrund – im Speicher und auf dem Gerät zwischengespeichert. */
object HeroArt {
    val images = mutableStateMapOf<String, ImageBitmap>()
    private val failed = HashSet<String>()

    private fun dir(ctx: Context) = File(ctx.cacheDir, "hero").apply { mkdirs() }

    /** Eigenes Bild gesetzt oder entfernt: beim nächsten Mal neu laden */
    fun forget(pkg: String) {
        images.remove(pkg)
        failed.remove(pkg)
    }

    suspend fun load(ctx: Context, pkg: String) = withContext(Dispatchers.IO) {
        if (images.containsKey(pkg)) return@withContext
        CustomArt.load(ctx, pkg, true)?.let {
            images[pkg] = it.asImageBitmap()
            return@withContext
        }
        if (pkg in failed) return@withContext
        val url = GameUpdates.heroFor(pkg) ?: return@withContext
        val f = File(dir(ctx), url.hashCode().toUInt().toString() + ".jpg")
        try {
            if (f.exists()) {
                BitmapFactory.decodeFile(f.absolutePath)?.let {
                    images[pkg] = it.asImageBitmap()
                    return@withContext
                }
            }
            // Play-Bilder lassen sich in passender Größe anfordern
            val sized = if (url.contains("googleusercontent.com") && !url.contains('=')) "$url=w1600" else url
            val bytes = NetGuard.getImage(sized)
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            var sample = 1
            while (opts.outWidth / sample > 1800) sample *= 2
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            if (bmp == null) {
                failed += pkg
                return@withContext
            }
            try {
                f.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it) }
            } catch (_: Exception) {
            }
            images[pkg] = bmp.asImageBitmap()
        } catch (_: Exception) {
            failed += pkg
        }
    }
}
