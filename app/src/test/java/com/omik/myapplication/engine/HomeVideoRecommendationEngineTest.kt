package com.omik.myapplication.engine

import com.omik.myapplication.data.video.VideoProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeVideoRecommendationEngineTest {
    @Test
    fun parsesCommonEpisodePatterns() {
        val s1e2 = HomeVideoRecommendationEngine.parseEpisode("All American S01E02")!!
        assertEquals("all american", s1e2.seriesKey)
        assertEquals(1, s1e2.season)
        assertEquals(2, s1e2.episode)

        val ep3 = HomeVideoRecommendationEngine.parseEpisode("VisionQuest Episode 3")!!
        assertEquals("visionquest", ep3.seriesKey)
        assertEquals(1, ep3.season)
        assertEquals(3, ep3.episode)
    }

    @Test
    fun returnsResumeVideosAndNextEpisodeAndUnwatchedSuggestions() {
        val v1 = HomeVideoRecommendationEngine.VideoItemRef(1L, "MySeries S01E01", 600_000L)
        val v2 = HomeVideoRecommendationEngine.VideoItemRef(2L, "MySeries S01E02", 600_000L)
        val v3 = HomeVideoRecommendationEngine.VideoItemRef(3L, "Documentary Unseen", 600_000L)
        val (resume, suggestions) = HomeVideoRecommendationEngine.rank(
            items = listOf(v1, v2, v3),
            resumePositions = listOf(VideoProgress(1L, 120_000L, 1L)),
            recentVideoIds = listOf(1L),
            favoriteVideoIds = emptyList()
        )

        assertEquals(listOf(1L), resume.map { it.videoId })
        assertEquals(VideoSuggestionReason.RESUME, resume.first().reason)

        assertEquals(2L, suggestions.first().videoId)
        assertEquals(VideoSuggestionReason.NEXT_EPISODE, suggestions.first().reason)
        assertTrue(suggestions.any { it.videoId == 3L && it.reason == VideoSuggestionReason.UNWATCHED })
    }
}
