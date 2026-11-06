package com.omik.myapplication.data.metadata

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.images.ArtworkFactory
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Écrit les tags après édition explicite et validation d'une copie de travail.
 * Le remplacement par chemin est atomique; MediaStore est utilisé seulement après
 * l'autorisation système de l'utilisateur pour l'URI concernée.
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
        "mp3", "flac", "ogg", "m4a", "m4p", "m4b", "mp4", "wav", "wma", "aif", "aiff"
    )

    fun writeSafely(
        context: Context,
        source: File?,
        contentUri: Uri?,
        allowMediaStoreWrite: Boolean,
        title: String,
        artist: String,
        album: String,
        genre: String,
        artwork: File? = null
    ): Result {
        val resolver = context.contentResolver
        if ((source == null || !source.isFile) && contentUri == null) return Result.SOURCE_UNAVAILABLE
        val extension = source?.extension?.lowercase()?.takeIf { it.isNotBlank() }
            ?: extensionFromMime(resolver.getType(contentUri!!))
            ?: return Result.UNSUPPORTED_FORMAT
        if (extension !in extensionsSupportees) return Result.UNSUPPORTED_FORMAT

        val parent = source?.parentFile
        val remplacementDirectPossible = source != null && source.isFile && source.canRead() &&
            source.canWrite() && parent?.canWrite() == true
        if (!remplacementDirectPossible && (!allowMediaStoreWrite || contentUri == null)) {
            return if (source?.isFile == true || contentUri != null) Result.PERMISSION_REQUIRED
            else Result.SOURCE_UNAVAILABLE
        }

        val dossierTravail = if (remplacementDirectPossible) parent!! else context.cacheDir
        var temporaire: File? = null
        var sauvegardeOriginale: File? = null
        return try {
            temporaire = File.createTempFile(".kintana-", ".$extension", dossierTravail)
            if (source != null && source.isFile && source.canRead()) {
                source.inputStream().use { input ->
                    temporaire.outputStream().use { output -> input.copyTo(output) }
                }
            } else {
                copyFromUri(resolver, contentUri!!, temporaire)
            }

            val audio = AudioFileIO.read(temporaire)
            val tag = audio.tagOrCreateAndSetDefault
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

            audio.commit()
            AudioFileIO.read(temporaire)

            if (remplacementDirectPossible) {
                Files.move(
                    temporaire.toPath(),
                    source!!.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
                )
                temporaire = null
            } else {
                sauvegardeOriginale = File.createTempFile(".kintana-original-", ".$extension", context.cacheDir)
                if (source != null && source.isFile && source.canRead()) {
                    source.inputStream().use { input ->
                        sauvegardeOriginale.outputStream().use { output -> input.copyTo(output) }
                    }
                } else {
                    copyFromUri(resolver, contentUri!!, sauvegardeOriginale)
                }
                try {
                    replaceUri(resolver, contentUri!!, temporaire)
                    val verification = File.createTempFile(".kintana-check-", ".$extension", context.cacheDir)
                    try {
                        copyFromUri(resolver, contentUri, verification)
                        AudioFileIO.read(verification)
                    } finally {
                        verification.delete()
                    }
                    temporaire.delete()
                    temporaire = null
                } catch (writeError: Exception) {
                    // Tente de remettre les octets originaux si le fournisseur a tronqué le fichier.
                    runCatching { replaceUri(resolver, contentUri!!, sauvegardeOriginale!!) }
                    throw writeError
                }
            }
            Result.SUCCESS
        } catch (_: SecurityException) {
            Result.PERMISSION_REQUIRED
        } catch (_: UnsupportedOperationException) {
            Result.UNSUPPORTED_FORMAT
        } catch (_: Exception) {
            Result.WRITE_FAILED
        } finally {
            temporaire?.delete()
            sauvegardeOriginale?.delete()
        }
    }

    private fun copyFromUri(resolver: ContentResolver, uri: Uri, destination: File) {
        val input = resolver.openInputStream(uri) ?: throw IOException("Source audio inaccessible")
        input.use { stream ->
            destination.outputStream().use { output -> stream.copyTo(output) }
        }
    }

    private fun replaceUri(resolver: ContentResolver, uri: Uri, replacement: File) {
        val descriptor = resolver.openFileDescriptor(uri, "rwt")
            ?: throw IOException("Le fournisseur MediaStore n'a pas ouvert le fichier en écriture")
        descriptor.use { parcel: ParcelFileDescriptor ->
            val output = FileOutputStream(parcel.fileDescriptor)
            replacement.inputStream().use { input -> input.copyTo(output) }
            output.flush()
            output.fd.sync()
        }
    }

    private fun extensionFromMime(mimeType: String?): String? = when (mimeType?.lowercase()) {
        "audio/mpeg" -> "mp3"
        "audio/flac" -> "flac"
        "audio/ogg", "application/ogg" -> "ogg"
        "audio/mp4", "audio/x-m4a" -> "m4a"
        "audio/wav", "audio/x-wav" -> "wav"
        "audio/x-ms-wma" -> "wma"
        "audio/aiff", "audio/x-aiff" -> "aif"
        else -> null
    }
}
