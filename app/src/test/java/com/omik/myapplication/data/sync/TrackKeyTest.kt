package com.omik.myapplication.data.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackKeyTest {

    @Test
    fun sameSongDifferentDevicesSameKey() {
        // Même morceau, casse/accents/espaces différents selon les tags de chaque appareil.
        val a = TrackKeys.keyFor("Hymne à l'Amour", "Édith Piaf", "Hymnes", 213_400L)
        val b = TrackKeys.keyFor(" hymne  a l amour ", "edith piaf", "HYMNES", 213_499L)
        assertEquals(a, b)
    }

    @Test
    fun differentDurationDistinguishesVersions() {
        val radio = TrackKeys.keyFor("Song", "Artist", "Album", 200_000L)
        val long = TrackKeys.keyFor("Song", "Artist", "Album", 260_000L)
        assertNotEquals(radio, long)
    }

    @Test
    fun genericMetadataHasNoKey() {
        assertNull(TrackKeys.keyFor("Inconnu", "Artiste inconnu", "Album inconnu", 100_000L))
        assertNull(TrackKeys.keyFor("", "Artist", "Album", 100_000L))
        assertNull(TrackKeys.keyFor("Title", "Artist", "Album", -1L))
    }

    @Test
    fun normalizationStripsAccentsAndPunctuation() {
        assertEquals("ete indien", TrackKeys.normalize("Été indien !")?.trim())
        assertTrue(TrackKeys.normalize("  AC/DC  ") == "ac dc")
    }
}
