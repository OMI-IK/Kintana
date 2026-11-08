package com.omik.myapplication.data.metadata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioFileRenamerTest {
    @Test
    fun preservesTheOriginalExtension() {
        assertEquals("Nouveau titre.mp3", AudioFileRenamer.desiredDisplayName("Nouveau titre", "ancien.mp3"))
    }

    @Test
    fun doesNotDuplicateAnExtensionIncludedInTheTitle() {
        assertEquals("Nouveau titre.mp3", AudioFileRenamer.desiredDisplayName("Nouveau titre.mp3", "ancien.mp3"))
    }

    @Test
    fun sanitizesPathSeparatorsAndControlCharacters() {
        assertEquals("Titre - Partie.mp3", AudioFileRenamer.desiredDisplayName("Titre / Partie", "ancien.mp3"))
    }

    @Test
    fun rejectsAnEmptyOrUnsafeTitle() {
        assertNull(AudioFileRenamer.desiredDisplayName(" /:*? ", "ancien.mp3"))
    }
}
