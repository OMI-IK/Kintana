package com.omik.myapplication.data.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryDiffTest {
    private fun sig(title: String) = SongSignature(title, "Artiste", "Album", "Pop", 180_000L, "/music/$title.mp3")

    @Test fun detectsNewModifiedAndRemovedSongs() {
        val old = mapOf(1L to sig("A"), 2L to sig("B"), 3L to sig("C"))
        val new = mapOf(1L to sig("A"), 2L to sig("B2"), 4L to sig("D"))
        val diff = LibraryDiff.compute(old, new, oldVideos = setOf(10L), newVideos = setOf(10L, 11L))

        assertEquals(setOf(4L), diff.newSongIds)
        assertEquals(setOf(3L), diff.removedSongIds)
        assertEquals(setOf(2L), diff.modifiedSongIds)
        assertEquals(setOf(11L), diff.newVideoIds)
        assertTrue(diff.hasChanges)
        assertTrue(diff.summaryMessage().contains("nouveau(x) titre(s)"))
    }

    @Test fun identicalLibrariesHaveNoChanges() {
        val songs = mapOf(1L to sig("A"))
        val diff = LibraryDiff.compute(songs, songs, setOf(1L), setOf(1L))
        assertFalse(diff.hasChanges)
        assertEquals("Bibliothèque à jour, aucune nouveauté.", diff.summaryMessage())
    }
}
