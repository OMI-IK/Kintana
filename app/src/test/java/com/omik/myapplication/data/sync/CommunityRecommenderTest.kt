package com.omik.myapplication.data.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CommunityRecommenderTest {

    private fun r(user: String, track: String, rating: Float) = CommunityRating(user, track, rating)

    @Test
    fun recommendsCandidatesLikedByUsersSharingTastes() {
        val mine = mapOf("a" to 5f, "b" to 4f, "x" to 5f)
        val community = listOf(
            r("cousin", "a", 5f), r("cousin", "b", 4f), r("cousin", "c", 5f), // 2 titres communs
            r("soeur", "a", 4f), r("soeur", "d", 5f),                          // 1 titre commun
            r("inconnu", "e", 5f),                                            // 0 titre commun : ignoré
        )
        val picks = CommunityRecommender.recommend(mine, community, myUid = "moi")
        assertEquals(listOf("c", "d"), picks.map { it.first })
    }

    @Test
    fun excludesAlreadyWellRatedAndOwnRatings() {
        val mine = mapOf("a" to 5f, "deja" to 4f)
        val community = listOf(
            r("moi", "a", 5f), r("moi", "nouveau", 5f),
            r("cousin", "a", 5f), r("cousin", "deja", 5f), r("cousin", "nouveau", 4f),
        )
        val picks = CommunityRecommender.recommend(mine, community, myUid = "moi")
        assertEquals(listOf("nouveau"), picks.map { it.first })
        assertFalse(picks.any { it.first == "deja" })
    }

    @Test
    fun noLikedTracksNoRecommendation() {
        val picks = CommunityRecommender.recommend(
            mapOf("a" to 2f),
            listOf(r("cousin", "a", 5f), r("cousin", "b", 5f)),
            myUid = "moi"
        )
        assertEquals(emptyList<Pair<String, Float>>(), picks)
    }
}
