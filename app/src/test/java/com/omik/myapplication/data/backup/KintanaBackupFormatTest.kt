package com.omik.myapplication.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KintanaBackupFormatTest {
    private val valid = KintanaBackupDocument(
        exportedAtEpochMs = 1_800_000_000_000L,
        preferences = BackupPreferences(
            themeMode = "SOMBRE",
            crossfadeActif = true,
            crossfadeDureeSec = 6,
            ponderationNotes = 1.25f,
            antiRepetition = true,
            decouvertePrioritaire = false
        ),
        ratings = listOf(
            BackupRating(
                sourceMediaStoreId = 43L,
                title = "L'été \"test\"",
                artist = "Artiste é",
                album = "Album",
                durationMs = 203_456L,
                rating = 4.5f,
                timestampEpochMs = 1_700_000_000_000L
            )
        )
    )

    @Test
    fun jsonRoundTripPreservesPreferencesAndRatings() {
        val decoded = KintanaBackupFormat.decode(KintanaBackupFormat.encode(valid))
        assertEquals(valid.exportedAtEpochMs, decoded.exportedAtEpochMs)
        assertEquals(valid.preferences, decoded.preferences)
        assertEquals(valid.ratings, decoded.ratings)
    }

    @Test
    fun allAvailableThemesIncludingVinylSurviveBackupRoundTrip() {
        com.omik.myapplication.ui.theme.ThemeMode.entries.forEach { mode ->
            val document = valid.copy(preferences = valid.preferences.copy(themeMode = mode.name))
            val decoded = KintanaBackupFormat.decode(KintanaBackupFormat.encode(document))
            assertEquals(mode.name, decoded.preferences.themeMode)
        }
    }

    @Test
    fun unsupportedVersionIsRejectedBeforeImportCanProceed() {
        val json = KintanaBackupFormat.encode(valid).replace("\"version\":1", "\"version\":99")
        val failure = runCatching { KintanaBackupFormat.decode(json) }.exceptionOrNull()
        assertTrue(failure is InvalidKintanaBackupException)
        assertTrue(failure?.message.orEmpty().contains("non prise en charge"))
    }

    @Test
    fun entireDocumentIsValidatedIncludingEachRating() {
        val json = KintanaBackupFormat.encode(valid).replace("\"rating\":4.5", "\"rating\":4.3")
        assertTrue(runCatching { KintanaBackupFormat.decode(json) }.exceptionOrNull() is InvalidKintanaBackupException)
    }

    @Test
    fun duplicateMediaStoreIdsInOneDocumentAreRejected() {
        val duplicate = valid.copy(ratings = valid.ratings + valid.ratings.single().copy(rating = 3.5f))
        assertTrue(runCatching { KintanaBackupFormat.encode(duplicate) }.exceptionOrNull() is InvalidKintanaBackupException)
    }

    @Test
    fun songIdentityDoesNotUseMediaStoreIdAndRequiresExactMetadataAndDuration() {
        val original = valid.ratings.single()
        val changedMediaId = original.copy(sourceMediaStoreId = 999L)
        val changedDuration = original.copy(durationMs = original.durationMs + 1)
        assertEquals(SongIdentity.from(original), SongIdentity.from(changedMediaId))
        assertFalse(SongIdentity.from(original) == SongIdentity.from(changedDuration))
    }

    @Test
    fun genericMetadataCannotBeUsedAsAnIdentity() {
        val generic = valid.ratings.single().copy(artist = " Artiste   inconnu ")
        assertEquals(null, SongIdentity.from(generic))
    }
}
