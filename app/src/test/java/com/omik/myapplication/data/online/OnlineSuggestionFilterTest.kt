package com.omik.myapplication.data.online

import org.junit.Assert.assertEquals
import org.junit.Test

class OnlineSuggestionFilterTest {
    @Test fun excludesLocalTracksAndDuplicates() {
        val local = setOf(OnlineSuggestion.normalize("Déjà Là") + "|" + OnlineSuggestion.normalize("Artiste"))
        val suggestions = listOf(
            OnlineSuggestion("Déjà Là", "Artiste", sourceLabel = "iTunes"),
            OnlineSuggestion("Nouveau", "Auteur", previewUrl = "https://example.com/p.m4a", sourceLabel = "iTunes"),
            OnlineSuggestion("Nouveau", "Auteur", previewUrl = "https://example.com/p.mp3", sourceLabel = "Deezer"),
            OnlineSuggestion("Autre", "Chanteur", sourceLabel = "Deezer")
        )

        val filtered = OnlineSuggestionFilter.filter(suggestions, local)
        assertEquals(listOf("Nouveau", "Autre"), filtered.map { it.title })
    }
}
