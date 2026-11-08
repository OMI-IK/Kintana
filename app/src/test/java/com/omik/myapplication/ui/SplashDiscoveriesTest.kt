package com.omik.myapplication.ui

import com.omik.myapplication.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

class SplashDiscoveriesTest {
    @Test
    fun `selects most recent distinct albums and respects limit`() {
        val songs = listOf(
            song(1, "Album A", "Artiste A", 10),
            song(2, "Album B", "Artiste B", 30),
            song(3, "Album A", "Artiste A", 40),
            song(4, "Album C", "Artiste C", 20),
            song(5, "Album D", "Artiste D", 50)
        )

        val result = selectSplashDiscoveries(songs, limit = 3)

        assertEquals(listOf(5L, 3L, 2L), result.map { it.id })
    }

    @Test
    fun `returns empty list for non-positive limit`() {
        assertEquals(emptyList<Song>(), selectSplashDiscoveries(listOf(song(1, "Album", "Artiste", 1)), 0))
    }

    private fun song(id: Long, album: String, artist: String, addedAt: Long) = Song(
        id = id,
        title = "Titre $id",
        artist = artist,
        album = album,
        durationMs = 180_000,
        dateAddedMs = addedAt
    )
}
