package com.omik.myapplication

import com.omik.myapplication.data.model.ModeLecture
import com.omik.myapplication.data.model.Song
import com.omik.myapplication.engine.QueuePlayback
import com.omik.myapplication.engine.QueuePlaybackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueuePlaybackTest {

    private fun song(id: Long) = Song(
        id = id,
        title = "Titre $id",
        artist = "Artiste $id",
        album = "Album",
        durationMs = 120_000L
    )

    @Test
    fun nextIndexAdvancesAndOnlyWrapsWhenRepeatQueueIsEnabled() {
        assertEquals(2, QueuePlayback.nextIndex(size = 4, currentIndex = 1, repeatQueue = false))
        assertNull(QueuePlayback.nextIndex(size = 4, currentIndex = 3, repeatQueue = false))
        assertEquals(0, QueuePlayback.nextIndex(size = 4, currentIndex = 3, repeatQueue = true))
    }

    @Test
    fun weightedSelectionMovesTheSameSongAndMediaItemAfterCurrentWithoutLosingEither() {
        val songs = listOf(song(1), song(2), song(3), song(4))
        val media = listOf("media-1", "media-2", "media-3", "media-4")
        val songResult = QueuePlayback.placeChosenAfterCurrent(songs, currentIndex = 2, chosenIndex = 0)!!
        val mediaResult = QueuePlayback.placeChosenAfterCurrent(media, currentIndex = 2, chosenIndex = 0)!!
        assertEquals(listOf(2L, 3L, 1L, 4L), songResult.first.map { it.id })
        assertEquals(listOf("media-2", "media-3", "media-1", "media-4"), mediaResult.first)
        assertEquals(2, songResult.second)
        assertEquals(songResult.second, mediaResult.second)

        val selectedLater = QueuePlayback.placeChosenAfterCurrent(songs, currentIndex = 0, chosenIndex = 3)!!
        assertEquals(listOf(1L, 4L, 2L, 3L), selectedLater.first.map { it.id })
        assertEquals(1, selectedLater.second)
        val single = QueuePlayback.placeChosenAfterCurrent(listOf(song(1)), 0, 0)!!
        assertEquals(0, single.second)
        assertNull(QueuePlayback.placeChosenAfterCurrent(songs, -1, 0))
        assertNull(QueuePlayback.placeChosenAfterCurrent(songs, 0, 8))
    }

    @Test
    fun detachedPlacementMatchesUiPlacementForEveryPairOfDistinctSongs() {
        val songs = listOf(song(1), song(2), song(3), song(4))
        for (current in songs.indices) for (chosen in songs.indices) {
            val expected = QueuePlayback.placeNext(QueuePlaybackState(songs, current), songs[chosen], songs[current].id)
            val actual = QueuePlayback.placeChosenAfterCurrent(songs, current, chosen)!!
            assertEquals(expected.songs, actual.first)
            assertEquals(expected.currentIndex, actual.second)
        }
    }

    @Test
    fun weightedDrawOnlyAppliesOutsideManualAndRepeatQueueModes() {
        assertTrue(QueuePlayback.usesWeightedDraw(ModeLecture.SELON_MES_NOTES, false, false))
        for (mode in ModeLecture.entries) {
            assertFalse(QueuePlayback.usesWeightedDraw(mode, true, false))
            assertFalse(QueuePlayback.usesWeightedDraw(mode, false, true))
            if (mode != ModeLecture.SELON_MES_NOTES) {
                assertFalse(QueuePlayback.usesWeightedDraw(mode, false, false))
            }
        }
    }

    @Test
    fun manualAddsReplaceSectionScopeThenAppendInTheSelectedOrder() {
        val section = QueuePlaybackState(listOf(song(1), song(2), song(3), song(4)), currentIndex = 1)
        val firstAdd = QueuePlayback.addManually(section, currentSong = song(2), song = song(4), manualQueueActive = false)
        val secondAdd = QueuePlayback.addManually(firstAdd, currentSong = song(2), song = song(3), manualQueueActive = true)

        assertEquals(listOf(2L, 4L, 3L), secondAdd.songs.map { it.id })
        assertEquals(0, secondAdd.currentIndex)
        assertEquals(2L, secondAdd.songs[secondAdd.currentIndex].id)
    }

    @Test
    fun manualQueueNeverWrapsEvenWhenRepeatQueueWasPreviouslyEnabled() {
        assertEquals(1, QueuePlayback.nextIndex(size = 3, currentIndex = 0, repeatQueue = true, manualQueue = true))
        assertNull(QueuePlayback.nextIndex(size = 3, currentIndex = 2, repeatQueue = true, manualQueue = true))
    }

    @Test
    fun addingOneSongWithoutAnActiveSongCreatesAOnePassQueue() {
        val queue = QueuePlayback.addManually(
            QueuePlaybackState(emptyList(), currentIndex = -1),
            currentSong = null,
            song = song(7),
            manualQueueActive = false
        )

        assertEquals(listOf(7L), queue.songs.map { it.id })
        assertEquals(0, queue.currentIndex)
        assertNull(QueuePlayback.nextIndex(size = 1, currentIndex = 0, repeatQueue = true, manualQueue = true))
    }

    @Test
    fun movingTracksKeepsTheSameCurrentSongSelected() {
        val initial = QueuePlaybackState(listOf(song(1), song(2), song(3), song(4)), 2)
        val moved = QueuePlayback.move(initial, from = 0, to = 3)

        assertEquals(listOf(2L, 3L, 4L, 1L), moved.songs.map { it.id })
        assertEquals(1, moved.currentIndex)
        assertEquals(3L, moved.songs[moved.currentIndex].id)
    }

    @Test
    fun removingAndRestoringTrackKeepsCurrentSongAndOriginalPosition() {
        val initial = QueuePlaybackState(listOf(song(1), song(2), song(3)), 2)
        val removed = QueuePlayback.remove(initial, index = 0)

        assertEquals(listOf(2L, 3L), removed?.songs?.map { it.id })
        assertEquals(1, removed?.currentIndex)

        val restored = QueuePlayback.restore(removed!!, song(1), index = 0)
        assertEquals(listOf(1L, 2L, 3L), restored.songs.map { it.id })
        assertEquals(2, restored.currentIndex)
        assertEquals(3L, restored.songs[restored.currentIndex].id)
    }

    @Test
    fun currentTrackCannotBeRemovedAndSelectedTrackMovesToNextWithoutDuplication() {
        val initial = QueuePlaybackState(listOf(song(1), song(2), song(3)), 1)
        assertNull(QueuePlayback.remove(initial, index = 1))

        val selected = QueuePlayback.placeNext(initial, song(1), currentSongId = 2)
        assertEquals(listOf(2L, 1L, 3L), selected.songs.map { it.id })
        assertEquals(1, selected.currentIndex)
        assertEquals(1L, selected.songs[selected.currentIndex].id)
        assertEquals(3, selected.songs.map { it.id }.distinct().size)
        assertTrue(selected.songs.none { it.id == 99L })
    }

    @Test
    fun movingCurrentTrackUpdatesItsIndex() {
        val initial = QueuePlaybackState(listOf(song(1), song(2), song(3)), 1)
        val moved = QueuePlayback.move(initial, from = 1, to = 2)

        assertEquals(listOf(1L, 3L, 2L), moved.songs.map { it.id })
        assertEquals(2, moved.currentIndex)
        assertFalse(moved.currentIndex == 1)
    }

    @Test
    fun restoringSnapshotPreservesLiveQueueAndRefreshesSongsFromLibrary() {
        val liveQueue = QueuePlaybackState(listOf(song(1), song(2)), 1)
        val ratedCurrent = song(2).copy(rating = 2.0f)
        val library = listOf(song(1), ratedCurrent, song(3))

        val restored = QueuePlayback.restoreFromSnapshot(
            state = liveQueue,
            persistedSongIds = listOf(3L),
            persistedCurrentIndex = 0,
            library = library,
            currentSong = song(2)
        )

        assertEquals(listOf(1L, 2L), restored.songs.map { it.id })
        assertEquals(1, restored.currentIndex)
        assertEquals(2.0f, restored.songs[restored.currentIndex].rating)
    }

    @Test
    fun restoringSnapshotAddsServiceCurrentSongAndKeepsItsLibraryRating() {
        val ratedCurrent = song(3).copy(rating = 2.5f)
        val library = listOf(song(1), song(2), ratedCurrent)

        val restored = QueuePlayback.restoreFromSnapshot(
            state = QueuePlaybackState(emptyList(), -1),
            persistedSongIds = listOf(1L, 2L),
            persistedCurrentIndex = 0,
            library = library,
            currentSong = song(3)
        )

        assertEquals(listOf(1L, 3L, 2L), restored.songs.map { it.id })
        assertEquals(1, restored.currentIndex)
        assertEquals(2.5f, restored.songs[restored.currentIndex].rating)
    }
}
