package app.foldup.storage

import android.content.Context
import android.provider.MediaStore
import java.io.File

/** The home screen's tiles. */
enum class Category(val label: String) {
    PHOTOS("Photos"), VIDEOS("Vidéos"), MUSIC("Musique"), DOCUMENTS("Documents"), DOWNLOADS("Téléchargements"), APKS("Applis (APK)");
}

data class CategoryStats(val count: Int, val bytes: Long)

/**
 * Android's media index (MediaStore) finds files across the whole phone
 * instantly, without walking every folder. With "all files access" it
 * returns the real paths. Our trash and hidden files are always left out.
 */
object Media {
    private val files = MediaStore.Files.getContentUri("external")
    private val DOC_MIMES = listOf(
        "application/pdf", "text/plain", "application/msword", "application/rtf",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/vnd.ms-excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "application/vnd.ms-powerpoint", "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "application/vnd.oasis.opendocument.text", "application/vnd.oasis.opendocument.spreadsheet", "text/csv",
    )

    private fun selection(c: Category): Pair<String, Array<String>> = when (c) {
        Category.PHOTOS -> "${MediaStore.Files.FileColumns.MEDIA_TYPE}=?" to arrayOf(MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString())
        Category.VIDEOS -> "${MediaStore.Files.FileColumns.MEDIA_TYPE}=?" to arrayOf(MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString())
        Category.MUSIC -> "${MediaStore.Files.FileColumns.MEDIA_TYPE}=?" to arrayOf(MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO.toString())
        Category.DOCUMENTS -> "${MediaStore.Files.FileColumns.MIME_TYPE} IN (${DOC_MIMES.joinToString(",") { "?" }})" to DOC_MIMES.toTypedArray()
        Category.DOWNLOADS -> "${MediaStore.Files.FileColumns.DATA} LIKE ?" to arrayOf("%/Download/%")
        Category.APKS -> "${MediaStore.Files.FileColumns.DATA} LIKE ?" to arrayOf("%.apk")
    }

    private fun keep(path: String): Boolean = !path.contains("/.") // hidden files and our .FoldUp trash

    /** Files of [selection], newest first (or biggest first). */
    private fun query(context: Context, where: String?, args: Array<String>?, order: String, limit: Int): List<File> {
        val out = ArrayList<File>()
        val proj = arrayOf(MediaStore.Files.FileColumns.DATA)
        val notDir = "${MediaStore.Files.FileColumns.MIME_TYPE} IS NOT NULL"
        val fullWhere = if (where == null) notDir else "($where) AND $notDir"
        context.contentResolver.query(files, proj, fullWhere, args, order)?.use { c ->
            while (c.moveToNext() && out.size < limit) {
                val path = c.getString(0) ?: continue
                if (!keep(path)) continue
                val f = File(path)
                if (f.isFile) out += f
            }
        }
        return out
    }

    fun list(context: Context, c: Category, limit: Int = 2000): List<File> {
        val (w, a) = selection(c)
        return query(context, w, a, "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC", limit)
    }

    fun stats(context: Context, c: Category): CategoryStats {
        val (w, a) = selection(c)
        var n = 0; var bytes = 0L
        val proj = arrayOf(MediaStore.Files.FileColumns.DATA, MediaStore.Files.FileColumns.SIZE)
        context.contentResolver.query(files, proj, "($w) AND ${MediaStore.Files.FileColumns.MIME_TYPE} IS NOT NULL", a, null)?.use { cur ->
            while (cur.moveToNext()) {
                if (!keep(cur.getString(0) ?: continue)) continue
                n++; bytes += cur.getLong(1)
            }
        }
        return CategoryStats(n, bytes)
    }

    fun recent(context: Context, limit: Int = 24): List<File> =
        query(context, null, null, "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC", limit)

    /** The text files (.txt, .md, .log…), newest first: what Kit-nNote asks for. */
    fun texts(context: Context, limit: Int = 30): List<File> {
        val exts = app.foldup.files.Readable.EXTENSIONS.toList()
        val where = exts.joinToString(" OR ") { "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?" }
        return query(context, where, exts.map { "%.$it" }.toTypedArray(), "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC", limit)
    }

    fun biggest(context: Context, limit: Int = 60): List<File> =
        query(context, "${MediaStore.Files.FileColumns.SIZE} > ?", arrayOf("${1024 * 1024}"), "${MediaStore.Files.FileColumns.SIZE} DESC", limit)

    /** Candidates for the duplicate finder: files of 100 Ko or more. */
    fun forDuplicates(context: Context, limit: Int = 8000): List<File> =
        query(context, "${MediaStore.Files.FileColumns.SIZE} >= ?", arrayOf("${100 * 1024}"), "${MediaStore.Files.FileColumns.SIZE} DESC", limit)

    /** Whole-phone search by name. */
    fun search(context: Context, text: String, limit: Int = 300): List<File> {
        val t = text.trim()
        if (t.isEmpty()) return emptyList()
        val escaped = t.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return query(
            context, "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ? ESCAPE '\\'", arrayOf("%$escaped%"),
            "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC", limit,
        )
    }
}
