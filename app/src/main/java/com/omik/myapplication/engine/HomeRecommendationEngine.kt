package com.omik.myapplication.engine

import com.omik.myapplication.data.model.ContentClassification
import com.omik.myapplication.data.model.ContentType
import com.omik.myapplication.data.model.Playlist
import com.omik.myapplication.data.model.Song
import kotlin.math.exp
import kotlin.math.ln

/** Une section de mix auto-générée localement pour l'écran Accueil. */
data class HomeMix(
    val id: String,
    val title: String,
    val subtitle: String,
    val songs: List<Song>,
    val accentKind: HomeMixAccent = HomeMixAccent.GOLD,
    /** Artiste ou genre qui identifie le mix, indépendamment de l'ordre des morceaux. */
    val displaySubject: String? = null,
)

enum class HomeMixAccent { GOLD, TURQUOISE }

enum class HomeGreeting { MORNING, AFTERNOON, EVENING, NIGHT }

/** Raccourci compact affiché dans la grille 2×3 du haut de l'Accueil. */
data class HomeQuickPick(
    val id: String,
    val title: String,
    val subtitle: String,
    val coverSong: Song?,
    val songs: List<Song>,
    val queueLabel: String,
)

/** Contenu complet de l'écran Accueil, calculé de façon déterministe et hors ligne. */
data class HomeFeed(
    val greeting: HomeGreeting,
    val quickPicks: List<HomeQuickPick> = emptyList(),
    val forYou: List<Song> = emptyList(),
    /** Titres notés 4★ et plus, affichés par le filtre « Favoris ». */
    val favorites: List<Song> = emptyList(),
    val mixes: List<HomeMix> = emptyList(),
    val discover: List<Song> = emptyList(),
    val recentlyAdded: List<Song> = emptyList(),
) {
    val isEmpty: Boolean
        get() = quickPicks.isEmpty() && forYou.isEmpty() && favorites.isEmpty() && mixes.isEmpty() &&
            discover.isEmpty() && recentlyAdded.isEmpty()
}

/**
 * Moteur de recommandations 100 % local pour l'écran Accueil.
 *
 * Combine :
 * - affinité artiste / genre pondérée par les notes et écoutes de l'utilisateur ;
 * - décroissance temporelle sur la dernière écoute (favorise le retour sans ressasser) ;
 * - diversité d'artistes dans chaque carrousel ;
 * - exclusion stricte des Podcasts, Classique, Instrumentaux et catégories personnalisées ;
 * - salutation et sélection légèrement adaptées au moment de la journée.
 */
object HomeRecommendationEngine {
    private const val DAY_MS = 86_400_000.0
    private const val MAX_QUICK_PICKS = 6
    private const val MAX_CAROUSEL = 12
    private const val MIN_MIX_SIZE = 3
    private const val MAX_MIXES = 5

    fun greetingForHour(hourOfDay: Int): HomeGreeting = when (hourOfDay.coerceIn(0, 23)) {
        in 5..11 -> HomeGreeting.MORNING
        in 12..17 -> HomeGreeting.AFTERNOON
        in 18..22 -> HomeGreeting.EVENING
        else -> HomeGreeting.NIGHT
    }

    fun build(
        songs: List<Song>,
        playlists: List<Playlist> = emptyList(),
        recentSongIds: List<Long> = emptyList(),
        nowMs: Long = System.currentTimeMillis(),
        hourOfDay: Int = 12,
    ): HomeFeed {
        val eligible = songs.filter { song -> !isExcludedFromGeneralHome(song.contentClassification) }
        if (eligible.isEmpty()) return HomeFeed(greeting = greetingForHour(hourOfDay))

        val byId = eligible.associateBy { it.id }
        val artistAffinity = buildAffinityMap(eligible) { normalizedArtist(it) }
        val genreAffinity = buildAffinityMap(eligible) { normalizedGenre(it) }

        val recentOrder = recentSongIds.mapNotNull { byId[it] }.distinctBy { it.id }
        val recentlyPlayed = recentOrder.ifEmpty {
            eligible.filter { it.lastPlayed > 0L }.sortedByDescending { it.lastPlayed }.take(12)
        }

        // 1. Score intelligent "Pour vous" (notes + habitudes + affinité + récence mesurée + moment de la journée)
        val nightOrEvening = hourOfDay >= 20 || hourOfDay < 5
        val scoredForYou = eligible
            .map { song ->
                val ratingScore = when {
                    song.rating >= 4.5f -> 4.2
                    song.rating >= 3.5f -> 3.0
                    song.rating >= 2.5f -> 1.8
                    song.rating >= 1.5f -> 0.5
                    song.rating > 0f -> -2.0 // Évite les titres 0,5–1 étoile dans l'accueil.
                    else -> 1.1 // Non notés gardent une chance d'apparaître.
                }
                val playScore = ln(1.0 + song.playCount.coerceAtLeast(0)) * 0.9
                val affinityBonus =
                    (artistAffinity[normalizedArtist(song)] ?: 0.0) * 1.4 +
                        (genreAffinity[normalizedGenre(song)] ?: 0.0) * 0.9
                val recencyAdjustment = if (song.lastPlayed > 0L) {
                    val daysAgo = ((nowMs - song.lastPlayed).coerceAtLeast(0L)) / DAY_MS
                    when {
                        daysAgo < 0.25 -> -1.2 // Évite ce qui vient tout juste de passer.
                        daysAgo in 1.0..14.0 -> 0.9 * exp(-(daysAgo - 1.0) / 14.0)
                        daysAgo > 30.0 && song.rating >= 3.5f -> 1.1 // "Redécouvrir vos coups de cœur"
                        else -> 0.2
                    }
                } else {
                    0.35
                }
                val moodBonus = if (nightOrEvening && song.durationMs >= 240_000L && song.rating >= 3.0f) 0.35 else 0.0
                song to (ratingScore + playScore + affinityBonus + recencyAdjustment + moodBonus)
            }
            .sortedWith(compareByDescending<Pair<Song, Double>> { it.second }.thenByDescending { it.first.rating }.thenBy { it.first.id })
            .map { it.first }

        val forYou = diversifyByArtist(scoredForYou, MAX_CAROUSEL)

        // 2. À découvrir : jamais écoutés ou non notés, triés par affinité artiste/genre + fraîcheur d'ajout
        val discoverCandidates = eligible
            .filter { it.rating == 0f || it.playCount == 0 }
            .sortedWith(
                compareByDescending<Song> {
                    (artistAffinity[normalizedArtist(it)] ?: 0.0) * 1.2 +
                        (genreAffinity[normalizedGenre(it)] ?: 0.0) * 0.8 +
                        if (it.playCount == 0) 0.6 else 0.0
                }.thenByDescending { it.dateAddedMs }.thenBy { it.id }
            )
        val discover = diversifyByArtist(discoverCandidates, MAX_CAROUSEL)

        // 3. Ajoutés récemment
        val recentlyAdded = eligible
            .sortedWith(compareByDescending<Song> { it.dateAddedMs }.thenByDescending { it.id })
            .take(MAX_CAROUSEL)

        // 4. Mixes intelligents par artiste et par genre
        val mixes = buildMixes(eligible, artistAffinity, genreAffinity)

        // 5. Coups de cœur (4★ et plus), partagés par la grille rapide et le filtre « Favoris »
        val favorites = eligible
            .filter { it.rating >= 4.0f }
            .sortedWith(
                compareByDescending<Song> { it.rating }
                    .thenByDescending { it.playCount }
                    .thenBy { it.id }
            )

        // 6. Grille rapide 2×3 : reprise récente, coups de cœur, mixes et découverte
        val quickPicks = buildQuickPicks(
            favorites = favorites,
            forYou = forYou,
            discover = discover,
            recentlyPlayed = recentlyPlayed,
            mixes = mixes,
        )

        return HomeFeed(
            greeting = greetingForHour(hourOfDay),
            quickPicks = quickPicks,
            forYou = forYou,
            favorites = favorites.take(MAX_CAROUSEL),
            mixes = mixes,
            discover = discover,
            recentlyAdded = recentlyAdded,
        )
    }

    private fun buildAffinityMap(songs: List<Song>, keySelector: (Song) -> String?): Map<String, Double> {
        val raw = mutableMapOf<String, MutableList<Double>>()
        songs.forEach { song ->
            val key = keySelector(song) ?: return@forEach
            val signal = when {
                song.rating >= 4.0f -> 1.0
                song.rating >= 3.0f -> 0.55
                song.rating > 0f && song.rating <= 1.0f -> -0.6
                else -> (ln(1.0 + song.playCount.coerceAtLeast(0)) * 0.2).coerceAtMost(0.6)
            }
            raw.getOrPut(key) { mutableListOf() }.add(signal)
        }
        return raw.mapValues { (_, values) ->
            (values.sum() / (values.size + 1.5)).coerceIn(-0.5, 1.0)
        }
    }

    private fun buildMixes(
        eligible: List<Song>,
        artistAffinity: Map<String, Double>,
        genreAffinity: Map<String, Double>,
    ): List<HomeMix> {
        val mixes = mutableListOf<HomeMix>()
        val artistGroups = eligible
            .mapNotNull { song -> normalizedArtist(song)?.let { it to song } }
            .groupBy({ it.first }, { it.second })
            .filter { it.value.size >= MIN_MIX_SIZE }
            .entries
            .sortedByDescending { (key, list) ->
                (artistAffinity[key] ?: 0.0) * 2.0 + ln(1.0 + list.size) * 0.8 +
                    list.count { it.rating >= 3.5f } * 0.35
            }
            .take(3)

        artistGroups.forEachIndexed { index, (artistKey, groupSongs) ->
            val displayArtist = groupSongs.first().artist.trim()
            val ordered = groupSongs.sortedWith(
                compareByDescending<Song> { it.rating }.thenByDescending { it.playCount }.thenBy { it.id }
            )
            mixes += HomeMix(
                id = "mix-artist-$artistKey",
                title = "Mix de $displayArtist",
                subtitle = "${ordered.size} titres",
                songs = ordered,
                accentKind = if (index % 2 == 0) HomeMixAccent.GOLD else HomeMixAccent.TURQUOISE,
                displaySubject = displayArtist,
            )
        }

        val genreGroups = eligible
            .mapNotNull { song -> normalizedGenre(song)?.let { it to song } }
            .groupBy({ it.first }, { it.second })
            .filter { it.value.size >= MIN_MIX_SIZE }
            .entries
            .sortedByDescending { (key, list) ->
                (genreAffinity[key] ?: 0.0) * 2.0 + ln(1.0 + list.size) * 0.7
            }
            .take(MAX_MIXES - mixes.size)

        genreGroups.forEachIndexed { index, (genreKey, groupSongs) ->
            val displayGenre = groupSongs.first().genre.trim()
            val ordered = diversifyByArtist(
                groupSongs.sortedWith(compareByDescending<Song> { it.rating }.thenByDescending { it.playCount }),
                MAX_CAROUSEL,
            )
            mixes += HomeMix(
                id = "mix-genre-$genreKey",
                title = "Mix $displayGenre",
                subtitle = "${groupSongs.size} titres",
                songs = ordered,
                accentKind = if (index % 2 == 0) HomeMixAccent.TURQUOISE else HomeMixAccent.GOLD,
                displaySubject = displayGenre,
            )
        }

        return mixes.take(MAX_MIXES)
    }

    private fun buildQuickPicks(
        favorites: List<Song>,
        forYou: List<Song>,
        discover: List<Song>,
        recentlyPlayed: List<Song>,
        mixes: List<HomeMix>,
    ): List<HomeQuickPick> {
        val picks = mutableListOf<HomeQuickPick>()
        val usedIds = mutableSetOf<String>()

        fun addPick(pick: HomeQuickPick) {
            if (picks.size >= MAX_QUICK_PICKS || pick.songs.isEmpty() || !usedIds.add(pick.id)) return
            picks += pick
        }

        if (favorites.isNotEmpty()) {
            addPick(
                HomeQuickPick(
                    id = "quick-favorites",
                    title = "Coups de cœur",
                    subtitle = "${favorites.size} titres",
                    coverSong = favorites.first(),
                    songs = favorites,
                    queueLabel = "Coups de cœur",
                )
            )
        }
        if (recentlyPlayed.isNotEmpty()) {
            addPick(
                HomeQuickPick(
                    id = "quick-recent",
                    title = "Réécouter",
                    subtitle = "${recentlyPlayed.size} titres",
                    coverSong = recentlyPlayed.first(),
                    songs = recentlyPlayed,
                    queueLabel = "Réécouter",
                )
            )
        }
        mixes.take(2).forEach { mix ->
            addPick(
                HomeQuickPick(
                    id = "quick-${mix.id}",
                    title = mix.title,
                    subtitle = mix.subtitle,
                    coverSong = mix.songs.firstOrNull(),
                    songs = mix.songs,
                    queueLabel = mix.title,
                )
            )
        }
        if (discover.isNotEmpty()) {
            addPick(
                HomeQuickPick(
                    id = "quick-discover",
                    title = "À découvrir",
                    subtitle = "${discover.size} titres",
                    coverSong = discover.first(),
                    songs = discover,
                    queueLabel = "À découvrir",
                )
            )
        }
        forYou.forEach { song ->
            if (picks.size >= MAX_QUICK_PICKS) return@forEach
            addPick(
                HomeQuickPick(
                    id = "quick-song-${song.id}",
                    title = song.title,
                    subtitle = song.artist,
                    coverSong = song,
                    songs = listOf(song) + forYou.filter { it.id != song.id },
                    queueLabel = "Pour vous",
                )
            )
        }
        return picks
    }

    /** Limite les titres consécutifs du même artiste tout en préservant l'ordre de score. */
    private fun diversifyByArtist(candidates: List<Song>, limit: Int): List<Song> {
        if (candidates.size <= 2) return candidates.take(limit)
        val remaining = candidates.toMutableList()
        val result = mutableListOf<Song>()
        while (remaining.isNotEmpty() && result.size < limit) {
            val lastArtist = result.lastOrNull()?.let { normalizedArtist(it) }
            val nextIndex = if (lastArtist == null) 0 else {
                remaining.indexOfFirst { normalizedArtist(it) != lastArtist }.takeIf { it >= 0 } ?: 0
            }
            result += remaining.removeAt(nextIndex)
        }
        return result
    }

    private fun isExcludedFromGeneralHome(classification: ContentClassification?): Boolean {
        classification ?: return false
        return classification.type != ContentType.MUSIC ||
            classification.isClassical ||
            classification.isInstrumental ||
            classification.customCategoryIds.isNotEmpty()
    }

    private fun normalizedArtist(song: Song): String? {
        val raw = song.artist.trim()
        if (raw.isEmpty() || raw.equals("inconnu", true) || raw.equals("unknown", true) || raw.equals("<unknown>", true)) {
            return null
        }
        return raw.lowercase()
    }

    private fun normalizedGenre(song: Song): String? {
        val raw = song.genre.trim()
        if (raw.isEmpty() || raw.equals("genre inconnu", true) || raw.equals("unknown", true) || raw.equals("<unknown>", true)) {
            return null
        }
        return raw.lowercase()
    }
}
