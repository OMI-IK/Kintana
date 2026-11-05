package com.omik.myapplication.data.model

enum class ModeLecture(val label: String) {
    SELON_MES_NOTES("Aléatoire intelligent"),
    ALEATOIRE("Aléatoire simple"),
    DANS_LORDRE("Lecture dans l'ordre");

    fun suivant(): ModeLecture = when (this) {
        SELON_MES_NOTES -> ALEATOIRE
        ALEATOIRE -> DANS_LORDRE
        DANS_LORDRE -> SELON_MES_NOTES
    }
}
