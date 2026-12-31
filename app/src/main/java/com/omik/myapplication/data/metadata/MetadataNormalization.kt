package com.omik.myapplication.data.metadata

import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Type de sortie d'un morceau, indépendant du nom d'album (un single peut appartenir à un album). */
enum class ReleaseType(val label: String) {
    SINGLE("Single"),
    ALBUM("Album");

    companion object {
        fun fromStorage(value: String?): ReleaseType? = entries.firstOrNull { it.name == value?.uppercase(Locale.ROOT) }
    }
}

/**
 * Normalisation des genres et des artistes.
 *
 * Principe : une seule écriture canonique par identité. La clé de comparaison
 * ignore casse, accents, espaces et ponctuation usuelle, donc « Afro pop »,
 * « AFROPOP » et « afropop » désignent le même genre ; « YARRIS » et « yarris »
 * le même artiste. Les variantes saisies sont ramenées à la forme déjà présente
 * dans la bibliothèque (la plus fréquente), sinon au catalogue canonique.
 */
object MetadataNormalization {

    val canonicalGenres: List<String> = listOf(
        "Afropop", "Afrobeat", "Afrofusion", "Amapiano", "Afrotrap", "Highlife", "Makossa",
        "Benga", "Soukous", "Rumba congolaise", "Zouk", "Kompa", "Kizomba", "Coupé Décalé",
        "Salegy", "Hiragasy", "Tsangambato", "Bekotroka",
        "Pop", "Rock", "Hip-Hop", "Rap", "R&B", "Soul", "Funk", "Disco", "Jazz", "Blues",
        "Classique", "Gospel", "Reggae", "Dancehall", "Shatta", "Drill", "Trap", "Grime",
        "Électro", "House", "Techno", "Ambient", "Lo-fi", "Indie", "Folk", "Country",
        "Metal", "Punk", "Latin", "Reggaeton", "Salsa", "Merengue", "Bachata",
        "Raï", "Chaabi", "Gnawa", "Variété", "Chanson française", "World", "Instrumental",
        "Podcast", "Livre audio"
    )

    // Regex compilées une seule fois : elles étaient auparavant reconstruites à chaque appel de key().
    private val MARKS = Regex("\\p{Mn}+")
    private val NON_ALPHANUMERIC = Regex("[^\\p{L}\\p{N}]+")
    private val WHITESPACE = Regex("\\s+")
    private val FEATURING_TOKEN = Regex("(?i)\\b(feat\\.?|ft\\.?|featuring|with|avec)\\b")
    private val FEATURING_PREFIX = Regex("(?i)^[.\\s]*(feat\\.?|ft\\.?|featuring)\\b")
    private val COLLAB_PREFIX = Regex("(?i)^[.\\s]*(feat\\.?|ft\\.?|featuring|with|avec)\\b")
    private val AMPERSAND_SEPARATOR = Regex("\\s+(?:&|and)\\s+|\\s*&\\s*")

    private const val KEY_CACHE_LIMIT = 10_000
    private val keyCache = ConcurrentHashMap<String, String>()

    private val canonicalGenreByKey: Map<String, String> by lazy {
        val map = HashMap<String, String>()
        for (genre in canonicalGenres) map.putIfAbsent(compactKey(genre), genre)
        map
    }

    fun key(value: String): String {
        keyCache[value]?.let { return it }
        val computed = computeKey(value)
        if (keyCache.size >= KEY_CACHE_LIMIT) keyCache.clear()
        keyCache[value] = computed
        return computed
    }

    private fun computeKey(value: String): String {
        val withoutAccents = Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(MARKS, "")
        return withoutAccents.lowercase(Locale.ROOT)
            .replace(NON_ALPHANUMERIC, " ")
            .trim()
            .replace(WHITESPACE, " ")
    }

    private fun compactKey(value: String): String = key(value).replace(" ", "")

    fun genreSuggestions(input: String, existingGenres: List<String>): List<String> {
        val query = key(input)
        if (query.isBlank()) return emptyList()
        val compactQuery = compactKey(input)
        val candidates = (canonicalGenres + existingGenres).distinctBy { compactKey(it) }
        return candidates.filter { candidate ->
            val candidateKey = key(candidate)
            candidateKey.startsWith(query) ||
                compactKey(candidate).startsWith(compactQuery) ||
                candidateKey.contains(query)
        }.take(6)
    }

    /** Forme canonique d'un genre : bibliothèque d'abord, puis catalogue, sinon saisie nettoyée. */
    fun normalizeGenre(input: String, existingGenres: List<String>): String {
        val trimmed = input.trim().replace(WHITESPACE, " ")
        if (trimmed.isBlank()) return trimmed
        val target = compactKey(trimmed)
        existingGenres.firstOrNull { it.isNotBlank() && it != "Genre inconnu" && compactKey(it) == target }
            ?.let { return it.trim() }
        canonicalGenreByKey[target]?.let { return it }
        return trimmed
    }

    fun artistSuggestions(input: String, existingArtists: List<String>): List<String> {
        val query = key(input.substringBeforeFeaturingToken())
        if (query.isBlank()) return emptyList()
        return existingArtists.distinctBy { key(it) }
            .filter { key(it).startsWith(query) || key(it).contains(query) }
            .take(6)
    }

    /**
     * Normalise un champ artiste complet : chaque identité est ramenée à l'écriture
     * déjà présente dans la bibliothèque, et les collaborations utilisent une seule
     * convention (« feat. » / « with »). Le « & » est conservé tel quel : il fait
     * souvent partie du nom d'un groupe (Simon & Garfunkel…).
     */
    fun normalizeArtist(input: String, existingArtists: List<String>): String =
        normalizeArtistWith(input) { name -> canonicalArtistName(name, existingArtists) }

    private fun normalizeArtistWith(input: String, canonicalize: (String) -> String): String {
        val cleaned = input.trim().replace(WHITESPACE, " ")
        if (cleaned.isBlank()) return cleaned
        val mainPart = cleaned.substringBeforeFeaturingToken()
        val canonicalMain = canonicalize(mainPart)
        val rest = cleaned.substring(mainPart.length).trim()
        if (rest.isBlank()) return canonicalMain
        val isFeat = rest.contains(FEATURING_PREFIX)
        val separator = if (isFeat) " feat. " else " with "
        val collaborators = rest
            .replace(COLLAB_PREFIX, "")
            .trim()
        val canonicalCollabs = collaborators.split(",").joinToString(", ") { part ->
            part.split(AMPERSAND_SEPARATOR).joinToString(" & ") { segment ->
                canonicalize(segment)
            }.trim()
        }
        return (canonicalMain + separator + canonicalCollabs).trim()
    }

    fun canonicalArtistName(name: String, existingArtists: List<String>): String {
        val trimmed = name.trim().replace(WHITESPACE, " ")
        if (trimmed.isBlank()) return trimmed
        val target = key(trimmed)
        val sameIdentity = existingArtists.filter { key(it.substringBeforeFeaturingToken()) == target }
        if (sameIdentity.isNotEmpty()) {
            // Écriture la plus fréquente dans la bibliothèque = forme de référence.
            return sameIdentity.groupingBy { it.trim() }.eachCount().maxByOrNull { it.value }?.key ?: trimmed
        }
        return trimmed
    }

    private fun String.substringBeforeFeaturingToken(): String {
        val match = FEATURING_TOKEN.find(this)
        return if (match != null) substring(0, match.range.first).trim() else this
    }

    /**
     * Index incrémental des artistes pour un scan complet de bibliothèque.
     *
     * Produit exactement le même résultat que [normalizeArtist] appelé successivement
     * avec la liste des artistes déjà normalisés, mais chaque morceau coûte O(1) au
     * lieu de reparcourir toute la liste (O(n²) sur un scan, avec en plus des clés
     * recalculées pour chaque comparaison).
     *
     * La forme de référence reste l'écriture la plus fréquente parmi les morceaux
     * précédents ; à égalité, la première rencontrée gagne, comme avec `maxByOrNull`.
     *
     * Non thread-safe : une instance par scan.
     */
    class ArtistNormalizer {
        private data class WritingStat(var count: Int, val firstSeen: Int)

        private class KeyStat(
            val writings: HashMap<String, WritingStat> = HashMap(),
            var reference: String? = null,
            var referenceCount: Int = 0,
            var referenceFirstSeen: Int = Int.MAX_VALUE
        )

        private val byKey = HashMap<String, KeyStat>()
        private var nextOrder = 0

        /** Normalise un artiste puis l'intègre à l'index pour les morceaux suivants. */
        fun normalize(input: String): String {
            val result = normalizeArtistWith(input, ::canonical)
            record(result)
            return result
        }

        private fun canonical(name: String): String {
            val trimmed = name.trim().replace(WHITESPACE, " ")
            if (trimmed.isBlank()) return trimmed
            return byKey[key(trimmed)]?.reference ?: trimmed
        }

        private fun record(artist: String) {
            val trimmed = artist.trim()
            val identity = key(trimmed.substringBeforeFeaturingToken())
            val keyStat = byKey.getOrPut(identity) { KeyStat() }
            val stat = keyStat.writings[trimmed]
                ?: WritingStat(0, nextOrder++).also { keyStat.writings[trimmed] = it }
            stat.count++
            if (stat.count > keyStat.referenceCount ||
                (stat.count == keyStat.referenceCount && stat.firstSeen < keyStat.referenceFirstSeen)
            ) {
                keyStat.reference = trimmed
                keyStat.referenceCount = stat.count
                keyStat.referenceFirstSeen = stat.firstSeen
            }
        }
    }
}
