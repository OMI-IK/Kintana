package com.omik.myapplication.data.model

import android.net.Uri
import com.omik.myapplication.data.metadata.ReleaseType

/**
 * Modèle de données représentant une chanson locale.
 *
 * @param id Identifiant unique MediaStore
 * @param title Titre du morceau (peut être surchargé localement)
 * @param artist Artiste
 * @param album Album
 * @param genre Genre musical
 * @param durationMs Durée en millisecondes
 * @param contentUri Uri MediaStore
 * @param albumArtUri Uri de la pochette affichée
 * @param coverPath Chemin de la pochette personnalisée stockée par KINTANA
 * @param path Chemin du fichier (utile pour retrouver un fichier .lrc voisin)
 * @param rating Note de 0.0 (non notée) ou 0.5 à 5.0
 * @param playCount Nombre d'écoutes complètes ou > 50%
 * @param lastPlayed Timestamp de la dernière écoute
 */
data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String = "Genre inconnu",
    /** Single ou Album, indépendant du nom d'album : un single peut appartenir à un album. */
    val releaseType: ReleaseType? = null,
    val durationMs: Long,
    val contentUri: Uri? = null,
    val albumArtUri: Uri? = null,
    val coverPath: String? = null,
    val path: String? = null,
    val rating: Float = 0.0f,
    val playCount: Int = 0,
    val lastPlayed: Long = 0L,
    val contentClassification: ContentClassification? = null,
    val dateAddedMs: Long = 0L,
    val titleManuallyEdited: Boolean = false,
    val artistManuallyEdited: Boolean = false,
    val ratingUpdatedAtMs: Long = 0L
) {
    /** Demi-étoiles : 0 = non noté, 1 à 10 pour 0.5 à 5.0 */
    val demiEtoiles: Int
        get() = (rating * 2).toInt().coerceIn(0, 10)

    val isRated: Boolean
        get() = rating > 0.0f

    val isNew: Boolean
        get() = playCount == 0 && !isRated

    val durationLabel: String
        get() {
            val total = (durationMs / 1000).coerceAtLeast(0)
            return "%d:%02d".format(total / 60, total % 60)
        }
}

const val HALF_STAR_REVIEW_DELAY_MS = 31L * 24L * 60L * 60L * 1_000L

fun Song.isHalfStarReviewDue(nowMs: Long): Boolean =
    rating == 0.5f &&
        ratingUpdatedAtMs > 0L &&
        nowMs >= ratingUpdatedAtMs &&
        nowMs - ratingUpdatedAtMs >= HALF_STAR_REVIEW_DELAY_MS
