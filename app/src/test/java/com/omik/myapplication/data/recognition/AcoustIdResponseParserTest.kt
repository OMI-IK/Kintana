package com.omik.myapplication.data.recognition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AcoustIdResponseParserTest {
    @Test
    fun parsesRecordingArtistsReleaseGroupAndScore() {
        val json = """
            {
              "status":"ok",
              "results":[{
                "score":0.987,
                "recordings":[{
                  "title":"Lower Your Eyelids",
                  "artists":[{"name":"M83"},{"name":"Guest Artist"}],
                  "releasegroups":[{"id":"12345678-1234-1234-1234-123456789abc","title":"Before the Dawn Heals Us","type":"Album"}]
                }]
              }]
            }
        """.trimIndent()

        val result = AcoustIdResponseParser.parse(json)
        assertTrue(result is AcoustIdLookupResult.Success)
        val suggestion = (result as AcoustIdLookupResult.Success).suggestions.single()
        assertEquals("Lower Your Eyelids", suggestion.title)
        assertEquals("M83, Guest Artist", suggestion.artist)
        assertEquals("Before the Dawn Heals Us", suggestion.releaseGroup)
        assertEquals("Album", suggestion.releaseGroupType)
        assertEquals("12345678-1234-1234-1234-123456789abc", suggestion.releaseGroupMbid)
        assertEquals(0.987, suggestion.score, 0.000001)
    }

    @Test
    fun missingReleaseGroupFieldsBecomeUnknown() {
        val json = """
            {"status":"ok","results":[{"score":0.5,"recordings":[
              {"title":"A Single","artists":[{"name":"Artist"}],"releasegroups":[{"type":"Single"}]},
              {"title":"No group","artists":[]}
            ]}]}
        """.trimIndent()

        val suggestions = (AcoustIdResponseParser.parse(json) as AcoustIdLookupResult.Success).suggestions
        assertEquals(2, suggestions.size)
        assertEquals("Inconnu", suggestions[0].releaseGroup)
        assertEquals("Single", suggestions[0].releaseGroupType)
        assertEquals("Inconnu", suggestions[1].releaseGroup)
        assertEquals("Inconnu", suggestions[1].releaseGroupType)
        assertEquals("Inconnu", suggestions[1].artist)
    }

    @Test
    fun noLinkedRecordingsKeepsMatchWithUnknownMetadata() {
        val result = AcoustIdResponseParser.parse("""{"status":"ok","results":[{"score":1.0}]}""")
        assertTrue(result is AcoustIdLookupResult.Success)
        val suggestion = (result as AcoustIdLookupResult.Success).suggestions.single()
        assertEquals("Inconnu", suggestion.title)
        assertEquals("Inconnu", suggestion.artist)
        assertEquals("Inconnu", suggestion.releaseGroup)
        assertEquals(1.0, suggestion.score, 0.0)
    }

    @Test
    fun serviceErrorIsTypedAndMalformedJsonIsClear() {
        val serviceFailure = AcoustIdResponseParser.parse(
            """{"status":"error","error":{"code":4,"message":"invalid key"}}"""
        ) as AcoustIdLookupResult.Failure
        assertEquals(AcoustIdLookupError.Kind.SERVICE, serviceFailure.error.kind)
        assertTrue(serviceFailure.error.message.contains("invalid key"))

        val malformed = AcoustIdResponseParser.parse("{not-json}") as AcoustIdLookupResult.Failure
        assertEquals(AcoustIdLookupError.Kind.MALFORMED_RESPONSE, malformed.error.kind)
    }

    @Test
    fun successfulEmptyResultsAreNotAnError() {
        val result = AcoustIdResponseParser.parse("""{"status":"ok","results":[]}""")
        assertEquals(AcoustIdLookupResult.Success(emptyList()), result)
    }
}
