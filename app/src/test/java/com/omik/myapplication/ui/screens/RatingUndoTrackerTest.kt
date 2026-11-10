package com.omik.myapplication.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RatingUndoTrackerTest {
    @Test
    fun undoRestoresThePreviousRatingIncludingUnratedStateAndCanOnlyBeUsedOnce() {
        val tracker = RatingUndoTracker()
        val ticket = tracker.record(songId = 42L, previousRating = 0f, newRating = 4.5f)

        assertEquals(0f, tracker.consume(ticket)!!, 0f)
        assertNull(tracker.consume(ticket))
    }

    @Test
    fun onlyTheLatestChangeCanBeUndone() {
        val tracker = RatingUndoTracker()
        val oldTicket = tracker.record(songId = 42L, previousRating = 2f, newRating = 3f)
        val latestTicket = tracker.record(songId = 42L, previousRating = 3f, newRating = 4f)

        assertNull(tracker.consume(oldTicket))
        assertEquals(3f, tracker.consume(latestTicket)!!, 0f)
    }

    @Test
    fun changesToDifferentSongsReplaceRatherThanCrossUndoEachOther() {
        val tracker = RatingUndoTracker()
        val firstTicket = tracker.record(songId = 1L, previousRating = 1f, newRating = 2f)
        val secondTicket = tracker.record(songId = 2L, previousRating = 4f, newRating = 5f)

        assertNull(tracker.consume(firstTicket))
        assertEquals(4f, tracker.consume(secondTicket)!!, 0f)
    }
}
