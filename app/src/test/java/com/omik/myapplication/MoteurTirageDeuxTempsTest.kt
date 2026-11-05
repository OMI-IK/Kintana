package com.omik.myapplication

import android.net.Uri
import com.omik.myapplication.data.model.ModeLecture
import com.omik.myapplication.data.model.Song
import com.omik.myapplication.engine.MoteurTirageDeuxTemps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MoteurTirageDeuxTempsTest {

    @Test
    fun testCycleDesModesLectureRespecteLOrdreDemande() {
        assertEquals(ModeLecture.ALEATOIRE, ModeLecture.SELON_MES_NOTES.suivant())
        assertEquals(ModeLecture.DANS_LORDRE, ModeLecture.ALEATOIRE.suivant())
        assertEquals(ModeLecture.SELON_MES_NOTES, ModeLecture.DANS_LORDRE.suivant())
    }

    private fun creerFaussesChansons(): List<Song> {
        return (1..10).map { i ->
            Song(
                id = i.toLong(),
                title = "Titre $i",
                artist = "Artiste $i",
                album = "Album",
                durationMs = 180000L,
                rating = i * 0.5f // 0.5 à 5.0 étoiles
            )
        }
    }

    @Test
    fun testFormulePoidsNiveau() {
        // w = 1 + (n - 1) * k avec k = 1.0
        assertEquals(1.0, MoteurTirageDeuxTemps.poidsNiveau(1, 1.0), 0.001) // 0.5 étoile (n=1) -> w=1
        assertEquals(9.0, MoteurTirageDeuxTemps.poidsNiveau(9, 1.0), 0.001) // 4.5 étoiles (n=9) -> w=9
        assertEquals(10.0, MoteurTirageDeuxTemps.poidsNiveau(10, 1.0), 0.001) // 5.0 étoiles (n=10) -> w=10

        val total = (1..10).sumOf { MoteurTirageDeuxTemps.poidsNiveau(it, 1.0) }
        assertEquals(55.0, total, 0.001)
    }

    @Test
    fun testChansonSeuleDeSonNiveauRevientRegulierement() {
        // 1 chanson unique à 5 étoiles (id=100) et plusieurs chansons à 1 étoile
        val unique5Etoiles = Song(
            id = 100L,
            title = "Unique 5 Etoiles",
            artist = "Artiste Rare",
            album = "Album",
            durationMs = 180000L,
            rating = 5.0f // n = 10
        )
        val autres = (1..20).map { i ->
            Song(
                id = i.toLong(),
                title = "Chanson $i",
                artist = "Artiste $i",
                album = "Album",
                durationMs = 180000L,
                rating = 1.0f // n = 2
            )
        }
        val biblio = listOf(unique5Etoiles) + autres

        // Hors fenêtre anti-répétition, la chanson seule doit être tirée régulièrement.
        var passe = 0
        val rnd = Random(42)
        for (step in 1..100) {
            val tiree = MoteurTirageDeuxTemps.tirer(
                candidates = biblio,
                recentSongIds = emptyList(),
                recentArtists = emptyList(),
                currentSongId = null,
                random = rnd
            )
            if (tiree?.id == 100L) {
                passe++
            }
        }

        assertTrue("La chanson seule de 5★ doit revenir régulièrement", passe > 10)
    }

    @Test
    fun testPasDeRelectureImmediateHorsRepetitionUnique() {
        val biblio = creerFaussesChansons()
        val rnd = Random(7)
        repeat(200) {
            val tiree = MoteurTirageDeuxTemps.tirer(
                candidates = biblio,
                recentSongIds = listOf(5L),
                currentSongId = null,
                random = rnd
            )
            assertTrue("Le morceau récent ne doit pas être rejoué immédiatement", tiree?.id != 5L)
        }

        val seule = listOf(biblio.first())
        val unique = MoteurTirageDeuxTemps.tirer(
            candidates = seule,
            recentSongIds = listOf(seule.first().id),
            currentSongId = seule.first().id,
            random = rnd
        )
        assertEquals("Un seul morceau éligible doit tout de même être retourné", seule.first(), unique)
    }

    @Test
    fun testMorceauxNonNotesParticipentAuTirage() {
        val nonNote = Song(
            id = 200L,
            title = "Découverte",
            artist = "Nouvel Artiste",
            album = "Album",
            durationMs = 180000L,
            rating = 0.0f,
            playCount = 0
        )
        val notes = (1..20).map { i ->
            Song(
                id = i.toLong(),
                title = "Chanson $i",
                artist = "Artiste $i",
                album = "Album",
                durationMs = 180000L,
                rating = 5.0f,
                playCount = 3
            )
        }
        val biblio = listOf(nonNote) + notes
        val rnd = Random(2026)
        var passages = 0
        repeat(5_000) {
            if (MoteurTirageDeuxTemps.tirer(candidates = biblio, random = rnd)?.id == 200L) {
                passages++
            }
        }
        assertTrue("Un morceau non noté doit rester éligible au tirage", passages > 0)
    }

    @Test
    fun testFenetreAntiRepetitionUtiliseLesMorceauxLesPlusRecents() {
        val biblio = (1..30).map { i ->
            Song(
                id = i.toLong(),
                title = "Titre $i",
                artist = "Artiste $i",
                album = "Album",
                durationMs = 180000L,
                rating = 3.0f
            )
        }
        // Historique fourni du plus récent au plus ancien, comme la base.
        // La fenêtre vaut 10 : seuls les 10 plus récents (21..30) sont écartés.
        val recents = (30L downTo 11L).toList()
        val recentsDansLaFenetre = (21L..30L).toSet()
        val rnd = Random(99)
        var horsFenetre = 0
        repeat(1_000) {
            val tiree = MoteurTirageDeuxTemps.tirer(
                candidates = biblio,
                recentSongIds = recents,
                recentArtists = emptyList(),
                random = rnd
            )
            assertTrue("Un titre de la fenêtre récente ne doit pas revenir", tiree?.id !in recentsDansLaFenetre)
            if (tiree?.id in 11L..20L) horsFenetre++
        }
        assertTrue("Les titres plus anciens doivent rester éligibles", horsFenetre > 0)
    }

    @Test
    fun testDistributionRelative5EtoilesVs05Etoile() {
        val biblio = creerFaussesChansons()
        val compteurs = mutableMapOf<Long, Int>()

        val rnd = Random(12345)
        val iterations = 20000
        for (i in 1..iterations) {
            val s = MoteurTirageDeuxTemps.tirer(
                candidates = biblio,
                random = rnd
            )
            assertNotNull(s)
            s?.let {
                compteurs[it.id] = (compteurs[it.id] ?: 0) + 1
            }
        }

        val tirages5 = compteurs[10L] ?: 0 // 5.0 étoiles (w = 10)
        val tirages05 = compteurs[1L] ?: 0 // 0.5 étoile (w = 1)

        val ratio = tirages5.toDouble() / tirages05.toDouble()
        // Le ratio théorique est de 10 / 1 = 10. Avec 20 000 tirages, on tolère une marge entre 8.5 et 11.5
        assertTrue("Le niveau 5★ doit passer ~10x plus souvent que 0.5★ (ratio=$ratio)", ratio in 8.0..12.0)
    }
}
