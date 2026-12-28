package com.omik.myapplication.data.settings

/**
 * Langue choisie dans l'interface de préférence.
 *
 * Utilisée par `LocalKintanaStrings` pour traduire immédiatement les écrans
 * principaux en français, anglais ou malgache (ou selon la langue du système).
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
