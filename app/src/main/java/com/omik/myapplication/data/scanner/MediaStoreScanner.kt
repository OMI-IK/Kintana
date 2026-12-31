package com.omik.myapplication.data.scanner

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import com.omik.myapplication.BuildConfig
import com.omik.myapplication.data.db.KintanaDb
import com.omik.myapplication.data.metadata.MetadataNormalization
import com.omik.myapplication.data.model.Song
import com.omik.myapplication.data.model.Video
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext

/** Requêtes « membres d'un genre » simultanées : borné pour ne pas saturer MediaProvider. */
private const val MAX_GENRE_QUERIES_PARALLELES = 4

class MediaStoreScanner(private val context: Context) {

    private val db = KintanaDb.getInstance(context)

    /**
     * Empreinte légère de la bibliothèque MediaStore (identifiants + dates de
     * modification), lue sans construire les morceaux ni interroger les genres.
     * Si elle est identique à celle du dernier scan, le scan complet est inutile.
     */
    suspend fun empreinteBibliotheque(): String? = withContext(Dispatchers.IO) {
        runCatching {
            fun empreinte(uri: Uri, selection: String?): String {
                val entrees = mutableListOf<Pair<Long, Long>>()
                val colonnes = arrayOf(
                    MediaStore.MediaColumns._ID,
                    MediaStore.MediaColumns.DATE_MODIFIED
                )
                context.contentResolver.query(uri, colonnes, selection, null, null)?.use { cursor ->
                    while (cursor.moveToNext()) {
                        entrees += cursor.getLong(0) to cursor.getLong(1)
                    }
                }
                return empreinteMediaStore(entrees)
            }
            val selectionAudio =
                "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.IS_PODCAST} != 0"
            "a=" + empreinte(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, selectionAudio) +
                ";v=" + empreinte(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, null)
        }.getOrNull()
    }

    suspend fun scanSongs(): List<Song> = withContext(Dispatchers.IO) {
        val debutMs = SystemClock.elapsedRealtime()
        val ratings = db.getAllRatingRecords().associateBy { it.songId }
        val stats = db.getAllStats()
        val overrides = db.getAllMetadataOverrides()
        val classifications = db.getAllContentClassifications()
        val genres = chargerGenres()

        val songs = mutableListOf<Song>()
        val artistNormalizer = MetadataNormalization.ArtistNormalizer()
        val uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DATE_ADDED
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.IS_PODCAST} != 0"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

        try {
            context.contentResolver.query(uri, projection, selection, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val override = overrides[id]

                    val titreBrut = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: "Inconnu"
                    val artisteBrut = cursor.getString(artistCol)?.takeIf { it.isNotBlank() } ?: "Artiste inconnu"
                    val albumBrut = cursor.getString(albumCol)?.takeIf { it.isNotBlank() } ?: "Album inconnu"

                    val title = override?.title?.takeIf { it.isNotBlank() } ?: titreBrut
                    val artist = when {
                        !override?.artist.isNullOrBlank() -> override.artist!!
                        artisteBrut == "<unknown>" -> "Artiste inconnu"
                        else -> artisteBrut
                    }
                    val album = override?.album?.takeIf { it.isNotBlank() } ?: albumBrut
                    val genre = when {
                        !override?.genre.isNullOrBlank() -> override.genre!!
                        genres[id] != null -> genres[id]!!
                        else -> "Genre inconnu"
                    }

                    val duration = cursor.getLong(durationCol)
                    val albumId = cursor.getLong(albumIdCol)
                    val chemin = cursor.getString(dataCol)

                    val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    val mediaStoreAlbumArtUri = ContentUris.withAppendedId(
                        Uri.parse("content://media/external/audio/albumart"),
                        albumId
                    )
                    val coverPath = override?.coverPath?.takeIf { File(it).isFile }
                    // La pochette MediaStore n'est plus ouverte pendant le scan : on transmet
                    // l'URI et Coil gère le chargement (et le repli visuel) à l'affichage.
                    val albumArtUri = coverPath?.let { Uri.fromFile(File(it)) } ?: mediaStoreAlbumArtUri

                    val rating = ratings[id]
                    val stat = stats[id]
                    val playCount = stat?.first ?: 0
                    val lastPlayed = stat?.second ?: 0L

                    songs.add(
                        Song(
                            id = id,
                            title = title,
                            artist = artistNormalizer.normalize(artist),
                            album = album,
                            genre = MetadataNormalization.normalizeGenre(genre, emptyList()),
                            releaseType = override?.releaseType,
                            durationMs = duration,
                            contentUri = contentUri,
                            albumArtUri = albumArtUri,
                            coverPath = coverPath,
                            path = chemin,
                            rating = rating?.rating ?: 0.0f,
                            playCount = playCount,
                            lastPlayed = lastPlayed,
                            contentClassification = classifications[id],
                            dateAddedMs = cursor.getLong(dateAddedCol) * 1_000L,
                            titleManuallyEdited = !override?.title.isNullOrBlank(),
                            artistManuallyEdited = !override?.artist.isNullOrBlank(),
                            ratingUpdatedAtMs = rating?.timestamp ?: 0L
                        )
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        if (BuildConfig.DEBUG) {
            Log.d("KintanaScan", "scanSongs: ${songs.size} morceaux en ${SystemClock.elapsedRealtime() - debutMs} ms")
        }
        songs
    }

    suspend fun scanVideos(): List<Video> = withContext(Dispatchers.IO) {
        val debutMs = SystemClock.elapsedRealtime()
        val videos = mutableListOf<Video>()
        val uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.RESOLUTION
        )
        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

        try {
            context.contentResolver.query(uri, projection, null, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATA)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val resolutionCol = cursor.getColumnIndex(MediaStore.Video.Media.RESOLUTION)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol) ?: "Vidéo"
                    val duration = cursor.getLong(durationCol)
                    val path = cursor.getString(dataCol) ?: ""
                    val mime = cursor.getString(mimeCol)
                    val contentUri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)

                    videos.add(
                        Video(
                            id = id,
                            title = title,
                            durationMs = duration,
                            contentUri = contentUri,
                            path = path,
                            mimeType = mime,
                            dateAddedMs = cursor.getLong(dateAddedCol) * 1_000L,
                            resolution = resolutionCol.takeIf { it >= 0 }?.let { cursor.getString(it) }
                        )
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        if (BuildConfig.DEBUG) {
            Log.d("KintanaScan", "scanVideos: ${videos.size} vidéos en ${SystemClock.elapsedRealtime() - debutMs} ms")
        }
        videos
    }

    /**
     * Construit la correspondance morceau -> genre à partir de MediaStore.
     * Un morceau peut appartenir à plusieurs genres : on conserve le premier.
     *
     * MediaStore n'expose pas de requête globale pour les appartenances : il faut
     * une requête « Members » par genre. Elles sont exécutées en parallèle borné
     * puis fusionnées dans l'ordre des genres, ce qui conserve exactement le
     * résultat « premier genre gagnant » tout en évitant N allers-retours en série.
     */
    private suspend fun chargerGenres(): Map<Long, String> = withContext(Dispatchers.IO) {
        val debutMs = SystemClock.elapsedRealtime()
        val genres = mutableListOf<Pair<Long, String>>()
        try {
            val genresUri = MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI
            context.contentResolver.query(
                genresUri,
                arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME),
                null, null, null
            )?.use { genreCursor ->
                val genreIdCol = genreCursor.getColumnIndexOrThrow(MediaStore.Audio.Genres._ID)
                val genreNameCol = genreCursor.getColumnIndexOrThrow(MediaStore.Audio.Genres.NAME)
                while (genreCursor.moveToNext()) {
                    val genreName = genreCursor.getString(genreNameCol)?.takeIf { it.isNotBlank() } ?: continue
                    genres += genreCursor.getLong(genreIdCol) to genreName
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        if (genres.isEmpty()) return@withContext emptyMap()

        val parallelisme = minOf(MAX_GENRE_QUERIES_PARALLELES, genres.size)
        val idsParGenre = arrayOfNulls<List<Long>>(genres.size)
        withContext(Dispatchers.IO.limitedParallelism(parallelisme)) {
            genres.mapIndexed { index, (genreId, _) ->
                async {
                    idsParGenre[index] = runCatching {
                        val ids = mutableListOf<Long>()
                        val membersUri = MediaStore.Audio.Genres.Members.getContentUri("external", genreId)
                        context.contentResolver.query(
                            membersUri,
                            arrayOf(MediaStore.Audio.Media._ID),
                            null, null, null
                        )?.use { membersCursor ->
                            val songIdCol = membersCursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                            while (membersCursor.moveToNext()) ids += membersCursor.getLong(songIdCol)
                        }
                        ids
                    }.getOrDefault(emptyList())
                }
            }.awaitAll()
        }
        val map = fusionnerGenres(genres, idsParGenre.map { it.orEmpty() })
        if (BuildConfig.DEBUG) {
            Log.d(
                "KintanaScan",
                "genres: ${genres.size} genres, ${map.size} associations en ${SystemClock.elapsedRealtime() - debutMs} ms"
            )
        }
        map
    }
}

/**
 * Fusionne les identifiants de morceaux par genre en conservant le premier genre
 * rencontré pour chaque morceau (même règle que l'ancien parcours séquentiel).
 */
internal fun fusionnerGenres(
    genres: List<Pair<Long, String>>,
    idsParGenre: List<List<Long>>
): Map<Long, String> {
    val map = HashMap<Long, String>()
    genres.forEachIndexed { index, (_, genreName) ->
        idsParGenre.getOrNull(index)?.forEach { songId ->
            if (!map.containsKey(songId)) map[songId] = genreName
        }
    }
    return map
}

/**
 * Empreinte indépendante de l'ordre des lignes : toute addition, suppression
 * ou modification de date change le résultat.
 */
internal fun empreinteMediaStore(entrees: List<Pair<Long, Long>>): String {
    var sommeIds = 0L
    var sommeModifs = 0L
    var maxModif = 0L
    entrees.forEach { (id, modifie) ->
        sommeIds += id
        sommeModifs += modifie
        if (modifie > maxModif) maxModif = modifie
    }
    return "${entrees.size}:$sommeIds:$sommeModifs:$maxModif"
}
