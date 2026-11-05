package com.omik.myapplication.data.backup

import com.omik.myapplication.data.db.KintanaDb
import com.omik.myapplication.data.model.Song
import com.omik.myapplication.data.settings.PreferencesKintana
import java.util.Locale

/** Résultat d'export: les notes non sérialisées sont comptabilisées et leur IDs exposés. */
data class BackupExportResult(
    val json: String,
    val exportedRatings: Int,
    val notExportedRatings: Int,
    val notExportedSongIds: List<Long>
)

data class BackupRestoreResult(
    val ratingsInBackup: Int,
    val ratingsImported: Int,
    val localRatingConflicts: Int,
    val unmatchedRatings: Int,
    val ambiguousRatings: Int,
    val preferencesReplaced: Boolean
)

/**
 * Sauvegarde/restauration strictement locale. L'appelant fournit son instance de
 * PreferencesKintana (notamment celle du ViewModel) afin que ses StateFlow soient mis
 * à jour immédiatement après une restauration approuvée par l'utilisateur.
 */
class KintanaLocalBackup(
    private val database: KintanaDb,
    private val preferences: PreferencesKintana
) {
    /**
     * Produit un JSON versionné. Une note est omise si la chanson est absente de la
     * bibliothèque fournie, si son identité est inutilisable ou si elle n'est pas unique.
     */
    suspend fun export(
        songs: Collection<Song>,
        exportedAtEpochMs: Long = System.currentTimeMillis()
    ): BackupExportResult {
        val byId = songs.groupBy { it.id }
        val identityCounts = songs.mapNotNull { SongIdentity.from(it) }.groupingBy { it }.eachCount()
        val exportable = mutableListOf<BackupRating>()
        val skipped = mutableListOf<Long>()

        for (record in database.getAllRatingRecords()) {
            val candidates = byId[record.songId]
            val song = candidates?.singleOrNull()
            val identity = song?.let(SongIdentity::from)
            if (song == null || identity == null || identityCounts[identity] != 1 ||
                !record.rating.isValidRating() || record.timestamp < 0L
            ) {
                skipped += record.songId
                continue
            }
            exportable += BackupRating(
                sourceMediaStoreId = song.id,
                title = song.title,
                artist = song.artist,
                album = song.album,
                durationMs = song.durationMs,
                rating = record.rating,
                timestampEpochMs = record.timestamp.coerceAtLeast(0L)
            )
        }

        val document = KintanaBackupDocument(
            exportedAtEpochMs = exportedAtEpochMs,
            preferences = BackupPreferences.from(preferences.snapshot()),
            ratings = exportable
        )
        return BackupExportResult(
            json = KintanaBackupFormat.encode(document),
            exportedRatings = exportable.size,
            notExportedRatings = skipped.size,
            notExportedSongIds = skipped
        )
    }

    /** Validation complète et sans effet de bord, à appeler avant de présenter les choix. */
    fun validate(json: String): KintanaBackupDocument = KintanaBackupFormat.decode(json)

    /**
     * Restaure un document validé. `preferencesWereExplicitlyApproved` doit être true
     * uniquement après action explicite de l'utilisateur; false laisse les préférences
     * locales intactes. Les notes locales ne sont jamais remplacées.
     *
     * L'identifiant MediaStore du backup n'est jamais utilisé comme seule preuve: seuls
     * titre, artiste, album et durée exacts, normalisés et uniques sont considérés.
     */
    suspend fun restore(
        json: String,
        songs: Collection<Song>,
        preferencesWereExplicitlyApproved: Boolean
    ): BackupRestoreResult {
        // Aucun changement de préférence ou de base avant décodage/validation intégrale.
        val document = KintanaBackupFormat.decode(json)
        val candidatesByIdentity = songs.mapNotNull { song ->
            SongIdentity.from(song)?.let { it to song }
        }.groupBy({ it.first }, { it.second })
        val backupByIdentity = document.ratings.groupBy { SongIdentity.from(it) }
        val databaseInsertions = mutableListOf<KintanaDb.RatingRecord>()
        var unmatched = 0
        var ambiguous = 0
        val proposedTargetIds = HashSet<Long>()

        for ((identity, backupRatings) in backupByIdentity) {
            if (identity == null) {
                unmatched += backupRatings.size
                continue
            }
            // Plusieurs pistes sources aux métadonnées identiques ne peuvent pas être
            // distinguées après changement de volume/ID: ne jamais deviner.
            if (backupRatings.size != 1) {
                ambiguous += backupRatings.size
                continue
            }
            val localMatches = candidatesByIdentity[identity].orEmpty()
            if (localMatches.isEmpty()) {
                unmatched++
                continue
            }
            if (localMatches.size != 1) {
                ambiguous++
                continue
            }
            val localSong = localMatches.single()
            if (!proposedTargetIds.add(localSong.id)) {
                ambiguous++
                continue
            }
            val backupRating = backupRatings.single()
            databaseInsertions += KintanaDb.RatingRecord(
                songId = localSong.id,
                rating = backupRating.rating,
                timestamp = backupRating.timestampEpochMs
            )
        }

        val dbResult = database.importRatingRecordsIfAbsent(databaseInsertions)
        val preferencesReplaced = if (preferencesWereExplicitlyApproved) {
            preferences.restore(document.preferences.toSnapshot(), replaceCurrentWithUserApproval = true)
        } else {
            false
        }
        return BackupRestoreResult(
            ratingsInBackup = document.ratings.size,
            ratingsImported = dbResult.inserted,
            localRatingConflicts = dbResult.alreadyPresent,
            unmatchedRatings = unmatched,
            ambiguousRatings = ambiguous,
            preferencesReplaced = preferencesReplaced
        )
    }
}

/**
 * Identité déterministe stricte. Ni chemin, ni URI, ni ID MediaStore ne sont utilisés:
 * ces valeurs changent avec les volumes ou une réindexation. Pas de rapprochement flou.
 */
internal data class SongIdentity(
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long
) {
    companion object {
        fun from(song: Song): SongIdentity? = from(song.title, song.artist, song.album, song.durationMs)
        fun from(rating: BackupRating): SongIdentity? = from(rating.title, rating.artist, rating.album, rating.durationMs)

        private fun from(title: String, artist: String, album: String, durationMs: Long): SongIdentity? {
            val normalizedTitle = normalize(title)
            val normalizedArtist = normalize(artist)
            val normalizedAlbum = normalize(album)
            if (durationMs < 0 || normalizedTitle.isNullOrBlank() || normalizedArtist.isNullOrBlank() || normalizedAlbum.isNullOrBlank()) return null
            if (normalizedTitle in GENERIC || normalizedArtist in GENERIC || normalizedAlbum in GENERIC) return null
            return SongIdentity(normalizedTitle, normalizedArtist, normalizedAlbum, durationMs)
        }

        private val GENERIC = setOf("inconnu", "artiste inconnu", "album inconnu", "<unknown>")
        private fun normalize(value: String): String = value.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
    }
}

private fun Float.isValidRating(): Boolean {
    if (!isFinite() || this !in 0.5f..5f) return false
    val halfSteps = this * 2f
    return kotlin.math.abs(halfSteps - halfSteps.toInt()) <= 0.0001f
}
