package io.github.sds100.keymapper.base.padmapper

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Einmal pro Woche eine Sicherung in den gewählten Ordner; die letzten vier bleiben liegen. */
object AutoBackup {
    private const val WEEK = 7 * 86_400_000L
    private const val KEEP = 4
    private var ver by mutableIntStateOf(0)

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("autobackup", Context.MODE_PRIVATE)

    fun folder(ctx: Context): Uri? {
        @Suppress("UNUSED_EXPRESSION")
        ver
        return prefs(ctx).getString("tree", null)?.let { Uri.parse(it) }
    }

    fun status(ctx: Context): String {
        if (folder(ctx) == null) return tr("Aus – zum Einschalten Ordner wählen", "Off – pick a folder to turn it on")
        val last = prefs(ctx).getLong("last", 0L)
        if (prefs(ctx).getBoolean("failed", false)) return tr("Ordner nicht erreichbar – bitte neu wählen", "Folder unavailable – please pick it again")
        if (last == 0L) return tr("An", "On")
        return tr("An · zuletzt ", "On · last ") + SimpleDateFormat("dd.MM.yyyy", Locale.US).format(Date(last))
    }

    fun setFolder(ctx: Context, uri: Uri) {
        try {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        } catch (_: Exception) {
        }
        prefs(ctx).edit().clear().putString("tree", uri.toString()).apply()
        ver++
    }

    fun off(ctx: Context) {
        folder(ctx)?.let {
            try {
                ctx.contentResolver.releasePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            } catch (_: Exception) {
            }
        }
        prefs(ctx).edit().clear().apply()
        ver++
    }

    suspend fun runIfDue(ctx: Context) {
        val tree = folder(ctx) ?: return
        val p = prefs(ctx)
        if (System.currentTimeMillis() - p.getLong("last", 0L) < WEEK) return
        val ok = withContext(Dispatchers.IO) {
            try {
                val cr = ctx.contentResolver
                val dir = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
                val name = "PadDeck-Sicherung-" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".json"
                val doc = DocumentsContract.createDocument(cr, dir, "application/json", name) ?: return@withContext false
                if (!Backup.export(ctx, doc)) return@withContext false
                val files = p.getString("files", "").orEmpty().split('\n').filter { it.isNotEmpty() } + doc.toString()
                files.dropLast(KEEP).forEach {
                    try {
                        DocumentsContract.deleteDocument(cr, Uri.parse(it))
                    } catch (_: Exception) {
                    }
                }
                p.edit().putString("files", files.takeLast(KEEP).joinToString("\n")).putLong("last", System.currentTimeMillis()).apply()
                true
            } catch (_: Exception) {
                false
            }
        }
        p.edit().putBoolean("failed", !ok).apply()
        ver++
    }
}
