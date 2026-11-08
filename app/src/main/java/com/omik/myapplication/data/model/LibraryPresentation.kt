package com.omik.myapplication.data.model

/** Tri local des bibliothèques de médias. La date la plus récente est affichée en premier. */
enum class MediaSortOrder {
    DATE_RECENTE,
    NOM_A_Z,
    NOM_Z_A;

    companion object {
        fun fromStored(value: String?): MediaSortOrder = entries.firstOrNull { it.name == value } ?: DATE_RECENTE
    }
}

enum class MediaViewMode {
    LISTE,
    GRILLE;

    companion object {
        fun fromStored(value: String?): MediaViewMode = entries.firstOrNull { it.name == value } ?: LISTE
    }
}

fun <T> sortMedia(
    items: List<T>,
    order: MediaSortOrder,
    title: (T) -> String,
    dateAddedMs: (T) -> Long
): List<T> = when (order) {
    MediaSortOrder.DATE_RECENTE -> items.sortedByDescending(dateAddedMs)
    MediaSortOrder.NOM_A_Z -> items.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, title))
    MediaSortOrder.NOM_Z_A -> items.sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER, title))
}

fun sortSongs(songs: List<Song>, order: MediaSortOrder): List<Song> =
    sortMedia(songs, order, Song::title, Song::dateAddedMs)

fun sortVideos(videos: List<Video>, order: MediaSortOrder): List<Video> =
    sortMedia(videos, order, Video::title, Video::dateAddedMs)
