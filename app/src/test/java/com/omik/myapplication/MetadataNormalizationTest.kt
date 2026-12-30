package com.omik.myapplication

import com.omik.myapplication.data.metadata.MetadataNormalization
import com.omik.myapplication.data.recognition.LlmProvider
import com.omik.myapplication.data.recognition.LlmRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataNormalizationTest {

    @Test
    fun genreVariantsCollapseToOneCanonicalForm() {
        val existing = listOf("Afropop")
        assertEquals("Afropop", MetadataNormalization.normalizeGenre("afropop", existing))
        assertEquals("Afropop", MetadataNormalization.normalizeGenre("AFROPOP", existing))
        assertEquals("Afropop", MetadataNormalization.normalizeGenre("Afro pop", existing))
        // Une saisie partielle n'est pas devinée : la suggestion « Pop » est proposée pendant la frappe.
        assertEquals("Po", MetadataNormalization.normalizeGenre("Po", listOf("Pop")))
    }

    @Test
    fun genreSuggestionsAppearWhileTyping() {
        assertTrue(MetadataNormalization.genreSuggestions("Afro", emptyList()).contains("Afropop"))
        assertTrue(MetadataNormalization.genreSuggestions("Po", emptyList()).contains("Pop"))
    }

    @Test
    fun artistCaseVariantsCollapseToMostFrequentForm() {
        val existing = listOf("YARRIS", "Yarris", "Yarris", "yarris")
        assertEquals("Yarris", MetadataNormalization.normalizeArtist("yaRRis", existing))
    }

    @Test
    fun featuringVariantsBecomeSingleConvention() {
        val existing = listOf("Artiste A", "Artiste B")
        assertEquals("Artiste A feat. Artiste B", MetadataNormalization.normalizeArtist("Artiste A FEAT Artiste B", existing))
        assertEquals("Artiste A feat. Artiste B", MetadataNormalization.normalizeArtist("Artiste A ft Artiste B", existing))
        assertEquals("Artiste A with Artiste B", MetadataNormalization.normalizeArtist("Artiste A Avec Artiste B", existing))
        // Le « & » d'un nom de groupe est conservé.
        assertEquals("Simon & Garfunkel", MetadataNormalization.normalizeArtist("Simon & Garfunkel", listOf("Simon & Garfunkel")))
    }

    @Test
    fun llmProviderDetectedFromKeyPrefix() {
        assertEquals(LlmProvider.OPENROUTER, LlmRouter.detectProvider("sk-or-v1-abc"))
        assertEquals(LlmProvider.GROQ, LlmRouter.detectProvider("gsk_abc"))
        assertEquals(LlmProvider.ANTHROPIC, LlmRouter.detectProvider("sk-ant-api03-abc"))
        assertEquals(LlmProvider.GOOGLE, LlmRouter.detectProvider("AIzaSyabc"))
        assertEquals(LlmProvider.OPENAI, LlmRouter.detectProvider("sk-proj-abc"))
        assertEquals(null, LlmRouter.detectProvider("bonjour"))
    }

    @Test
    fun llmMetadataFieldsParsedIncludingReleaseType() {
        val fields = LlmRouter.parseMetadataFields(
            """{"title":"X","artist":"Y","album":"Z","genre":"Pop","releaseType":"single","confidence":"sur"}"""
        )
        assertEquals("single", fields["releaseType"])
        assertEquals("X", fields["title"])
    }
}
