package com.omik.myapplication.data.metadata

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

object AudioFileRenamer {
    enum class Status {
        RENAMED,
        ALREADY_MATCHED,
        PERMISSION_REQUIRED,
        SOURCE_UNAVAILABLE,
        INVALID_TITLE,
        NAME_CONFLICT,
        FAILED
    }

    data class Result(
        val status: Status,
        val newPath: String? = null,
        val displayName: String? = null,
        /** Un fichier de paroles voisin existait mais n'a pas pu être renommé. */
        val lyricsSidecarRenameFailed: Boolean = false
    )

    private val invalidCharacters = Regex("""[\\/:*?"<>|\p{Cntrl}]""")

    fun desiredDisplayName(title: String, currentDisplayName: String): String? {
        val extension = currentDisplayName.substringAfterLast('.', "")
            .takeIf { it.isNotBlank() && currentDisplayName.lastIndexOf('.') > 0 }
        val meaningfulText = title.trim().replace(invalidCharacters, "").trim().trimEnd('.', ' ')
        if (meaningfulText.isBlank()) return null
        var baseName = title.trim().replace(invalidCharacters, "-").trim().trimEnd('.', ' ').take(180)
        if (extension != null && baseName.endsWith(".$extension", ignoreCase = true)) {
            baseName = baseName.dropLast(extension.length + 1).trimEnd('.', ' ')
        }
        if (baseName.isBlank()) return null
        return if (extension == null) baseName else "$baseName.$extension"
    }

    fun renameToTitle(
        context: Context,
        source: File?,
        contentUri: Uri?,
        title: String,
        allowMediaStoreWrite: Boolean
    ): Result {
        if (title.isBlank()) return Result(Status.INVALID_TITLE)
        val resolver = context.contentResolver
        val mediaUri = contentUri?.takeIf { it.scheme == "content" && it.authority == "media" }
        val requiresConsent = MediaStoreWritePermission.isRequired(
            Build.VERSION.SDK_INT,
            mediaUri?.scheme,
            mediaUri?.authority
        )
        if (requiresConsent && !allowMediaStoreWrite) return Result(Status.PERMISSION_REQUIRED)

        val currentName = mediaUri?.let {
            queryValue(resolver, it, MediaStore.MediaColumns.DISPLAY_NAME)?.takeIf(String::isNotBlank)
        } ?: source?.name ?: return Result(Status.SOURCE_UNAVAILABLE)
        val targetName = desiredDisplayName(title, currentName) ?: return Result(Status.INVALID_TITLE)
        val currentPath = mediaUri?.let {
            queryValue(resolver, it, MediaStore.MediaColumns.DATA)?.takeIf(String::isNotBlank)
        } ?: source?.absolutePath
        if (currentName == targetName) return Result(Status.ALREADY_MATCHED, currentPath, currentName)

        val sourceFile = currentPath?.let(::File) ?: source
        val destination = sourceFile?.parentFile?.let { File(it, targetName) }
        if (destination != null && destination.exists() &&
            sourceFile?.canonicalFile?.path != destination.canonicalFile.path
        ) return Result(Status.NAME_CONFLICT, currentPath, currentName)

        if (mediaUri != null) {
            return try {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, targetName)
                }
                if (resolver.update(mediaUri, values, null, null) <= 0) {
                    return Result(Status.FAILED, currentPath, currentName)
                }
                val actualName = queryValue(resolver, mediaUri, MediaStore.MediaColumns.DISPLAY_NAME) ?: targetName
                val providerPath = queryValue(resolver, mediaUri, MediaStore.MediaColumns.DATA)
                val actualPath = providerPath?.takeIf { File(it).name == actualName }
                    ?: sourceFile?.parentFile?.let { File(it, actualName).absolutePath }
                    ?: providerPath
                if (actualName != currentName) {
                    Result(
                        Status.RENAMED,
                        actualPath,
                        actualName,
                        lyricsSidecarRenameFailed = !renommerSidecarsParoles(sourceFile, currentName, actualName)
                    )
                } else {
                    Result(Status.FAILED, currentPath, currentName)
                }
            } catch (_: SecurityException) {
                Result(Status.PERMISSION_REQUIRED, currentPath, currentName)
            } catch (_: Exception) {
                Result(Status.FAILED, currentPath, currentName)
            }
        }

        if (sourceFile == null || !sourceFile.isFile) return Result(Status.SOURCE_UNAVAILABLE, currentPath, currentName)
        val parent = sourceFile.parentFile ?: return Result(Status.SOURCE_UNAVAILABLE, currentPath, currentName)
        if (!sourceFile.canWrite() || !parent.canWrite()) return Result(Status.PERMISSION_REQUIRED, currentPath, currentName)
        val target = destination ?: File(parent, targetName)
        if (target.exists()) return Result(Status.NAME_CONFLICT, currentPath, currentName)
        return try {
            Files.move(sourceFile.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
            MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), null, null)
            Result(
                Status.RENAMED,
                target.absolutePath,
                targetName,
                lyricsSidecarRenameFailed = !renommerSidecarsParoles(sourceFile, currentName, targetName)
            )
        } catch (_: SecurityException) {
            Result(Status.PERMISSION_REQUIRED, currentPath, currentName)
        } catch (_: Exception) {
            Result(Status.FAILED, currentPath, currentName)
        }
    }

    private fun queryValue(
        resolver: android.content.ContentResolver,
        uri: Uri,
        column: String
    ): String? = runCatching {
        resolver.query(uri, arrayOf(column), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    /**
     * Renomme les fichiers de paroles voisins (.lrc/.txt) pour qu'ils gardent le
     * même nom de base que l'audio. Retourne faux si un sidecar existant n'a pas
     * pu être renommé (par exemple s'il existe déjà un fichier du même nom).
     */
    private fun renommerSidecarsParoles(
        audioFile: File?,
        ancienNomAudio: String,
        nouveauNomAudio: String
    ): Boolean {
        val parent = audioFile?.parentFile ?: return true
        val ancienneBase = ancienNomAudio.substringBeforeLast('.', ancienNomAudio)
        val nouvelleBase = nouveauNomAudio.substringBeforeLast('.', nouveauNomAudio)
        if (ancienneBase == nouvelleBase) return true
        var succes = true
        parent.listFiles()?.forEach { sidecar ->
            if (!sidecar.isFile || sidecar.extension.lowercase() !in setOf("lrc", "txt") ||
                !sidecar.nameWithoutExtension.equals(ancienneBase, ignoreCase = true)
            ) {
                return@forEach
            }
            val cible = File(parent, "$nouvelleBase.${sidecar.extension}")
            if (cible.exists() || !sidecar.renameTo(cible)) succes = false
        }
        return succes
    }
}
