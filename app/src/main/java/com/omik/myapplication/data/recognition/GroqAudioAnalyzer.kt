package com.omik.myapplication.data.recognition

import android.content.Context
import android.net.Uri
import com.omik.myapplication.BuildConfig
import com.omik.myapplication.data.network.NetworkAccessPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import java.util.UUID
import javax.net.ssl.HttpsURLConnection

/** Fournisseur du jeton Firebase ID du compte KINTANA pour le proxy Cloudflare Groq (modèle Bazary). */
object GroqAuthBridge {
    @Volatile
    var idTokenProvider: (suspend () -> String?)? = null
}

/** Selected Groq transport target: personal key goes direct, otherwise Cloudflare Worker proxy. */
data class GroqRoute(
    val baseUrl: String,
    val bearerToken: String,
    val viaProxy: Boolean
)

/** Pure routing helper mirroring Bazary's GroqClient (no key ever embedded in the APK). */
object GroqRouting {
    const val DIRECT_BASE_URL = "https://api.groq.com/openai/v1"

    fun resolve(
        personalApiKey: String?,
        proxyUrl: String,
        firebaseIdToken: String?
    ): GroqRoute? {
        val personal = personalApiKey?.trim().orEmpty()
        if (personal.isNotEmpty()) {
            return GroqRoute(DIRECT_BASE_URL, personal, viaProxy = false)
        }
        val proxy = proxyUrl.trim().trimEnd('/')
        val token = firebaseIdToken?.trim().orEmpty()
        if (proxy.isNotEmpty() && token.isNotEmpty()) {
            return GroqRoute(proxy, token, viaProxy = true)
        }
        return null
    }

    fun isProxyConfigured(proxyUrl: String): Boolean = proxyUrl.trim().startsWith("https://")
}

/** Result of Groq Whisper transcription + LLM song candidate extraction. */
sealed class GroqAudioResult {
    data class Success(val guess: GeminiAudioGuess) : GroqAudioResult()
    data class Failure(
        val message: String,
        val rateLimited: Boolean = false,
        val canFallbackToGemini: Boolean = true
    ) : GroqAudioResult()
}

/**
 * Pure response parsers and validation helpers for Groq audio transcription and LLM song lookup.
 * Kept free of Android dependencies so they can be verified directly by JVM unit tests.
 */
object GroqAudioParser {
    private const val MIN_TRANSCRIPT_CHARS = 24
    private const val MIN_TRANSCRIPT_WORDS = 5
    private const val MAX_PROMPT_TRANSCRIPT_CHARS = 2_500

    fun normalizeMime(value: String?): String? {
        val base = value?.lowercase()?.substringBefore(';')?.trim() ?: return null
        return when (base) {
            "audio/mpeg", "audio/mp3", "audio/wav", "audio/ogg", "audio/flac",
            "audio/m4a", "audio/mp4", "audio/webm", "audio/aac", "audio/opus" -> base
            "audio/x-wav" -> "audio/wav"
            "audio/x-m4a" -> "audio/m4a"
            else -> null
        }
    }

    fun fileExtensionForMime(mime: String): String = when (mime) {
        "audio/mpeg", "audio/mp3" -> "mp3"
        "audio/wav" -> "wav"
        "audio/ogg", "audio/opus" -> "ogg"
        "audio/flac" -> "flac"
        "audio/m4a", "audio/mp4" -> "m4a"
        "audio/webm" -> "webm"
        "audio/aac" -> "aac"
        else -> "mp3"
    }

    fun parseTranscriptJson(json: String): String? {
        val root = parseObject(json) ?: return null
        return root.string("text")?.trim()?.takeIf { it.isNotEmpty() }
    }

    /**
     * Rejects empty, too-short, or heavily repetitive Whisper outputs (typical for
     * instrumentals or silence) so Gemini can take over when configured.
     */
    fun isTranscriptUsable(transcript: String?): Boolean {
        val cleaned = transcript
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?: return false
        if (cleaned.length < MIN_TRANSCRIPT_CHARS) return false
        val words = cleaned.lowercase().split(' ')
            .map { it.trim { ch -> !ch.isLetterOrDigit() } }
            .filter { it.isNotEmpty() }
        if (words.size < MIN_TRANSCRIPT_WORDS) return false
        val uniqueRatio = words.toSet().size.toDouble() / words.size.toDouble()
        if (uniqueRatio < 0.25) return false
        return true
    }

    fun excerptForPrompt(transcript: String): String {
        val normalized = transcript.replace(Regex("\\s+"), " ").trim()
        return if (normalized.length <= MAX_PROMPT_TRANSCRIPT_CHARS) normalized
        else normalized.take(MAX_PROMPT_TRANSCRIPT_CHARS)
    }

    fun parseChatGuessJson(responseJson: String): GeminiAudioGuess? {
        val root = parseObject(responseJson) ?: return null
        val choices = root.array("choices")?.values.orEmpty()
        val firstMessage = choices.asSequence()
            .mapNotNull { it as? JsonValue.ObjectValue }
            .mapNotNull { it.obj("message") }
            .firstOrNull() ?: return null
        val content = firstMessage.string("content") ?: return null
        return parseGuessText(content)
    }

    fun parseGuessText(text: String): GeminiAudioGuess? {
        val trimmed = text.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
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
    } catch (_: Exception) {
        null
    }
}

/**
 * Two-step Groq client bound strictly to the active allowed network:
 * 1) Whisper transcription (`whisper-large-v3-turbo`)
 * 2) LLM song identification (`llama-3.3-70b-versatile`) from the transcribed lyrics excerpt
 * Audio is held in memory only and never written to disk by this client.
 */
class GroqAudioAnalyzer(
    context: Context,
    private val networkPolicy: NetworkAccessPolicy = NetworkAccessPolicy(context)
) {
    private val appContext = context.applicationContext

    fun hasAllowedNetwork(): Boolean = networkPolicy.hasAllowedNetwork()

    suspend fun analyze(uri: Uri, mimeType: String?, personalApiKey: String?): GroqAudioResult =
        withContext(Dispatchers.IO) {
            currentCoroutineContext().ensureActive()
            val proxyUrl = BuildConfig.GROQ_PROXY_URL
            val hasPersonalKey = !personalApiKey.isNullOrBlank()
            val firebaseToken = if (!hasPersonalKey && GroqRouting.isProxyConfigured(proxyUrl)) {
                GroqAuthBridge.idTokenProvider?.invoke()
            } else null
            val route = GroqRouting.resolve(personalApiKey, proxyUrl, firebaseToken)
                ?: return@withContext GroqAudioResult.Failure(
                    if (GroqRouting.isProxyConfigured(proxyUrl)) {
                        "Connectez-vous au Compte KINTANA ou ajoutez une clé Groq personnelle dans les réglages."
                    } else {
                        "Ajoutez une clé Groq personnelle dans les réglages."
                    }
                )
            val allowedMime = GroqAudioParser.normalizeMime(mimeType)
                ?: return@withContext GroqAudioResult.Failure("Ce format audio n’est pas accepté par Groq Whisper.")

            val audio = try {
                val input = appContext.contentResolver.openInputStream(uri)
                    ?: return@withContext GroqAudioResult.Failure("Le fichier audio n’est pas accessible.")
                input.use { stream ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(16_384)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = stream.read(buffer)
                        if (count < 0) break
                        if (output.size() + count > MAX_AUDIO_BYTES) {
                            return@withContext GroqAudioResult.Failure(
                                "Ce fichier dépasse la limite de sécurité de 18 Mio pour l’envoi Groq."
                            )
                        }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                return@withContext GroqAudioResult.Failure("KINTANA n’a pas pu lire le fichier audio.")
            }
            if (audio.isEmpty()) return@withContext GroqAudioResult.Failure("Le fichier audio est vide.")

            val network = networkPolicy.activeValidatedNetwork()
                ?: return@withContext GroqAudioResult.Failure(
                    "Aucun réseau autorisé n’est disponible; activez les données mobiles dans les réglages pour les utiliser."
                )

            val transcriptResult = transcribe(network, audio, allowedMime, route)
            if (transcriptResult is GroqStepResult.Failure) {
                return@withContext GroqAudioResult.Failure(
                    transcriptResult.message,
                    rateLimited = transcriptResult.rateLimited
                )
            }
            val transcript = (transcriptResult as GroqStepResult.Success).text
            if (!GroqAudioParser.isTranscriptUsable(transcript)) {
                return@withContext GroqAudioResult.Failure(
                    "Pas assez de paroles exploitables détectées par Groq (morceau peut-être instrumental)."
                )
            }

            currentCoroutineContext().ensureActive()
            if (!networkPolicy.isAllowed(network)) {
                return@withContext GroqAudioResult.Failure(
                    "Le réseau autorisé s’est interrompu avant l’identification Groq; aucun autre réseau n’a été utilisé."
                )
            }

            when (val guessResult = identifyFromLyrics(network, transcript, route)) {
                is GroqStepResult.Failure -> GroqAudioResult.Failure(
                    guessResult.message,
                    rateLimited = guessResult.rateLimited
                )
                is GroqStepResult.Success -> {
                    val guess = GroqAudioParser.parseGuessText(guessResult.text)
                        ?: return@withContext GroqAudioResult.Failure(
                            "Groq n’a pas pu identifier le titre à partir de la transcription."
                        )
                    GroqAudioResult.Success(guess)
                }
            }
        }

    private suspend fun transcribe(
        network: android.net.Network,
        audio: ByteArray,
        mime: String,
        route: GroqRoute
    ): GroqStepResult {
        val boundary = "----KintanaGroq${UUID.randomUUID().toString().replace("-", "")}"
        val extension = GroqAudioParser.fileExtensionForMime(mime)
        val body = ByteArrayOutputStream().apply {
            fun writeText(value: String) = write(value.toByteArray(Charsets.UTF_8))
            writeText("--$boundary\r\n")
            writeText("Content-Disposition: form-data; name=\"model\"\r\n\r\n")
            writeText("$WHISPER_MODEL\r\n")
            writeText("--$boundary\r\n")
            writeText("Content-Disposition: form-data; name=\"response_format\"\r\n\r\n")
            writeText("json\r\n")
            writeText("--$boundary\r\n")
            writeText("Content-Disposition: form-data; name=\"temperature\"\r\n\r\n")
            writeText("0\r\n")
            writeText("--$boundary\r\n")
            writeText("Content-Disposition: form-data; name=\"file\"; filename=\"track.$extension\"\r\n")
            writeText("Content-Type: $mime\r\n\r\n")
            write(audio)
            writeText("\r\n--$boundary--\r\n")
        }.toByteArray()

        val response = post(
            network = network,
            url = "${route.baseUrl}/audio/transcriptions",
            contentType = "multipart/form-data; boundary=$boundary",
            body = body,
            route = route,
            readTimeoutMs = WHISPER_READ_TIMEOUT_MS,
            label = "Groq Whisper"
        )
        return when (response) {
            is GroqStepResult.Failure -> response
            is GroqStepResult.Success -> {
                val text = GroqAudioParser.parseTranscriptJson(response.text)
                    ?: return GroqStepResult.Failure("Groq Whisper n’a pas renvoyé de texte lisible.")
                GroqStepResult.Success(text)
            }
        }
    }

    private suspend fun identifyFromLyrics(
        network: android.net.Network,
        transcript: String,
        route: GroqRoute
    ): GroqStepResult {
        val excerpt = GroqAudioParser.excerptForPrompt(transcript)
        val messages = org.json.JSONArray()
            .put(
                org.json.JSONObject()
                    .put("role", "system")
                    .put("content", IDENTIFICATION_SYSTEM_PROMPT)
            )
            .put(
                org.json.JSONObject()
                    .put("role", "user")
                    .put("content", "Extrait transcrit :\n$excerpt")
            )
        val body = org.json.JSONObject()
            .put("model", CHAT_MODEL)
            .put("temperature", 0)
            .put("max_completion_tokens", 200)
            .put("response_format", org.json.JSONObject().put("type", "json_object"))
            .put("messages", messages)
            .toString()
            .toByteArray(Charsets.UTF_8)

        val response = post(
            network = network,
            url = "${route.baseUrl}/chat/completions",
            contentType = "application/json; charset=UTF-8",
            body = body,
            route = route,
            readTimeoutMs = CHAT_READ_TIMEOUT_MS,
            label = "Groq"
        )
        return when (response) {
            is GroqStepResult.Failure -> response
            is GroqStepResult.Success -> {
                val guess = GroqAudioParser.parseChatGuessJson(response.text)
                    ?: return GroqStepResult.Failure("Groq n’a pas renvoyé une proposition exploitable.")
                // Re-encode normalized fields so callers parse cleanly through parseGuessText.
                val normalized = org.json.JSONObject()
                    .put("title", guess.title)
                    .put("artist", guess.artist)
                    .put("album", guess.album)
                    .put("releaseType", guess.releaseType)
                    .toString()
                GroqStepResult.Success(normalized)
            }
        }
    }

    private suspend fun post(
        network: android.net.Network,
        url: String,
        contentType: String,
        body: ByteArray,
        route: GroqRoute,
        readTimeoutMs: Int,
        label: String
    ): GroqStepResult {
        var connection: HttpsURLConnection? = null
        return try {
            currentCoroutineContext().ensureActive()
            val opened = network.openConnection(URL(url))
            if (opened !is HttpsURLConnection) {
                return GroqStepResult.Failure("$label n’a pas fourni une connexion HTTPS sécurisée.")
            }
            connection = opened
            connection.requestMethod = "POST"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = readTimeoutMs
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.doInput = true
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", contentType)
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Authorization", "Bearer ${route.bearerToken}")
            if (route.viaProxy) {
                connection.setRequestProperty("X-Kintana-Version", BuildConfig.VERSION_CODE.toString())
            }
            connection.setFixedLengthStreamingMode(body.size)
            connection.outputStream.use { it.write(body) }
            currentCoroutineContext().ensureActive()
            val code = connection.responseCode
            if (code !in 200..299) {
                val rateLimited = code == 429
                val message = if (rateLimited) {
                    "Limite de requêtes $label atteinte temporairement (HTTP 429)."
                } else {
                    "$label a refusé la requête (HTTP $code). Vérifiez votre clé Groq personnelle."
                }
                return GroqStepResult.Failure(message, rateLimited = rateLimited)
            }
            val responseText = connection.inputStream.use { inputStream ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8_192)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = inputStream.read(buffer)
                    if (count < 0) break
                    if (output.size() + count > MAX_RESPONSE_BYTES) {
                        return GroqStepResult.Failure("La réponse $label dépasse la taille autorisée.")
                    }
                    output.write(buffer, 0, count)
                }
                output.toString(Charsets.UTF_8.name())
            }
            GroqStepResult.Success(responseText)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IOException) {
            GroqStepResult.Failure("La requête $label a échoué sur le réseau actif; aucun basculement vers un autre réseau n’est tenté.")
        } catch (_: Exception) {
            GroqStepResult.Failure("L’analyse audio $label n’a pas pu aboutir.")
        } finally {
            connection?.disconnect()
        }
    }

    private sealed class GroqStepResult {
        data class Success(val text: String) : GroqStepResult()
        data class Failure(val message: String, val rateLimited: Boolean = false) : GroqStepResult()
    }

    private companion object {
        val IDENTIFICATION_SYSTEM_PROMPT = """
            You receive a raw lyrics transcript excerpt extracted by Whisper from a song.
            If you genuinely recognize a specific released song, return your best candidate.
            Do not claim certainty and do not invent a title or artist. If unsure or the text looks like noise/hallucination, return null for title and artist.
            Return exactly one JSON object with these string-or-null fields: title, artist, album, releaseType.
            Never return lyrics or commentary.
        """.trimIndent()
        const val WHISPER_MODEL = "whisper-large-v3-turbo"
        const val CHAT_MODEL = "llama-3.3-70b-versatile"
        const val MAX_AUDIO_BYTES = 18 * 1024 * 1024
        const val MAX_RESPONSE_BYTES = 512 * 1024
        const val CONNECT_TIMEOUT_MS = 15_000
        const val WHISPER_READ_TIMEOUT_MS = 60_000
        const val CHAT_READ_TIMEOUT_MS = 30_000
    }
}
