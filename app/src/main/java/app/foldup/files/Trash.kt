package app.foldup.files

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

/**
 * The trash of one storage (internal, or an SD card): "<root>/.FoldUp/corbeille".
 *
 * Each deleted item is moved (an instant rename, same storage) into its own
 * folder "<id>/" next to a "meta.json" recording where it came from and when.
 * A ".nomedia" file keeps trashed photos out of the gallery. Items older than
 * [KEEP_DAYS] are erased by [purgeExpired].
 */
class Trash(storageRoot: File) {
    companion object {
        const val KEEP_DAYS = 30
        private const val DAY_MS = 24 * 60 * 60 * 1000L
        private val json = Json { ignoreUnknownKeys = true }
    }

    @Serializable
    private data class Meta(val originalPath: String, val deletedAt: Long)

    data class Entry(val id: String, val item: File, val originalPath: String, val deletedAt: Long) {
        val name: String get() = item.name
        fun daysLeft(now: Long): Int = maxOf(1, ((deletedAt + KEEP_DAYS * DAY_MS - now + DAY_MS - 1) / DAY_MS).toInt())
    }

    private val base = File(storageRoot, ".FoldUp")
    val dir = File(base, "corbeille")

    private fun ensure() {
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Impossible de créer la corbeille")
        File(base, ".nomedia").let { if (!it.exists()) it.createNewFile() }
    }

    /** Move [file] to the trash. */
    fun put(file: File, now: Long = System.currentTimeMillis()): Entry {
        ensure()
        if (FileOps.isInside(file, base)) throw IOException("Déjà dans la corbeille")
        val id = "$now-${(1000..9999).random()}"
        val slot = File(dir, id)
        if (!slot.mkdirs()) throw IOException("Impossible de préparer la corbeille")
        File(slot, "meta.json").writeText(json.encodeToString(Meta.serializer(), Meta(file.absolutePath, now)))
        val target = File(slot, file.name)
        if (!file.renameTo(target)) {
            // Should not happen (same storage), but never lose the file: undo the slot.
            slot.deleteRecursively()
            throw IOException("Impossible de mettre « ${file.name} » à la corbeille")
        }
        return Entry(id, target, file.absolutePath, now)
    }

    fun list(): List<Entry> = dir.listFiles()?.mapNotNull { slot ->
        runCatching {
            val meta = json.decodeFromString(Meta.serializer(), File(slot, "meta.json").readText())
            val item = slot.listFiles()?.firstOrNull { it.name != "meta.json" } ?: return@runCatching null
            Entry(slot.name, item, meta.originalPath, meta.deletedAt)
        }.getOrNull()
    }.orEmpty().sortedByDescending { it.deletedAt }

    /** Put it back where it was (under a free name if that one was taken since). */
    fun restore(e: Entry): File {
        val original = File(e.originalPath)
        val parent = original.parentFile ?: throw IOException("Emplacement d'origine inconnu")
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException("Impossible de recréer ${parent.name}")
        val target = File(parent, Names.free(parent, original.name))
        if (!e.item.renameTo(target)) throw IOException("Impossible de restaurer « ${e.name} »")
        File(dir, e.id).deleteRecursively()
        return target
    }

    /** Erase for good. */
    fun purge(e: Entry) {
        File(dir, e.id).deleteRecursively()
    }

    /** Erase what has waited [KEEP_DAYS] days; returns how many. */
    fun purgeExpired(now: Long = System.currentTimeMillis()): Int {
        val old = list().filter { now - it.deletedAt >= KEEP_DAYS * DAY_MS }
        old.forEach(::purge)
        return old.size
    }
}
