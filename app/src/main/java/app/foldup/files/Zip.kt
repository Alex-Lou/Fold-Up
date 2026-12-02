package app.foldup.files

import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

object Zip {
    data class Item(val name: String, val size: Long, val isDirectory: Boolean)

    /** What a .zip holds, to show before extracting. */
    fun entries(zip: File): List<Item> = ZipFile(zip).use { z ->
        z.entries().asSequence().map { Item(it.name, it.size, it.isDirectory) }.toList()
    }

    /**
     * Extract [zip] into a new folder next to it ("name" or "name (2)"), never
     * over existing files. Every entry is checked to land inside that folder:
     * a crafted archive ("../../x") cannot write anywhere else.
     */
    fun extract(zip: File, intoParent: File = zip.parentFile!!): File {
        val target = File(intoParent, Names.free(intoParent, zip.nameWithoutExtension.ifBlank { "Archive" }))
        if (!target.mkdirs()) throw IOException("Impossible de créer le dossier")
        try {
            ZipFile(zip).use { z ->
                for (e in z.entries()) {
                    val out = File(target, e.name)
                    if (!FileOps.isInside(out, target)) throw IOException("Archive refusée : chemin dangereux (${e.name})")
                    if (e.isDirectory) {
                        out.mkdirs()
                    } else {
                        out.parentFile?.mkdirs()
                        z.getInputStream(e).use { input -> out.outputStream().use { input.copyTo(it, 256 * 1024) } }
                        if (e.time > 0) out.setLastModified(e.time)
                    }
                }
            }
        } catch (t: Throwable) {
            target.deleteRecursively() // no half-extracted folder left behind
            throw if (t is IOException) t else IOException("Archive illisible", t)
        }
        return target
    }

    /** Compress [items] (files and folders) into a new .zip in [dir]. */
    fun compress(items: List<File>, dir: File, name: String = if (items.size == 1) items[0].nameWithoutExtension else "Archive"): File {
        val target = File(dir, Names.free(dir, "$name.zip"))
        try {
            ZipOutputStream(target.outputStream().buffered()).use { zos ->
                for (item in items) add(zos, item, item.name)
            }
        } catch (t: Throwable) {
            target.delete()
            throw if (t is IOException) t else IOException("Compression impossible", t)
        }
        return target
    }

    private fun add(zos: ZipOutputStream, f: File, path: String) {
        if (f.isDirectory) {
            zos.putNextEntry(ZipEntry("$path/").apply { time = f.lastModified() })
            zos.closeEntry()
            f.listFiles()?.forEach { add(zos, it, "$path/${it.name}") }
        } else {
            zos.putNextEntry(ZipEntry(path).apply { time = f.lastModified() })
            f.inputStream().use { it.copyTo(zos, 256 * 1024) }
            zos.closeEntry()
        }
    }
}
