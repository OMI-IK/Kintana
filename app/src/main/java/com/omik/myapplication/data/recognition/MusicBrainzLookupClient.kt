package com.omik.myapplication.data.recognition

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

/** A catalogue entry returned by MusicBrainz after checking Gemini's audio-based guess. */
data class MusicBrainzMatch(
    val title: String,
    val artist: String,
    val album: String,
    val releaseType: String,
    val url: String,
    val releaseGroupMbid: String? = null
)

sealed class MusicBrainzResult {
    data class Success(val matches: List<MusicBrainzMatch>) : MusicBrainzResult()
    data class Failure(val message: String) : MusicBrainzResult()
}

/** Public MusicBrainz recording search. One request per second maximum, bound to validated Wi-Fi. */
class MusicBrainzLookupClient(context: Context) {
    private val connectivity = context.applicationContext
        .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    suspend fun lookup(guess: GeminiAudioGuess): MusicBrainzResult = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        val title = guess.title?.trim().orEmpty()
        val artist = guess.artist?.trim().orEmpty()
        if (title.isBlank() || artist.isBlank()) return@withContext MusicBrainzResult.Success(emptyList())
        val manager = connectivity ?: return@withContext MusicBrainzResult.Failure("Le service MusicBrainz est indisponible.")
        val network = manager.activeNetwork ?: return@withContext MusicBrainzResult.Failure("Aucun Wi-Fi actif; aucune recherche catalogue n’a été envoyée.")
        if (!validatedWifi(manager, network)) return@withContext MusicBrainzResult.Failure("La recherche MusicBrainz est limitée au Wi-Fi validé.")

        synchronized(rateLock) {
            val wait = (lastRequestAtMs + 1_100L - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            if (wait > 0L) {
                // Delay outside the monitor below to preserve cancellation and avoid blocking another caller.
                pendingDelayMs = maxOf(pendingDelayMs, wait)
            }
        }
        val wait = synchronized(rateLock) { pendingDelayMs.also { pendingDelayMs = 0L } }
        if (wait > 0L) delay(wait)
        currentCoroutineContext().ensureActive()
        if (!validatedWifi(manager, network)) return@withContext MusicBrainzResult.Failure("Le Wi-Fi s’est interrompu avant la recherche; aucun autre réseau n’a été utilisé.")
        synchronized(rateLock) { lastRequestAtMs = SystemClock.elapsedRealtime() }

        val query = "recording:\"${escapeLucene(title)}\" AND artist:\"${escapeLucene(artist)}\""
        val url = URL(
            "https://musicbrainz.org/ws/2/recording/?query=${URLEncoder.encode(query, Charsets.UTF_8.name())}" +
                "&fmt=json&limit=5&inc=artists+releases+release-groups"
        )
        var connection: HttpsURLConnection? = null
        try {
            val opened = network.openConnection(url)
            if (opened !is HttpsURLConnection) return@withContext MusicBrainzResult.Failure("MusicBrainz n’a pas fourni une connexion HTTPS sécurisée.")
            connection = opened
            connection.requestMethod = "GET"
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", USER_AGENT)
            currentCoroutineContext().ensureActive()
            if (connection.responseCode !in 200..299) return@withContext MusicBrainzResult.Failure("MusicBrainz a répondu avec le code HTTP ${connection.responseCode}.")
            val response = connection.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8_192)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (out.size() + count > MAX_RESPONSE_BYTES) return@withContext MusicBrainzResult.Failure("La réponse MusicBrainz dépasse la taille autorisée.")
                    out.write(buffer, 0, count)
                }
                out.toString(Charsets.UTF_8.name())
            }
            currentCoroutineContext().ensureActive()
            MusicBrainzResult.Success(parseMatches(response, guess).take(5))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IOException) {
            MusicBrainzResult.Failure("La recherche MusicBrainz a échoué sur le Wi-Fi actif; aucun réseau cellulaire n’a été utilisé.")
        } catch (_: Exception) {
            MusicBrainzResult.Failure("La recherche du catalogue MusicBrainz n’a pas pu aboutir.")
        } finally {
            connection?.disconnect()
        }
    }

    private fun parseMatches(json: String, guess: GeminiAudioGuess): List<MusicBrainzMatch> {
        val root = try { JsonReader(json).readDocument() as? JsonValue.ObjectValue } catch (_: Exception) { null } ?: return emptyList()
        return root.array("recordings")?.values.orEmpty().mapNotNull { value ->
            val recording = value as? JsonValue.ObjectValue ?: return@mapNotNull null
            val id = recording.string("id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val title = recording.string("title")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val artist = recording.array("artist-credit")?.values.orEmpty().mapNotNull { credit ->
                val obj = credit as? JsonValue.ObjectValue ?: return@mapNotNull null
                obj.string("name") ?: obj.obj("artist")?.string("name")
            }.joinToString(", ").ifBlank { return@mapNotNull null }
            if (!similar(title, guess.title.orEmpty()) || !similar(artist, guess.artist.orEmpty())) return@mapNotNull null
            val release = recording.array("releases")?.values.orEmpty().firstOrNull() as? JsonValue.ObjectValue
            val group = release?.obj("release-group")
            MusicBrainzMatch(
                title = title,
                artist = artist,
                album = group?.string("title") ?: release?.string("title") ?: guess.album ?: "Inconnu",
                releaseType = group?.string("primary-type") ?: guess.releaseType ?: "Inconnu",
                url = "https://musicbrainz.org/recording/$id",
                releaseGroupMbid = group?.string("id")?.takeIf { it.isNotBlank() }
            )
        }.distinctBy { Triple(it.title, it.artist, it.album) }
    }

    private fun similar(actual: String, predicted: String): Boolean {
        val a = normalize(actual)
        val p = normalize(predicted)
        return a.isNotEmpty() && p.isNotEmpty() && (a == p || a.contains(p) || p.contains(a))
    }

    private fun normalize(text: String): String = text.lowercase(Locale.ROOT).filter(Char::isLetterOrDigit)
    private fun escapeLucene(text: String): String = text.replace("\\", "\\\\").replace("\"", "\\\"")
    private fun validatedWifi(manager: ConnectivityManager, network: Network): Boolean =
        manager.getNetworkCapabilities(network)?.let {
            it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && it.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } == true

    private companion object {
        const val USER_AGENT = "KINTANA/1.3 (https://github.com/OMI-IK/Kintana)"
        const val MAX_RESPONSE_BYTES = 1_048_576
        val rateLock = Any()
        @Volatile var lastRequestAtMs: Long = 0L
        var pendingDelayMs: Long = 0L
    }
}
