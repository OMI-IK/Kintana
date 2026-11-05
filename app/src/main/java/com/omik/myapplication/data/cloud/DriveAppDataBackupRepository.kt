package com.omik.myapplication.data.cloud

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID

private const val BACKUP_NAME_PREFIX = "kintana-backup_"

/**
 * REST-only Drive appDataFolder backup transport. All blocking HTTP and stream I/O is
 * isolated on Dispatchers.IO, so offline/local playback never waits on Drive from its
 * calling thread.
 *
 * The caller serializes its local backup to bytes. No local state is changed by restore;
 * the caller owns validation and applying the returned bytes.
 */
class DriveAppDataBackupRepository(
    private val authorization: DriveAuthorizationManager
) {
    /** Creates a new timestamped file; this class never updates or deletes an existing file. */
    suspend fun createBackup(user: GoogleUser, bytes: ByteArray): DriveBackupFile {
        if (bytes.isEmpty()) throw DriveBackupException("La sauvegarde est vide.")
        if (bytes.size > MAX_DRIVE_BACKUP_BYTES) {
            throw DriveBackupException("La sauvegarde dépasse la limite de 10 Mio.")
        }
        return withAuthorization(user) { token -> DriveAppDataRest(token).createBackup(bytes) }
    }

    /** Lists KINTANA backup files, newest first. */
    suspend fun listBackups(user: GoogleUser): List<DriveBackupFile> =
        withAuthorization(user) { token -> DriveAppDataRest(token).listBackups() }

    /** Downloads the newest KINTANA backup; returns bytes without applying them locally. */
    suspend fun restoreLatestBackup(user: GoogleUser): RestoredDriveBackup =
        withAuthorization(user) { token ->
            val rest = DriveAppDataRest(token)
            val latest = rest.listBackups().firstOrNull()
                ?: throw DriveBackupException("Aucune sauvegarde KINTANA n’a été trouvée dans Drive.")
            RestoredDriveBackup(latest, rest.download(latest))
        }

    /** Downloads a selected item from [listBackups], without modifying local data. */
    suspend fun restoreBackup(user: GoogleUser, backup: DriveBackupFile): RestoredDriveBackup {
        if (backup.id.isBlank() || !backup.name.startsWith(BACKUP_NAME_PREFIX)) {
            throw DriveBackupException("Ce fichier n’est pas une sauvegarde KINTANA reconnue.")
        }
        return withAuthorization(user) { token ->
            RestoredDriveBackup(backup, DriveAppDataRest(token).download(backup))
        }
    }

    private suspend fun <T> withAuthorization(
        user: GoogleUser,
        operation: suspend (String) -> T
    ): T = authorization.withAccessToken(user) { token ->
        try {
            operation(token)
        } catch (error: DriveBackupException) {
            if (error.httpStatus == 401) authorization.clearGrantAfterUnauthorizedResponse(user)
            throw error
        }
    }
}

private class DriveAppDataRest(private val accessToken: String) {
    suspend fun createBackup(bytes: ByteArray): DriveBackupFile = withContext(Dispatchers.IO) {
        val timestamp = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmssSSS'Z'")
            .withZone(ZoneOffset.UTC)
            .format(Instant.now())
        // Random suffix prevents a same-millisecond collision; Drive files are append-only here.
        val fileName = "${BACKUP_NAME_PREFIX}${timestamp}_${UUID.randomUUID()}.bin"
        val metadata = JSONObject()
            .put("name", fileName)
            .put("mimeType", "application/octet-stream")
            .put("parents", JSONArray().put("appDataFolder"))
        val boundary = "kintana_${UUID.randomUUID().toString().replace("-", "")}"
        val connection = openConnection(
            "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=" +
                encode("id,name,createdTime,size,mimeType"),
            "POST"
        )
        try {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
            connection.setFixedLengthStreamingMode(
                multipartLength(boundary, metadata.toString().toByteArray(Charsets.UTF_8), bytes.size)
            )
            connection.outputStream.use { output ->
                output.write("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n".toByteArray())
                output.write(metadata.toString().toByteArray(Charsets.UTF_8))
                output.write("\r\n--$boundary\r\nContent-Type: application/octet-stream\r\nContent-Transfer-Encoding: binary\r\n\r\n".toByteArray())
                output.write(bytes)
                output.write("\r\n--$boundary--\r\n".toByteArray())
            }
            parseFile(readJsonResponse(connection))
        } catch (error: DriveBackupException) {
            throw error
        } catch (error: IOException) {
            throw DriveBackupException("Connexion à Google Drive impossible. Vérifiez votre réseau et réessayez.", error)
        } finally {
            connection.disconnect()
        }
    }

    suspend fun listBackups(): List<DriveBackupFile> = withContext(Dispatchers.IO) {
        try {
            val found = mutableListOf<DriveBackupFile>()
            var pageToken: String? = null
            var pageCount = 0
            do {
                if (++pageCount > MAX_LIST_PAGES) {
                    throw DriveBackupException("Trop de sauvegardes Drive pour terminer le listage.")
                }
                val query = buildString {
                    append("q=")
                    append(encode("'appDataFolder' in parents and trashed = false and name contains '$BACKUP_NAME_PREFIX'"))
                    append("&spaces=appDataFolder&pageSize=1000")
                    append("&orderBy=createdTime%20desc&fields=")
                    append(encode("nextPageToken,files(id,name,createdTime,size,mimeType)"))
                    if (!pageToken.isNullOrBlank()) append("&pageToken=").append(encode(pageToken))
                }
                val connection = openConnection("https://www.googleapis.com/drive/v3/files?$query", "GET")
                val response = try {
                    readJsonResponse(connection)
                } finally {
                    connection.disconnect()
                }
                val files = response.optJSONArray("files") ?: JSONArray()
                for (index in 0 until files.length()) {
                    val json = files.optJSONObject(index) ?: continue
                    val file = parseFile(json)
                    if (file.name.startsWith(BACKUP_NAME_PREFIX) && file.name.endsWith(".bin")) {
                        found += file
                    }
                }
                pageToken = response.optString("nextPageToken").takeIf { it.isNotBlank() }
            } while (pageToken != null)

            found.sortedByDescending { file ->
                runCatching { Instant.parse(file.createdTime) }.getOrDefault(Instant.EPOCH)
            }
        } catch (error: DriveBackupException) {
            throw error
        } catch (error: IOException) {
            throw DriveBackupException("Lecture des sauvegardes Google Drive impossible. Vérifiez votre réseau et réessayez.", error)
        }
    }

    suspend fun download(file: DriveBackupFile): ByteArray = withContext(Dispatchers.IO) {
        if (file.sizeBytes != null && file.sizeBytes > MAX_DRIVE_BACKUP_BYTES) {
            throw DriveBackupException("Cette sauvegarde dépasse la limite de restauration de 10 Mio.")
        }
        val connection = openConnection(
            "https://www.googleapis.com/drive/v3/files/${Uri.encode(file.id)}?alt=media",
            "GET"
        )
        try {
            val status = connection.responseCode
            if (status !in 200..299) throw apiFailure(connection, status)
            connection.inputStream.use { input ->
                val initialCapacity = minOf(file.sizeBytes?.toInt() ?: 8192, MAX_DRIVE_BACKUP_BYTES)
                val output = ByteArrayOutputStream(initialCapacity)
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_DRIVE_BACKUP_BYTES) {
                        throw DriveBackupException("Cette sauvegarde dépasse la limite de restauration de 10 Mio.")
                    }
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
        } catch (error: DriveBackupException) {
            throw error
        } catch (error: IOException) {
            throw DriveBackupException("Téléchargement Google Drive interrompu. Vérifiez votre réseau et réessayez.", error)
        } finally {
            connection.disconnect()
        }
    }

    private fun openConnection(url: String, method: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Accept", "application/json")
            useCaches = false
        }

    private fun readJsonResponse(connection: HttpURLConnection): JSONObject {
        val status = connection.responseCode
        if (status !in 200..299) throw apiFailure(connection, status)
        val bytes = connection.inputStream.use { it.readLimited(MAX_RESPONSE_BYTES) }
        return try {
            JSONObject(bytes.toString(Charsets.UTF_8))
        } catch (error: Exception) {
            throw DriveBackupException("Google Drive a renvoyé une réponse illisible.", error)
        }
    }

    private fun apiFailure(connection: HttpURLConnection, status: Int): DriveBackupException {
        // Read only a small response prefix; never include request headers or token values.
        val serverMessage = runCatching {
            connection.errorStream?.use { stream ->
                val json = JSONObject(stream.readLimited(MAX_ERROR_BYTES).toString(Charsets.UTF_8))
                json.optJSONObject("error")?.optString("message")
            }
        }.getOrNull()
        val readable = when (status) {
            401 -> "L’autorisation Drive a expiré. Relancez l’action pour autoriser le compte."
            403 -> "Google Drive a refusé l’accès. Vérifiez que Drive API est activée et que le compte a autorisé les sauvegardes."
            404 -> "La sauvegarde Drive est introuvable ou n’est plus disponible."
            429 -> "Google Drive limite temporairement les requêtes. Réessayez plus tard."
            in 500..599 -> "Google Drive rencontre un problème temporaire. Réessayez plus tard."
            else -> "Google Drive a refusé l’opération (erreur $status)."
        }
        val hint = serverMessage?.replace(Regex("[\\r\\n\\t]+"), " ")?.take(160)
        val suffix = if (status in 400..499 && !hint.isNullOrBlank()) " Détail : $hint" else ""
        return DriveBackupException("$readable$suffix [HTTP $status]", httpStatus = status)
    }

    private fun parseFile(json: JSONObject): DriveBackupFile {
        val id = json.optString("id")
        val name = json.optString("name")
        if (id.isBlank() || name.isBlank()) {
            throw DriveBackupException("Google Drive a renvoyé une sauvegarde sans identifiant ou nom.")
        }
        val size = json.optString("size").toLongOrNull()
        return DriveBackupFile(
            id = id,
            name = name,
            createdTime = json.optString("createdTime"),
            sizeBytes = size,
            mimeType = json.optString("mimeType").takeIf { it.isNotBlank() }
        )
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

    private fun multipartLength(boundary: String, metadata: ByteArray, payloadLength: Int): Long {
        val first = "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n".toByteArray()
        val second = "\r\n--$boundary\r\nContent-Type: application/octet-stream\r\nContent-Transfer-Encoding: binary\r\n\r\n".toByteArray()
        val end = "\r\n--$boundary--\r\n".toByteArray()
        return first.size.toLong() + metadata.size + second.size + payloadLength + end.size
    }

    private fun java.io.InputStream.readLimited(maxBytes: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            total += count
            if (total > maxBytes) throw DriveBackupException("La réponse de Google Drive est trop volumineuse.")
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 30_000
        const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024
        const val MAX_ERROR_BYTES = 16 * 1024
        const val MAX_LIST_PAGES = 100
    }
}
