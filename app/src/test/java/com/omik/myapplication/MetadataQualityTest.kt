package com.omik.myapplication

import com.omik.myapplication.data.recognition.MetadataQuality
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataQualityTest {
    @Test fun detectsUnknownArtistAndFilenameTitle() {
        val missing = MetadataQuality.inspect("Track 01", "<unknown>", "Album inconnu", "/music/Track 01.mp3")
        assertTrue(missing.title)
        assertTrue(missing.artist)
        assertTrue(missing.album)
    }

    @Test fun doesNotTreatAValidFilenameTitleAsMissingAlone() {
        val missing = MetadataQuality.inspect("Hello", "Adele", "25", "/music/Hello.mp3")
        assertFalse(missing.any)
    }

    @Test fun detectsFilenameUsedAsAlbumWithoutReplacingKnownArtist() {
        val missing = MetadataQuality.inspect("Mon titre", "Artiste réel", "track001", "/music/track001.mp3")
        assertFalse(missing.title)
        assertFalse(missing.artist)
        assertTrue(missing.album)
    }

    @Test fun detectsUnknownGenreAlone() {
        val missing = MetadataQuality.inspect("Hello", "Adele", "25", "/music/Hello.mp3", "Genre inconnu")
        assertTrue(missing.genre)
        assertFalse(missing.anyCore)
        assertTrue(missing.any)
    }

    @Test fun knownGenreIsNotMissing() {
        val missing = MetadataQuality.inspect("Hello", "Adele", "25", "/music/Hello.mp3", "Soul")
        assertFalse(missing.genre)
        assertFalse(missing.any)
    }

    @Test fun detectsLocalizedGenericValuesWithoutAPath() {
        val missing = MetadataQuality.inspect("Titre inconnu", "Unknown Artist", "UNKNOWN ALBUM", null)
        assertTrue(missing.title && missing.artist && missing.album)
    }
}
