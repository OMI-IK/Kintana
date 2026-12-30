package com.omik.myapplication.ui

import com.omik.myapplication.data.model.ModeLecture
import com.omik.myapplication.data.model.ModeRepetition

/** Textes et compteurs de présentation de la liste de lecture. */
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
            weightedDraw: Boolean,
            modeLecture: ModeLecture = if (weightedDraw) ModeLecture.SELON_MES_NOTES else ModeLecture.DANS_LORDRE,
            modeRepetition: ModeRepetition = ModeRepetition.DESACTIVEE,
            manualQueue: Boolean = false,
            remainingCount: Int? = null
        ): QueuePresentation {
            val safeSource = sourceLabel.ifBlank { "Bibliothèque" }
            val safeTotal = songCount.coerceAtLeast(0)
            val remaining = (remainingCount ?: computeRemainingCount(
                songCount = safeTotal,
                currentIndex = currentIndex,
                weightedDraw = weightedDraw,
                repeatQueue = modeRepetition == ModeRepetition.REPETER_FILE
            )).coerceIn(0, safeTotal)

            val modeDescription = when {
                manualQueue -> "File personnalisée"
                modeRepetition == ModeRepetition.REPETER_MORCEAU ->
                    "Répéter le morceau à partir de : $safeSource"
                modeRepetition == ModeRepetition.REPETER_FILE ->
                    "Lecture en boucle à partir de : $safeSource"
                modeLecture == ModeLecture.SELON_MES_NOTES ->
                    "Lecture aléatoire intelligente à partir de : $safeSource"
                modeLecture == ModeLecture.ALEATOIRE ->
                    "Lecture aléatoire à partir de : $safeSource"
                else ->
                    "Lecture dans l'ordre à partir de : $safeSource"
            }

            val countText = when {
                safeTotal == 0 -> null
                modeRepetition == ModeRepetition.REPETER_FILE ->
                    "$safeTotal titre(s) · en boucle"
                remaining == 0 ->
                    "Aucun titre restant"
                remaining == 1 ->
                    "Dernier titre de la liste"
                else ->
                    "$remaining titres restants"
            }

            return QueuePresentation(
                title = "Liste de lecture",
                detail = modeDescription,
                source = countText,
                candidateCount = remaining,
                actionLabel = if (weightedDraw) "Choisir" else null
            )
        }

        fun computeRemainingCount(
            songCount: Int,
            currentIndex: Int,
            weightedDraw: Boolean,
            repeatQueue: Boolean = false
        ): Int {
            val safeCount = songCount.coerceAtLeast(0)
            if (safeCount <= 0) return 0
            if (repeatQueue) return safeCount
            if (currentIndex !in 0 until safeCount) return safeCount
            return if (weightedDraw) {
                // Le compteur inclut la chanson en cours : il ne baisse qu'après sa fin.
                safeCount
            } else {
                (safeCount - currentIndex).coerceAtLeast(0)
            }
        }

        fun candidateCount(songCount: Int, currentIndex: Int, weightedDraw: Boolean): Int {
            val safeCount = songCount.coerceAtLeast(0)
            if (!weightedDraw || safeCount <= 1) return safeCount
            return if (currentIndex in 0 until safeCount) safeCount - 1 else safeCount
        }
    }
}
