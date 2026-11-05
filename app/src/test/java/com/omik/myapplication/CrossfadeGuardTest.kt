package com.omik.myapplication

import com.omik.myapplication.engine.CrossfadeGuard
import com.omik.myapplication.engine.FadeProgress
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossfadeGuardTest {
    @Test
    fun concurrentReservationsAllowOnlyOneTicketAndCommitOnlyOnce() {
        val guard = CrossfadeGuard().apply { startOccurrence("source") }
        val ready = CountDownLatch(2)
        val start = CountDownLatch(1)
        val results = Collections.synchronizedList(mutableListOf<CrossfadeGuard.Ticket?>())
        val workers = (1..2).map {
            Thread {
                ready.countDown()
                start.await()
                results.add(guard.reserve("source", queueRevision = 7L))
            }.apply { start() }
        }

        assertTrue("workers did not become ready", ready.await(2, TimeUnit.SECONDS))
        start.countDown()
        workers.forEach { it.join(2_000) }
        assertTrue(workers.none { it.isAlive })
        assertEquals(1, results.count { it != null })

        val ticket = results.filterNotNull().single()
        assertTrue(guard.isValid(ticket, queueRevision = 7L))
        assertTrue(guard.commit(ticket, queueRevision = 7L, incomingMediaId = "incoming"))
        assertFalse(guard.commit(ticket, queueRevision = 7L, incomingMediaId = "twice"))
        assertEquals("incoming", guard.currentMediaId)
        assertNull(guard.reservation)
    }

    @Test
    fun repeatingSameSongStartsDistinctOccurrenceAndRejectsOldEndCallback() {
        val guard = CrossfadeGuard().apply { startOccurrence("song:occurrence-1") }
        val firstTicket = guard.reserve("song:occurrence-1", queueRevision = 1L)!!

        // A repeat of the same song has a different media ID for its new occurrence.
        guard.startOccurrence("song:occurrence-2")
        assertFalse(guard.isValid(firstTicket, queueRevision = 1L))
        val repeatedTicket = guard.reserve("song:occurrence-2", queueRevision = 1L)!!
        assertNotEquals(firstTicket.serial, repeatedTicket.serial)
        assertFalse(guard.commit(firstTicket, queueRevision = 1L, incomingMediaId = "stale"))
        assertFalse("an end callback from the prior occurrence must be ignored", guard.claimEnd("song:occurrence-1"))
        assertTrue(guard.claimEnd("song:occurrence-2"))
        assertFalse(guard.claimEnd("song:occurrence-2"))
    }

    @Test
    fun queueRevisionChangeInvalidatesReservationAndAllowsRereservation() {
        val guard = CrossfadeGuard().apply { startOccurrence("source") }
        val oldTicket = guard.reserve("source", queueRevision = 10L)!!

        assertFalse(guard.isValid(oldTicket, queueRevision = 11L))
        assertNull(guard.reservation)
        val refreshed = guard.reserve("source", queueRevision = 11L)
        assertNotNull(refreshed)
        assertTrue(guard.isValid(refreshed!!, queueRevision = 11L))

        guard.cancel()
        assertNull(guard.reservation)
        assertFalse(guard.isValid(refreshed, queueRevision = 11L))
        val afterCancel = guard.reserve("source", queueRevision = 11L)
        assertNotNull(afterCancel)
        assertNotEquals(refreshed.serial, afterCancel!!.serial)
    }

    @Test
    fun nextOrPreviousDuringTransitionInvalidatesPendingTicket() {
        val guard = CrossfadeGuard().apply { startOccurrence("current") }
        val ticket = guard.reserve("current", queueRevision = 3L)!!

        // Simulate a manual next/previous action while a crossfade is pending.
        guard.startOccurrence("manually-selected")
        assertFalse(guard.isValid(ticket, queueRevision = 3L))
        assertFalse(guard.commit(ticket, queueRevision = 3L, incomingMediaId = "fade-incoming"))
        assertEquals("manually-selected", guard.currentMediaId)
        assertNull(guard.reservation)
    }

    @Test
    fun endCanBeClaimedOnceAndCancelsPendingReservation() {
        val guard = CrossfadeGuard().apply { startOccurrence("track:1") }
        val ticket = guard.reserve("track:1", queueRevision = 0L)!!

        assertTrue(guard.claimEnd("track:1"))
        assertFalse(guard.claimEnd("track:1"))
        assertFalse(guard.isValid(ticket, queueRevision = 0L))
        assertNull(guard.reservation)
        assertNull(guard.reserve("track:1", queueRevision = 0L))

        guard.startOccurrence("track:2")
        assertFalse(guard.claimEnd("track:1"))
        assertTrue("a new occurrence resets end consumption", guard.claimEnd("track:2"))
    }

    @Test
    fun fadeProgressPausesResumesAndStaysWithinBounds() {
        val progress = FadeProgress(durationMs = 1_000L)
        assertEquals(0f, progress.fraction, 0f)
        assertEquals(0.25f, progress.advance(elapsedMs = 250L, bothPlaying = true), 0.0001f)
        assertEquals(0.25f, progress.advance(elapsedMs = 900L, bothPlaying = false), 0.0001f)
        assertEquals(0.25f, progress.fraction, 0.0001f)
        assertEquals(0.5f, progress.advance(elapsedMs = 250L, bothPlaying = true), 0.0001f)
        assertEquals(0.5f, progress.advance(elapsedMs = -300L, bothPlaying = true), 0.0001f)
        assertEquals(1f, progress.advance(elapsedMs = Long.MAX_VALUE, bothPlaying = true), 0f)
        assertEquals(1f, progress.advance(elapsedMs = 100L, bothPlaying = true), 0f)
    }

    @Test
    fun zeroOrNegativeDurationAndElapsedValuesAreSafe() {
        assertEquals(1f, FadeProgress(durationMs = 0L).fraction, 0f)
        assertEquals(1f, FadeProgress(durationMs = -5L).advance(10L, bothPlaying = true), 0f)

        val progress = FadeProgress(durationMs = 50L)
        assertEquals(0f, progress.advance(-10L, bothPlaying = true), 0f)
        assertEquals(0f, progress.advance(50L, bothPlaying = false), 0f)
    }
}
