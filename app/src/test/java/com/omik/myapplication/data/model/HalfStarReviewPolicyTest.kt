package com.omik.myapplication.data.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HalfStarReviewPolicyTest {
    private fun song(rating: Float, ratingUpdatedAtMs: Long) = Song(
        id = 1L,
        title = "Song",
        artist = "Artist",
        album = "Album",
        durationMs = 180_000L,
        rating = rating,
        ratingUpdatedAtMs = ratingUpdatedAtMs,
    )

    @Test
    fun halfStarReviewBecomesDueAtThe31DayBoundary() {
        val ratedAt = 1_000_000L
        val song = song(rating = 0.5f, ratingUpdatedAtMs = ratedAt)

        assertFalse(song.isHalfStarReviewDue(ratedAt + HALF_STAR_REVIEW_DELAY_MS - 1L))
        assertTrue(song.isHalfStarReviewDue(ratedAt + HALF_STAR_REVIEW_DELAY_MS))
    }

    @Test
    fun reviewRequiresAnUnchangedHalfStarRatingAndKnownPastTimestamp() {
        val now = 40L * 24L * 60L * 60L * 1_000L
        val oldTimestamp = now - HALF_STAR_REVIEW_DELAY_MS

        assertFalse(song(1.0f, oldTimestamp).isHalfStarReviewDue(now))
        assertFalse(song(0.5f, 0L).isHalfStarReviewDue(now))
        assertFalse(song(0.5f, now + 1L).isHalfStarReviewDue(now))
        assertTrue(song(0.5f, oldTimestamp).isHalfStarReviewDue(now))
    }
}
