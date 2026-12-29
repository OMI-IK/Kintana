package com.omik.myapplication.engine

import com.omik.myapplication.data.model.Video
import com.omik.myapplication.data.video.VideoProgress
import java.util.Locale

enum class VideoSuggestionReason(val label: String) {
    RESUME("À reprendre"),
    NEXT_EPISODE("Suite"),
    UNWATCHED("Non vue"),
    FAVORITE("Favori"),
    RECENT("À voir")
}

data class HomeVideoSuggestion(
    val video: Video,
    val positionMs: Long = 0L,
    val reason: VideoSuggestionReason
)

/**
 * Sélection locale des vidéos affichées sur l'Accueil :
 * 1. vidéos à reprendre ;
 * 2. suite probable d'une série déjà commencée (même dossier ou préfixe + numéro d'épisode supérieur) ;
 * 3. vidéos pas encore vues ;
 * 4. favoris et vidéos récentes.
 */
object HomeVideoRecommendationEngine {
    private val EPISODE_REGEX = Regex(
        """(?i)(?:s(\d{1,2})\s*e(\d{1,3})|(?:ep|episode|épisode|part|partie|ch|chapitre)\s*[.\-:#]?\s*(\d{1,3}))"""
    )

    data class EpisodeInfo(val seriesKey: String, val season: Int, val episode: Int)

    fun build(
        videos: List<Video>,
        resumePositions: List<VideoProgress>,
        recentVideoIds: List<Long>,
        favoriteVideoIds: List<Long>,
        maxResume: Int = 6,
        maxSuggestions: Int = 8
    ): Pair<List<HomeVideoSuggestion>, List<HomeVideoSuggestion>> {
        if (videos.isEmpty()) return emptyList<HomeVideoSuggestion>() to emptyList()
        val byId = videos.associateBy { it.id }
        val (resumeRefs, suggestionRefs) = rank(
            items = videos.map { VideoItemRef(it.id, it.title, it.durationMs) },
            resumePositions = resumePositions,
            recentVideoIds = recentVideoIds,
            favoriteVideoIds = favoriteVideoIds,
            maxResume = maxResume,
            maxSuggestions = maxSuggestions
        )
        val resume = resumeRefs.mapNotNull { ref ->
            byId[ref.videoId]?.let { HomeVideoSuggestion(it, ref.positionMs, ref.reason) }
        }
        val suggestions = suggestionRefs.mapNotNull { ref ->
            byId[ref.videoId]?.let { HomeVideoSuggestion(it, ref.positionMs, ref.reason) }
        }
        return resume to suggestions
    }

    internal data class VideoItemRef(val id: Long, val title: String, val durationMs: Long)
    internal data class VideoSuggestionRef(
        val videoId: Long,
        val positionMs: Long,
        val reason: VideoSuggestionReason
    )

    internal fun rank(
        items: List<VideoItemRef>,
        resumePositions: List<VideoProgress>,
        recentVideoIds: List<Long>,
        favoriteVideoIds: List<Long>,
        maxResume: Int = 6,
        maxSuggestions: Int = 8
    ): Pair<List<VideoSuggestionRef>, List<VideoSuggestionRef>> {
        if (items.isEmpty()) return emptyList<VideoSuggestionRef>() to emptyList()
        val byId = items.associateBy { it.id }
        val progressById = resumePositions.associateBy { it.videoId }
        val recentSet = recentVideoIds.toSet()
        val favSet = favoriteVideoIds.toSet()

        val resume = resumePositions
            .mapNotNull { p ->
                val v = byId[p.videoId] ?: return@mapNotNull null
                if (p.positionMs > 0L && (v.durationMs <= 0L || p.positionMs < v.durationMs)) {
                    VideoSuggestionRef(v.id, p.positionMs, VideoSuggestionReason.RESUME)
                } else null
            }
            .distinctBy { it.videoId }
            .take(maxResume)

        val resumeIds = resume.map { it.videoId }.toSet()
        val watchedIds = recentSet + resumeIds
        val suggestions = mutableListOf<VideoSuggestionRef>()
        val used = resumeIds.toMutableSet()

        // 1. Suite d'une série déjà commencée
        val episodesByVideo = items.associateWith { parseEpisode(it.title) }
        val startedSeries = watchedIds.mapNotNull { id ->
            val video = byId[id] ?: return@mapNotNull null
            val info = episodesByVideo[video] ?: return@mapNotNull null
            info.seriesKey to info
        }.groupBy({ it.first }, { it.second })

        for ((seriesKey, startedList) in startedSeries) {
            val highestStarted = startedList.maxWithOrNull(compareBy({ it.season }, { it.episode })) ?: continue
            val next = items
                .mapNotNull { v ->
                    val info = episodesByVideo[v] ?: return@mapNotNull null
                    if (info.seriesKey == seriesKey &&
                        v.id !in used &&
                        (info.season > highestStarted.season ||
                            (info.season == highestStarted.season && info.episode > highestStarted.episode))
                    ) v to info else null
                }
                .minWithOrNull(compareBy({ it.second.season }, { it.second.episode }))
                ?.first
            if (next != null && used.add(next.id)) {
                suggestions += VideoSuggestionRef(
                    videoId = next.id,
                    positionMs = progressById[next.id]?.positionMs ?: 0L,
                    reason = VideoSuggestionReason.NEXT_EPISODE
                )
            }
        }

        // 2. Vidéos pas encore vues
        for (video in items) {
            if (suggestions.size >= maxSuggestions) break
            if (video.id !in used && video.id !in watchedIds) {
                used.add(video.id)
                suggestions += VideoSuggestionRef(
                    videoId = video.id,
                    positionMs = 0L,
                    reason = VideoSuggestionReason.UNWATCHED
                )
            }
        }

        // 3. Favoris ou autres vidéos pertinentes si encore de la place
        for (video in items) {
            if (suggestions.size >= maxSuggestions) break
            if (video.id !in used && video.id in favSet) {
                used.add(video.id)
                suggestions += VideoSuggestionRef(
                    videoId = video.id,
                    positionMs = progressById[video.id]?.positionMs ?: 0L,
                    reason = VideoSuggestionReason.FAVORITE
                )
            }
        }
        for (video in items) {
            if (suggestions.size >= maxSuggestions) break
            if (video.id !in used) {
                used.add(video.id)
                suggestions += VideoSuggestionRef(
                    videoId = video.id,
                    positionMs = progressById[video.id]?.positionMs ?: 0L,
                    reason = VideoSuggestionReason.RECENT
                )
            }
        }

        return resume to suggestions.take(maxSuggestions)
    }

    internal fun parseEpisode(title: String): EpisodeInfo? {
        val match = EPISODE_REGEX.find(title) ?: return null
        val season = match.groupValues[1].toIntOrNull() ?: 1
        val episode = match.groupValues[2].toIntOrNull() ?: match.groupValues[3].toIntOrNull() ?: return null
        val prefix = title.substring(0, match.range.first)
            .lowercase(Locale.ROOT)
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()
        if (prefix.length < 2) return null
        return EpisodeInfo(prefix, season, episode)
    }
}
