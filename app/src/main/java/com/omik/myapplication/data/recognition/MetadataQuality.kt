package com.omik.myapplication.data.recognition

import java.io.File
import java.text.Normalizer
import java.util.Locale

/** Détection heuristique; un résultat en ligne doit toujours être confirmé par l'utilisateur. */
object MetadataQuality {
    data class Missing(
        val title: Boolean,
        val artist: Boolean,
        val album: Boolean,
        val genre: Boolean = false
    ) {
        val any: Boolean get() = title || artist || album || genre
        /** Champs qui déclenchent une identification complète (le genre seul est complété en ligne). */
        val anyCore: Boolean get() = title || artist || album
    }

    fun inspect(
        title: String,
        artist: String,
        album: String,
        path: String?,
        genre: String? = null
    ): Missing {
        val fileStem = path?.takeIf { it.isNotBlank() }?.let { File(it).nameWithoutExtension }
        val artistMissing = generic(artist) || sameAsFilename(artist, fileStem)
        val albumMissing = generic(album) || sameAsFilename(album, fileStem)
        // Un titre égal au nom de fichier peut être légitime : ne le considérer incomplet
        // que si au moins un autre champ est déjà générique.
        val titleMissing = generic(title) ||
            ((artistMissing || albumMissing) && sameAsFilename(title, fileStem))
        val genreMissing = genre != null && (generic(genre) || normaliser(genre) == "genreinconnu")
        return Missing(titleMissing, artistMissing, albumMissing, genreMissing)
    }

    private fun generic(value: String): Boolean = normaliser(value) in GENERIC

    private fun sameAsFilename(value: String, fileStem: String?): Boolean {
        val filename = fileStem?.let(::normaliser).orEmpty()
        return filename.isNotEmpty() && normaliser(value) == filename
    }

    private fun normaliser(value: String): String = Normalizer
        .normalize(value.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .filter { it.isLetterOrDigit() && Character.getType(it) != Character.NON_SPACING_MARK.toInt() }

    private val GENERIC = setOf(
        "", "unknown", "unknownartist", "unknownalbum", "unknowntitle", "unknowntrack",
        "artistunknown", "albumunknown", "titleunknown", "inconnu", "artisteinconnu",
        "albuminconnu", "titrenconnu", "titreinconnu", "pisteinconnue", "sansartiste",
        "sansalbum", "na"
    )
}
