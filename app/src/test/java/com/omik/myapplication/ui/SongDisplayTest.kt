package com.omik.myapplication.ui

import android.net.Uri
import com.omik.myapplication.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SongDisplayTest {
    @Test
    fun automaticTitleCleansMarkersAndExtractsUnknownArtist() {
        val song = song(
            title = "Lalao_Vao - Hira_mahafinaritra (256k) Official Lyrics Video",
            artist = "Artiste inconnu"
        )

        val display = song.displayMetadata()

        assertEquals("Hira mahafinaritra", display.title)
        assertEquals("Lalao Vao", display.artist)
    }

    @Test
    fun knownArtistGetsOnlyVisualTitleCleanup() {
        val song = song(title = "Hira_Vao (256k) Official Music Video", artist = "Mpanakanto")

        assertEquals("Hira Vao", song.displayTitle())
        assertEquals("Mpanakanto", song.displayArtist())
        assertEquals("Album", song.displayAlbum())
    }

    @Test
    fun legitimateVideoWordInATitleIsPreserved() {
        val song = song(title = "My_Video_Song", artist = "Mpanakanto")

        assertEquals("My Video Song", song.displayTitle())
    }

    @Test
    fun aTruncatedTitleIsShownAsItExistsWithoutCompletingIt() {
        val song = song(title = "Mpanakanto - Titre coupé", artist = "")

        assertEquals("Titre coupé", song.displayTitle())
        assertEquals("Mpanakanto", song.displayArtist())
    }

    @Test
    fun manuallyEditedTitleIsNeverAutoCleanedOrSplit() {
        val song = song(
            title = "Titre_manuel (256k) Official Video",
            artist = "Artiste inconnu",
            titleManuallyEdited = true
        )

        assertEquals("Titre_manuel (256k) Official Video", song.displayTitle())
        assertEquals("Artiste inconnu", song.displayArtist())
    }

    @Test
    fun fakeArtistIsRemovedAndArtistTitleIsSplitAfterUnderscoreCleanup() {
        val song = song(title = "O.MI IK_-_SOMAYAH (256k)", artist = "freefiremichel911")

        assertEquals("SOMAYAH", song.displayTitle())
        assertEquals("O.MI IK", song.displayArtist())
    }

    @Test
    fun manuallyEditedArtistIsNeverAutoCleaned() {
        val song = song(
            title = "Hira",
            artist = "Freefire_michel911 (256k)",
            artistManuallyEdited = true
        )

        assertEquals("Freefire_michel911 (256k)", song.displayArtist())
    }

    @Test
    fun downloadFolderIsNotPresentedAsAnAlbum() {
        val song = song(title = "Titre", artist = "Artiste", album = "DOWNLOAD")

        assertNull(song.displayAlbum())
        assertEquals("Artiste", song.displaySubtitle())
    }

    private fun song(
        title: String,
        artist: String,
        album: String = "Album",
        titleManuallyEdited: Boolean = false,
        artistManuallyEdited: Boolean = false
    ) = Song(
        id = 1L,
        title = title,
        artist = artist,
        album = album,
        durationMs = 120_000L,
        contentUri = Uri.parse("content://audio/1"),
        titleManuallyEdited = titleManuallyEdited,
        artistManuallyEdited = artistManuallyEdited
    )
}
