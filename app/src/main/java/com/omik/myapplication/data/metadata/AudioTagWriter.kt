package com.omik.myapplication.data.metadata

import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.images.ArtworkFactory
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Écrit des tags uniquement après édition et validation d'une copie temporaire.
 * Le fichier source n'est remplacé que si le système accepte un déplacement atomique.
 */
object AudioTagWriter {

    enum class Result {
        SUCCESS,
        SOURCE_UNAVAILABLE,
        PERMISSION_REQUIRED,
        UNSUPPORTED_FORMAT,
        WRITE_FAILED
    }

    private val extensionsSupportees = setOf(
        "mp3", "flac", "ogg", "m4a", "m4p", "m4b", "mp4", "wav", "wma", "aif"
    )

    fun writeSafely(
        source: File?,
        title: String,
        artist: String,
        album: String,
        genre: String,
        artwork: File? = null
    ): Result {
        if (source == null || !source.isFile) return Result.SOURCE_UNAVAILABLE
        val extension = source.extension.lowercase()
        if (extension !in extensionsSupportees) return Result.UNSUPPORTED_FORMAT
        if (!source.canRead() || !source.canWrite()) return Result.PERMISSION_REQUIRED

        val parent = source.parentFile ?: return Result.SOURCE_UNAVAILABLE
        var temporaire: File? = null
        return try {
            // Temp placé dans le même répertoire pour que le remplacement puisse être atomique.
            temporaire = File.createTempFile(".kintana-", ".$extension", parent)
            source.copyTo(temporaire, overwrite = true)

            val fichierAudio = AudioFileIO.read(temporaire)
            val tag = fichierAudio.tagOrCreateAndSetDefault
            tag.setField(FieldKey.TITLE, title)
            tag.setField(FieldKey.ARTIST, artist)
            tag.setField(FieldKey.ALBUM, album)
            tag.setField(FieldKey.GENRE, genre)

            if (artwork != null) {
                if (!artwork.isFile || artwork.length() <= 0L) return Result.WRITE_FAILED
                val tagArtwork = ArtworkFactory.getNew()
                tagArtwork.setFromFile(artwork)
                tag.deleteArtworkField()
                tag.setField(tagArtwork)
            }

            fichierAudio.commit()

            // Relire la copie écrite avant toute opération qui touche au chemin d'origine.
            AudioFileIO.read(temporaire)
            Files.move(
                temporaire.toPath(),
                source.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING
            )
            temporaire = null
            Result.SUCCESS
        } catch (_: SecurityException) {
            Result.PERMISSION_REQUIRED
        } catch (_: UnsupportedOperationException) {
            Result.UNSUPPORTED_FORMAT
        } catch (_: Exception) {
            // Aucun remplacement non atomique de repli : la source reste intacte.
            Result.WRITE_FAILED
        } finally {
            temporaire?.delete()
        }
    }
}
