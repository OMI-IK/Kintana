package com.omik.myapplication.ui

import com.omik.myapplication.data.model.Song
import java.text.Normalizer
import java.util.Locale

/** Textes prêts à afficher; ne remplace jamais les métadonnées enregistrées dans Song ou les fichiers. */
data class SongDisplay(
    val title: String,
    val artist: String,
    val album: String?
) {
    val subtitle: String
        get() = listOfNotNull(artist.takeIf { it.isNotBlank() }, album).joinToString(" · ")
}

fun Song.displayMetadata(): SongDisplay {
    val artisteInconnu = !artistManuallyEdited && artist.estArtisteInconnuPourAffichage()
    val titreInconnu = !titleManuallyEdited && title.estTitreInconnuPourAffichage()
    val titreNettoyePourSeparation = when {
        titleManuallyEdited || titreInconnu -> title
        else -> cleanAutomaticTitle(title)
    }
    val separation = if (!titleManuallyEdited && !artistManuallyEdited && artisteInconnu && !titreInconnu) {
        splitArtistTitle(titreNettoyePourSeparation)
    } else null
    val titreAffiche = when {
        titleManuallyEdited -> title
        titreInconnu -> "Titre inconnu"
        else -> cleanAutomaticTitle(separation?.second ?: title)
    }
    val artisteAffiche = when {
        artistManuallyEdited -> artist
        separation != null -> cleanAutomaticTitle(separation.first)
        artisteInconnu -> "Artiste inconnu"
        else -> cleanAutomaticTitle(artist).ifBlank { "Artiste inconnu" }
    }
    val albumAffiche = album.trim().takeIf {
        it.isNotEmpty() && !it.equals("download", ignoreCase = true) && !it.estSentinelleMetadata()
    }
    return SongDisplay(titreAffiche, artisteAffiche, albumAffiche)
}

private fun String.estArtisteInconnuPourAffichage(): Boolean =
    isBlank() || estSentinelleMetadata() || Regex("(?i)^freefiremichel\\d*$").matches(trim())

private fun String.estTitreInconnuPourAffichage(): Boolean =
    estSentinelleMetadata() || Regex("(?i)^(?:track|piste)\\s*0*\\d{1,3}$").matches(trim())

private fun String.estSentinelleMetadata(): Boolean = normalizedSentinel(this) in DISPLAY_SENTINELS

private fun normalizedSentinel(value: String): String = Normalizer
    .normalize(value.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
    .filter { it.isLetterOrDigit() && Character.getType(it) != Character.NON_SPACING_MARK.toInt() }

fun Song.displayTitle(): String = displayMetadata().title
fun Song.displayArtist(): String = displayMetadata().artist
fun Song.displayAlbum(): String? = displayMetadata().album
fun Song.displaySubtitle(): String = displayMetadata().subtitle

/** Nettoie les marqueurs de fichiers uniquement dans le texte rendu à l’écran. */
internal fun cleanAutomaticTitle(value: String): String {
    var cleaned = value.replace('_', ' ')
    DISPLAY_NOISE.forEach { pattern -> cleaned = pattern.replace(cleaned, " ") }
    return cleaned
        .replace(Regex("\\(\\s*\\)"), " ")
        .replace(Regex("\\[\\s*]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim { it.isWhitespace() || it == '|' || it == '·' || it == '–' || it == '—' || it == '-' }
}

private fun splitArtistTitle(value: String): Pair<String, String>? {
    val separator = Regex("\\s+[-–—]\\s+").find(value) ?: return null
    val artiste = value.substring(0, separator.range.first).trim()
    val titre = value.substring(separator.range.last + 1).trim()
    return if (artiste.isNotEmpty() && titre.isNotEmpty()) artiste to titre else null
}

private val DISPLAY_SENTINELS = setOf(
    "unknown", "unknownartist", "unknownalbum", "unknowntitle", "unknowntrack",
    "artistunknown", "albumunknown", "titleunknown", "inconnu", "artisteinconnu",
    "albuminconnu", "titrenconnu", "titreinconnu", "pisteinconnue", "sansartiste",
    "sansalbum", "na"
)

private val DISPLAY_NOISE = listOf(
    Regex("(?i)\\(\\s*\\d{2,4}\\s*k(?:bps)?\\s*\\)"),
    Regex("(?i)\\b(?:official\\s+(?:music\\s+|lyrics?\\s+)?|(?:music|lyrics?)\\s+)video\\b"),
    Regex("(?i)\\bofficial\\s+(?:lyrics?\\s+)?audio\\b"),
    Regex("(?i)\\[[^\\]]*(?:\\d{3,4}p|4k|hd|hq|\\d+\\s?kbps)[^\\]]*]"),
    Regex("(?i)\\(\\s*(?:\\d{3,4}p|4k|hd|hq|\\d+\\s?kbps)\\s*\\)"),
    Regex("(?i)\\s*\\.(?:mp3|m4a|aac|flac|wav|ogg|opus|wma)\\s*$")
)
