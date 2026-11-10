package com.omik.myapplication.ui

/** Textes et compteurs de présentation; ne change ni l'ordre ni le contenu de la file. */
data class QueuePresentation(
    val title: String,
    val detail: String,
    val source: String?,
    val candidateCount: Int,
    val actionLabel: String?
) {
    companion object {
        fun from(
            sourceLabel: String,
            songCount: Int,
            currentIndex: Int,
            weightedDraw: Boolean
        ): QueuePresentation {
            val count = candidateCount(songCount, currentIndex, weightedDraw)
            if (!weightedDraw) {
                return QueuePresentation(
                    title = sourceLabel.ifBlank { "File d'attente" },
                    detail = "$songCount morceau(x) dans la file",
                    source = null,
                    candidateCount = count,
                    actionLabel = null
                )
            }

            val plural = if (count == 1) "candidat" else "candidats"
            return QueuePresentation(
                title = "Candidats du tirage pondéré",
                detail = "$count $plural dans la source · touchez « Choisir » pour en lancer un",
                source = "Source : ${sourceLabel.ifBlank { "File d'attente" }}",
                candidateCount = count,
                actionLabel = "Choisir"
            )
        }

        fun candidateCount(songCount: Int, currentIndex: Int, weightedDraw: Boolean): Int {
            val safeCount = songCount.coerceAtLeast(0)
            if (!weightedDraw || safeCount <= 1) return safeCount
            return if (currentIndex in 0 until safeCount) safeCount - 1 else safeCount
        }
    }
}
