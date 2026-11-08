package com.omik.myapplication.data.recognition

import android.content.Context
import com.omik.myapplication.data.network.NetworkAccessPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection

/**
 * Explicitly consented AcoustID lookup client. Only the fingerprint and its duration are sent;
 * audio samples or audio files are never read or transmitted by this class.
 */
class AcoustIdLookupClient(
    context: Context,
    private val networkPolicy: NetworkAccessPolicy = NetworkAccessPolicy(context)
) {

    /** Wi-Fi is allowed by default; validated cellular requires the explicit mobile-data setting. */
    fun hasAllowedNetwork(): Boolean = networkPolicy.hasAllowedNetwork()

    /**
     * Looks up a Chromaprint-encoded fingerprint. The application client key is supplied by the
     * caller and is never stored in this class. Requests are bound to the selected validated
     * Network, so a disconnect cannot transparently fall back to another transport.
     */
    suspend fun lookup(
        fingerprint: String,
        durationSeconds: Int,
        clientKey: String
    ): AcoustIdLookupResult = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        if (fingerprint.isBlank() || durationSeconds <= 0 || clientKey.isBlank()) {
            return@withContext failure(
                AcoustIdLookupError.Kind.INVALID_INPUT,
                "L’empreinte, sa durée et la clé client AcoustID doivent être renseignées."
            )
        }

        val network = networkPolicy.activeValidatedNetwork() ?: return@withContext failure(
            AcoustIdLookupError.Kind.WIFI_UNAVAILABLE,
            "Aucun réseau autorisé n’est disponible; activez les données mobiles dans les réglages pour les utiliser."
        )

        var connection: HttpsURLConnection? = null
        try {
            val body = formBody(fingerprint, durationSeconds, clientKey)
            // Deliberately use this exact Network, not URL.openConnection or a default HTTP client.
            val opened = network.openConnection(URL(LOOKUP_URL))
            if (opened !is HttpsURLConnection) {
                return@withContext failure(
                    AcoustIdLookupError.Kind.NETWORK,
                    "La connexion AcoustID n’a pas fourni un canal HTTPS sécurisé."
                )
            }
            connection = opened
            connection.requestMethod = "POST"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.doInput = true
            connection.doOutput = true
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            connection.setFixedLengthStreamingMode(body.size)
            currentCoroutineContext().ensureActive()
            connection.outputStream.use { it.write(body) }

            val statusCode = connection.responseCode
            currentCoroutineContext().ensureActive()
            if (statusCode == HTTP_TOO_MANY_REQUESTS) {
                val retryAfter = connection.getHeaderField("Retry-After")?.trim()?.toLongOrNull()
                return@withContext AcoustIdLookupResult.Failure(
                    AcoustIdLookupError(
                        kind = AcoustIdLookupError.Kind.RATE_LIMITED,
                        message = "AcoustID limite temporairement les recherches; réessayez plus tard.",
                        retryAfterSeconds = retryAfter
                    )
                )
            }
            if (statusCode !in 200..299) {
                return@withContext failure(
                    AcoustIdLookupError.Kind.HTTP,
                    "Le service AcoustID a répondu avec le code HTTP $statusCode."
                )
            }
            val response = connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8_192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (output.size() + count > MAX_RESPONSE_BYTES) {
                        return@withContext failure(
                            AcoustIdLookupError.Kind.MALFORMED_RESPONSE,
                            "La réponse AcoustID dépasse la taille autorisée."
                        )
                    }
                    output.write(buffer, 0, count)
                }
                output.toByteArray().toString(Charsets.UTF_8)
            }
            currentCoroutineContext().ensureActive()
            AcoustIdResponseParser.parse(response)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: IOException) {
            failure(
                AcoustIdLookupError.Kind.NETWORK,
                "La recherche AcoustID a échoué sur le réseau actif; aucun basculement vers un autre réseau n’est tenté."
            )
        } catch (error: SecurityException) {
            failure(
                AcoustIdLookupError.Kind.NETWORK,
                "Android a refusé l’accès réseau nécessaire à la recherche AcoustID."
            )
        } catch (error: Exception) {
            failure(
                AcoustIdLookupError.Kind.NETWORK,
                "La recherche AcoustID n’a pas pu être effectuée."
            )
        } finally {
            connection?.disconnect()
        }
    }

    private fun formBody(fingerprint: String, durationSeconds: Int, clientKey: String): ByteArray {
        fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())
        val fields = listOf(
            "client" to clientKey,
            "duration" to durationSeconds.toString(),
            "fingerprint" to fingerprint,
            "format" to "json",
            "meta" to "recordings releasegroups compress"
        )
        return fields.joinToString("&") { (key, value) -> "$key=${encode(value)}" }
            .toByteArray(Charsets.UTF_8)
    }

    private fun failure(kind: AcoustIdLookupError.Kind, message: String) =
        AcoustIdLookupResult.Failure(AcoustIdLookupError(kind, message))

    private companion object {
        const val LOOKUP_URL = "https://api.acoustid.org/v2/lookup"
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 15_000
        const val MAX_RESPONSE_BYTES = 1_048_576
        const val HTTP_TOO_MANY_REQUESTS = 429
    }
}
