package com.omik.myapplication.data.recognition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroqAudioParserTest {
    @Test
    fun parseTranscriptJsonExtractsCleanTextAndRejectsBlank() {
        assertEquals(
            "Is this the real life or just fantasy",
            GroqAudioParser.parseTranscriptJson("""{"text":"  Is this the real life or just fantasy  "}""")
        )
        assertNull(GroqAudioParser.parseTranscriptJson("""{"text":"   "}"""))
        assertNull(GroqAudioParser.parseTranscriptJson("""{"other":"value"}"""))
        assertNull(GroqAudioParser.parseTranscriptJson("not json"))
    }

    @Test
    fun isTranscriptUsableFiltersInstrumentalsAndRepetition() {
        assertFalse(GroqAudioParser.isTranscriptUsable(null))
        assertFalse(GroqAudioParser.isTranscriptUsable("oh oh"))
        assertFalse(GroqAudioParser.isTranscriptUsable("la la la la la la la la la la la la la la"))
        assertTrue(GroqAudioParser.isTranscriptUsable("Is this the real life is this just fantasy caught in a landslide"))
    }

    @Test
    fun parseChatGuessJsonHandlesValidAndFencedAndNullResponses() {
        val valid = """
            {
              "choices": [
                {
                  "message": {
                    "content": "{\"title\":\"Bohemian Rhapsody\",\"artist\":\"Queen\",\"album\":\"A Night at the Opera\",\"releaseType\":\"Album\"}"
                  }
                }
              ]
            }
        """.trimIndent()
        val guess = GroqAudioParser.parseChatGuessJson(valid)
        assertNotNull(guess)
        assertEquals("Bohemian Rhapsody", guess?.title)
        assertEquals("Queen", guess?.artist)
        assertEquals("A Night at the Opera", guess?.album)
        assertEquals("Album", guess?.releaseType)

        val fenced = """
            ```json
            {"title":"Billie Jean","artist":"Michael Jackson","album":"unknown","releaseType":null}
            ```
        """.trimIndent()
        val fencedGuess = GroqAudioParser.parseGuessText(fenced)
        assertEquals("Billie Jean", fencedGuess?.title)
        assertEquals("Michael Jackson", fencedGuess?.artist)
        assertNull(fencedGuess?.album)
        assertNull(fencedGuess?.releaseType)

        assertNull(GroqAudioParser.parseGuessText("""{"title":null,"artist":"Queen"}"""))
        assertNull(GroqAudioParser.parseGuessText("""{"title":"Unknown","artist":"Queen"}"""))
        assertNull(GroqAudioParser.parseChatGuessJson("""{"choices":[]}"""))
    }

    @Test
    fun normalizeMimeAndExtensionMapAudioFormats() {
        assertEquals("audio/mpeg", GroqAudioParser.normalizeMime("audio/mpeg; charset=utf-8"))
        assertEquals("audio/wav", GroqAudioParser.normalizeMime("audio/x-wav"))
        assertEquals("audio/m4a", GroqAudioParser.normalizeMime("audio/x-m4a"))
        assertNull(GroqAudioParser.normalizeMime("video/mp4"))
        assertEquals("m4a", GroqAudioParser.fileExtensionForMime("audio/mp4"))
        assertEquals("mp3", GroqAudioParser.fileExtensionForMime("audio/mpeg"))
    }
}
