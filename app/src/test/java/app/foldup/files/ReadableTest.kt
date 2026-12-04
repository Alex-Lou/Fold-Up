package app.foldup.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReadableTest {
    private val kitnNote = listOf("text/*", "application/json", "application/xml")

    @Test fun textFilesHaveATypeEvenWhenAndroidHasNone() {
        assertEquals("text/markdown", Readable.textMime(File("Notes.MD")))
        assertEquals("text/plain", Readable.textMime(File("journal.log")))
        assertEquals("application/json", Readable.textMime(File("a.json")))
        assertNull(Readable.textMime(File("photo.jpg")))
        assertNull(Readable.textMime(File("sans-extension")))
    }

    @Test fun whatKitnNoteAsksFor() {
        assertTrue(Readable.accepts(kitnNote, "text/plain"))
        assertTrue(Readable.accepts(kitnNote, "text/markdown"))
        assertTrue(Readable.accepts(kitnNote, "application/json"))
        assertFalse(Readable.accepts(kitnNote, "image/jpeg"))
        assertFalse(Readable.accepts(kitnNote, "application/pdf"))
        assertTrue(Readable.onlyText(kitnNote))
    }

    @Test fun anyOtherAppStillSeesEverything() {
        assertTrue(Readable.accepts(emptyList(), "image/jpeg"))
        assertTrue(Readable.accepts(listOf("*/*"), "application/pdf"))
        assertFalse(Readable.onlyText(listOf("*/*")))
        assertFalse(Readable.onlyText(emptyList()))
        assertTrue(Readable.accepts(listOf("image/*"), "image/png"))
        assertFalse(Readable.accepts(listOf("image/*"), "text/plain"))
    }
}
