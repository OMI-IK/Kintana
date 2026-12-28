package com.omik.myapplication.data.model

/**
 * État combiné pour le bouton unique Boucle + Aléatoire de l'écran En cours.
 * Garde [ModeLecture] et [ModeRepetition] intacts dans le moteur de lecture.
 */
enum class PlaybackCycleMode(
    val lecture: ModeLecture,
    val repetition: ModeRepetition,
    val label: String,
) {
    SMART_SHUFFLE(ModeLecture.SELON_MES_NOTES, ModeRepetition.DESACTIVEE, "Aléatoire intelligent"),
    SHUFFLE(ModeLecture.ALEATOIRE, ModeRepetition.DESACTIVEE, "Aléatoire simple"),
    IN_ORDER(ModeLecture.DANS_LORDRE, ModeRepetition.DESACTIVEE, "Dans l’ordre"),
    REPEAT_QUEUE(ModeLecture.DANS_LORDRE, ModeRepetition.REPETER_FILE, "Répéter la file"),
    REPEAT_ONE(ModeLecture.DANS_LORDRE, ModeRepetition.REPETER_MORCEAU, "Répéter le morceau");

    fun next(): PlaybackCycleMode = entries[(ordinal + 1) % entries.size]

    companion object {
        fun from(lecture: ModeLecture, repetition: ModeRepetition): PlaybackCycleMode = when {
            repetition == ModeRepetition.REPETER_MORCEAU -> REPEAT_ONE
            repetition == ModeRepetition.REPETER_FILE -> REPEAT_QUEUE
            lecture == ModeLecture.SELON_MES_NOTES -> SMART_SHUFFLE
            lecture == ModeLecture.ALEATOIRE -> SHUFFLE
            else -> IN_ORDER
        }
    }
}
