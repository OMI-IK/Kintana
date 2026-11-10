package com.omik.myapplication.data.settings

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LanguagePreferencePersistenceTest {
    @Test
    fun preferenceSurvivesRecreatingPreferencesStore() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val sharedPreferences = context.getSharedPreferences("kintana_settings", Context.MODE_PRIVATE)
        val previousValue = sharedPreferences.getString("language_preference", null)

        try {
            PreferencesKintana(context).setLanguagePreference(LanguagePreference.MALAGASY)

            val reopenedPreferences = PreferencesKintana(context)
            assertEquals(LanguagePreference.MALAGASY, reopenedPreferences.languagePreference.value)
        } finally {
            sharedPreferences.edit().apply {
                if (previousValue == null) remove("language_preference")
                else putString("language_preference", previousValue)
            }.commit()
        }
    }
}
