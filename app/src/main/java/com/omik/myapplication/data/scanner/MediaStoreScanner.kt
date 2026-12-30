package com.omik.myapplication.data.scanner

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.omik.myapplication.data.db.KintanaDb
import com.omik.myapplication.data.model.Song
import com.omik.myapplication.data.model.Video
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaStoreScanner(private val context: Context) {

    private val db = KintanaDb.getInstance(context)

    suspend fun scanSongs(): List<Song> = withContext(Dispatchers.IO) {
        val ratings = db.getAllRatingRecords().associateBy { it.songId }
        val stats = db.getAllStats()
        val overrides = db.getAllMetadataOverrides()
        val classifications = db.getAllContentClassifications()
        val genres = chargerGenres()

        val songs = mutableListOf<Song>()
        val albumArtsByAlbumId = mutableMapOf<Long, Uri?>()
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
                    val albumArtUri = coverPath?.let { Uri.fromFile(File(it)) } ?: run {
                        if (albumArtsByAlbumId.containsKey(albumId)) {
                            albumArtsByAlbumId[albumId]
                        } else {
                            val availableArt = runCatching {
                                context.contentResolver.openAssetFileDescriptor(mediaStoreAlbumArtUri, "r")
                                    ?.use { mediaStoreAlbumArtUri }
                            }.getOrNull()
                            albumArtsByAlbumId[albumId] = availableArt
                            availableArt
                        }
                    }

                    val rating = ratings[id]
                    val stat = stats[id]
                    val playCount = stat?.first ?: 0
                    val lastPlayed = stat?.second ?: 0L

                    songs.add(
                        Song(
                            id = id,
                            title = title,
                            artist = com.omik.myapplication.data.metadata.MetadataNormalization.normalizeArtist(artist, songs.map { it.artist }),
                            album = album,
                            genre = com.omik.myapplication.data.metadata.MetadataNormalization.normalizeGenre(genre, emptyList()),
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
        songs
    }

    suspend fun scanVideos(): List<Video> = withContext(Dispatchers.IO) {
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
        videos
    }

    /**
     * Construit la correspondance morceau -> genre à partir de MediaStore.
     * Un morceau peut appartenir à plusieurs genres : on conserve le premier.
     */
    private fun chargerGenres(): Map<Long, String> {
        val map = mutableMapOf<Long, String>()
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
                    val genreId = genreCursor.getLong(genreIdCol)
                    val genreName = genreCursor.getString(genreNameCol)?.takeIf { it.isNotBlank() } ?: continue
                    val membersUri = MediaStore.Audio.Genres.Members.getContentUri("external", genreId)
                    context.contentResolver.query(
                        membersUri,
                        arrayOf(MediaStore.Audio.Media._ID),
                        null, null, null
                    )?.use { membersCursor ->
                        val songIdCol = membersCursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                        while (membersCursor.moveToNext()) {
                            val songId = membersCursor.getLong(songIdCol)
                            if (!map.containsKey(songId)) map[songId] = genreName
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return map
    }
}
