package com.omik.myapplication.data.lyrics

import com.omik.myapplication.data.model.Song
import com.omik.myapplication.data.network.NetworkAccessPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale

/** Résultat d'une recherche à la demande; aucun audio ni empreinte ne quitte l'appareil. */
sealed interface RemoteLyricsLookup {
    data class Found(val content: String) : RemoteLyricsLookup
    data object NotFound : RemoteLyricsLookup
    data object RateLimited : RemoteLyricsLookup
    data object Failed : RemoteLyricsLookup
}

/** Client LRCLIB minimal : une recherche explicite, un seul fallback, aucun balayage de bibliothèque. */
object RemoteLyricsRepository {
    private const val BASE_URL = "https://lrclib.net"
    private const val USER_AGENT = "KINTANA/1.3 (https://github.com/OMI-IK/Kintana)"
    private const val TIMEOUT_MS = 8_000
    private const val MAX_RESPONSE_BYTES = 512 * 1024

    suspend fun chercher(
        song: Song,
        networkPolicy: NetworkAccessPolicy,
    ): RemoteLyricsLookup = withContext(Dispatchers.IO) {
        if (song.title.isBlank() || song.artist.isBlank() ||
            song.title.equals("Lecture en cours", ignoreCase = true) ||
            song.artist.equals("Artiste inconnu", ignoreCase = true)
        ) {
            return@withContext RemoteLyricsLookup.NotFound
        }

        try {
            val params = buildList {
                add("artist_name" to song.artist)
                add("track_name" to song.title)
                song.album.takeIf { it.isNotBlank() && !it.equals("Album inconnu", ignoreCase = true) }
                    ?.let { add("album_name" to it) }
                song.durationMs.takeIf { it > 0L }
                    ?.let { add("duration" to (((it + 500L) / 1_000L).toString())) }
            }.joinToString("&") { (key, value) ->
                "$key=${URLEncoder.encode(value, Charsets.UTF_8.name())}"
            }

            val direct = request("/api/get?$params", networkPolicy)
            when (direct.status) {
                200 -> {
                    val record = JSONObject(direct.body)
                    val lyrics = recordLyrics(record)
                    if (lyrics != null && matches(song, record)) {
                        return@withContext RemoteLyricsLookup.Found(lyrics)
                    }
                }
                429 -> return@withContext RemoteLyricsLookup.RateLimited
                404 -> Unit // Repli vers la recherche par mots-clés.
                else -> return@withContext RemoteLyricsLookup.Failed
            }

            val query = URLEncoder.encode("${song.artist} ${song.title}", Charsets.UTF_8.name())
            val search = request("/api/search?q=$query", networkPolicy)
            when (search.status) {
                200 -> {
                    val records = JSONArray(search.body)
                    val candidates = (0 until records.length())
                        .mapNotNull { index -> records.optJSONObject(index) }
                        .filter { matches(song, it) }
                    val best = candidates.minByOrNull { durationDifferenceSeconds(song, it) }
                    val lyrics = best?.let(::recordLyrics)
                    if (lyrics != null) RemoteLyricsLookup.Found(lyrics) else RemoteLyricsLookup.NotFound
                }
                404 -> RemoteLyricsLookup.NotFound
                429 -> RemoteLyricsLookup.RateLimited
                else -> RemoteLyricsLookup.Failed
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            RemoteLyricsLookup.Failed
        }
    }

    private fun request(path: String, networkPolicy: NetworkAccessPolicy): HttpResponse {
        // Respecte le réglage « Wi-Fi uniquement » et utilise la Network validée.
        val network = networkPolicy.activeValidatedNetwork() ?: return HttpResponse(-1, "")
        val connection = (network.openConnection(URL(BASE_URL + path)) as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            useCaches = false
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        return try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { readBoundedText(it) }.orEmpty()
            HttpResponse(status, body)
        } finally {
            connection.disconnect()
        }
    }

    /** Lit au plus [MAX_RESPONSE_BYTES] : null si la réponse est trop grande. */
    private fun readBoundedText(input: InputStream): String? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (out.size() + read > MAX_RESPONSE_BYTES) return null
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun recordLyrics(record: JSONObject): String? {
        if (record.optBoolean("instrumental", false)) return null
        return record.optString("syncedLyrics").takeIf { it.isNotBlank() }
            ?: record.optString("plainLyrics").takeIf { it.isNotBlank() }
    }

    private fun matches(song: Song, record: JSONObject): Boolean {
        val expectedTitle = normaliser(song.title)
        val returnedTitle = normaliser(record.optString("trackName", record.optString("name")))
        val expectedArtist = normaliser(song.artist)
        val returnedArtist = normaliser(record.optString("artistName"))
        if (expectedTitle.isBlank() || returnedTitle != expectedTitle ||
            expectedArtist.isBlank() || returnedArtist.isBlank()
        ) return false
        return returnedArtist == expectedArtist ||
            returnedArtist.contains(expectedArtist) || expectedArtist.contains(returnedArtist)
    }

    private fun durationDifferenceSeconds(song: Song, record: JSONObject): Long {
        if (song.durationMs <= 0L) return 0L
        val returned = record.optDouble("duration", 0.0).toLong()
        if (returned <= 0L) return Long.MAX_VALUE
        return kotlin.math.abs(returned - ((song.durationMs + 500L) / 1_000L))
    }

    private fun normaliser(value: String): String = Normalizer
        .normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace(Regex("[^a-z0-9]"), "")

    private data class HttpResponse(val status: Int, val body: String)
}
