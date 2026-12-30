package com.omik.myapplication.data.metadata

import java.text.Normalizer
import java.util.Locale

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

    fun key(value: String): String {
        val withoutAccents = Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        return withoutAccents.lowercase(Locale.ROOT)
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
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
        val trimmed = input.trim().replace(Regex("\\s+"), " ")
        if (trimmed.isBlank()) return trimmed
        val target = compactKey(trimmed)
        existingGenres.firstOrNull { it.isNotBlank() && it != "Genre inconnu" && compactKey(it) == target }
            ?.let { return it.trim() }
        canonicalGenres.firstOrNull { compactKey(it) == target }?.let { return it }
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
    fun normalizeArtist(input: String, existingArtists: List<String>): String {
        val cleaned = input.trim().replace(Regex("\\s+"), " ")
        if (cleaned.isBlank()) return cleaned
        val mainPart = cleaned.substringBeforeFeaturingToken()
        val canonicalMain = canonicalArtistName(mainPart, existingArtists)
        val rest = cleaned.substring(mainPart.length).trim()
        if (rest.isBlank()) return canonicalMain
        val isFeat = rest.contains(Regex("(?i)^[.\\s]*(feat\\.?|ft\\.?|featuring)\\b"))
        val separator = if (isFeat) " feat. " else " with "
        val collaborators = rest
            .replace(Regex("(?i)^[.\\s]*(feat\\.?|ft\\.?|featuring|with|avec)\\b"), "")
            .trim()
        val canonicalCollabs = collaborators.split(",").joinToString(", ") { part ->
            part.split(Regex("\\s+(?:&|and)\\s+|\\s*&\\s*")).joinToString(" & ") { segment ->
                canonicalArtistName(segment, existingArtists)
            }.trim()
        }
        return (canonicalMain + separator + canonicalCollabs).trim()
    }

    fun canonicalArtistName(name: String, existingArtists: List<String>): String {
        val trimmed = name.trim().replace(Regex("\\s+"), " ")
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
        val match = Regex("(?i)\\b(feat\\.?|ft\\.?|featuring|with|avec)\\b").find(this)
        return if (match != null) substring(0, match.range.first).trim() else this
    }
}
