package com.omik.myapplication.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RatingUndoTrackerTest {
    @Test
    fun undoRestoresThePreviousRatingIncludingUnratedStateAndCanOnlyBeUsedOnce() {
        val tracker = RatingUndoTracker()
        val ticket = tracker.record(songId = 42L, previousRating = 0f, newRating = 4.5f)

        assertEquals(0f, tracker.consume(ticket)!!.previousRating, 0f)
        assertNull(tracker.consume(ticket))
    }

    @Test
    fun undoRestoresThePreviousRatingTimestampSoTheMonthlyReviewIsNotPostponed() {
        val tracker = RatingUndoTracker()
        val ticket = tracker.record(
            songId = 42L,
            previousRating = 0.5f,
            newRating = 1f,
            previousRatingUpdatedAtMs = 1_700_000_000_000L,
        )

        val previous = tracker.consume(ticket)!!
        assertEquals(42L, previous.songId)
        assertEquals(0.5f, previous.previousRating, 0f)
        assertEquals(1_700_000_000_000L, previous.previousRatingUpdatedAtMs)
    }

    @Test
    fun onlyTheLatestChangeCanBeUndone() {
        val tracker = RatingUndoTracker()
        val oldTicket = tracker.record(songId = 42L, previousRating = 2f, newRating = 3f)
        val latestTicket = tracker.record(songId = 42L, previousRating = 3f, newRating = 4f)

        assertNull(tracker.consume(oldTicket))
        assertEquals(3f, tracker.consume(latestTicket)!!.previousRating, 0f)
    }

    @Test
    fun changesToDifferentSongsReplaceRatherThanCrossUndoEachOther() {
        val tracker = RatingUndoTracker()
        val firstTicket = tracker.record(songId = 1L, previousRating = 1f, newRating = 2f)
        val secondTicket = tracker.record(songId = 2L, previousRating = 4f, newRating = 5f)

        assertNull(tracker.consume(firstTicket))
        assertEquals(4f, tracker.consume(secondTicket)!!.previousRating, 0f)
    }
}
