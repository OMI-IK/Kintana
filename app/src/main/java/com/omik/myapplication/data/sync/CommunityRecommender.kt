package com.omik.myapplication.data.sync

/** Une note partagée dans `tracks/{trackKey}/communityRatings/{uid}` : jamais d'e-mail ni de paroles. */
data class CommunityRating(
    val userId: String,
    val trackKey: String,
    val rating: Float,
)

/**
 * Recommandations entre utilisateurs, calculées **sur le téléphone** (pas de Cloud Functions/Blaze).
 *
 * Principe item-item par co-occurrence : pour chaque autre utilisateur qui a aimé (≥ 4★)
 * au moins un titre que j'aime aussi, ses autres titres aimés reçoivent un score pondéré
 * par le nombre de titres communs et par sa note. Les titres que j'ai déjà bien notés
 * (≥ 3,5★) sont exclus. Fonction pure, testable sans Android ni réseau.
 */
object CommunityRecommender {

    const val LIKED_THRESHOLD = 4.0f
    const val EXCLUDE_THRESHOLD = 3.5f

    fun recommend(
        myRatings: Map<String, Float>,
        community: List<CommunityRating>,
        myUid: String,
        limit: Int = 10,
    ): List<Pair<String, Float>> {
        if (limit <= 0 || community.isEmpty()) return emptyList()
        val myLiked = myRatings.filterValues { it >= LIKED_THRESHOLD }.keys
        val excluded = myRatings.filterValues { it >= EXCLUDE_THRESHOLD }.keys
        if (myLiked.isEmpty()) return emptyList()

        val byUser = community
            .filter { it.userId != myUid }
            .groupBy({ it.userId }, { it })

        val scores = mutableMapOf<String, Float>()
        for ((_, ratings) in byUser) {
            val overlap = ratings.count { it.rating >= LIKED_THRESHOLD && it.trackKey in myLiked }
            if (overlap == 0) continue
            for (rating in ratings) {
                if (rating.rating < LIKED_THRESHOLD) continue
                if (rating.trackKey in excluded) continue
                scores[rating.trackKey] = (scores[rating.trackKey] ?: 0f) + overlap * rating.rating
            }
        }
        return scores.entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key to it.value }
    }
}
