package com.omik.myapplication.data.scanner

/** Résultat d'une comparaison entre l'ancienne et la nouvelle analyse de la bibliothèque. */
data class LibraryDiff(
    val newSongIds: Set<Long> = emptySet(),
    val newVideoIds: Set<Long> = emptySet(),
    val removedSongIds: Set<Long> = emptySet(),
    val removedVideoIds: Set<Long> = emptySet(),
    val modifiedSongIds: Set<Long> = emptySet()
) {
    val totalNew: Int get() = newSongIds.size + newVideoIds.size
    val totalRemoved: Int get() = removedSongIds.size + removedVideoIds.size
    val hasChanges: Boolean get() = totalNew > 0 || totalRemoved > 0 || modifiedSongIds.isNotEmpty()

    fun summaryMessage(): String {
        if (!hasChanges) return "Bibliothèque à jour, aucune nouveauté."
        val parts = mutableListOf<String>()
        if (newSongIds.isNotEmpty()) parts += "${newSongIds.size} nouveau(x) titre(s)"
        if (newVideoIds.isNotEmpty()) parts += "${newVideoIds.size} nouvelle(s) vidéo(s)"
        if (modifiedSongIds.isNotEmpty()) parts += "${modifiedSongIds.size} titre(s) modifié(s)"
        if (totalRemoved > 0) parts += "$totalRemoved élément(s) retiré(s)"
        return "Bibliothèque actualisée : " + parts.joinToString(", ") + "."
    }

    companion object {
        /**
         * Compare sur les identifiants MediaStore : un id apparu = nouveauté (y compris un
         * fichier copié puis indexé par Android), un id disparu = retrait, un id conservé
         * dont les champs centraux ont changé = modification.
         */
        fun compute(
            oldSongs: Map<Long, SongSignature>,
            newSongs: Map<Long, SongSignature>,
            oldVideos: Set<Long>,
            newVideos: Set<Long>
        ): LibraryDiff {
            val modified = (oldSongs.keys intersect newSongs.keys).filter { id ->
                oldSongs[id] != newSongs[id]
            }.toSet()
            return LibraryDiff(
                newSongIds = newSongs.keys - oldSongs.keys,
                newVideoIds = newVideos - oldVideos,
                removedSongIds = oldSongs.keys - newSongs.keys,
                removedVideoIds = oldVideos - newVideos,
                modifiedSongIds = modified
            )
        }
    }
}

/** Empreinte comparable d'un morceau pour détecter une modification de fichier entre deux scans. */
data class SongSignature(
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val durationMs: Long,
    val path: String?
)
