package com.omik.myapplication.ui.screens

/** Une annulation d'une seule modification de note, limitée à la durée du snackbar. */
internal data class RatingUndoTicket(
    val token: Long,
    val songId: Long,
    val previousRating: Float,
    val newRating: Float,
    val previousRatingUpdatedAtMs: Long = 0L
)

internal class RatingUndoTracker {
    private var nextToken = 0L
    private var pending: RatingUndoTicket? = null

    fun record(
        songId: Long,
        previousRating: Float,
        newRating: Float,
        previousRatingUpdatedAtMs: Long = 0L
    ): RatingUndoTicket {
        val priorPending = pending?.takeIf { it.songId == songId }
        val ticket = RatingUndoTicket(
            token = ++nextToken,
            songId = songId,
            previousRating = priorPending?.newRating ?: previousRating,
            newRating = newRating,
            previousRatingUpdatedAtMs = previousRatingUpdatedAtMs
        )
        pending = ticket
        return ticket
    }

    /** Renvoie l'état précédent complet seulement si ce ticket est encore le dernier et n'a pas déjà servi. */
    fun consume(ticket: RatingUndoTicket): RatingUndoTicket? {
        if (pending != ticket) return null
        pending = null
        return ticket
    }

    fun discard(ticket: RatingUndoTicket) {
        if (pending == ticket) pending = null
    }
}
