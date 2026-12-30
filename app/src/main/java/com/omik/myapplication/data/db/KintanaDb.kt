package com.omik.myapplication.data.db

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.omik.myapplication.data.metadata.ReleaseType
import com.omik.myapplication.data.model.Playlist
import com.omik.myapplication.data.model.ContentClassification
import com.omik.myapplication.data.model.ContentType
import com.omik.myapplication.data.model.CustomCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Base de données locale SQLite de KINTANA.
 * Gère les notes, les statistiques d'écoute, l'historique anti-répétition,
 * la file d'insistance, les playlists, les métadonnées modifiées et les paroles.
 */
class KintanaDb private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    /** Corrections locales de métadonnées; une édition manuelle peut aussi écrire les tags du fichier. */
    data class MetadataOverride(
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null,
        val genre: String? = null,
        val coverPath: String? = null,
        val releaseType: ReleaseType? = null
    )

    /** Note locale et date de sa dernière modification. */
    data class RatingRecord(val songId: Long, val rating: Float, val timestamp: Long)

    /** Résultat d'une restauration additive de notes. */
    data class RatingImportCounts(val inserted: Int, val alreadyPresent: Int)

    companion object {
        private const val DB_NAME = "kintana_player.db"
        private const val DB_VERSION = 6

        @Volatile
        private var instance: KintanaDb? = null

        fun getInstance(context: Context): KintanaDb =
            instance ?: synchronized(this) {
                instance ?: KintanaDb(context).also { instance = it }
            }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE notes (
                song_id INTEGER PRIMARY KEY,
                rating REAL NOT NULL,
                timestamp INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE stats (
                song_id INTEGER PRIMARY KEY,
                play_count INTEGER NOT NULL DEFAULT 0,
                last_played INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE playlists (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE playlist_tracks (
                playlist_id INTEGER NOT NULL,
                song_id INTEGER NOT NULL,
                position INTEGER NOT NULL,
                PRIMARY KEY (playlist_id, song_id),
                FOREIGN KEY (playlist_id) REFERENCES playlists (id) ON DELETE CASCADE
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE historique (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                song_id INTEGER NOT NULL,
                artist TEXT NOT NULL,
                played_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE insistance (
                song_id INTEGER PRIMARY KEY,
                added_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        creerTablesSupplementaires(db)
        creerTableClassifications(db)
        creerTablesCategoriesPersonnalisees(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            creerTablesSupplementaires(db)
        }
        if (oldVersion == 2) {
            db.execSQL("ALTER TABLE metadata_overrides ADD COLUMN cover_path TEXT")
        }
        if (oldVersion < 4) {
            creerTableClassifications(db)
        }
        if (oldVersion < 5) {
            creerTablesCategoriesPersonnalisees(db)
        }
        if (oldVersion < 6) {
            db.execSQL("ALTER TABLE metadata_overrides ADD COLUMN release_type TEXT")
        }
    }

    private fun creerTableClassifications(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS content_classifications (
                song_id INTEGER PRIMARY KEY,
                content_type TEXT NOT NULL,
                is_classical INTEGER NOT NULL DEFAULT 0,
                is_instrumental INTEGER NOT NULL DEFAULT 0,
                classified_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun creerTablesCategoriesPersonnalisees(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS custom_categories (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL COLLATE NOCASE UNIQUE,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS custom_category_tracks (
                category_id INTEGER NOT NULL,
                song_id INTEGER NOT NULL,
                PRIMARY KEY (category_id, song_id),
                FOREIGN KEY (category_id) REFERENCES custom_categories (id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
    }

    private fun creerTablesSupplementaires(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS metadata_overrides (song_id INTEGER PRIMARY KEY, title TEXT, artist TEXT, album TEXT, genre TEXT, cover_path TEXT, release_type TEXT, updated_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS lyrics (song_id INTEGER PRIMARY KEY, content TEXT NOT NULL, updated_at INTEGER NOT NULL)")
    }

    /** Classement local exporté lors d'un scan; absent signifie « à classer ». */
    suspend fun getAllContentClassifications(): Map<Long, ContentClassification> =
        withContext(Dispatchers.IO) {
            val result = mutableMapOf<Long, ContentClassification>()
            val categoryIdsBySong = chargerIdsCategoriesParChanson(readableDatabase)
            readableDatabase.rawQuery(
                "SELECT song_id, content_type, is_classical, is_instrumental FROM content_classifications",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    result[cursor.getLong(0)] = ContentClassification(
                        type = ContentType.fromStorage(cursor.getString(1)),
                        isClassical = cursor.getInt(2) != 0,
                        isInstrumental = cursor.getInt(3) != 0,
                        customCategoryIds = categoryIdsBySong[cursor.getLong(0)].orEmpty()
                    )
                }
            }
            result
        }

    suspend fun getContentClassification(songId: Long): ContentClassification? =
        withContext(Dispatchers.IO) {
            readableDatabase.rawQuery(
                "SELECT content_type, is_classical, is_instrumental FROM content_classifications WHERE song_id = ?",
                arrayOf(songId.toString())
            ).use { cursor ->
                if (!cursor.moveToFirst()) null else ContentClassification(
                    type = ContentType.fromStorage(cursor.getString(0)),
                    isClassical = cursor.getInt(1) != 0,
                    isInstrumental = cursor.getInt(2) != 0,
                    customCategoryIds = chargerIdsCategoriesParChanson(readableDatabase)[songId].orEmpty()
                )
            }
        }

    suspend fun setContentClassification(songId: Long, classification: ContentClassification): Unit =
        withContext(Dispatchers.IO) {
            val values = ContentValues().apply {
                put("song_id", songId)
                put("content_type", classification.type.name)
                put("is_classical", if (classification.isClassical) 1 else 0)
                put("is_instrumental", if (classification.isInstrumental) 1 else 0)
                put("classified_at", System.currentTimeMillis())
            }
            val db = writableDatabase
            db.beginTransaction()
            try {
                db.insertWithOnConflict(
                    "content_classifications", null, values, SQLiteDatabase.CONFLICT_REPLACE
                )
                db.delete("custom_category_tracks", "song_id = ?", arrayOf(songId.toString()))
                classification.customCategoryIds.distinct().forEach { categoryId ->
                    val categoryExists = db.rawQuery(
                        "SELECT 1 FROM custom_categories WHERE id = ?",
                        arrayOf(categoryId.toString())
                    ).use { it.moveToFirst() }
                    if (categoryExists) {
                        db.insertWithOnConflict(
                            "custom_category_tracks",
                            null,
                            ContentValues().apply {
                                put("category_id", categoryId)
                                put("song_id", songId)
                            },
                            SQLiteDatabase.CONFLICT_REPLACE
                        )
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }

    suspend fun getCustomCategories(): List<CustomCategory> = withContext(Dispatchers.IO) {
        val categories = mutableListOf<CustomCategory>()
        readableDatabase.rawQuery(
            "SELECT id, name FROM custom_categories ORDER BY id ASC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) categories += CustomCategory(cursor.getLong(0), cursor.getString(1))
        }
        categories
    }

    /** Retourne null si le nom est vide ou déjà utilisé (sans tenir compte de la casse). */
    suspend fun creerCategoriePersonnalisee(name: String): CustomCategory? = withContext(Dispatchers.IO) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return@withContext null
        val values = ContentValues().apply {
            put("name", cleanName)
            put("created_at", System.currentTimeMillis())
        }
        val id = writableDatabase.insertWithOnConflict(
            "custom_categories", null, values, SQLiteDatabase.CONFLICT_IGNORE
        )
        if (id == -1L) null else CustomCategory(id, cleanName)
    }

    private fun chargerIdsCategoriesParChanson(db: SQLiteDatabase): Map<Long, Set<Long>> {
        val result = mutableMapOf<Long, MutableSet<Long>>()
        db.rawQuery("SELECT song_id, category_id FROM custom_category_tracks", null).use { cursor ->
            while (cursor.moveToNext()) {
                result.getOrPut(cursor.getLong(0)) { mutableSetOf() }.add(cursor.getLong(1))
            }
        }
        return result
    }

    /* =========================================================================
     * NOTES (0.0 non noté, 0.5 à 5.0)
     * ========================================================================= */

    suspend fun setRating(
        songId: Long,
        rating: Float,
        timestampMs: Long = System.currentTimeMillis(),
    ): Unit = withContext(Dispatchers.IO) {
        val db = writableDatabase
        if (rating <= 0.0f) {
            db.delete("notes", "song_id = ?", arrayOf(songId.toString()))
        } else {
            val cv = ContentValues().apply {
                put("song_id", songId)
                put("rating", rating)
                put("timestamp", timestampMs)
            }
            db.insertWithOnConflict("notes", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            // Si la chanson était en insistance, l'attribution d'une note la retire immédiatement.
            retirerInsistance(songId)
        }
    }

    suspend fun getRating(songId: Long): Float = withContext(Dispatchers.IO) {
        val db = readableDatabase
        db.rawQuery("SELECT rating FROM notes WHERE song_id = ?", arrayOf(songId.toString())).use { cursor ->
            if (cursor.moveToFirst()) cursor.getFloat(0) else 0.0f
        }
    }

    suspend fun getAllRatings(): Map<Long, Float> = withContext(Dispatchers.IO) {
        val map = mutableMapOf<Long, Float>()
        val db = readableDatabase
        db.rawQuery("SELECT song_id, rating FROM notes", null).use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow("song_id")
            val ratingCol = cursor.getColumnIndexOrThrow("rating")
            while (cursor.moveToNext()) {
                map[cursor.getLong(idCol)] = cursor.getFloat(ratingCol)
            }
        }
        map
    }

    /** Lecture complète utilisée par l'export local, timestamp compris. */
    suspend fun getAllRatingRecords(): List<RatingRecord> = withContext(Dispatchers.IO) {
        val records = mutableListOf<RatingRecord>()
        readableDatabase.rawQuery(
            "SELECT song_id, rating, timestamp FROM notes ORDER BY song_id",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                records += RatingRecord(cursor.getLong(0), cursor.getFloat(1), cursor.getLong(2))
            }
        }
        records
    }

    /** Les notes locales existantes sont conservées; insertions exécutées en transaction. */
    suspend fun importRatingRecordsIfAbsent(records: List<RatingRecord>): RatingImportCounts =
        withContext(Dispatchers.IO) {
            val db = writableDatabase
            var inserted = 0
            var alreadyPresent = 0
            db.beginTransaction()
            try {
                for (record in records) {
                    val values = ContentValues().apply {
                        put("song_id", record.songId)
                        put("rating", record.rating)
                        put("timestamp", record.timestamp)
                    }
                    val result = db.insertWithOnConflict(
                        "notes", null, values, SQLiteDatabase.CONFLICT_IGNORE
                    )
                    if (result == -1L) alreadyPresent++ else inserted++
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            RatingImportCounts(inserted, alreadyPresent)
        }

    /* =========================================================================
     * STATISTIQUES D'ÉCOUTE
     * ========================================================================= */

    suspend fun recordPlay(songId: Long): Unit = withContext(Dispatchers.IO) {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        val current = db.rawQuery("SELECT play_count FROM stats WHERE song_id = ?", arrayOf(songId.toString())).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
        val cv = ContentValues().apply {
            put("song_id", songId)
            put("play_count", current + 1)
            put("last_played", now)
        }
        db.insertWithOnConflict("stats", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    suspend fun getAllStats(): Map<Long, Pair<Int, Long>> = withContext(Dispatchers.IO) {
        val map = mutableMapOf<Long, Pair<Int, Long>>()
        val db = readableDatabase
        db.rawQuery("SELECT song_id, play_count, last_played FROM stats", null).use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow("song_id")
            val countCol = cursor.getColumnIndexOrThrow("play_count")
            val lastCol = cursor.getColumnIndexOrThrow("last_played")
            while (cursor.moveToNext()) {
                map[cursor.getLong(idCol)] = Pair(cursor.getInt(countCol), cursor.getLong(lastCol))
            }
        }
        map
    }

    /* =========================================================================
     * INSISTANCE (les morceaux non notés gagnent un peu de poids)
     * ========================================================================= */

    suspend fun ajouterInsistance(songId: Long): Unit = withContext(Dispatchers.IO) {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("song_id", songId)
            put("added_at", System.currentTimeMillis())
        }
        db.insertWithOnConflict("insistance", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    suspend fun retirerInsistance(songId: Long): Unit = withContext(Dispatchers.IO) {
        val db = writableDatabase
        db.delete("insistance", "song_id = ?", arrayOf(songId.toString()))
    }

    suspend fun getToutesInsistances(): List<Long> = withContext(Dispatchers.IO) {
        val list = mutableListOf<Long>()
        val db = readableDatabase
        db.rawQuery("SELECT song_id FROM insistance ORDER BY added_at ASC", null).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursor.getLong(0))
            }
        }
        list
    }

    /* =========================================================================
     * HISTORIQUE (Anti-répétition)
     * ========================================================================= */

    suspend fun ajouterHistorique(songId: Long, artist: String): Unit = withContext(Dispatchers.IO) {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("song_id", songId)
            put("artist", artist)
            put("played_at", System.currentTimeMillis())
        }
        db.insert("historique", null, cv)

        // Purge automatique des anciens tirages au-delà de 200 entrées.
        db.execSQL(
            """
            DELETE FROM historique WHERE id NOT IN (
                SELECT id FROM historique ORDER BY id DESC LIMIT 200
            )
            """.trimIndent()
        )
    }

    suspend fun getRecentSongIds(limit: Int): List<Long> = withContext(Dispatchers.IO) {
        val list = mutableListOf<Long>()
        val db = readableDatabase
        db.rawQuery("SELECT song_id FROM historique ORDER BY id DESC LIMIT ?", arrayOf(limit.toString())).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursor.getLong(0))
            }
        }
        list
    }

    suspend fun getRecentArtists(limit: Int): List<String> = withContext(Dispatchers.IO) {
        val list = mutableListOf<String>()
        val db = readableDatabase
        db.rawQuery("SELECT artist FROM historique ORDER BY id DESC LIMIT ?", arrayOf(limit.toString())).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursor.getString(0))
            }
        }
        list
    }

    /* =========================================================================
     * PLAYLISTS
     * ========================================================================= */

    suspend fun creerPlaylist(name: String): Long = withContext(Dispatchers.IO) {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("name", name)
            put("created_at", System.currentTimeMillis())
        }
        db.insert("playlists", null, cv)
    }

    suspend fun renommerPlaylist(playlistId: Long, nouveauNom: String): Unit = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply { put("name", nouveauNom) }
        writableDatabase.update("playlists", cv, "id = ?", arrayOf(playlistId.toString()))
    }

    suspend fun supprimerPlaylist(playlistId: Long): Unit = withContext(Dispatchers.IO) {
        val db = writableDatabase
        db.delete("playlist_tracks", "playlist_id = ?", arrayOf(playlistId.toString()))
        db.delete("playlists", "id = ?", arrayOf(playlistId.toString()))
    }

    suspend fun ajouterChansonPlaylist(playlistId: Long, songId: Long): Unit = withContext(Dispatchers.IO) {
        val db = writableDatabase
        val nextPos = db.rawQuery(
            "SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_tracks WHERE playlist_id = ?",
            arrayOf(playlistId.toString())
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }

        val cv = ContentValues().apply {
            put("playlist_id", playlistId)
            put("song_id", songId)
            put("position", nextPos)
        }
        db.insertWithOnConflict("playlist_tracks", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    suspend fun retirerChansonPlaylist(playlistId: Long, songId: Long): Unit = withContext(Dispatchers.IO) {
        writableDatabase.delete(
            "playlist_tracks",
            "playlist_id = ? AND song_id = ?",
            arrayOf(playlistId.toString(), songId.toString())
        )
    }

    suspend fun getPlaylists(): List<Pair<Long, String>> = withContext(Dispatchers.IO) {
        val list = mutableListOf<Pair<Long, String>>()
        val db = readableDatabase
        db.rawQuery("SELECT id, name FROM playlists ORDER BY created_at DESC", null).use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow("id")
            val nameCol = cursor.getColumnIndexOrThrow("name")
            while (cursor.moveToNext()) {
                list.add(Pair(cursor.getLong(idCol), cursor.getString(nameCol)))
            }
        }
        list
    }

    suspend fun getPlaylistsAvecCompte(): List<Playlist> = withContext(Dispatchers.IO) {
        val list = mutableListOf<Playlist>()
        val db = readableDatabase
        db.rawQuery(
            """
            SELECT p.id, p.name, p.created_at, COUNT(t.song_id) AS total
            FROM playlists p
            LEFT JOIN playlist_tracks t ON t.playlist_id = p.id
            GROUP BY p.id, p.name, p.created_at
            ORDER BY p.created_at DESC
            """.trimIndent(),
            null
        ).use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow("id")
            val nameCol = cursor.getColumnIndexOrThrow("name")
            val createdCol = cursor.getColumnIndexOrThrow("created_at")
            val totalCol = cursor.getColumnIndexOrThrow("total")
            while (cursor.moveToNext()) {
                list.add(
                    Playlist(
                        id = cursor.getLong(idCol),
                        name = cursor.getString(nameCol),
                        songCount = cursor.getInt(totalCol),
                        createdAt = cursor.getLong(createdCol)
                    )
                )
            }
        }
        list
    }

    suspend fun getPlaylist(playlistId: Long): Playlist? = withContext(Dispatchers.IO) {
        val db = readableDatabase
        db.rawQuery(
            """
            SELECT p.id, p.name, p.created_at, COUNT(t.song_id) AS total
            FROM playlists p
            LEFT JOIN playlist_tracks t ON t.playlist_id = p.id
            WHERE p.id = ?
            GROUP BY p.id, p.name, p.created_at
            """.trimIndent(),
            arrayOf(playlistId.toString())
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                Playlist(
                    id = cursor.getLong(0),
                    name = cursor.getString(1),
                    createdAt = cursor.getLong(2),
                    songCount = cursor.getInt(3)
                )
            } else null
        }
    }

    suspend fun getChansonsPlaylist(playlistId: Long): List<Long> = withContext(Dispatchers.IO) {
        val list = mutableListOf<Long>()
        val db = readableDatabase
        db.rawQuery(
            "SELECT song_id FROM playlist_tracks WHERE playlist_id = ? ORDER BY position ASC",
            arrayOf(playlistId.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursor.getLong(0))
            }
        }
        list
    }

    /* =========================================================================
     * MÉTADONNÉES MODIFIÉES LOCALEMENT
     * ========================================================================= */

    suspend fun getAllMetadataOverrides(): Map<Long, MetadataOverride> = withContext(Dispatchers.IO) {
        val map = mutableMapOf<Long, MetadataOverride>()
        val db = readableDatabase
        db.rawQuery("SELECT song_id, title, artist, album, genre, cover_path, release_type FROM metadata_overrides", null).use { cursor ->
            while (cursor.moveToNext()) {
                map[cursor.getLong(0)] = MetadataOverride(
                    title = cursor.getStringOrNull(1),
                    artist = cursor.getStringOrNull(2),
                    album = cursor.getStringOrNull(3),
                    genre = cursor.getStringOrNull(4),
                    coverPath = cursor.getStringOrNull(5),
                    releaseType = ReleaseType.fromStorage(cursor.getStringOrNull(6))
                )
            }
        }
        map
    }

    suspend fun setMetadataOverride(
        songId: Long,
        title: String?,
        artist: String?,
        album: String?,
        genre: String?,
        coverPath: String? = null,
        releaseType: ReleaseType? = null
    ): Unit = withContext(Dispatchers.IO) {
        // Un appelant qui ne précise pas le type conserve celui déjà enregistré.
        val typeEffectif = releaseType ?: readableDatabase.rawQuery(
            "SELECT release_type FROM metadata_overrides WHERE song_id = ?", arrayOf(songId.toString())
        ).use { cursor -> if (cursor.moveToFirst()) ReleaseType.fromStorage(cursor.getStringOrNull(0)) else null }
        val cv = ContentValues().apply {
            put("song_id", songId)
            put("title", title)
            put("artist", artist)
            put("album", album)
            put("genre", genre)
            put("cover_path", coverPath)
            put("release_type", typeEffectif?.name)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(
            "metadata_overrides", null, cv, SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    suspend fun clearMetadataOverride(songId: Long): Unit = withContext(Dispatchers.IO) {
        writableDatabase.delete("metadata_overrides", "song_id = ?", arrayOf(songId.toString()))
    }

    /* =========================================================================
     * PAROLES MANUELLES
     * ========================================================================= */

    data class LyricsRecord(val songId: Long, val content: String, val updatedAt: Long)
    data class OverrideRecord(val songId: Long, val override: MetadataOverride, val updatedAt: Long)

    suspend fun getAllLyricsRecords(): List<LyricsRecord> = withContext(Dispatchers.IO) {
        val records = mutableListOf<LyricsRecord>()
        readableDatabase.rawQuery("SELECT song_id, content, updated_at FROM lyrics", null).use { cursor ->
            while (cursor.moveToNext()) records += LyricsRecord(cursor.getLong(0), cursor.getString(1), cursor.getLong(2))
        }
        records
    }

    suspend fun getAllOverrideRecords(): List<OverrideRecord> = withContext(Dispatchers.IO) {
        val records = mutableListOf<OverrideRecord>()
        readableDatabase.rawQuery("SELECT song_id, title, artist, album, genre, cover_path, release_type, updated_at FROM metadata_overrides", null).use { cursor ->
            while (cursor.moveToNext()) {
                records += OverrideRecord(cursor.getLong(0), MetadataOverride(
                    title = cursor.getStringOrNull(1), artist = cursor.getStringOrNull(2),
                    album = cursor.getStringOrNull(3), genre = cursor.getStringOrNull(4),
                    coverPath = cursor.getStringOrNull(5),
                    releaseType = ReleaseType.fromStorage(cursor.getStringOrNull(6))
                ), cursor.getLong(7))
            }
        }
        records
    }

    /** Fusion d'une statistique distante : le compteur le plus élevé et l'écoute la plus récente gagnent. */
    suspend fun fusionnerStats(songId: Long, playCount: Int, lastPlayed: Long): Unit = withContext(Dispatchers.IO) {
        val db = writableDatabase
        val local = db.rawQuery("SELECT play_count, last_played FROM stats WHERE song_id = ?", arrayOf(songId.toString())).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) to cursor.getLong(1) else 0 to 0L
        }
        val cv = ContentValues().apply {
            put("song_id", songId)
            put("play_count", maxOf(local.first, playCount))
            put("last_played", maxOf(local.second, lastPlayed))
        }
        db.insertWithOnConflict("stats", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /** Ajoute un lien catégorie↔morceau sans toucher à la classification existante (synchro pull). */
    suspend fun ajouterChansonCategorie(categoryId: Long, songId: Long): Unit = withContext(Dispatchers.IO) {
        writableDatabase.insertWithOnConflict(
            "custom_category_tracks", null,
            ContentValues().apply { put("category_id", categoryId); put("song_id", songId) },
            SQLiteDatabase.CONFLICT_IGNORE
        )
    }

    suspend fun getCustomCategoryTracks(): Map<Long, Set<Long>> = withContext(Dispatchers.IO) {
        chargerIdsCategoriesParChanson(readableDatabase)
    }

    suspend fun getAllLyrics(): Map<Long, String> = withContext(Dispatchers.IO) {
        val map = mutableMapOf<Long, String>()
        val db = readableDatabase
        db.rawQuery("SELECT song_id, content FROM lyrics", null).use { cursor ->
            while (cursor.moveToNext()) {
                map[cursor.getLong(0)] = cursor.getString(1)
            }
        }
        map
    }

    suspend fun getLyrics(songId: Long): String? = withContext(Dispatchers.IO) {
        val db = readableDatabase
        db.rawQuery("SELECT content FROM lyrics WHERE song_id = ?", arrayOf(songId.toString())).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    suspend fun setLyrics(songId: Long, contenu: String): Unit = withContext(Dispatchers.IO) {
        val cv = ContentValues().apply {
            put("song_id", songId)
            put("content", contenu)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("lyrics", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    suspend fun supprimerLyrics(songId: Long): Unit = withContext(Dispatchers.IO) {
        writableDatabase.delete("lyrics", "song_id = ?", arrayOf(songId.toString()))
    }
}

private fun android.database.Cursor.getStringOrNull(index: Int): String? =
    if (isNull(index)) null else getString(index)
