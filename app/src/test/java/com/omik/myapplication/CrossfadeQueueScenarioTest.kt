package com.omik.myapplication

import com.omik.myapplication.data.model.Song
import com.omik.myapplication.engine.CrossfadeGuard
import com.omik.myapplication.engine.FadeProgress
import com.omik.myapplication.engine.QueuePlayback
import com.omik.myapplication.engine.QueuePlaybackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Scénarios déterministes sur les primitives réelles de file et de réservation.
 * Le banc ci-dessous ne simule ni le ViewModel, ni ExoPlayer, ni des commandes
 * utilisateur/audio réelles : il ne modélise que leurs changements d'état.
 */
class CrossfadeQueueScenarioTest {

    private fun song(id: Long) = Song(
        id = id,
        title = "Titre $id",
        artist = "Artiste $id",
        album = "Album",
        durationMs = 120_000L
    )

    private data class Pending(
        val ticket: CrossfadeGuard.Ticket,
        val targetIndex: Int,
        val target: Song,
        val incomingOccurrence: String
    )

    /** Banc explicite : QueuePlayback choisit réellement l'index et les mutations. */
    private class Scenario(
        songs: List<Song>,
        currentIndex: Int
    ) {
        var state = QueuePlaybackState(songs, currentIndex)
            private set
        var revision = 0L
            private set
        val guard = CrossfadeGuard()
        var currentOccurrence: String
            private set
        private var occurrenceSerial = 1L
        val committedOccurrences = mutableListOf<String>()

        init {
            require(currentIndex in songs.indices)
            currentOccurrence = occurrence(songs[currentIndex], occurrenceSerial)
            guard.startOccurrence(currentOccurrence)
        }

        private fun occurrence(song: Song, serial: Long) = "song:${song.id}:occurrence:$serial"

        fun reserveNext(repeatQueue: Boolean = false): Pending? {
            val targetIndex = QueuePlayback.nextIndex(
                size = state.songs.size,
                currentIndex = state.currentIndex,
                repeatQueue = repeatQueue
            ) ?: return null
            val target = state.songs[targetIndex]
            val ticket = guard.reserve(currentOccurrence, revision) ?: return null
            occurrenceSerial += 1L
            return Pending(ticket, targetIndex, target, occurrence(target, occurrenceSerial))
        }

        fun commit(pending: Pending): Boolean {
            if (!guard.commit(pending.ticket, revision, pending.incomingOccurrence)) return false
            state = QueuePlaybackState(state.songs, pending.targetIndex)
            currentOccurrence = pending.incomingOccurrence
            committedOccurrences += currentOccurrence
            return true
        }

        fun manualSelect(index: Int): String {
            require(index in state.songs.indices)
            state = QueuePlaybackState(state.songs, index)
            occurrenceSerial += 1L
            currentOccurrence = occurrence(state.songs[index], occurrenceSerial)
            guard.startOccurrence(currentOccurrence)
            return currentOccurrence
        }

        fun replaceQueue(updated: QueuePlaybackState) {
            state = updated
            revision += 1L
        }

        fun editQueue(edit: (QueuePlaybackState) -> QueuePlaybackState?) {
            val edited = edit(state) ?: error("La mutation de file attendue a échoué")
            replaceQueue(edited)
        }
    }

    @Test
    fun commitAdvancesOnceAndLateEndCallbacksCannotAdvanceAgain() {
        val scenario = Scenario(listOf(song(1), song(2), song(3)), currentIndex = 0)
        val sourceOccurrence = scenario.currentOccurrence
        val pending = scenario.reserveNext()!!

        assertEquals(listOf(1L, 2L, 3L), scenario.state.songs.map { it.id })
        assertEquals(0, scenario.state.currentIndex)
        assertEquals(1, pending.targetIndex)
        assertTrue(scenario.commit(pending))
        assertEquals(1, scenario.state.currentIndex)
        assertEquals(2L, scenario.state.songs[scenario.state.currentIndex].id)
        assertEquals(listOf(pending.incomingOccurrence), scenario.committedOccurrences)

        // Le commit est à usage unique; une fin tardive de la source est obsolète.
        assertFalse(scenario.commit(pending))
        assertFalse(scenario.guard.claimEnd(sourceOccurrence))
        assertEquals(1, scenario.state.currentIndex)
        assertEquals(listOf(pending.incomingOccurrence), scenario.committedOccurrences)
        assertTrue(scenario.guard.claimEnd(pending.incomingOccurrence))
        assertFalse(scenario.guard.claimEnd(pending.incomingOccurrence))
        assertEquals(1, scenario.state.currentIndex)
    }

    @Test
    fun manualNextDuringFadeInvalidatesTheTicketAndSelectsTheQueueNext() {
        val scenario = Scenario(listOf(song(1), song(2), song(3), song(4)), currentIndex = 0)
        val pendingFade = scenario.reserveNext()!!
        val manualOccurrence = scenario.manualSelect(1)

        assertEquals(listOf(1L, 2L, 3L, 4L), scenario.state.songs.map { it.id })
        assertEquals(1, scenario.state.currentIndex)
        assertEquals(2L, scenario.state.songs[scenario.state.currentIndex].id)
        assertFalse(scenario.guard.isValid(pendingFade.ticket, scenario.revision))
        assertFalse(scenario.commit(pendingFade))
        assertEquals(manualOccurrence, scenario.guard.currentMediaId)
        assertEquals(emptyList<String>(), scenario.committedOccurrences)
    }

    @Test
    fun manualPreviousDuringFadeInvalidatesTheTicketAndSelectsTheQueuePrevious() {
        val scenario = Scenario(listOf(song(1), song(2), song(3), song(4)), currentIndex = 2)
        val pendingFade = scenario.reserveNext()!!
        assertEquals(4L, pendingFade.target.id)
        val manualOccurrence = scenario.manualSelect(1)

        assertEquals(1, scenario.state.currentIndex)
        assertEquals(2L, scenario.state.songs[scenario.state.currentIndex].id)
        assertFalse(scenario.guard.isValid(pendingFade.ticket, scenario.revision))
        assertFalse(scenario.commit(pendingFade))
        assertEquals(manualOccurrence, scenario.guard.currentMediaId)
        assertEquals(emptyList<String>(), scenario.committedOccurrences)
    }

    @Test
    fun insertRemoveAndMoveEachInvalidateTheTicketAndUseTheActualNextSong() {
        // Insertion/restauration par QueuePlayback.restore : le nouveau titre est le vrai prochain.
        val inserted = Scenario(listOf(song(1), song(2), song(3)), currentIndex = 0)
        val oldInsertTicket = inserted.reserveNext()!!
        inserted.editQueue { QueuePlayback.restore(it, song(4), index = 1) }
        assertEquals(listOf(1L, 4L, 2L, 3L), inserted.state.songs.map { it.id })
        assertEquals(0, inserted.state.currentIndex)
        assertFalse(inserted.guard.isValid(oldInsertTicket.ticket, inserted.revision))
        assertFalse(inserted.commit(oldInsertTicket))
        val afterInsert = inserted.reserveNext()!!
        assertEquals(4L, afterInsert.target.id)
        assertEquals(1, afterInsert.targetIndex)

        // Suppression du titre réservé : l'index suivant est recalculé dans la file réelle.
        val removed = Scenario(listOf(song(1), song(2), song(3), song(4)), currentIndex = 0)
        val oldRemoveTicket = removed.reserveNext()!!
        removed.editQueue { QueuePlayback.remove(it, index = 1) }
        assertEquals(listOf(1L, 3L, 4L), removed.state.songs.map { it.id })
        assertEquals(0, removed.state.currentIndex)
        assertFalse(removed.guard.isValid(oldRemoveTicket.ticket, removed.revision))
        assertFalse(removed.commit(oldRemoveTicket))
        val afterRemove = removed.reserveNext()!!
        assertEquals(3L, afterRemove.target.id)
        assertEquals(1, afterRemove.targetIndex)

        // Déplacement via QueuePlayback.move : le titre déplacé devient le prochain.
        val moved = Scenario(listOf(song(1), song(2), song(3), song(4)), currentIndex = 0)
        val oldMoveTicket = moved.reserveNext()!!
        moved.editQueue { QueuePlayback.move(it, from = 3, to = 1) }
        assertEquals(listOf(1L, 4L, 2L, 3L), moved.state.songs.map { it.id })
        assertEquals(0, moved.state.currentIndex)
        assertFalse(moved.guard.isValid(oldMoveTicket.ticket, moved.revision))
        assertFalse(moved.commit(oldMoveTicket))
        val afterMove = moved.reserveNext()!!
        assertEquals(4L, afterMove.target.id)
        assertEquals(1, afterMove.targetIndex)
    }

    @Test
    fun clearingUpcomingQueueInvalidatesTicketAndRestorationCreatesNewNext() {
        val scenario = Scenario(listOf(song(1), song(2), song(3)), currentIndex = 0)
        val stale = scenario.reserveNext()!!

        // QueuePlayback n'expose pas d'opération clear : le banc conserve le titre
        // courant et représente explicitement la suppression de tous les suivants.
        scenario.replaceQueue(QueuePlaybackState(listOf(song(1)), currentIndex = 0))
        assertEquals(listOf(1L), scenario.state.songs.map { it.id })
        assertFalse(scenario.guard.isValid(stale.ticket, scenario.revision))
        assertFalse(scenario.commit(stale))
        assertNull(scenario.reserveNext())
        assertEquals(0, scenario.state.currentIndex)

        scenario.editQueue { QueuePlayback.restore(it, song(5), index = 1) }
        assertEquals(listOf(1L, 5L), scenario.state.songs.map { it.id })
        assertEquals(0, scenario.state.currentIndex)
        val restoredNext = scenario.reserveNext()!!
        assertEquals(5L, restoredNext.target.id)
        assertEquals(1, restoredNext.targetIndex)
        assertTrue(scenario.guard.isValid(restoredNext.ticket, scenario.revision))
    }

    @Test
    fun placeNextReordersWithQueuePlaybackAndInvalidatesThePriorReservation() {
        val scenario = Scenario(listOf(song(1), song(2), song(3), song(4)), currentIndex = 0)
        val stale = scenario.reserveNext()!!
        val chosen = song(4)
        scenario.editQueue {
            QueuePlayback.placeNext(it, chosen, currentSongId = it.songs[it.currentIndex].id)
        }

        assertEquals(listOf(1L, 4L, 2L, 3L), scenario.state.songs.map { it.id })
        assertEquals(1, scenario.state.currentIndex)
        assertEquals(4L, scenario.state.songs[scenario.state.currentIndex].id)
        assertFalse(scenario.guard.isValid(stale.ticket, scenario.revision))
        assertFalse(scenario.commit(stale))
        val nextAfterPlaceNext = scenario.reserveNext()!!
        assertEquals(2L, nextAfterPlaceNext.target.id)
        assertEquals(2, nextAfterPlaceNext.targetIndex)
    }

    @Test
    fun repeatedSongUsesANewOccurrenceAndRejectsThePriorOccurrenceTicketAndEnd() {
        val repeatedSong = song(7)
        val scenario = Scenario(listOf(repeatedSong), currentIndex = 0)
        val firstOccurrence = scenario.currentOccurrence
        val pending = scenario.reserveNext(repeatQueue = true)!!
        assertEquals(7L, pending.target.id)
        assertTrue(scenario.commit(pending))
        assertEquals(0, scenario.state.currentIndex)
        assertEquals(7L, scenario.state.songs[scenario.state.currentIndex].id)
        assertTrue(firstOccurrence != pending.incomingOccurrence)

        // Même Song.id, mais nouvelle occurrence de lecture; aucun callback/ticket ancien ne passe.
        assertFalse(scenario.guard.claimEnd(firstOccurrence))
        assertFalse(scenario.commit(pending))
        assertEquals(pending.incomingOccurrence, scenario.guard.currentMediaId)
        assertEquals(listOf(pending.incomingOccurrence), scenario.committedOccurrences)
    }

    @Test
    fun fadeProgressPausesAndResumesWithoutLosingElapsedProgress() {
        val fade = FadeProgress(durationMs = 1_000L)
        assertEquals(0f, fade.fraction, 0f)
        assertEquals(0.3f, fade.advance(elapsedMs = 300L, bothPlaying = true), 0.0001f)
        assertEquals(0.3f, fade.advance(elapsedMs = 500L, bothPlaying = false), 0.0001f)
        assertEquals(0.3f, fade.fraction, 0.0001f)
        assertEquals(0.55f, fade.advance(elapsedMs = 250L, bothPlaying = true), 0.0001f)
        assertEquals(1f, fade.advance(elapsedMs = 900L, bothPlaying = true), 0f)
    }
}
