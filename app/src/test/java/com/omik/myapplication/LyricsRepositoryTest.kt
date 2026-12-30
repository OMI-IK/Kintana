package com.omik.myapplication

import com.omik.myapplication.data.lyrics.LyricsRepository
import com.omik.myapplication.data.model.LyricsLine
import com.omik.myapplication.data.model.LyricsUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsRepositoryTest {

    @Test
    fun analyseLrcSynchroniseEtTrieLesLignes() {
        val contenu = """
            [00:12.50]Deuxième ligne
            [00:02.00]Première ligne
            [00:20]Troisième ligne
        """.trimIndent()

        val etat = LyricsRepository.analyser(contenu, LyricsUiState.Source.FICHIER)

        assertTrue(etat is LyricsUiState.Disponible)
        val disponible = etat as LyricsUiState.Disponible
        assertTrue(disponible.synchronisees)
        assertEquals(
            listOf("Première ligne", "Deuxième ligne", "Troisième ligne"),
            disponible.lignes.map { it.text }
        )
        assertEquals(listOf(2_000L, 12_500L, 20_000L), disponible.lignes.map { it.timeMs })
        assertEquals(LyricsUiState.Source.FICHIER, disponible.source)
    }

    @Test
    fun analyseTexteSimpleSansHorodatage() {
        val etat = LyricsRepository.analyser(
            "Ligne une\n\nLigne deux",
            LyricsUiState.Source.MANUELLE
        )

        assertTrue(etat is LyricsUiState.Disponible)
        val disponible = etat as LyricsUiState.Disponible
        assertFalse(disponible.synchronisees)
        assertEquals(2, disponible.lignes.size)
        assertTrue(disponible.lignes.all { it.timeMs == -1L })
    }

    @Test
    fun contenuVideRetourneLEtatIndisponible() {
        assertEquals(LyricsUiState.Vide, LyricsRepository.analyser(null, LyricsUiState.Source.MANUELLE))
        assertEquals(LyricsUiState.Vide, LyricsRepository.analyser("   ", LyricsUiState.Source.FICHIER))
        assertEquals(LyricsUiState.Vide, LyricsRepository.analyser("[00:10.00]", LyricsUiState.Source.FICHIER))
    }

    @Test
    fun detecteCorrectementLaPresenceDHorodatagesLrc() {
        assertTrue(LyricsRepository.contientHorodatagesLrc("[00:12.50]Première ligne"))
        assertTrue(LyricsRepository.contientHorodatagesLrc("Intro\n[01:05]Refrain"))
        assertFalse(LyricsRepository.contientHorodatagesLrc("[00:10.00]"))
        assertFalse(LyricsRepository.contientHorodatagesLrc("Paroles en texte brut sans timing"))
        assertFalse(LyricsRepository.contientHorodatagesLrc(null))
        assertFalse(LyricsRepository.contientHorodatagesLrc("   "))
    }

    @Test
    fun lignesEditionIgnoreLesMetadonneesEtConserveLOrdre() {
        val contenu = """
            [ar:Artiste]
            [ti:Titre]
            [00:02.00]Première ligne
            Ligne sans temps
            [01:05.25]Dernière ligne
        """.trimIndent()

        val lignes = LyricsRepository.lignesEdition(contenu)

        assertEquals(listOf("Première ligne", "Ligne sans temps", "Dernière ligne"), lignes.map { it.text })
        assertEquals(listOf(2_000L, -1L, 65_250L), lignes.map { it.timeMs })
        assertTrue(LyricsRepository.lignesEdition(null).isEmpty())
    }

    @Test
    fun formaterLrcEcritLesHorodatagesEtLaisseLeTexteBrut() {
        val lignes = listOf(
            LyricsLine(timeMs = 2_000L, text = "Première ligne"),
            LyricsLine(timeMs = -1L, text = "Sans temps"),
            LyricsLine(timeMs = 65_250L, text = "Dernière ligne"),
            LyricsLine(timeMs = 70_000L, text = "   ")
        )

        val lrc = LyricsRepository.formaterLrc(lignes)

        assertEquals(
            "[00:02.00] Première ligne\nSans temps\n[01:05.25] Dernière ligne",
            lrc
        )
        val relu = LyricsRepository.analyser(lrc, LyricsUiState.Source.MANUELLE) as LyricsUiState.Disponible
        assertTrue(relu.synchronisees)
        assertEquals(listOf("Sans temps", "Première ligne", "Dernière ligne"), relu.lignes.map { it.text })
    }

    @Test
    fun formaterTempsLrcArronditALaCentisecondeInferieure() {
        assertEquals("00:00.00", LyricsRepository.formaterTempsLrc(0L))
        assertEquals("00:02.99", LyricsRepository.formaterTempsLrc(2_999L))
        assertEquals("01:05.25", LyricsRepository.formaterTempsLrc(65_250L))
        assertEquals("00:00.00", LyricsRepository.formaterTempsLrc(-500L))
    }
}
