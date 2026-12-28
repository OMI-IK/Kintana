package com.omik.myapplication.engine

import com.omik.myapplication.data.model.ContentClassification
import com.omik.myapplication.data.model.ContentType
import com.omik.myapplication.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeRecommendationEngineTest {
    private fun song(
        id: Long,
        artist: String = "Artist $id",
        genre: String = "Pop",
        rating: Float = 0f,
        playCount: Int = 0,
        lastPlayed: Long = 0L,
        dateAddedMs: Long = id * 1000L,
        classification: ContentClassification? = null,
    ) = Song(
        id = id,
        title = "Title $id",
        artist = artist,
        album = "Album $id",
        genre = genre,
        durationMs = 210_000L,
        rating = rating,
        playCount = playCount,
        lastPlayed = lastPlayed,
        dateAddedMs = dateAddedMs,
        contentClassification = classification,
    )

    @Test
    fun emptyLibraryReturnsEmptyFeedWithGreeting() {
        val feed = HomeRecommendationEngine.build(songs = emptyList(), hourOfDay = 9)
        assertTrue(feed.isEmpty)
        assertEquals(HomeGreeting.MORNING, feed.greeting)
    }

    @Test
    fun excludesPodcastClassicalAndInstrumentalFromGeneralHome() {
        val items = listOf(
            song(1, artist = "Main", rating = 5f, playCount = 10),
            song(2, artist = "Pod", rating = 5f, classification = ContentClassification(type = ContentType.PODCAST)),
            song(3, artist = "Classic", rating = 5f, classification = ContentClassification(type = ContentType.MUSIC, isClassical = true)),
            song(4, artist = "Inst", rating = 5f, classification = ContentClassification(type = ContentType.MUSIC, isInstrumental = true)),
            song(5, artist = "Custom", rating = 5f, classification = ContentClassification(type = ContentType.MUSIC, customCategoryIds = setOf(42L))),
        )
        val feed = HomeRecommendationEngine.build(items, hourOfDay = 20)
        assertEquals(HomeGreeting.EVENING, feed.greeting)
        val allIds = (feed.forYou + feed.discover + feed.recentlyAdded).map { it.id }.toSet()
        assertTrue(1L in allIds)
        assertFalse(2L in allIds)
        assertFalse(3L in allIds)
        assertFalse(4L in allIds)
        assertFalse(5L in allIds)
    }

    @Test
    fun generatesArtistMixesAndDiversifiesForYou() {
        val now = 10_000_000_000L
        val items = listOf(
            song(1, artist = "Alpha", genre = "Afro", rating = 5f, playCount = 20, lastPlayed = now - 5 * 86_400_000L),
            song(2, artist = "Alpha", genre = "Afro", rating = 4.5f, playCount = 12, lastPlayed = now - 3 * 86_400_000L),
            song(3, artist = "Alpha", genre = "Afro", rating = 4f, playCount = 8, lastPlayed = now - 2 * 86_400_000L),
            song(4, artist = "Beta", genre = "Rock", rating = 4f, playCount = 6, lastPlayed = now - 4 * 86_400_000L),
            song(5, artist = "Gamma", genre = "Afro", rating = 0f, playCount = 0, dateAddedMs = now),
            song(6, artist = "Delta", genre = "Jazz", rating = 0.5f, playCount = 1),
        )
        val feed = HomeRecommendationEngine.build(items, nowMs = now, hourOfDay = 15)
        assertTrue(feed.mixes.any { it.title == "Mix de Alpha" })
        // Deux titres consécutifs du même artiste doivent être évités quand d'autres artistes existent.
        assertFalse(feed.forYou[0].artist == "Alpha" && feed.forYou[1].artist == "Alpha")
        assertTrue(feed.discover.any { it.id == 5L })
        assertTrue(feed.quickPicks.isNotEmpty())
        assertTrue(feed.quickPicks.all { it.songs.isNotEmpty() })
    }

    @Test
    fun favoritesExposeOnlySongsRatedFourStarsOrMore() {
        val items = listOf(
            song(1, rating = 5f),
            song(2, rating = 4.5f),
            song(3, rating = 4f),
            song(4, rating = 3.5f),
            song(5, rating = 0.5f),
            song(6, rating = 0f),
            song(7, rating = 5f, classification = ContentClassification(type = ContentType.PODCAST)),
        )

        val feed = HomeRecommendationEngine.build(items, hourOfDay = 12)

        assertEquals(listOf(1L, 2L, 3L), feed.favorites.map { it.id })
        assertEquals(listOf(1L, 2L, 3L), feed.quickPicks.first { it.id == "quick-favorites" }.songs.map { it.id })
    }

    @Test
    fun mixDisplaySubjectComesFromTheMixNotFromTheFirstSortedSong() {
        val items = listOf(
            song(1, artist = "alpha", genre = "rock", rating = 2f),
            song(2, artist = "Alpha", genre = "Rock", rating = 5f),
            song(3, artist = "ALPHA", genre = "ROCK", rating = 4f),
        )

        val feed = HomeRecommendationEngine.build(items, hourOfDay = 12)

        val artistMix = feed.mixes.first { it.id == "mix-artist-alpha" }
        val genreMix = feed.mixes.first { it.id == "mix-genre-rock" }
        assertEquals("alpha", artistMix.displaySubject)
        assertEquals("Alpha", artistMix.songs.first().artist)
        assertEquals("rock", genreMix.displaySubject)
        assertEquals("Rock", genreMix.songs.first().genre)
    }
}
