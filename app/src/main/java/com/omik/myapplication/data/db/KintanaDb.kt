package com.omik.myapplication.data.db

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import com.omik.myapplication.data.metadata.ReleaseType
import com.omik.myapplication.data.model.Playlist
import com.omik.myapplication.data.model.ContentClassification
import com.omik.myapplication.data.model.ContentType
import com.omik.myapplication.data.model.CustomCategory
import com.omik.myapplication.data.model.Song
import com.omik.myapplication.data.model.Video
import java.io.File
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

    /** Instantané de la bibliothèque pour un affichage immédiat au prochain démarrage. */
    data class LibraryCache(val songs: List<Song>, val videos: List<Video>)

    companion object {
        private const val DB_NAME = "kintana_player.db"
        private const val DB_VERSION = 9
        private const val CLE_CACHE_EMPREINTE = "empreinte_mediastore"

        // Entités synchronisées pouvant être supprimées localement (tombstones).
        const val TOMBSTONE_RATING = "rating"
        const val TOMBSTONE_LYRICS = "lyrics"
        const val TOMBSTONE_OVERRIDE = "override"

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
        creerTableTombstones(db)
        creerTablesCacheBibliotheque(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            creerTablesSupplementaires(db)
        }
        if (oldVersion <= 2) {
            ajouterColonneSiAbsente(db, "metadata_overrides", "cover_path", "TEXT")
        }
        if (oldVersion < 6) {
            ajouterColonneSiAbsente(db, "metadata_overrides", "release_type", "TEXT")
        }
        if (oldVersion < 4) {
            creerTableClassifications(db)
        }
        if (oldVersion < 5) {
            creerTablesCategoriesPersonnalisees(db)
        }
        if (oldVersion < 7) {
            creerTableTombstones(db)
        }
        if (oldVersion < 9) {
            creerTablesCacheBibliotheque(db)
        }
    }

    /** Migration idempotente : ajoute la colonne seulement si elle n'existe pas déjà. */
    private fun ajouterColonneSiAbsente(db: SQLiteDatabase, table: String, colonne: String, type: String) {
        var existe = false
        db.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
            val nameIndex = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (cursor.getString(nameIndex) == colonne) {
                    existe = true
                    break
                }
            }
        }
        if (!existe) db.execSQL("ALTER TABLE $table ADD COLUMN $colonne $type")
    }

    private fun creerTableTombstones(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS sync_tombstones (
                entity TEXT NOT NULL,
                song_id INTEGER NOT NULL,
                deleted_at INTEGER NOT NULL,
                PRIMARY KEY (entity, song_id)
            )
            """.trimIndent()
        )
    }

    private fun enregistrerTombstone(db: SQLiteDatabase, entity: String, songId: Long, deletedAt: Long) {
        val values = ContentValues().apply {
            put("entity", entity)
            put("song_id", songId)
            put("deleted_at", deletedAt)
        }
        db.insertWithOnConflict("sync_tombstones", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun effacerTombstone(db: SQLiteDatabase, entity: String, songId: Long) {
        db.delete("sync_tombstones", "entity = ? AND song_id = ?", arrayOf(entity, songId.toString()))
    }

    /** Suppressions locales en attente de propagation : songId → date de suppression. */
    suspend fun getTombstones(entity: String): Map<Long, Long> = withContext(Dispatchers.IO) {
        val result = mutableMapOf<Long, Long>()
        readableDatabase.rawQuery(
            "SELECT song_id, deleted_at FROM sync_tombstones WHERE entity = ?",
            arrayOf(entity)
        ).use { cursor ->
            while (cursor.moveToNext()) result[cursor.getLong(0)] = cursor.getLong(1)
        }
        result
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

    /**
     * Cache de la bibliothèque scannée. Les notes, statistiques, classifications
     * et surcharges de métadonnées restent lues dans leurs tables respectives :
     * seules les données issues du dernier scan sont stockées ici.
     */
    private fun creerTablesCacheBibliotheque(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS library_songs (
                song_id INTEGER PRIMARY KEY,
                position INTEGER NOT NULL,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                album TEXT NOT NULL,
                genre TEXT NOT NULL,
                duration_ms INTEGER NOT NULL,
                content_uri TEXT,
                album_art_uri TEXT,
                path TEXT,
                date_added_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS library_videos (
                video_id INTEGER PRIMARY KEY,
                position INTEGER NOT NULL,
                title TEXT NOT NULL,
                duration_ms INTEGER NOT NULL,
                content_uri TEXT NOT NULL,
                path TEXT NOT NULL,
                mime_type TEXT,
                date_added_ms INTEGER NOT NULL,
                resolution TEXT
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS library_meta (key TEXT PRIMARY KEY, value TEXT NOT NULL)"
        )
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
            val deletedAt = if (timestampMs > 0L) timestampMs else System.currentTimeMillis()
            enregistrerTombstone(db, TOMBSTONE_RATING, songId, deletedAt)
        } else {
            val cv = ContentValues().apply {
                put("song_id", songId)
                put("rating", rating)
                put("timestamp", timestampMs)
            }
            db.insertWithOnConflict("notes", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            effacerTombstone(db, TOMBSTONE_RATING, songId)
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
                    if (result == -1L) {
                        alreadyPresent++
                    } else {
                        effacerTombstone(db, TOMBSTONE_RATING, record.songId)
                        inserted++
                    }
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
        releaseType: ReleaseType? = null,
        timestampMs: Long = System.currentTimeMillis()
    ): Unit = withContext(Dispatchers.IO) {
        val db = writableDatabase
        // Un appelant qui ne précise pas le type conserve celui déjà enregistré.
        val typeEffectif = releaseType ?: db.rawQuery(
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
            put("updated_at", timestampMs)
        }
        db.insertWithOnConflict(
            "metadata_overrides", null, cv, SQLiteDatabase.CONFLICT_REPLACE
        )
        effacerTombstone(db, TOMBSTONE_OVERRIDE, songId)
    }

    /** Applique une métadonnée venue du cloud en conservant la pochette locale et sa date exacte. */
    suspend fun applyRemoteMetadataOverride(
        songId: Long,
        title: String?,
        artist: String?,
        album: String?,
        genre: String?,
        releaseType: ReleaseType?,
        timestampMs: Long
    ): Unit = withContext(Dispatchers.IO) {
        val db = writableDatabase
        val coverPath = db.rawQuery(
            "SELECT cover_path FROM metadata_overrides WHERE song_id = ?", arrayOf(songId.toString())
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getStringOrNull(0) else null }
        val cv = ContentValues().apply {
            put("song_id", songId)
            put("title", title)
            put("artist", artist)
            put("album", album)
            put("genre", genre)
            put("cover_path", coverPath)
            put("release_type", releaseType?.name)
            put("updated_at", timestampMs)
        }
        db.insertWithOnConflict(
            "metadata_overrides", null, cv, SQLiteDatabase.CONFLICT_REPLACE
        )
        effacerTombstone(db, TOMBSTONE_OVERRIDE, songId)
    }

    suspend fun clearMetadataOverride(
        songId: Long,
        timestampMs: Long = System.currentTimeMillis()
    ): Unit = withContext(Dispatchers.IO) {
        val db = writableDatabase
        db.delete("metadata_overrides", "song_id = ?", arrayOf(songId.toString()))
        enregistrerTombstone(db, TOMBSTONE_OVERRIDE, songId, timestampMs)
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

    suspend fun setLyrics(
        songId: Long,
        contenu: String,
        timestampMs: Long = System.currentTimeMillis()
    ): Unit = withContext(Dispatchers.IO) {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("song_id", songId)
            put("content", contenu)
            put("updated_at", timestampMs)
        }
        db.insertWithOnConflict("lyrics", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        effacerTombstone(db, TOMBSTONE_LYRICS, songId)
    }

    suspend fun supprimerLyrics(
        songId: Long,
        timestampMs: Long = System.currentTimeMillis()
    ): Unit = withContext(Dispatchers.IO) {
        val db = writableDatabase
        db.delete("lyrics", "song_id = ?", arrayOf(songId.toString()))
        enregistrerTombstone(db, TOMBSTONE_LYRICS, songId, timestampMs)
    }

    /* =========================================================================
     * CACHE BIBLIOTHÈQUE (affichage immédiat au démarrage)
     * ========================================================================= */

    /**
     * Remplace atomiquement le cache par le résultat d'un scan. Les champs
     * dynamiques (notes, écoutes, classifications, surcharges) sont réappliqués
     * à la lecture pour refléter les modifications faites hors scan.
     */
    suspend fun replaceLibraryCache(
        songs: List<Song>,
        videos: List<Video>,
        empreinteMediaStore: String? = null
    ): Unit =
        withContext(Dispatchers.IO) {
            val db = writableDatabase
            db.beginTransaction()
            try {
                db.delete("library_songs", null, null)
                db.delete("library_videos", null, null)
                if (empreinteMediaStore != null) {
                    db.insertWithOnConflict(
                        "library_meta",
                        null,
                        ContentValues().apply {
                            put("key", CLE_CACHE_EMPREINTE)
                            put("value", empreinteMediaStore)
                        },
                        SQLiteDatabase.CONFLICT_REPLACE
                    )
                } else {
                    db.delete("library_meta", "key = ?", arrayOf(CLE_CACHE_EMPREINTE))
                }
                songs.forEachIndexed { position, song ->
                    val cv = ContentValues().apply {
                        put("song_id", song.id)
                        put("position", position)
                        put("title", song.title)
                        put("artist", song.artist)
                        put("album", song.album)
                        put("genre", song.genre)
                        put("duration_ms", song.durationMs)
                        put("content_uri", song.contentUri?.toString())
                        put("album_art_uri", song.albumArtUri?.toString())
                        put("path", song.path)
                        put("date_added_ms", song.dateAddedMs)
                    }
                    db.insertWithOnConflict("library_songs", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                }
                videos.forEachIndexed { position, video ->
                    val cv = ContentValues().apply {
                        put("video_id", video.id)
                        put("position", position)
                        put("title", video.title)
                        put("duration_ms", video.durationMs)
                        put("content_uri", video.contentUri.toString())
                        put("path", video.path)
                        put("mime_type", video.mimeType)
                        put("date_added_ms", video.dateAddedMs)
                        put("resolution", video.resolution)
                    }
                    db.insertWithOnConflict("library_videos", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }

    /** Empreinte MediaStore correspondant au dernier scan enregistré, si disponible. */
    suspend fun getLibraryFingerprint(): String? = withContext(Dispatchers.IO) {
        readableDatabase.rawQuery(
            "SELECT value FROM library_meta WHERE key = ?",
            arrayOf(CLE_CACHE_EMPREINTE)
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    /** Lecture complète du cache, avec superposition des tables dynamiques. */
    suspend fun getLibraryCache(): LibraryCache = withContext(Dispatchers.IO) {
        val db = readableDatabase
        val ratings = getAllRatingRecords().associateBy { it.songId }
        val stats = getAllStats()
        val overrides = getAllMetadataOverrides()
        val classifications = getAllContentClassifications()

        val songs = mutableListOf<Song>()
        db.rawQuery(
            """
            SELECT song_id, title, artist, album, genre, duration_ms,
                   content_uri, album_art_uri, path, date_added_ms
            FROM library_songs ORDER BY position ASC
            """.trimIndent(),
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getLong(0)
                val override = overrides[id]
                val coverPath = override?.coverPath?.takeIf { File(it).isFile }
                val cachedAlbumArt = cursor.getStringOrNull(7)?.let(Uri::parse)
                val albumArtUri = coverPath?.let { Uri.fromFile(File(it)) } ?: cachedAlbumArt
                val rating = ratings[id]
                val stat = stats[id]
                songs += Song(
                    id = id,
                    title = override?.title?.takeIf { it.isNotBlank() } ?: cursor.getString(1),
                    artist = override?.artist?.takeIf { it.isNotBlank() } ?: cursor.getString(2),
                    album = override?.album?.takeIf { it.isNotBlank() } ?: cursor.getString(3),
                    genre = override?.genre?.takeIf { it.isNotBlank() } ?: cursor.getString(4),
                    releaseType = override?.releaseType,
                    durationMs = cursor.getLong(5),
                    contentUri = cursor.getStringOrNull(6)?.let(Uri::parse),
                    albumArtUri = albumArtUri,
                    coverPath = coverPath,
                    path = cursor.getStringOrNull(8),
                    rating = rating?.rating ?: 0.0f,
                    playCount = stat?.first ?: 0,
                    lastPlayed = stat?.second ?: 0L,
                    contentClassification = classifications[id],
                    dateAddedMs = cursor.getLong(9),
                    titleManuallyEdited = !override?.title.isNullOrBlank(),
                    artistManuallyEdited = !override?.artist.isNullOrBlank(),
                    ratingUpdatedAtMs = rating?.timestamp ?: 0L
                )
            }
        }

        val videos = mutableListOf<Video>()
        db.rawQuery(
            """
            SELECT video_id, title, duration_ms, content_uri, path,
                   mime_type, date_added_ms, resolution
            FROM library_videos ORDER BY position ASC
            """.trimIndent(),
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                videos += Video(
                    id = cursor.getLong(0),
                    title = cursor.getString(1),
                    durationMs = cursor.getLong(2),
                    contentUri = Uri.parse(cursor.getString(3)),
                    path = cursor.getString(4),
                    mimeType = cursor.getStringOrNull(5),
                    dateAddedMs = cursor.getLong(6),
                    resolution = cursor.getStringOrNull(7)
                )
            }
        }
        LibraryCache(songs, videos)
    }
}

private fun android.database.Cursor.getStringOrNull(index: Int): String? =
    if (isNull(index)) null else getString(index)
