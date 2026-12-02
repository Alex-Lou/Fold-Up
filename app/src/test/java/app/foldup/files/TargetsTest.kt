package app.foldup.files

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TargetsTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun dir(rel: String) = File(tmp.root, rel).apply { mkdirs() }

    @Test fun recentFirstThenFavoritesThenUsualOnesWithFrenchNames() {
        val dl = dir("Download"); dir("Documents"); val photos = dir("DCIM/Camera")
        val work = dir("Travail"); val trip = dir("Voyage")
        val file = File(dir("Inbox"), "a.pdf").apply { writeText("x") }
        val t = Targets.list(tmp.root, recent = listOf(trip.path), favorites = listOf(work.path, dl.path), items = listOf(file))
        assertEquals(listOf("Voyage", "Travail", "Téléchargements", "Documents", "Appareil photo"), t.map { it.label })
        assertEquals(photos, t.last().dir)
    }

    @Test fun skipsMissingTheCurrentFolderAndFoldersInsideTheSelection() {
        val dl = dir("Download"); val docs = dir("Documents"); val inner = dir("Documents/Factures")
        val file = File(dl, "a.pdf").apply { writeText("x") }
        // Moving a file that is already in Download: Download is not offered.
        assertEquals(listOf("Documents", "Factures"), Targets.list(tmp.root, listOf(inner.path, "/nope"), emptyList(), listOf(file)).map { it.label }.sorted())
        // Moving the Documents folder: neither it nor anything inside it.
        assertEquals(listOf("Téléchargements"), Targets.list(tmp.root, listOf(inner.path), emptyList(), listOf(docs)).map { it.label })
    }

    @Test fun remembersFiveRecentTargetsNewestFirst() {
        var r = emptyList<String>()
        for (i in 1..6) r = Targets.remember(r, File("/d$i"))
        assertEquals(listOf("/d6", "/d5", "/d4", "/d3", "/d2"), r)
        assertEquals(listOf("/d3", "/d6", "/d5", "/d4", "/d2"), Targets.remember(r, File("/d3")))
    }
}
