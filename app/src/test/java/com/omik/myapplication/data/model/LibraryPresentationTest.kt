package com.omik.myapplication.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryPresentationTest {
    private data class Entry(val title: String, val added: Long, val artist: String = "", val album: String = "", val duration: Long = 0L)
    private val entries = listOf(
        Entry("zeta", 10, artist = "Zulu", album = "Beta", duration = 30),
        Entry("Alpha", 30, artist = "AlphaArtist", album = "Gamma", duration = 20),
        Entry("beta", 20, artist = "Bravo", album = "Alpha", duration = 10)
    )

    @Test fun recentFirstUsesNewestTimestamp() {
        assertEquals(listOf("Alpha", "beta", "zeta"), sortMedia(entries, MediaSortOrder.DATE_RECENTE, Entry::title, Entry::added).map { it.title })
    }

    @Test fun alphabeticalSortingIgnoresCaseAndSupportsBothDirections() {
        assertEquals(listOf("Alpha", "beta", "zeta"), sortMedia(entries, MediaSortOrder.NOM_A_Z, Entry::title, Entry::added).map { it.title })
        assertEquals(listOf("zeta", "beta", "Alpha"), sortMedia(entries, MediaSortOrder.NOM_Z_A, Entry::title, Entry::added).map { it.title })
    }

    @Test fun musicSortSupportsArtistDurationAndAlbum() {
        val artists = sortMedia(entries, MediaSortOrder.ARTISTE_A_Z, Entry::title, Entry::added, Entry::artist, Entry::album, Entry::duration)
        val durations = sortMedia(entries, MediaSortOrder.DUREE, Entry::title, Entry::added, Entry::artist, Entry::album, Entry::duration)
        val albums = sortMedia(entries, MediaSortOrder.ALBUM, Entry::title, Entry::added, Entry::artist, Entry::album, Entry::duration)
        assertEquals(listOf("Alpha", "beta", "zeta"), artists.map { it.title })
        assertEquals(listOf("beta", "Alpha", "zeta"), durations.map { it.title })
        assertEquals(listOf("beta", "zeta", "Alpha"), albums.map { it.title })
    }

    @Test fun unknownStoredOptionsFallBackToRecentList() {
        assertEquals(MediaSortOrder.DATE_RECENTE, MediaSortOrder.fromStored("unknown"))
        assertEquals(MediaViewMode.LISTE, MediaViewMode.fromStored("unknown"))
    }
}
