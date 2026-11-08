package com.omik.myapplication.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryPresentationTest {
    private data class Entry(val title: String, val added: Long)
    private val entries = listOf(Entry("zeta", 10), Entry("Alpha", 30), Entry("beta", 20))

    @Test fun recentFirstUsesNewestTimestamp() {
        assertEquals(listOf("Alpha", "beta", "zeta"), sortMedia(entries, MediaSortOrder.DATE_RECENTE, Entry::title, Entry::added).map { it.title })
    }

    @Test fun alphabeticalSortingIgnoresCaseAndSupportsBothDirections() {
        assertEquals(listOf("Alpha", "beta", "zeta"), sortMedia(entries, MediaSortOrder.NOM_A_Z, Entry::title, Entry::added).map { it.title })
        assertEquals(listOf("zeta", "beta", "Alpha"), sortMedia(entries, MediaSortOrder.NOM_Z_A, Entry::title, Entry::added).map { it.title })
    }

    @Test fun unknownStoredOptionsFallBackToRecentList() {
        assertEquals(MediaSortOrder.DATE_RECENTE, MediaSortOrder.fromStored("unknown"))
        assertEquals(MediaViewMode.LISTE, MediaViewMode.fromStored("unknown"))
    }
}
