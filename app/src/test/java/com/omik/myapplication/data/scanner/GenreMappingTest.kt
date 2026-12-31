package com.omik.myapplication.data.scanner

import org.junit.Assert.assertEquals
import org.junit.Test

class GenreMappingTest {
    @Test
    fun firstGenreEncounteredWinsForMultiGenreSongs() {
        val genres = listOf(1L to "Pop", 2L to "Rock", 3L to "Jazz")
        val members = listOf(
            listOf(10L, 11L),
            listOf(11L, 12L),
            listOf(10L, 12L)
        )

        assertEquals(
            mapOf(10L to "Pop", 11L to "Pop", 12L to "Rock"),
            fusionnerGenres(genres, members)
        )
    }

    @Test
    fun missingOrEmptyGenreResultsAreIgnored() {
        val genres = listOf(1L to "Pop", 2L to "Rock")
        val members = listOf(emptyList<Long>(), listOf(7L))

        assertEquals(mapOf(7L to "Rock"), fusionnerGenres(genres, members))
    }
}
