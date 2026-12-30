package com.omik.myapplication.ui

import com.omik.myapplication.data.model.ModeLecture
import com.omik.myapplication.data.model.ModeRepetition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QueuePresentationTest {
    @Test
    fun smartShuffleDisplaysListeDeLectureWithModeDescriptionAndDecreasingRemainingCount() {
        val presentation = QueuePresentation.from(
            sourceLabel = "Bibliothèque",
            songCount = 15,
            currentIndex = 0,
            weightedDraw = true,
            modeLecture = ModeLecture.SELON_MES_NOTES,
            modeRepetition = ModeRepetition.DESACTIVEE,
            remainingCount = 14
        )

        assertEquals("Liste de lecture", presentation.title)
        assertEquals("Lecture aléatoire intelligente à partir de : Bibliothèque", presentation.detail)
        assertEquals("14 titres restants", presentation.source)
        assertEquals(14, presentation.candidateCount)
        assertEquals("Choisir", presentation.actionLabel)
    }

    @Test
    fun randomAndSequentialModesAdaptSubtitleAndCountDownToZero() {
        val random = QueuePresentation.from(
            sourceLabel = "Favoris",
            songCount = 15,
            currentIndex = 4,
            weightedDraw = false,
            modeLecture = ModeLecture.ALEATOIRE,
            modeRepetition = ModeRepetition.DESACTIVEE
        )
        assertEquals("Liste de lecture", random.title)
        assertEquals("Lecture aléatoire à partir de : Favoris", random.detail)
        assertEquals(11, random.candidateCount)
        assertEquals("11 titres restants", random.source)

        val orderedEnd = QueuePresentation.from(
            sourceLabel = "Album",
            songCount = 8,
            currentIndex = 7,
            weightedDraw = false,
            modeLecture = ModeLecture.DANS_LORDRE,
            modeRepetition = ModeRepetition.DESACTIVEE
        )
        assertEquals("Liste de lecture", orderedEnd.title)
        assertEquals("Lecture dans l'ordre à partir de : Album", orderedEnd.detail)
        assertEquals(1, orderedEnd.candidateCount)
        assertEquals("Dernier titre de la liste", orderedEnd.source)
    }

    @Test
    fun loopAndSingleRepeatAndManualQueueDisplayAppropriateDescriptions() {
        val loop = QueuePresentation.from(
            sourceLabel = "Playlist",
            songCount = 12,
            currentIndex = 3,
            weightedDraw = false,
            modeLecture = ModeLecture.DANS_LORDRE,
            modeRepetition = ModeRepetition.REPETER_FILE
        )
        assertEquals("Lecture en boucle à partir de : Playlist", loop.detail)
        assertEquals(12, loop.candidateCount)
        assertTrue(loop.source!!.contains("en boucle"))

        val single = QueuePresentation.from(
            sourceLabel = "Album",
            songCount = 5,
            currentIndex = 1,
            weightedDraw = false,
            modeLecture = ModeLecture.DANS_LORDRE,
            modeRepetition = ModeRepetition.REPETER_MORCEAU
        )
        assertEquals("Répéter le morceau à partir de : Album", single.detail)

        val manual = QueuePresentation.from(
            sourceLabel = "File personnalisée",
            songCount = 3,
            currentIndex = 0,
            weightedDraw = false,
            manualQueue = true
        )
        assertEquals("File personnalisée", manual.detail)
        assertEquals(3, manual.candidateCount)
    }

    @Test
    fun singleWeightedSongRemainsAsFallbackCandidate() {
        assertEquals(1, QueuePresentation.candidateCount(1, 0, weightedDraw = true))
        assertEquals(0, QueuePresentation.candidateCount(0, -1, weightedDraw = true))
    }
}
