package app.foldup.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ShowFileTest {
    @get:Rule val tmp = TemporaryFolder()

    private val storage get() = File(tmp.root, "storage").apply { mkdirs() }
    private fun roots() = listOf(storage)

    @Test fun aFileOpensItsFolderPointingAtIt() {
        val dir = File(storage, "Download/MemoChat").apply { mkdirs() }
        val file = File(dir, "courses Anya.txt").apply { writeText("lait") }
        assertEquals(ShowFile.Target(dir.canonicalFile, file.canonicalFile), ShowFile.resolve(file.path, roots()))
    }

    @Test fun aFolderOpensItself() {
        val dir = File(storage, "Documents").apply { mkdirs() }
        assertEquals(ShowFile.Target(dir.canonicalFile, null), ShowFile.resolve(dir.path, roots()))
    }

    @Test fun aFileDeletedSinceOpensItsFolderOnly() {
        val dir = File(storage, "Download").apply { mkdirs() }
        assertEquals(ShowFile.Target(dir.canonicalFile, null), ShowFile.resolve(File(dir, "parti.txt").path, roots()))
        assertNull(ShowFile.resolve(File(storage, "nulle-part/parti.txt").path, roots()))
    }

    @Test fun nothingOutsideTheStoragesNorAWayOut() {
        val outside = File(tmp.root, "secret").apply { mkdirs() }
        File(outside, "a.txt").writeText("x")
        assertNull(ShowFile.resolve(File(outside, "a.txt").path, roots()))
        File(storage, "Download").mkdirs()
        assertNull(ShowFile.resolve(storage.path + "/Download/../../secret/a.txt", roots()))
        assertNull(ShowFile.resolve("Download/a.txt", roots())) // not an absolute path
        assertNull(ShowFile.resolve(null, roots()))
        assertNull(ShowFile.resolve("", roots()))
    }
}
