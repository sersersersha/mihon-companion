package app.mihon.companion.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ModelsTest {
    @Test
    fun summarizeCountsAddedAlreadyAndFailed() {
        val summary = summarizeAddResults(
            listOf(
                AddResultDto(source = 1, url = "/a", success = true),
                AddResultDto(source = 1, url = "/b", success = true, alreadyInLibrary = true),
                AddResultDto(source = 1, url = "/c", success = false, error = "nope"),
            ),
        )
        assertEquals(1, summary.added)
        assertEquals(1, summary.alreadyInLibrary)
        assertEquals(1, summary.failed)
        assertEquals("Added 1, already in library 1, failed 1.", summary.message)
    }

    @Test
    fun mangaKeyUsesSourceAndUrl() {
        val manga = MangaDto(
            title = "Spider-Man",
            source = 42,
            sourceName = "Example",
            url = "/manga/spider-man",
        )
        assertEquals("42|/manga/spider-man", manga.key)
    }
}
