package com.omik.myapplication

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
}
