package app.foldup.wu

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import app.foldup.files.Names
import app.foldup.files.ShowFile
import app.foldup.storage.Storage
import java.io.File

/**
 * WuOS's image viewer, for Fold-Up's images: the folder's images handed over (read
 * only, as content links), swiped one after the other from the one touched. Its
 * « Supprimer » never deletes anything there: the paths come back in its answer,
 * and Fold-Up puts them in its own trash (with « Annuler »). Without WuOS (or an
 * older one), images open as any other file.
 */
object WuViewer {
    const val ACTION = "app.wuos.action.VIEW_IMAGES"
    const val PACKAGE = "app.wuos"
    const val EXTRA_INDEX = "app.wuos.extra.INDEX"
    const val EXTRA_PATHS = "app.wuos.extra.PATHS"
    const val EXTRA_DELETE = "app.wuos.extra.DELETE"

    /** At most this many images handed over, around the one touched. */
    const val MAX = 500

    /** What WuOS's viewer reads (SVG and RAW files open elsewhere, as before). */
    private val IMAGES = setOf("jpg", "jpeg", "jpe", "jfif", "png", "webp", "gif", "heic", "heif", "avif", "bmp")

    fun isImage(f: File): Boolean = Names.extension(f) in IMAGES

    /** The images to show and the one touched among them. */
    data class Siblings(val files: List<File>, val index: Int)

    /**
     * The images of [tapped]'s folder in the order [shown] has them (the list on screen,
     * as sorted), at most [max] around it; just [tapped] when it is not in [shown].
     */
    fun siblings(shown: List<File>, tapped: File, max: Int = MAX): Siblings {
        val dir = tapped.parentFile
        val images = shown.filter { it == tapped || (it.parentFile == dir && isImage(it)) }.distinct()
        val at = images.indexOf(tapped)
        if (at < 0) return Siblings(listOf(tapped), 0)
        if (images.size <= max) return Siblings(images, at)
        val from = (at - max / 2).coerceIn(0, images.size - max)
        return Siblings(images.subList(from, from + max).toList(), at - from)
    }

    /**
     * The viewer's intent: the links (ClipData, read permission), the paths in the same
     * order, the one to start on. Null when the touched file has no link to give.
     */
    fun intent(context: Context, s: Siblings): Intent? {
        val tapped = s.files.getOrNull(s.index) ?: return null
        val linked = s.files.mapNotNull { f -> runCatching { f to Storage.uri(context, f) }.getOrNull() }
        val index = linked.indexOfFirst { it.first == tapped }
        if (index < 0) return null
        val clip = ClipData.newRawUri("", linked[0].second)
        linked.drop(1).forEach { clip.addItem(ClipData.Item(it.second)) }
        return Intent(ACTION).setPackage(PACKAGE)
            .putExtra(EXTRA_INDEX, index)
            .putExtra(EXTRA_PATHS, linked.map { it.first.absolutePath }.toTypedArray())
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .also { it.clipData = clip }
    }

    /** Is WuOS's viewer on the phone (a WuOS recent enough)? */
    fun available(context: Context): Boolean =
        runCatching { context.packageManager.resolveActivity(Intent(ACTION).setPackage(PACKAGE), 0) != null }.getOrDefault(false)

    /**
     * The files to put in the trash from the viewer's answer: only paths Fold-Up handed over
     * ([handed]), still images inside one of the storages ([roots]), each once.
     */
    fun toTrash(resultCode: Int, answer: List<String>?, handed: Collection<String>, roots: List<File>): List<File> {
        if (resultCode != Activity.RESULT_OK || answer.isNullOrEmpty()) return emptyList()
        val known = handed.toHashSet()
        return answer.asSequence().distinct().filter { it in known }
            .mapNotNull { ShowFile.resolve(it, roots)?.file }
            .filter { it.isFile && isImage(it) }
            .distinct().toList()
    }
}
