package com.omik.myapplication.ui.i18n

import com.omik.myapplication.data.settings.LanguagePreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KintanaStringsTest {

    @Test
    fun resolveExplicitLanguages() {
        assertEquals(ResolvedLanguage.FR, resolveLanguage(LanguagePreference.FRANCAIS, "en"))
        assertEquals(ResolvedLanguage.EN, resolveLanguage(LanguagePreference.ENGLISH, "mg"))
        assertEquals(ResolvedLanguage.MG, resolveLanguage(LanguagePreference.MALAGASY, "fr"))
    }

    @Test
    fun resolveSystemLanguageWithFrenchFallback() {
        assertEquals(ResolvedLanguage.MG, resolveLanguage(LanguagePreference.SYSTEME, "mg"))
        assertEquals(ResolvedLanguage.MG, resolveLanguage(LanguagePreference.SYSTEME, "mg-MG"))
        assertEquals(ResolvedLanguage.EN, resolveLanguage(LanguagePreference.SYSTEME, "en-US"))
        assertEquals(ResolvedLanguage.FR, resolveLanguage(LanguagePreference.SYSTEME, "fr-FR"))
        assertEquals(ResolvedLanguage.FR, resolveLanguage(LanguagePreference.SYSTEME, "de"))
    }

    @Test
    fun frenchAttributionMatchesRequestedTextExactly() {
        val fr = stringsFor(LanguagePreference.FRANCAIS)
        assertEquals(
            "Créé par LAHINIRIKO Odilon Michel — créateur des applications Bazary et KINTANA.",
            fr.aboutCreator
        )
    }

    @Test
    fun malagasyAndEnglishTranslationsProvideCreatorAndNavLabels() {
        val mg = stringsFor(LanguagePreference.MALAGASY)
        assertTrue(mg.aboutCreator.contains("LAHINIRIKO Odilon Michel"))
        assertTrue(mg.aboutCreator.contains("Bazary"))
        assertTrue(mg.aboutCreator.contains("KINTANA"))
        assertEquals("Mozika", mg.navMusic)
        assertEquals("Lahatsary", mg.navVideos)
        assertEquals("Fanamarihako", mg.navRatings)
        assertEquals("Fandrindrana", mg.settingsTitle)

        val en = stringsFor(LanguagePreference.ENGLISH)
        assertTrue(en.aboutCreator.contains("LAHINIRIKO Odilon Michel"))
        assertTrue(en.aboutCreator.contains("Bazary"))
        assertTrue(en.aboutCreator.contains("KINTANA"))
        assertEquals("Music", en.navMusic)
        assertEquals("Videos", en.navVideos)
        assertEquals("My ratings", en.navRatings)
        assertEquals("Settings", en.settingsTitle)
    }
}
