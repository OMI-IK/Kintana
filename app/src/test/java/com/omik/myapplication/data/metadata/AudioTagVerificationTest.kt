package com.omik.myapplication.data.metadata

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioTagVerificationTest {
    private val expected = arrayOf("Nouveau titre", "Artiste", "Album", "Rock")

    @Test
    fun confirmsFieldsReadBackFromAudioFile() {
        assertTrue(
            AudioTagVerification.matches(
                actualTitle = " Nouveau titre ",
                actualArtist = "Artiste",
                actualAlbum = "Album",
                actualGenre = "Rock",
                expectedTitle = expected[0],
                expectedArtist = expected[1],
                expectedAlbum = expected[2],
                expectedGenre = expected[3]
            )
        )
    }

    @Test
    fun rejectsSuccessWhenTheTitleWasNotPersisted() {
        assertFalse(
            AudioTagVerification.matches(
                actualTitle = "Ancien titre",
                actualArtist = "Artiste",
                actualAlbum = "Album",
                actualGenre = "Rock",
                expectedTitle = expected[0],
                expectedArtist = expected[1],
                expectedAlbum = expected[2],
                expectedGenre = expected[3]
            )
        )
    }
}
