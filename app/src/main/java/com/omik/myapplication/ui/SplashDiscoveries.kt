package com.omik.myapplication.ui

import com.omik.myapplication.data.model.Song
import java.util.Locale

/** Sélectionne jusqu'à quatre albums récents de la bibliothèque locale. */
fun selectSplashDiscoveries(songs: List<Song>, limit: Int = 4): List<Song> {
    if (limit <= 0) return emptyList()

    return songs.asSequence()
        .sortedWith(compareByDescending<Song> { it.dateAddedMs }.thenByDescending { it.id })
        .distinctBy { song ->
            val album = song.album.trim().lowercase(Locale.ROOT)
            val artist = song.artist.trim().lowercase(Locale.ROOT)
            if (album.isBlank() || album == "album inconnu") {
                "track:${song.id}"
            } else {
                "$album|$artist"
            }
        }
        .take(limit)
        .toList()
}
