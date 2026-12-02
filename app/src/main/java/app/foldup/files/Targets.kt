package app.foldup.files

import java.io.File

/**
 * The folders offered in one tap by "Déplacer" / "Copier": the last ones
 * used first, then the favorites, then the usual ones (Downloads, Documents…).
 * Each folder once, only if it exists, and never one that makes no sense for
 * [items]: the folder they are already in, or a folder inside one of them.
 */
object Targets {
    /** The usual folders, relative to the phone's storage, with their French names. */
    val STANDARD = listOf(
        "Download" to "Téléchargements",
        "Documents" to "Documents",
        "Pictures" to "Images",
        "DCIM/Camera" to "Appareil photo",
        "Music" to "Musique",
        "Movies" to "Vidéos",
    )

    data class Target(val dir: File, val label: String)

    fun list(storageRoot: File, recent: List<String>, favorites: List<String>, items: List<File>, max: Int = 10): List<Target> {
        val names = STANDARD.associate { (rel, label) -> File(storageRoot, rel).absolutePath to label }
        val candidates = (recent + favorites + STANDARD.map { File(storageRoot, it.first).absolutePath }).distinct()
        val sameParent = items.mapNotNull { it.parentFile?.absolutePath }.toSet()
        return candidates.asSequence()
            .map(::File)
            .filter { it.isDirectory }
            .filter { it.absolutePath !in sameParent || sameParent.size > 1 }
            .filter { dir -> items.none { it.isDirectory && FileOps.isInside(dir, it) } }
            .map { Target(it, names[it.absolutePath] ?: it.name) }
            .take(max)
            .toList()
    }

    /** Remember [dir] as the most recent target (5 kept). */
    fun remember(recent: List<String>, dir: File): List<String> = (listOf(dir.absolutePath) + (recent - dir.absolutePath)).take(5)
}
