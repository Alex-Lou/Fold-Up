package app.foldup.files

import java.io.File
import java.security.MessageDigest

/**
 * Exact duplicates: same size, then same SHA-256 of the whole content.
 * Only files of equal size are ever read, so it stays quick.
 */
object Duplicates {
    fun find(files: List<File>, minSize: Long = 1): List<List<File>> =
        files.asSequence()
            .filter { it.isFile && it.length() >= minSize }
            .groupBy { it.length() }
            .values.asSequence()
            .filter { it.size > 1 }
            .flatMap { sameSize -> sameSize.groupBy(::sha256).values.filter { it.size > 1 } }
            .map { group -> group.sortedBy { it.lastModified() } } // oldest first: the one to keep
            .sortedByDescending { it.first().length() * (it.size - 1) } // most space to win first
            .toList()

    /** Space freed by keeping one file of each group. */
    fun wasted(groups: List<List<File>>): Long = groups.sumOf { it.first().length() * (it.size - 1) }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(256 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
