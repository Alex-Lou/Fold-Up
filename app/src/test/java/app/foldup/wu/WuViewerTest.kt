package app.foldup.wu

import android.app.Activity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WuViewerTest {
    @get:Rule val tmp = TemporaryFolder()

    private val dir = File("/storage/emulated/0/DCIM/Camera")

    @Test fun imagesByTheirName() {
        assertTrue(WuViewer.isImage(File("Été.JPG")))
        listOf("a.jpeg", "b.png", "c.webp", "d.gif", "e.heic", "f.HEIF", "g.avif", "h.bmp").forEach { assertTrue(it, WuViewer.isImage(File(it))) }
        listOf("a.svg", "b.mp4", "c.txt", "jpg", "d.dng", "e.jpg.zip").forEach { assertFalse(it, WuViewer.isImage(File(it))) }
    }

    @Test fun theFoldersImagesInTheListsOrder() {
        val shown = listOf(File(dir, "Vacances"), File(dir, "c.jpg"), File(dir, "notes.txt"), File(dir, "a.png"), File(dir, "clip.mp4"), File(dir, "b.gif"))
        val s = WuViewer.siblings(shown, File(dir, "a.png"))
        assertEquals(listOf("c.jpg", "a.png", "b.gif"), s.files.map { it.name })
        assertEquals(1, s.index)
    }

    @Test fun onlyTheTouchedOnesFolder() {
        // A list of several folders (a search, « Photos »): only the images beside the one touched.
        val other = File("/storage/emulated/0/Pictures")
        val shown = listOf(File(other, "x.jpg"), File(dir, "a.jpg"), File(other, "y.jpg"), File(dir, "b.jpg"))
        val s = WuViewer.siblings(shown, File(dir, "b.jpg"))
        assertEquals(listOf(File(dir, "a.jpg"), File(dir, "b.jpg")), s.files)
        assertEquals(1, s.index)
    }

    @Test fun notInTheListJustItself() {
        val s = WuViewer.siblings(emptyList(), File(dir, "a.jpg"))
        assertEquals(listOf(File(dir, "a.jpg")), s.files)
        assertEquals(0, s.index)
    }

    @Test fun cappedAroundTheTouchedOne() {
        val shown = (0 until 2000).map { File(dir, "IMG_%04d.jpg".format(it)) }
        val middle = WuViewer.siblings(shown, shown[1200])
        assertEquals(WuViewer.MAX, middle.files.size)
        assertEquals(shown[1200], middle.files[middle.index])
        assertEquals(250, middle.index)
        val first = WuViewer.siblings(shown, shown[3])
        assertEquals(WuViewer.MAX, first.files.size)
        assertEquals(3, first.index)
        assertEquals(shown[0], first.files[0])
        val last = WuViewer.siblings(shown, shown.last())
        assertEquals(WuViewer.MAX - 1, last.index)
        assertEquals(shown.last(), last.files.last())
        // Small cap, exact window.
        val s = WuViewer.siblings(shown.take(10), shown[5], max = 4)
        assertEquals(shown.subList(3, 7), s.files)
        assertEquals(2, s.index)
    }

    @Test fun theAnswerOnlyTrashesImagesHandedOverInsideTheStorage() {
        val storage = File(tmp.root, "storage").apply { mkdirs() }
        val photos = File(storage, "DCIM").apply { mkdirs() }
        val a = File(photos, "a.jpg").apply { writeText("x") }
        val b = File(photos, "b.png").apply { writeText("x") }
        val text = File(photos, "c.txt").apply { writeText("x") }
        val outside = File(tmp.root, "secret.jpg").apply { writeText("x") }
        val handed = listOf(a, b, text, outside).map { it.path }
        val answer = listOf(b.path, a.path, b.path, text.path, outside.path, File(photos, "gone.jpg").path, File(photos, "notHanded.jpg").apply { writeText("x") }.path)
        val trash = WuViewer.toTrash(Activity.RESULT_OK, answer, handed, listOf(storage))
        assertEquals(listOf(b.canonicalFile, a.canonicalFile), trash)
    }

    @Test fun noAnswerNothingTrashed() {
        val storage = File(tmp.root, "storage").apply { mkdirs() }
        val a = File(storage, "a.jpg").apply { writeText("x") }
        assertTrue(WuViewer.toTrash(Activity.RESULT_CANCELED, listOf(a.path), listOf(a.path), listOf(storage)).isEmpty())
        assertTrue(WuViewer.toTrash(Activity.RESULT_OK, null, listOf(a.path), listOf(storage)).isEmpty())
        assertTrue(WuViewer.toTrash(Activity.RESULT_OK, listOf(a.path), emptyList(), listOf(storage)).isEmpty())
        assertEquals(listOf(a.canonicalFile), WuViewer.toTrash(Activity.RESULT_OK, listOf(a.path), listOf(a.path), listOf(storage)))
    }
}
