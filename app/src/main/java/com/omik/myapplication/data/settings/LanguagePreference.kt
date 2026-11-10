package com.omik.myapplication.data.settings

/**
 * Langue choisie dans l'interface de préférence.
 *
 * Cette valeur est actuellement stockée pour préparer l'internationalisation ;
 * elle ne change pas encore les textes codés en dur de l'application.
 */
enum class LanguagePreference(val label: String) {
    FRANCAIS("Français"),
    ENGLISH("English"),
    MALAGASY("Malagasy"),
    SYSTEME("Système / Automatique");

    companion object {
        fun fromStored(value: String?): LanguagePreference =
            entries.firstOrNull { it.name == value } ?: FRANCAIS
    }
}
