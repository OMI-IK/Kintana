package com.omik.myapplication.ui.screens

import com.omik.myapplication.data.model.LyricsUiState
import com.omik.myapplication.data.settings.LanguagePreference
import com.omik.myapplication.ui.components.computeListBottomPadding
import com.omik.myapplication.ui.i18n.stringsFor
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UxFixesPolicyTest {

    @Test
    fun lyricsBadgeDistinguishesSyncedLrcFromPlainText() {
        val fr = stringsFor(LanguagePreference.FRANCAIS)

        val lrcFile = lyricsBadgeInfo(true, LyricsUiState.Source.FICHIER, fr)
        assertTrue(lrcFile.isSynced)
        assertTrue(lrcFile.label.contains(".LRC"))

        val lrcManual = lyricsBadgeInfo(true, LyricsUiState.Source.MANUELLE, fr)
        assertTrue(lrcManual.isSynced)
        assertTrue(lrcManual.label.contains("LRC"))

        val onlineSynced = lyricsBadgeInfo(true, LyricsUiState.Source.EN_LIGNE, fr)
        assertTrue(onlineSynced.isSynced)
        assertTrue(onlineSynced.label.contains("LRCLIB"))

        val txtFile = lyricsBadgeInfo(false, LyricsUiState.Source.FICHIER, fr)
        assertFalse(txtFile.isSynced)
        assertTrue(txtFile.label.contains(".TXT"))

        val plainManual = lyricsBadgeInfo(false, LyricsUiState.Source.MANUELLE, fr)
        assertFalse(plainManual.isSynced)
        assertEquals(fr.lyricsPlainManual, plainManual.label)

        val onlinePlain = lyricsBadgeInfo(false, LyricsUiState.Source.EN_LIGNE, fr)
        assertFalse(onlinePlain.isSynced)
        assertTrue(onlinePlain.label.contains("LRCLIB"))
    }

    @Test
    fun bottomPaddingCombinesDynamicChromeAndExtraClearance() {
        assertEquals(16.dp, computeListBottomPadding(0.dp, 16.dp))
        assertEquals(156.dp, computeListBottomPadding(140.dp, 16.dp))
        assertEquals(224.dp, computeListBottomPadding(140.dp, 84.dp))
        assertEquals(16.dp, computeListBottomPadding((-12).dp, 16.dp))
    }
}
