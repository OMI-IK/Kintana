package com.omik.myapplication.engine

import com.omik.myapplication.data.model.Song

/** État immuable de la file utile aux opérations de navigation. */
data class QueuePlaybackState(
    val songs: List<Song>,
    val currentIndex: Int
)

/**
 * Opérations déterministes sur la file afin de garder le morceau courant cohérent
 * quand une piste est déplacée, choisie, supprimée ou restaurée.
 */
object QueuePlayback {

    fun nextIndex(size: Int, currentIndex: Int, repeatQueue: Boolean): Int? {
        if (size <= 0 || currentIndex !in 0 until size) return null
        if (currentIndex < size - 1) return currentIndex + 1
        return if (repeatQueue) 0 else null
    }

    fun move(state: QueuePlaybackState, from: Int, to: Int): QueuePlaybackState {
        if (from !in state.songs.indices || to !in state.songs.indices || from == to) return state
        val reordered = state.songs.toMutableList().apply {
            add(to, removeAt(from))
        }
        val current = when {
            state.currentIndex == from -> to
            from < state.currentIndex && to >= state.currentIndex -> state.currentIndex - 1
            from > state.currentIndex && to <= state.currentIndex -> state.currentIndex + 1
            else -> state.currentIndex
        }
        return QueuePlaybackState(reordered, current)
    }

    /** Renvoie null si l'élément est absent ou s'il s'agit du morceau en cours. */
    fun remove(state: QueuePlaybackState, index: Int): QueuePlaybackState? {
        if (index !in state.songs.indices || index == state.currentIndex) return null
        val remaining = state.songs.toMutableList().apply { removeAt(index) }
        val current = if (index < state.currentIndex) state.currentIndex - 1 else state.currentIndex
        return QueuePlaybackState(remaining, current.coerceAtLeast(-1))
    }

    fun restore(state: QueuePlaybackState, song: Song, index: Int): QueuePlaybackState {
        if (state.songs.any { it.id == song.id }) return state
        val insertion = index.coerceIn(0, state.songs.size)
        val restored = state.songs.toMutableList().apply { add(insertion, song) }
        val current = if (state.currentIndex >= 0 && insertion <= state.currentIndex) {
            state.currentIndex + 1
        } else state.currentIndex
        return QueuePlaybackState(restored, current)
    }

    /** Place le titre choisi juste après le titre courant, sans créer de doublon. */
    fun placeNext(
        state: QueuePlaybackState,
        song: Song,
        currentSongId: Long?
    ): QueuePlaybackState {
        val currentIndex = state.songs.indexOfFirst { it.id == currentSongId }
        if (song.id == currentSongId && currentIndex >= 0) {
            return QueuePlaybackState(state.songs, currentIndex)
        }

        val reordered = state.songs.toMutableList()
        val existingIndex = reordered.indexOfFirst { it.id == song.id }
        if (existingIndex >= 0) reordered.removeAt(existingIndex)

        val adjustedCurrent = when {
            currentIndex < 0 -> -1
            existingIndex in 0 until currentIndex -> currentIndex - 1
            else -> currentIndex
        }
        val insertion = (adjustedCurrent + 1).coerceIn(0, reordered.size)
        reordered.add(insertion, song)
        return QueuePlaybackState(reordered, insertion)
    }
}
