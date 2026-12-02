package app.foldup.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class FileOpsTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun file(dir: File, name: String, text: String = name) = File(dir, name).apply { parentFile?.mkdirs(); writeText(text) }
    private fun dir(parent: File, name: String) = File(parent, name).apply { mkdirs() }

    @Test fun listsFoldersFirstAlphabeticallyAndHidesDotFiles() {
        val root = tmp.root
        file(root, "zèbre.txt"); file(root, "Été.jpg"); file(root, ".secret"); dir(root, "Photos"); dir(root, "archives")
        assertEquals(listOf("archives", "Photos", "Été.jpg", "zèbre.txt"), FileOps.list(root).map { it.name })
        assertTrue(FileOps.list(root, showHidden = true).any { it.name == ".secret" })
    }

    @Test fun sortsBySizeDescending() {
        file(tmp.root, "a", "1"); file(tmp.root, "b", "333"); file(tmp.root, "c", "22")
        assertEquals(listOf("b", "c", "a"), FileOps.list(tmp.root, FileOps.Sort.SIZE, ascending = false).map { it.name })
    }

    @Test fun neverOverwritesWhenCopying() {
        val src = dir(tmp.root, "src"); val dst = dir(tmp.root, "dst")
        val a = file(src, "photo.jpg", "new")
        file(dst, "photo.jpg", "old")
        val copy = FileOps.copyInto(a, dst)
        assertEquals("photo (2).jpg", copy.name)
        assertEquals("old", File(dst, "photo.jpg").readText())
        assertEquals("new", copy.readText())
        assertEquals("photo (3).jpg", FileOps.copyInto(a, dst).name)
    }

    @Test fun copiesFoldersRecursively() {
        val src = dir(tmp.root, "Vacances"); file(src, "a.txt", "A"); file(File(src, "sous"), "b.txt", "B")
        val dst = dir(tmp.root, "dst")
        val c = FileOps.copyInto(src, dst)
        assertEquals("B", File(c, "sous/b.txt").readText())
        assertTrue(File(src, "a.txt").exists()) // the original stays
    }

    @Test fun refusesToCopyOrMoveAFolderIntoItself() {
        val d = dir(tmp.root, "d"); val inner = dir(d, "inner")
        assertThrows(IOException::class.java) { FileOps.copyInto(d, inner) }
        assertThrows(IOException::class.java) { FileOps.moveInto(d, inner) }
        assertThrows(IOException::class.java) { FileOps.moveInto(d, d) }
    }

    @Test fun movesAndKeepsContent() {
        val src = dir(tmp.root, "src"); val dst = dir(tmp.root, "dst")
        val f = file(src, "note.txt", "hello")
        val moved = FileOps.moveInto(f, dst)
        assertFalse(f.exists())
        assertEquals("hello", moved.readText())
        assertEquals(moved, FileOps.moveInto(moved, dst)) // same folder: nothing happens
    }

    @Test fun renameChecksTheName() {
        val f = file(tmp.root, "a.txt"); file(tmp.root, "b.txt")
        assertThrows(IOException::class.java) { FileOps.rename(f, "b.txt") }
        assertThrows(IOException::class.java) { FileOps.rename(f, "x/y") }
        assertThrows(IOException::class.java) { FileOps.rename(f, "  ") }
        assertEquals("c.txt", FileOps.rename(f, " c.txt ").name)
    }

    @Test fun namesAreValidated() {
        assertNull(Names.problem("Mes photos"))
        assertEquals("Le nom est vide", Names.problem(""))
        assertEquals("Ce nom n'est pas permis", Names.problem(".."))
    }

    @Test fun newFolderGetsAFreeName() {
        dir(tmp.root, "Nouveau dossier")
        assertEquals("Nouveau dossier (2)", FileOps.newFolder(tmp.root, "Nouveau dossier").name)
    }

    @Test fun searchIgnoresAccentsAndCase() {
        file(tmp.root, "Été 2026/plage.jpg"); file(tmp.root, "notes/ETE.txt"); file(tmp.root, "autre.txt")
        val found = FileOps.search(tmp.root, "ete").map { it.name }.toSet()
        assertEquals(setOf("Été 2026", "ETE.txt"), found)
    }

    @Test fun datesInFrench() {
        val z = java.time.ZoneId.of("Europe/Paris")
        val now = java.time.ZonedDateTime.of(2026, 12, 3, 15, 0, 0, 0, z).toInstant().toEpochMilli()
        assertEquals("à l'instant", Names.date(now - 20_000, now, z))
        assertEquals("il y a 5 min", Names.date(now - 5 * 60_000, now, z))
        assertEquals("aujourd'hui 09:30", Names.date(now - (5 * 60 + 30) * 60_000L, now, z))
        assertEquals("hier 22:00", Names.date(now - 17 * 3_600_000L, now, z))
        assertEquals("12 mars", Names.date(java.time.ZonedDateTime.of(2026, 3, 12, 8, 0, 0, 0, z).toInstant().toEpochMilli(), now, z))
        assertEquals("12 mars 2024", Names.date(java.time.ZonedDateTime.of(2024, 3, 12, 8, 0, 0, 0, z).toInstant().toEpochMilli(), now, z))
    }

    @Test fun sizesInFrench() {
        assertEquals("512 o", Names.size(512))
        assertEquals("1,5 Ko", Names.size(1536))
        assertEquals("120 Mo", Names.size(120L * 1024 * 1024))
    }

    // ---------------------------------------------------------------- Trash

    @Test fun trashPutRestoreAndHideFromGallery() {
        val storage = tmp.root
        val photos = dir(storage, "DCIM")
        val f = file(photos, "chat.jpg", "miaou")
        val trash = Trash(storage)
        val e = trash.put(f, now = 1000)
        assertFalse(f.exists())
        assertTrue(File(storage, ".FoldUp/.nomedia").exists())
        assertEquals(listOf("chat.jpg"), trash.list().map { it.name })
        // Something else took the name meanwhile: restored under a free name.
        file(photos, "chat.jpg", "autre")
        val back = trash.restore(e)
        assertEquals("chat (2).jpg", back.name)
        assertEquals("miaou", back.readText())
        assertTrue(trash.list().isEmpty())
    }

    @Test fun trashRecreatesAMissingFolderOnRestore() {
        val d = dir(tmp.root, "Vieux"); val f = file(d, "x.txt")
        val trash = Trash(tmp.root)
        val e = trash.put(f)
        d.deleteRecursively()
        assertTrue(trash.restore(e).exists())
    }

    @Test fun trashKeeps30Days() {
        val day = 24 * 60 * 60 * 1000L
        val trash = Trash(tmp.root)
        trash.put(file(tmp.root, "old.txt"), now = 0)
        trash.put(file(tmp.root, "new.txt"), now = 20 * day)
        assertEquals(1, trash.purgeExpired(now = 30 * day))
        assertEquals(listOf("new.txt"), trash.list().map { it.name })
        assertEquals(20, trash.list().single().daysLeft(30 * day)) // deleted on day 20, erased on day 50
    }

    @Test fun trashRefusesItsOwnFolder() {
        val trash = Trash(tmp.root)
        trash.put(file(tmp.root, "a.txt"))
        assertThrows(IOException::class.java) { trash.put(File(tmp.root, ".FoldUp")) }
    }

    // ------------------------------------------------------------------ Zip

    @Test fun compressThenExtractRoundTrips() {
        val d = dir(tmp.root, "Projet"); file(d, "a.txt", "A"); file(File(d, "sous"), "b.txt", "B")
        val zip = Zip.compress(listOf(d), tmp.root)
        assertEquals("Projet.zip", zip.name)
        assertTrue(Zip.entries(zip).any { it.name == "Projet/sous/b.txt" })
        val out = Zip.extract(zip)
        assertEquals("Projet (2)", out.name) // "Projet" exists: never mixed into it
        assertEquals("B", File(out, "Projet/sous/b.txt").readText())
    }

    @Test fun extractRefusesPathsEscapingTheFolder() {
        val zip = File(tmp.root, "piege.zip")
        ZipOutputStream(zip.outputStream()).use {
            it.putNextEntry(ZipEntry("../evil.txt")); it.write("x".toByteArray()); it.closeEntry()
        }
        assertThrows(IOException::class.java) { Zip.extract(zip) }
        assertFalse(File(tmp.root.parentFile, "evil.txt").exists())
        assertFalse(File(tmp.root, "piege").exists()) // nothing half-extracted left
    }

    // ----------------------------------------------------------- Duplicates

    @Test fun findsExactDuplicatesOnly() {
        val a = file(tmp.root, "a.jpg", "same content")
        val b = file(tmp.root, "copie/a.jpg", "same content")
        file(tmp.root, "c.jpg", "same lengthX") // same size, other content
        b.setLastModified(a.lastModified() + 5000)
        val groups = Duplicates.find(listOf(a, b, File(tmp.root, "c.jpg")))
        assertEquals(1, groups.size)
        assertEquals(listOf(a, b), groups[0]) // oldest first: the one kept
        assertEquals(12L, Duplicates.wasted(groups))
    }
}
