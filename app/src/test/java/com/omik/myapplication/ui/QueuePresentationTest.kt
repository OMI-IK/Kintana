package com.omik.myapplication.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QueuePresentationTest {
    @Test
    fun weightedDrawCountsCandidatesExceptCurrentAndKeepsTheExplicitChoice() {
        val presentation = QueuePresentation.from(
            sourceLabel = "Bibliothèque",
            songCount = 30,
            currentIndex = 7,
            weightedDraw = true
        )

        assertEquals(29, presentation.candidateCount)
        assertEquals("Candidats du tirage pondéré", presentation.title)
        assertEquals("Source : Bibliothèque", presentation.source)
        assertEquals("Choisir", presentation.actionLabel)
        assertEquals(true, presentation.detail.contains("29 candidats dans la source"))
        assertEquals(true, presentation.detail.contains("« Choisir »"))
    }

    @Test
    fun singleWeightedSongRemainsAsFallbackCandidate() {
        assertEquals(1, QueuePresentation.candidateCount(1, 0, weightedDraw = true))
        assertEquals(0, QueuePresentation.candidateCount(0, -1, weightedDraw = true))
    }

    @Test
    fun ordinaryQueueRetainsItsOriginalLabelAndCount() {
        val presentation = QueuePresentation.from(
            sourceLabel = "Album",
            songCount = 8,
            currentIndex = 2,
            weightedDraw = false
        )

        assertEquals("Album", presentation.title)
        assertEquals("8 morceau(x) dans la file", presentation.detail)
        assertNull(presentation.source)
        assertNull(presentation.actionLabel)
        assertEquals(8, presentation.candidateCount)
    }
}
