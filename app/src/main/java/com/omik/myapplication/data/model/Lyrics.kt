package com.omik.myapplication.data.model

/** Une ligne de paroles, éventuellement synchronisée sur la lecture. */
data class LyricsLine(
    val timeMs: Long,
    val text: String
)

/** État d'affichage de l'onglet Paroles. */
sealed interface LyricsUiState {
    data object Chargement : LyricsUiState
    data object Vide : LyricsUiState
    data class Disponible(
        val lignes: List<LyricsLine>,
        val synchronisees: Boolean,
        val source: Source = Source.MANUELLE
    ) : LyricsUiState

    enum class Source { FICHIER, MANUELLE, EN_LIGNE }
}
