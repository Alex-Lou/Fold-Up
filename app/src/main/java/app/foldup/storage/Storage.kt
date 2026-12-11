package app.foldup.storage

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import app.foldup.files.Names
import java.io.File

/** A storage the user can browse: the phone's, an SD card, a USB key. */
data class Volume(val root: File, val label: String, val removable: Boolean) {
    val total: Long get() = runCatching { StatFs(root.path).totalBytes }.getOrDefault(0)
    val free: Long get() = runCatching { StatFs(root.path).availableBytes }.getOrDefault(0)
}

object Storage {

    /** "All files access" (Android 11+), or the old storage permission before. */
    fun hasAccess(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager()
        else ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    /** The settings page where the user grants it (Android 11+). */
    @androidx.annotation.RequiresApi(Build.VERSION_CODES.R)
    fun accessSettings(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))

    fun volumes(context: Context): List<Volume> {
        val sm = context.getSystemService(StorageManager::class.java)
        val out = mutableListOf<Volume>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            for (v in sm.storageVolumes) {
                val dir = v.directory ?: continue
                if (v.state != Environment.MEDIA_MOUNTED) continue
                out += Volume(dir, if (v.isPrimary) "Stockage interne" else (v.getDescription(context) ?: "Carte SD"), v.isRemovable)
            }
        } else {
            out += Volume(Environment.getExternalStorageDirectory(), "Stockage interne", false)
            // Other storages show up as ".../<root>/Android/data/<pkg>/files".
            context.getExternalFilesDirs(null).drop(1).filterNotNull().forEach { f ->
                val root = f.path.substringBefore("/Android/")
                out += Volume(File(root), "Carte SD", true)
            }
        }
        // Never an empty list: at the very least, the phone's own storage.
        if (out.isEmpty()) out += Volume(Environment.getExternalStorageDirectory(), "Stockage interne", false)
        return out
    }

    /** The storage [file] lives on (its trash must be on the same one). */
    fun rootOf(context: Context, file: File): File {
        val path = file.absolutePath
        return volumes(context).map { it.root }.filter { path == it.path || path.startsWith(it.path + "/") }
            .maxByOrNull { it.path.length } ?: Environment.getExternalStorageDirectory()
    }

    fun mime(file: File): String = app.foldup.files.Readable.textMime(file)
        // Not in every Android's table: without it, WuTorrent is not offered for a .torrent.
        ?: "application/x-bittorrent".takeIf { Names.extension(file).equals("torrent", ignoreCase = true) }
        ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(Names.extension(file)) ?: "application/octet-stream"

    /** Kit-nNote, our notes app: text files open there directly when it is installed. */
    private const val KIT_N_NOTE = "app.kitnnote.notes"

    fun uri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    /** Open with the right app. Returns false when no app can open it. */
    fun open(context: Context, file: File): Boolean {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri(context, file), mime(file))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        // A text file: straight into Kit-nNote (« Ouvrir avec » still offers the others).
        if (app.foldup.files.Readable.textMime(file) != null) {
            try {
                context.startActivity(Intent(intent).setPackage(KIT_N_NOTE)); return true
            } catch (_: ActivityNotFoundException) {
                // Not installed: Android's usual choice below.
            }
        }
        return try {
            context.startActivity(intent); true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    /** Always ask which app, even when one is set as the default. */
    fun openWith(context: Context, file: File): Boolean {
        val view = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri(context, file), mime(file))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return try {
            context.startActivity(Intent.createChooser(view, "Ouvrir avec").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    fun share(context: Context, files: List<File>) {
        if (files.isEmpty()) return
        val uris = ArrayList(files.map { uri(context, it) })
        val type = files.map(::mime).distinct().singleOrNull() ?: "*/*"
        val send = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).setType(type).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "Partager").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /**
     * Tell Android's media index about changed paths (new, moved, deleted),
     * so the gallery, the music app and our categories stay right.
     */
    fun rescan(context: Context, paths: Collection<File>) {
        if (paths.isEmpty()) return
        val all = paths.flatMap { f -> if (f.isDirectory) f.walkTopDown().toList() else listOf(f) }.map { it.absolutePath }
        MediaScannerConnection.scanFile(context.applicationContext, all.toTypedArray(), null, null)
    }
}
