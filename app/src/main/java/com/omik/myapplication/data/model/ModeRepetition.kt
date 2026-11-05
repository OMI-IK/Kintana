package com.omik.myapplication.data.model

/**
 * Modes de répétition proposés par le lecteur.
 */
enum class ModeRepetition(val label: String) {
    DESACTIVEE("Désactivée"),
    REPETER_MORCEAU("Répéter le morceau"),
    REPETER_FILE("Répéter la file");

    fun suivant(): ModeRepetition = when (this) {
        DESACTIVEE -> REPETER_MORCEAU
        REPETER_MORCEAU -> REPETER_FILE
        REPETER_FILE -> DESACTIVEE
    }
}
