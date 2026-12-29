package com.omik.myapplication.engine

import com.omik.myapplication.data.model.ModeLecture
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

    fun usesWeightedDraw(mode: ModeLecture, manualQueue: Boolean, repeatQueue: Boolean): Boolean =
        mode == ModeLecture.SELON_MES_NOTES && !manualQueue && !repeatQueue

    fun nextIndex(size: Int, currentIndex: Int, repeatQueue: Boolean): Int? =
        nextIndex(size, currentIndex, repeatQueue, manualQueue = false)

    fun nextIndex(size: Int, currentIndex: Int, repeatQueue: Boolean, manualQueue: Boolean): Int? {
        if (size <= 0 || currentIndex !in 0 until size) return null
        if (currentIndex < size - 1) return currentIndex + 1
        return if (repeatQueue && !manualQueue) 0 else null
    }

    /**
     * Retourne les morceaux restants à jouer dans la liste courante, en excluant
     * ceux déjà lus pendant le cycle en cours. Utilisé pour le tirage pondéré
     * afin que le compteur diminue comme sur Spotify et que la lecture s'arrête
     * une fois toute la liste jouée sans boucle.
     */
    fun remainingUnplayed(pool: List<Song>, playedSongIds: Set<Long>): List<Song> =
        pool.filter { it.id !in playedSongIds }

    /** Déplace l'élément choisi après le courant et renvoie sa nouvelle position. */
    fun <T> placeChosenAfterCurrent(items: List<T>, currentIndex: Int, chosenIndex: Int): Pair<List<T>, Int>? {
        if (currentIndex !in items.indices || chosenIndex !in items.indices) return null
        if (currentIndex == chosenIndex) return items to currentIndex
        val destination = if (chosenIndex < currentIndex) currentIndex else currentIndex + 1
        val reordered = items.toMutableList()
        reordered.add(destination, reordered.removeAt(chosenIndex))
        return reordered to destination
    }

    /**
     * Remplace la portée de lecture par la sélection manuelle au premier ajout ;
     * les ajouts suivants prolongent cette file sans déplacer le morceau courant.
     */
    fun addManually(
        state: QueuePlaybackState,
        currentSong: Song?,
        song: Song,
        manualQueueActive: Boolean
    ): QueuePlaybackState {
        val songs = if (manualQueueActive) state.songs.toMutableList() else mutableListOf()
        if (currentSong != null && songs.none { it.id == currentSong.id }) {
            songs.add(0, currentSong)
        }
        if (songs.none { it.id == song.id }) songs.add(song)
        val currentIndex = currentSong?.let { current -> songs.indexOfFirst { it.id == current.id } }
            ?.takeIf { it >= 0 }
            ?: state.currentIndex.takeIf { it in songs.indices }
            ?: 0
        return QueuePlaybackState(songs, currentIndex)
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

    /**
     * Reconcile la file active avec la bibliothèque et restaure l'instantané si
     * aucune file n'a déjà été créée pendant le chargement. Le morceau du service
     * reste l'élément courant, même s'il ne figure pas dans l'instantané.
     */
    fun restoreFromSnapshot(
        state: QueuePlaybackState,
        persistedSongIds: List<Long>,
        persistedCurrentIndex: Int,
        library: List<Song>,
        currentSong: Song?
    ): QueuePlaybackState {
        val libraryById = library.associateBy { it.id }
        val hasLiveQueue = state.songs.isNotEmpty()
        val restored = if (hasLiveQueue) {
            state.songs.map { libraryById[it.id] ?: it }.toMutableList()
        } else {
            persistedSongIds.mapNotNull { id ->
                libraryById[id] ?: currentSong?.takeIf { it.id == id }
            }.toMutableList()
        }
        var index = when {
            restored.isEmpty() -> -1
            hasLiveQueue -> state.currentIndex.takeIf { it in restored.indices } ?: 0
            else -> persistedCurrentIndex.coerceIn(0, restored.lastIndex)
        }
        val current = currentSong?.let { libraryById[it.id] ?: it }
        if (current != null) {
            val currentIndex = restored.indexOfLast { it.id == current.id }
            if (currentIndex >= 0) {
                index = currentIndex
            } else {
                val insertion = when {
                    hasLiveQueue && index in restored.indices -> index + 1
                    !hasLiveQueue && persistedSongIds.isNotEmpty() ->
                        (persistedCurrentIndex + 1).coerceIn(0, restored.size)
                    else -> restored.size
                }
                restored.add(insertion, current)
                index = insertion
            }
        }
        return QueuePlaybackState(restored, index)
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
