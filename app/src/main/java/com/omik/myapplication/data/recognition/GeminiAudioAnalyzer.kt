package com.omik.myapplication.data.recognition

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import java.util.Base64
import javax.net.ssl.HttpsURLConnection

/** Gemini may suggest a candidate; it is not a guaranteed music fingerprint matcher. */
data class GeminiAudioGuess(
    val title: String?,
    val artist: String?,
    val album: String?,
    val releaseType: String?
)

sealed class GeminiAudioResult {
    data class Success(val guess: GeminiAudioGuess) : GeminiAudioResult()
    data class Failure(val message: String) : GeminiAudioResult()
}

private sealed class GeminiRequestResult {
    data class Success(val text: String) : GeminiRequestResult()
    data class Failure(val message: String) : GeminiRequestResult()
}

/** Direct, Wi-Fi-bound request. Audio is held in memory only and never written to disk by this client. */
class GeminiAudioAnalyzer(context: Context) {
    private val appContext = context.applicationContext
    private val connectivity = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    fun hasValidatedWifi(): Boolean {
        val manager = connectivity ?: return false
        val network = manager.activeNetwork ?: return false
        return manager.getNetworkCapabilities(network)?.let(::isValidatedWifi) == true
    }

    suspend fun analyze(uri: Uri, mimeType: String?, apiKey: String): GeminiAudioResult {
        return when (val response = requestAudio(uri, mimeType, apiKey, IDENTIFICATION_PROMPT)) {
            is GeminiRequestResult.Failure -> GeminiAudioResult.Failure(response.message)
            is GeminiRequestResult.Success -> {
                val guess = parseGuess(response.text)
                    ?: return GeminiAudioResult.Failure("Gemini n’a pas renvoyé une proposition exploitable.")
                GeminiAudioResult.Success(guess)
            }
        }
    }

    private suspend fun requestAudio(
        uri: Uri,
        mimeType: String?,
        apiKey: String,
        prompt: String
    ): GeminiRequestResult = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        if (apiKey.isBlank()) return@withContext GeminiRequestResult.Failure("Ajoutez une clé Gemini personnelle dans les réglages.")
        val allowedMime = normalizeMime(mimeType) ?: return@withContext GeminiRequestResult.Failure("Ce format audio n’est pas accepté par Gemini.")
        val resolver = appContext.contentResolver
        val audio = try {
            val input = resolver.openInputStream(uri)
                ?: return@withContext GeminiRequestResult.Failure("Le fichier audio n’est pas accessible.")
            input.use { stream ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(16_384)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = stream.read(buffer)
                    if (count < 0) break
                    if (output.size() + count > MAX_AUDIO_BYTES) {
                        return@withContext GeminiRequestResult.Failure(
                            "Ce fichier dépasse la limite de sécurité de 12 Mio pour l’envoi Gemini. AcoustID reste disponible sans envoyer l’audio."
                        )
                    }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return@withContext GeminiRequestResult.Failure("KINTANA n’a pas pu lire le fichier audio.")
        }
        if (audio.isEmpty()) return@withContext GeminiRequestResult.Failure("Le fichier audio est vide.")

        val manager = connectivity ?: return@withContext GeminiRequestResult.Failure("Le gestionnaire réseau est indisponible; Gemini exige le Wi-Fi.")
        val network = manager.activeNetwork ?: return@withContext GeminiRequestResult.Failure("Aucun Wi-Fi actif; aucun audio n’a été envoyé à Gemini.")
        if (manager.getNetworkCapabilities(network)?.let(::isValidatedWifi) != true) {
            return@withContext GeminiRequestResult.Failure("Un Wi-Fi actif et validé est requis; aucun réseau cellulaire ne sera utilisé.")
        }

        var connection: HttpsURLConnection? = null
        try {
            val encoded = Base64.getEncoder().encodeToString(audio)
            val input = org.json.JSONArray()
                .put(org.json.JSONObject().put("type", "text").put("text", prompt))
                .put(org.json.JSONObject().put("type", "audio").put("data", encoded).put("mime_type", allowedMime))
            val body = org.json.JSONObject()
                .put("model", MODEL)
                .put("store", false)
                .put("input", input)
                .toString()
                .toByteArray(Charsets.UTF_8)
            if (body.size > MAX_REQUEST_BYTES) {
                return@withContext GeminiRequestResult.Failure("La requête audio dépasse la taille autorisée par KINTANA.")
            }
            currentCoroutineContext().ensureActive()
            val opened = network.openConnection(URL(INTERACTIONS_URL))
            if (opened !is HttpsURLConnection) return@withContext GeminiRequestResult.Failure("Gemini n’a pas fourni une connexion HTTPS sécurisée.")
            connection = opened
            connection.requestMethod = "POST"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.doInput = true
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("x-goog-api-key", apiKey)
            connection.setFixedLengthStreamingMode(body.size)
            connection.outputStream.use { it.write(body) }
            currentCoroutineContext().ensureActive()
            if (connection.responseCode !in 200..299) {
                return@withContext GeminiRequestResult.Failure(
                    "Gemini a refusé l’analyse audio (HTTP ${connection.responseCode}). Vérifiez la clé personnelle et le quota gratuit."
                )
            }
            val response = connection.inputStream.use { inputStream ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8_192)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = inputStream.read(buffer)
                    if (count < 0) break
                    if (output.size() + count > MAX_RESPONSE_BYTES) {
                        return@withContext GeminiRequestResult.Failure("La réponse Gemini dépasse la taille autorisée.")
                    }
                    output.write(buffer, 0, count)
                }
                output.toString(Charsets.UTF_8.name())
            }
            currentCoroutineContext().ensureActive()
            val text = extractOutputText(response)
                ?: return@withContext GeminiRequestResult.Failure("Gemini n’a pas renvoyé de réponse lisible.")
            GeminiRequestResult.Success(text)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IOException) {
            GeminiRequestResult.Failure("L’analyse Gemini a échoué sur le Wi-Fi actif; aucun basculement cellulaire n’est tenté.")
        } catch (_: Exception) {
            GeminiRequestResult.Failure("L’analyse audio Gemini n’a pas pu aboutir.")
        } finally {
            connection?.disconnect()
        }
    }

    private fun extractOutputText(json: String): String? {
        val root = parseObject(json) ?: return null
        root.string("output_text")?.takeIf { it.isNotBlank() }?.let { return it }
        val steps = root.array("steps")?.values.orEmpty()
        return steps.asReversed().asSequence()
            .mapNotNull { it as? JsonValue.ObjectValue }
            .filter { it.string("type") == "model_output" }
            .flatMap { it.array("content")?.values.orEmpty().asSequence() }
            .mapNotNull { it as? JsonValue.ObjectValue }
            .filter { it.string("type") == "text" }
            .mapNotNull { it.string("text") }
            .firstOrNull { it.isNotBlank() }
    }

    private fun parseGuess(text: String): GeminiAudioGuess? {
        val trimmed = text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val first = trimmed.indexOf('{')
        val last = trimmed.lastIndexOf('}')
        if (first < 0 || last <= first) return null
        val obj = parseObject(trimmed.substring(first, last + 1)) ?: return null
        fun candidate(name: String): String? = obj.string(name)?.trim()?.takeIf {
            it.isNotEmpty() && !it.equals("null", ignoreCase = true) && !it.equals("unknown", ignoreCase = true)
        }
        val title = candidate("title")
        val artist = candidate("artist")
        if (title == null || artist == null) return null
        return GeminiAudioGuess(title, artist, candidate("album"), candidate("releaseType"))
    }

    private fun parseObject(json: String): JsonValue.ObjectValue? = try {
        JsonReader(json).readDocument() as? JsonValue.ObjectValue
    } catch (_: Exception) { null }

    private fun isValidatedWifi(capabilities: NetworkCapabilities): Boolean =
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

    private fun normalizeMime(value: String?): String? = when (value?.lowercase()?.substringBefore(';')) {
        "audio/mpeg", "audio/mp3", "audio/aac", "audio/ogg", "audio/flac", "audio/wav",
        "audio/aiff", "audio/m4a", "audio/opus", "audio/l16", "audio/alaw", "audio/mulaw" ->
            value.lowercase().substringBefore(';')
        "audio/x-wav" -> "audio/wav"
        "audio/mp4" -> "audio/m4a"
        else -> null
    }

    private companion object {
        val IDENTIFICATION_PROMPT = """
            Analyze the supplied music audio. If you genuinely recognize a specific released song, return your best candidate.
            Do not claim certainty and do not invent a title or artist. If unsure, return null for title and artist.
            Return exactly one JSON object, no Markdown, with these string-or-null fields: title, artist, album, releaseType.
            Do not infer from the filename; none is provided. Never return lyrics or unrelated commentary.
        """.trimIndent()
        const val MODEL = "gemini-3.6-flash"
        const val INTERACTIONS_URL = "https://generativelanguage.googleapis.com/v1beta/interactions"
        const val MAX_AUDIO_BYTES = 12 * 1024 * 1024
        const val MAX_REQUEST_BYTES = 17 * 1024 * 1024
        const val MAX_RESPONSE_BYTES = 512 * 1024
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 45_000
    }
}
