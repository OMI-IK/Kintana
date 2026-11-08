package com.omik.myapplication.engine

import android.content.Context
import com.omik.myapplication.data.db.KintanaDb
import com.omik.myapplication.data.model.ModeLecture
import com.omik.myapplication.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Chef d'orchestre de la lecture et de l'alimentation de la file d'attente.
 */
class OrchestrateurLecture(context: Context) {

    private val appContext = context.applicationContext
    private val db = KintanaDb.getInstance(context)
    val insistance = GestionnaireInsistance(db)
    private val mutex = Mutex()

    /**
     * Choisit la chanson suivante selon le mode sélectionné.
     */
    suspend fun choisirSuivante(
        mode: ModeLecture,
        bibliotheque: List<Song>,
        chansonCourante: Song?,
        fileEnCours: List<Song> = emptyList(),
        k: Double = MoteurTirageDeuxTemps.K_PAR_DEFAUT,
        antiRepetition: Boolean = true,
        decouvertePrioritaire: Boolean = true,
        diagnosticBibliotheque: List<Song> = bibliotheque,
        fileActive: Boolean = fileEnCours.isNotEmpty()
    ): Song? = mutex.withLock {
        withContext(Dispatchers.Default) {
            if (bibliotheque.isEmpty()) return@withContext null

            when (mode) {
                ModeLecture.DANS_LORDRE -> {
                    val base = fileEnCours.ifEmpty { bibliotheque }
                    val index = if (chansonCourante != null) {
                        base.indexOfFirst { it.id == chansonCourante.id }
                    } else -1
                    if (base.isEmpty()) return@withContext null
                    val nextIndex = if (index < 0) 0 else (index + 1) % base.size
                    base[nextIndex]
                }

                ModeLecture.ALEATOIRE -> {
                    val recents = db.getRecentSongIds(MoteurTirageDeuxTemps.HISTORIQUE_MAX)
                    val exclusions = recents.toSet() + listOfNotNull(chansonCourante?.id)
                    val pool = bibliotheque.filter { it.id !in exclusions }
                    val base = if (pool.isNotEmpty()) pool else bibliotheque.filter { it.id != chansonCourante?.id }
                    if (base.isNotEmpty()) base.random() else bibliotheque.random()
                }

                ModeLecture.SELON_MES_NOTES -> choisirSelonMesNotes(
                    bibliotheque = bibliotheque,
                    chansonCourante = chansonCourante,
                    k = k,
                    antiRepetition = antiRepetition,
                    decouvertePrioritaire = decouvertePrioritaire,
                    diagnosticBibliotheque = diagnosticBibliotheque,
                    fileActive = fileActive
                )
            }
        }
    }

    private suspend fun choisirSelonMesNotes(
        bibliotheque: List<Song>,
        chansonCourante: Song?,
        k: Double,
        antiRepetition: Boolean,
        decouvertePrioritaire: Boolean,
        diagnosticBibliotheque: List<Song>,
        fileActive: Boolean
    ): Song? {
        val recentIds = if (antiRepetition) {
            db.getRecentSongIds(MoteurTirageDeuxTemps.HISTORIQUE_MAX)
        } else emptyList()
        val recentArtists = if (antiRepetition) {
            db.getRecentArtists(MoteurTirageDeuxTemps.FENETRE_ARTISTE)
        } else emptyList()
        val insistants = insistance.obtenirIdsInsistants()

        return MoteurTirageDeuxTemps.tirer(
            candidates = bibliotheque,
            recentSongIds = recentIds,
            recentArtists = recentArtists,
            currentSongId = chansonCourante?.id,
            k = k,
            insistants = insistants,
            antiRepetition = antiRepetition,
            decouvertePrioritaire = decouvertePrioritaire,
            diagnosticLibrary = diagnosticBibliotheque,
            activeQueue = fileActive,
            onDiagnostic = { diagnostic -> ShuffleDiagnosticLogger.record(appContext, diagnostic) }
        )
    }

    /**
     * Appelé à 50 % d'écoute pour comptabiliser l'écoute en base.
     */
    suspend fun enregistrerEcoute50Pourcent(song: Song) {
        db.recordPlay(song.id)
    }

    /**
     * Appelé en fin de lecture du morceau pour évaluer l'insistance et
     * l'historique anti-répétition.
     */
    suspend fun finaliserMorceau(song: Song) {
        if (!song.isRated) {
            insistance.evaluerFinEcoute(song.id)
        }
        db.ajouterHistorique(song.id, song.artist)
    }
}
