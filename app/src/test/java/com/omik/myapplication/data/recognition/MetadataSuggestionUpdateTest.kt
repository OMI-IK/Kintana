package com.omik.myapplication.data.recognition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataSuggestionUpdateTest {
    private val suggestion = AcoustIdSuggestion(
        title = "Recovered title",
        artist = "Recovered artist",
        releaseGroup = "Recovered album",
        releaseGroupType = "Album",
        score = 0.98
    )

    @Test
    fun fillsOnlyMissingFieldsAndKeepsKnownMetadataUntouched() {
        val update = MetadataSuggestionUpdate.resolve(
            missing = MetadataQuality.Missing(title = true, artist = false, album = true),
            suggestion = suggestion,
            hasExplicitTitle = false,
            hasExplicitArtist = false,
            hasExplicitAlbum = false
        )

        assertEquals("Recovered title", update.title)
        assertEquals(null, update.artist)
        assertEquals("Recovered album", update.album)
    }

    @Test
    fun explicitLocalValuesTakePriorityEvenIfQualityCheckFlagsTheField() {
        val update = MetadataSuggestionUpdate.resolve(
            missing = MetadataQuality.Missing(title = true, artist = true, album = true),
            suggestion = suggestion,
            hasExplicitTitle = true,
            hasExplicitArtist = false,
            hasExplicitAlbum = true
        )

        assertEquals(null, update.title)
        assertEquals("Recovered artist", update.artist)
        assertEquals(null, update.album)
    }

    @Test
    fun fillsGenreOnlyWhenMissingAndNotExplicit() {
        val withGenre = suggestion.copy(genre = "Afrobeat")
        val update = MetadataSuggestionUpdate.resolve(
            missing = MetadataQuality.Missing(title = false, artist = false, album = false, genre = true),
            suggestion = withGenre,
            hasExplicitTitle = false,
            hasExplicitArtist = false,
            hasExplicitAlbum = false,
            hasExplicitGenre = false
        )
        assertEquals("Afrobeat", update.genre)
        assertEquals(null, update.title)

        val blocked = MetadataSuggestionUpdate.resolve(
            missing = MetadataQuality.Missing(title = false, artist = false, album = false, genre = true),
            suggestion = withGenre,
            hasExplicitTitle = false,
            hasExplicitArtist = false,
            hasExplicitAlbum = false,
            hasExplicitGenre = true
        )
        assertEquals(null, blocked.genre)
        assertFalse(blocked.hasChanges)
    }

    @Test
    fun ignoresUnknownOnlyCandidates() {
        val update = MetadataSuggestionUpdate.resolve(
            missing = MetadataQuality.Missing(title = true, artist = true, album = true),
            suggestion = suggestion.copy(title = " Inconnu ", artist = "inconnu", releaseGroup = ""),
            hasExplicitTitle = false,
            hasExplicitArtist = false,
            hasExplicitAlbum = false
        )

        assertFalse(update.hasChanges)
        assertTrue(update.title == null && update.artist == null && update.album == null)
    }
}
