package app.foldup.files

import java.io.File

/**
 * Another app asks Fold-Up to show one of its files (MemoChat's « Voir dans Fold-Up »):
 * the folder to open and the file in it to point at. Only a path inside a storage the user
 * can browse is followed; anything else just opens Fold-Up as usual.
 */
object ShowFile {
    const val ACTION = "app.foldup.action.SHOW_FILE"
    const val EXTRA_PATH = "app.foldup.extra.PATH"

    /** [file]: the one to point at, null when a folder was asked for or the file is gone. */
    data class Target(val dir: File, val file: File?)

    fun resolve(path: String?, roots: List<File>): Target? {
        if (path.isNullOrBlank() || !path.startsWith("/")) return null
        // Canonical: no « .. », no link leading elsewhere.
        val wanted = runCatching { File(path).canonicalFile }.getOrNull() ?: return null
        val inside = roots.mapNotNull { runCatching { it.canonicalFile }.getOrNull() }
            .any { wanted.path == it.path || wanted.path.startsWith(it.path + "/") }
        if (!inside) return null
        return when {
            wanted.isDirectory -> Target(wanted, null)
            wanted.isFile -> wanted.parentFile?.let { Target(it, wanted) }
            else -> wanted.parentFile?.takeIf { it.isDirectory }?.let { Target(it, null) } // deleted since: its folder
        }
    }
}
