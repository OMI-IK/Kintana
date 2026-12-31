package com.omik.myapplication.data.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class MediaStoreFingerprintTest {
    @Test
    fun fingerprintIsIndependentOfRowOrder() {
        val entrees = listOf(1L to 100L, 2L to 200L, 3L to 300L)
        assertEquals(
            empreinteMediaStore(entrees),
            empreinteMediaStore(entrees.reversed())
        )
    }

    @Test
    fun fingerprintChangesOnAddDeleteOrModification() {
        val base = listOf(1L to 100L, 2L to 200L)
        assertNotEquals(empreinteMediaStore(base), empreinteMediaStore(base + (3L to 300L)))
        assertNotEquals(empreinteMediaStore(base), empreinteMediaStore(listOf(1L to 100L)))
        assertNotEquals(
            empreinteMediaStore(base),
            empreinteMediaStore(listOf(1L to 100L, 2L to 201L))
        )
    }
}
