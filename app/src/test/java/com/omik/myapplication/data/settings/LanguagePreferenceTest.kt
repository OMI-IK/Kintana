package com.omik.myapplication.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class LanguagePreferenceTest {
    @Test
    fun storedNamesRestoreEachSupportedChoice() {
        LanguagePreference.entries.forEach { expected ->
            assertEquals(expected, LanguagePreference.fromStored(expected.name))
        }
    }

    @Test
    fun missingOrUnknownValueDefaultsToCurrentFrenchInterface() {
        assertEquals(LanguagePreference.FRANCAIS, LanguagePreference.fromStored(null))
        assertEquals(LanguagePreference.FRANCAIS, LanguagePreference.fromStored("unknown"))
    }

    @Test
    fun choicesArePresentedInRequestedOrder() {
        assertEquals(
            listOf("Français", "English", "Malagasy", "Système / Automatique"),
            LanguagePreference.entries.map { it.label }
        )
    }
}
