package com.omik.myapplication.engine

import com.omik.myapplication.data.model.Song
import kotlin.math.min
import kotlin.random.Random

/**
 * Tirage pondéré « Selon mes notes ».
 *
 * Règle retenue (naturelle et prévisible) :
 *  - chaque morceau reçoit un poids individuel : 0,5★ = 1 … 5★ = 10 ;
 *  - les morceaux non notés participent aussi, avec un poids de base de 1 ;
 *  - les nouveautés et les morceaux non notés encore en attente de note
 *    reçoivent un petit bonus, sans jamais forcer une répétition ;
 *  - les morceaux déjà entendus récemment sont écartés pendant une fenêtre
 *    anti-répétition, ce qui évite qu'un titre revienne juste après sa lecture ;
 *  - le morceau en cours est toujours exclu (sauf s'il est seul).
 *
 * La pondération s'applique au morceau et non à la catégorie de note : une
 * bibliothèque contenant peu de 4★ ne fait donc plus revenir ces titres en
 * boucle.
 */
object MoteurTirageDeuxTemps {

    const val K_PAR_DEFAUT = 1.0
    const val FENETRE_ARTISTE = 5
    const val HISTORIQUE_MAX = 60

    const val POIDS_NON_NOTE = 1.0
    const val BONUS_NOUVEAUTE = 1.0
    const val BONUS_INSISTANCE = 1.5

    /** Calcule la taille de l'historique anti-répétition H = min(60, taille / 3) */
    fun tailleHistorique(tailleBiblio: Int): Int = min(HISTORIQUE_MAX, tailleBiblio / 3)

    /** Poids d'un niveau de demi-étoiles n (1..10) : w = 1 + (n - 1) * k. */
    fun poidsNiveau(n: Int, k: Double = K_PAR_DEFAUT): Double {
        val borne = n.coerceIn(1, 10)
        return 1.0 + (borne - 1) * k
    }

    /** Poids individuel d'un morceau. */
    fun poidsMorceau(
        song: Song,
        k: Double = K_PAR_DEFAUT,
        insistant: Boolean = false,
        decouvertePrioritaire: Boolean = true
    ): Double {
        val base = if (song.isRated) poidsNiveau(song.demiEtoiles, k) else POIDS_NON_NOTE
        val bonusNouveaute = if (decouvertePrioritaire && song.isNew) BONUS_NOUVEAUTE else 0.0
        val bonusInsistance = if (insistant) BONUS_INSISTANCE else 0.0
        return (base + bonusNouveaute + bonusInsistance).coerceAtLeast(0.1)
    }

    /**
     * Effectue le tirage parmi toutes les chansons éligibles.
     */
    fun tirer(
        candidates: List<Song>,
        recentSongIds: List<Long> = emptyList(),
        recentArtists: List<String> = emptyList(),
        currentSongId: Long? = null,
        k: Double = K_PAR_DEFAUT,
        insistants: Set<Long> = emptySet(),
        antiRepetition: Boolean = true,
        decouvertePrioritaire: Boolean = true,
        random: Random = Random.Default,
        diagnosticLibrary: List<Song> = candidates,
        activeQueue: Boolean = false,
        onDiagnostic: ((ShuffleDrawDiagnostic) -> Unit)? = null
    ): Song? {
        if (candidates.isEmpty()) return null

        var excludedCurrent = ShuffleDiagnosticLogger.zeroRatingCounts()
        var excludedRecentTrack = ShuffleDiagnosticLogger.zeroRatingCounts()
        var excludedRecentArtist = ShuffleDiagnosticLogger.zeroRatingCounts()
        var recentTrackFilterRelaxed = false
        var recentArtistFilterRelaxed = false

        // Tous les morceaux participent, y compris ceux qui ne sont pas notés.
        var pool = if (candidates.size > 1 && currentSongId != null) {
            candidates.filter { it.id != currentSongId }
        } else {
            candidates
        }
        if (pool.isEmpty()) pool = candidates
        excludedCurrent = excludedByRating(candidates, pool)

        if (antiRepetition && pool.size > 1) {
            val fenetre = tailleHistorique(candidates.size)
            // Les historiques sont fournis du plus récent au plus ancien.
            val recents = recentSongIds.distinct().take(fenetre).toSet()
            val sansRecents = pool.filter { it.id !in recents }
            if (sansRecents.isNotEmpty()) {
                excludedRecentTrack = excludedByRating(pool, sansRecents)
                pool = sansRecents
            } else {
                recentTrackFilterRelaxed = true
            }

            val artistesRecents = recentArtists.take(FENETRE_ARTISTE - 1).toSet()
            val sansArtistes = pool.filter { it.artist !in artistesRecents }
            if (sansArtistes.isNotEmpty()) {
                excludedRecentArtist = excludedByRating(pool, sansArtistes)
                pool = sansArtistes
            } else {
                recentArtistFilterRelaxed = true
            }
        }

        fun report(selected: Song, selectedWeight: Double?) {
            val library = diagnosticLibrary.distinctBy { it.id }
            val candidateIds = candidates.mapTo(mutableSetOf()) { it.id }
            val outsideQueue = if (activeQueue) library.filter { it.id !in candidateIds } else emptyList()
            val diagnostic = ShuffleDrawDiagnostic(
                mode = "SELON_MES_NOTES",
                activeQueue = activeQueue,
                weighted = true,
                antiRepetition = antiRepetition,
                libraryByRating = ShuffleDiagnosticLogger.ratingCounts(library),
                activeQueueByRating = if (activeQueue) {
                    ShuffleDiagnosticLogger.ratingCounts(candidates)
                } else {
                    ShuffleDiagnosticLogger.zeroRatingCounts()
                },
                outsideActiveQueueByRating = ShuffleDiagnosticLogger.ratingCounts(outsideQueue),
                candidatePoolByRating = ShuffleDiagnosticLogger.ratingCounts(candidates),
                excludedCurrentByRating = excludedCurrent,
                excludedRecentTrackByRating = excludedRecentTrack,
                excludedRecentArtistByRating = excludedRecentArtist,
                eligibleByRating = ShuffleDiagnosticLogger.ratingCounts(pool),
                selectedRating = ShuffleDiagnosticLogger.ratingBucket(selected),
                selectedWeight = selectedWeight,
                recentTrackFilterRelaxed = recentTrackFilterRelaxed,
                recentArtistFilterRelaxed = recentArtistFilterRelaxed
            )
            runCatching { onDiagnostic?.invoke(diagnostic) }
        }

        val poids = pool.map {
            poidsMorceau(
                song = it,
                k = k,
                insistant = it.id in insistants,
                decouvertePrioritaire = decouvertePrioritaire
            )
        }
        val total = poids.sum()
        if (total <= 0.0) {
            val selected = pool.random(random)
            report(selected, poids.getOrNull(pool.indexOfFirst { it.id == selected.id }))
            return selected
        }

        var seuil = random.nextDouble(total)
        for (i in pool.indices) {
            seuil -= poids[i]
            if (seuil <= 0.0) {
                report(pool[i], poids[i])
                return pool[i]
            }
        }
        return pool.last().also { report(it, poids.last()) }
    }

    private fun excludedByRating(before: List<Song>, after: List<Song>): Map<String, Int> {
        val keptIds = after.mapTo(mutableSetOf()) { it.id }
        return ShuffleDiagnosticLogger.ratingCounts(before.filter { it.id !in keptIds })
    }
}
