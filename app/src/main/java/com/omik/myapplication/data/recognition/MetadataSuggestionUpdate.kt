package com.omik.myapplication.data.recognition

/** Only fields that are genuinely missing and not explicitly overridden are eligible for update. */
data class MetadataSuggestionUpdate(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val genre: String? = null
) {
    val hasChanges: Boolean get() = title != null || artist != null || album != null || genre != null

    companion object {
        fun resolve(
            missing: MetadataQuality.Missing,
            suggestion: AcoustIdSuggestion,
            hasExplicitTitle: Boolean,
            hasExplicitArtist: Boolean,
            hasExplicitAlbum: Boolean,
            hasExplicitGenre: Boolean = false
        ): MetadataSuggestionUpdate {
            fun useful(value: String?): String? = value?.trim()
                ?.takeIf { it.isNotEmpty() && !it.equals("Inconnu", ignoreCase = true) }

            return MetadataSuggestionUpdate(
                title = if (missing.title && !hasExplicitTitle) useful(suggestion.title) else null,
                artist = if (missing.artist && !hasExplicitArtist) useful(suggestion.artist) else null,
                album = if (missing.album && !hasExplicitAlbum) useful(suggestion.releaseGroup) else null,
                genre = if (missing.genre && !hasExplicitGenre) useful(suggestion.genre) else null
            )
        }
    }
}
