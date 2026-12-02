package app.foldup.files

import java.io.File
import java.io.IOException
import java.text.Normalizer
import java.util.Locale

/**
 * Plain file operations on java.io.File (the app holds "all files access").
 * No Android here, so all of it is unit-tested on real temporary folders.
 *
 * Rules that keep files safe:
 *  - nothing is ever overwritten: a name already taken becomes "name (2).ext";
 *  - a folder is never copied or moved into itself;
 *  - a move across storages copies everything first and deletes the source
 *    only once the copy is complete.
 */
object FileOps {

    enum class Sort { NAME, DATE, SIZE }

    /** Folders first, then files; hidden ones (".name") only if asked. */
    fun list(dir: File, sort: Sort = Sort.NAME, ascending: Boolean = true, showHidden: Boolean = false): List<File> {
        val all = dir.listFiles()?.toList().orEmpty().filter { showHidden || !it.name.startsWith(".") }
        val byKey: Comparator<File> = when (sort) {
            Sort.NAME -> compareBy(Names.collator) { it.name }
            Sort.DATE -> compareBy { it.lastModified() }
            Sort.SIZE -> compareBy { if (it.isDirectory) 0L else it.length() }
        }
        val ordered = if (ascending) byKey else byKey.reversed()
        return all.sortedWith(compareBy<File> { !it.isDirectory }.then(ordered))
    }

    /** Is [child] the same as, or inside, [parent]? (canonical paths, so links can't fool it) */
    fun isInside(child: File, parent: File): Boolean {
        val c = child.canonicalPath
        val p = parent.canonicalPath
        return c == p || c.startsWith(p + File.separator)
    }

    /** Copy [src] (file or folder) into [dstDir]; returns the new item. */
    fun copyInto(src: File, dstDir: File): File {
        if (src.isDirectory && isInside(dstDir, src)) throw IOException("Impossible de copier un dossier dans lui-même")
        val target = File(dstDir, Names.free(dstDir, src.name))
        copyRecursively(src, target)
        return target
    }

    private fun copyRecursively(src: File, target: File) {
        if (src.isDirectory) {
            if (!target.mkdirs() && !target.isDirectory) throw IOException("Impossible de créer ${target.name}")
            src.listFiles()?.forEach { copyRecursively(it, File(target, it.name)) }
        } else {
            src.inputStream().use { input -> target.outputStream().use { input.copyTo(it, 256 * 1024) } }
            target.setLastModified(src.lastModified())
        }
    }

    /**
     * Move [src] into [dstDir]; returns where it ended up. Same storage: an
     * instant rename. Otherwise: full copy, then delete the original.
     */
    fun moveInto(src: File, dstDir: File): File {
        if (src.parentFile?.canonicalPath == dstDir.canonicalPath) return src
        if (src.isDirectory && isInside(dstDir, src)) throw IOException("Impossible de déplacer un dossier dans lui-même")
        val target = File(dstDir, Names.free(dstDir, src.name))
        if (src.renameTo(target)) return target
        copyRecursively(src, target)
        if (!src.deleteRecursively()) throw IOException("Copié, mais l'original n'a pas pu être supprimé")
        return target
    }

    fun rename(file: File, newName: String): File {
        val name = newName.trim()
        Names.problem(name)?.let { throw IOException(it) }
        if (name == file.name) return file
        val target = File(file.parentFile, name)
        // Changing only the case ("photo" → "Photo") is allowed; anything else must be free.
        if (target.exists() && !name.equals(file.name, ignoreCase = true)) throw IOException("Ce nom est déjà pris")
        if (!file.renameTo(target)) throw IOException("Impossible de renommer")
        return target
    }

    fun newFolder(parent: File, name: String): File {
        val clean = name.trim()
        Names.problem(clean)?.let { throw IOException(it) }
        val dir = File(parent, Names.free(parent, clean))
        if (!dir.mkdirs()) throw IOException("Impossible de créer le dossier")
        return dir
    }

    /** Total size of a file or a folder's contents. */
    fun sizeOf(f: File): Long = if (f.isDirectory) f.listFiles()?.sumOf { sizeOf(it) } ?: 0L else f.length()

    /** Files under [dir] whose name contains every word of [query] (accents and case ignored). */
    fun search(dir: File, query: String, showHidden: Boolean = false, limit: Int = 500): List<File> {
        val words = Names.fold(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val out = ArrayList<File>()
        dir.walkTopDown()
            .onEnter { it == dir || showHidden || !it.name.startsWith(".") }
            .filter { it != dir && (showHidden || !it.name.startsWith(".")) }
            .forEach { f ->
                if (out.size >= limit) return out
                val name = Names.fold(f.name)
                if (words.all { it in name }) out += f
            }
        return out
    }
}

object Names {
    private val frCollator = java.text.Collator.getInstance(Locale.FRENCH).apply { strength = java.text.Collator.SECONDARY }

    /** French alphabetical order: "été" next to "ete", case ignored. */
    val collator: Comparator<String> = Comparator { a, b -> synchronized(frCollator) { frCollator.compare(a, b) } }

    /** Lowercase without accents, so "ete" finds "Été". */
    fun fold(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase(Locale.ROOT)

    /** Why [name] cannot be a file name, or null if it can. */
    fun problem(name: String): String? = when {
        name.isBlank() -> "Le nom est vide"
        name == "." || name == ".." -> "Ce nom n'est pas permis"
        name.any { it == '/' || it == '\u0000' } -> "Le nom ne peut pas contenir « / »"
        name.toByteArray().size > 255 -> "Le nom est trop long"
        else -> null
    }

    /** [name] if free in [dir], else "name (2).ext", "name (3).ext"… (folders: "name (2)"). */
    fun free(dir: File, name: String): String {
        if (!File(dir, name).exists()) return name
        val dot = name.lastIndexOf('.')
        val isFolderLike = File(dir, name).isDirectory || dot <= 0
        val base = if (isFolderLike) name else name.substring(0, dot)
        val ext = if (isFolderLike) "" else name.substring(dot)
        var i = 2
        while (true) {
            val candidate = "$base ($i)$ext"
            if (!File(dir, candidate).exists()) return candidate
            i++
        }
    }

    /** 1,2 Mo — French units. */
    fun size(bytes: Long): String {
        if (bytes < 1024) return "$bytes o"
        val units = listOf("Ko", "Mo", "Go", "To")
        var v = bytes / 1024.0
        var u = 0
        while (v >= 1024 && u < units.lastIndex) { v /= 1024; u++ }
        val txt = if (v >= 100) "%.0f".format(Locale.FRENCH, v) else "%.1f".format(Locale.FRENCH, v)
        return "$txt ${units[u]}"
    }

    fun extension(f: File): String = f.name.substringAfterLast('.', "").lowercase(Locale.ROOT)

    /** "à l'instant", "il y a 5 min", "aujourd'hui 14:32", "hier 09:10", "12 mars", "12 mars 2024". */
    fun date(ts: Long, now: Long = System.currentTimeMillis(), zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String {
        val diff = now - ts
        if (diff in 0 until 60_000) return "à l'instant"
        if (diff in 60_000 until 3_600_000) return "il y a ${diff / 60_000} min"
        val t = java.time.Instant.ofEpochMilli(ts).atZone(zone)
        val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val hm = "%02d:%02d".format(t.hour, t.minute)
        return when (t.toLocalDate()) {
            today -> "aujourd'hui $hm"
            today.minusDays(1) -> "hier $hm"
            else -> {
                val month = t.month.getDisplayName(java.time.format.TextStyle.FULL, Locale.FRENCH)
                if (t.year == today.year) "${t.dayOfMonth} $month" else "${t.dayOfMonth} $month ${t.year}"
            }
        }
    }
}
