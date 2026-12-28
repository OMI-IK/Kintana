package com.omik.myapplication.ui.screens

import com.omik.myapplication.data.model.Song
import com.omik.myapplication.data.settings.LanguagePreference
import com.omik.myapplication.engine.HomeMix
import com.omik.myapplication.engine.HomeQuickPick
import com.omik.myapplication.ui.i18n.stringsFor
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeLocalizationTest {
    private fun song(artist: String = "Alpha") = Song(
        id = 1L,
        title = "A song",
        artist = artist,
        album = "An album",
        genre = "Pop",
        durationMs = 180_000L,
    )

    @Test
    fun localizesGeneratedMixTitlesAndQueueLabels() {
        val song = song()
        val mix = HomeMix(
            id = "mix-artist-alpha",
            title = "Mix de Alpha",
            subtitle = "3 titres",
            songs = listOf(song),
        )
        val pick = HomeQuickPick(
            id = "quick-${mix.id}",
            title = mix.title,
            subtitle = mix.subtitle,
            coverSong = song,
            songs = mix.songs,
            queueLabel = mix.title,
        )
        val strings = stringsFor(LanguagePreference.ENGLISH)

        assertEquals("Artist mix: Alpha", mix.displayTitle(strings))
        assertEquals("Artist mix: Alpha", pick.displayTitle(listOf(mix), strings))
        assertEquals("Artist mix: Alpha", pick.displayQueueLabel(listOf(mix), strings))
    }

    @Test
    fun mixTitleUsesTheStoredDisplaySubjectEvenWhenTheFirstSongDiffers() {
        val song = song(artist = "alpha")
        val mix = HomeMix(
            id = "mix-artist-alpha",
            title = "Mix de Alpha",
            subtitle = "2 titres",
            songs = listOf(song),
            displaySubject = "Alpha",
        )
        val strings = stringsFor(LanguagePreference.ENGLISH)

        assertEquals("Artist mix: Alpha", mix.displayTitle(strings))
    }

    @Test
    fun preservesSongMetadataAndLocalizesGeneralQuickPickLabels() {
        val song = song()
        val pick = HomeQuickPick(
            id = "quick-song-1",
            title = song.title,
            subtitle = song.artist,
            coverSong = song,
            songs = listOf(song),
            queueLabel = "Pour vous",
        )
        val strings = stringsFor(LanguagePreference.MALAGASY)

        assertEquals(song.title, pick.displayTitle(emptyList(), strings))
        assertEquals("For you", pick.displayQueueLabel(emptyList(), stringsFor(LanguagePreference.ENGLISH)))
        assertEquals("Tiana indrindra", HomeQuickPick(
            id = "quick-favorites",
            title = "Coups de cœur",
            subtitle = "1 titres",
            coverSong = song,
            songs = listOf(song),
            queueLabel = "Coups de cœur",
        ).displayTitle(emptyList(), strings))
    }
}
