package com.omik.myapplication.data.recognition

import android.content.Context
import com.omik.myapplication.BuildConfig
import com.omik.myapplication.data.network.NetworkAccessPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** Proposition de métadonnées issue d'une recherche web Groq, à vérifier avant application. */
data class WebMetadataGuess(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val genre: String? = null
)

/**
 * Recherche web intégrée Groq (Browser Search, modèles GPT-OSS uniquement).
 * Groq navigue côté serveur via Exa ; KINTANA ne reçoit que la réponse finale.
 * Le mode structuré JSON est incompatible avec cet outil : on demande donc un
 * JSON en texte libre, puis on le valide strictement avant tout usage.
 * Aucun audio n'est envoyé par ce client ; seul le texte du prompt part.
 */
class GroqWebSearchClient(
    context: Context,
    private val networkPolicy: NetworkAccessPolicy = NetworkAccessPolicy(context)
) {
    fun hasAllowedNetwork(): Boolean = networkPolicy.hasAllowedNetwork()

    suspend fun suggestDiscovery(profileSummary: String, personalApiKey: String?): List<Pair<String, String>> =
        withContext(Dispatchers.IO) {
            val prompt = """
                Tu es un conseiller musical. À partir de ce profil d'écoute locale (noms d'artistes et genres préférés) :
                $profileSummary
                Cherche sur le web des chansons réelles, récentes ou moins connues, qui correspondent à ce goût
                et qui ne sont probablement pas très célèbres grand public. Donne 8 propositions variées.
                Réponds UNIQUEMENT avec un tableau JSON d'objets {"title": "...", "artist": "..."}.
                Aucun commentaire, aucun titre inventé : utilise des chansons réellement publiées et vérifiables sur le web.
            """.trimIndent()
            val text = askWeb(prompt, personalApiKey) ?: return@withContext emptyList()
            parseDiscovery(text)
        }

    suspend fun suggestMetadata(
        title: String,
        artist: String,
        album: String,
        personalApiKey: String?
    ): WebMetadataGuess? = withContext(Dispatchers.IO) {
        val prompt = """
            Un fichier musical local a ces informations possiblement incomplètes :
            titre="${title.take(160)}", artiste="${artist.take(120)}", album="${album.take(160)}".
            Cherche sur le web l'enregistrement réel correspondant (aide-toi du titre, de l'artiste,
            de l'album et des paroles si le titre les contient). Réponds UNIQUEMENT avec un objet JSON
            {"title": "...", "artist": "...", "album": "...", "genre": "..."} en utilisant null
            quand un champ reste inconnu. Genre : un seul genre principal court (ex. "Afrobeat", "Rock", "Variété française").
            N'invente rien : si tu n'es pas sûr, mets null. Aucun commentaire.
        """.trimIndent()
        val text = askWeb(prompt, personalApiKey) ?: return@withContext null
        parseMetadataGuess(text)
    }

    private suspend fun askWeb(prompt: String, personalApiKey: String?): String? {
        currentCoroutineContext().ensureActive()
        val proxyUrl = BuildConfig.GROQ_PROXY_URL
        val hasPersonalKey = !personalApiKey.isNullOrBlank()
        val firebaseToken = if (!hasPersonalKey && GroqRouting.isProxyConfigured(proxyUrl)) {
            GroqAuthBridge.idTokenProvider?.invoke()
        } else null
        val route = GroqRouting.resolve(personalApiKey, proxyUrl, firebaseToken) ?: return null
        val network = networkPolicy.activeValidatedNetwork() ?: return null

        val body = JSONObject()
            .put("model", WEB_MODEL)
            .put("temperature", 0.2)
            .put("max_completion_tokens", 1_500)
            .put("reasoning_effort", "low")
            .put("tool_choice", "required")
            .put("tools", JSONArray().put(JSONObject().put("type", "browser_search")))
            .put(
                "messages", JSONArray()
                    .put(JSONObject().put("role", "user").put("content", prompt))
            )
            .toString().toByteArray(Charsets.UTF_8)

        var connection: HttpsURLConnection? = null
        return try {
            currentCoroutineContext().ensureActive()
            val opened = network.openConnection(URL("${route.baseUrl}/chat/completions"))
            if (opened !is HttpsURLConnection) return null
            connection = opened
            connection.requestMethod = "POST"
            connection.connectTimeout = 15_000
            connection.readTimeout = 90_000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.doInput = true
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Authorization", "Bearer ${route.bearerToken}")
            if (route.viaProxy) {
                connection.setRequestProperty("X-Kintana-Version", BuildConfig.VERSION_CODE.toString())
            }
            connection.setFixedLengthStreamingMode(body.size)
            connection.outputStream.use { it.write(body) }
            currentCoroutineContext().ensureActive()
            if (connection.responseCode !in 200..299) return null
            val responseText = connection.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8_192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (out.size() + count > MAX_RESPONSE_BYTES) return null
                    out.write(buffer, 0, count)
                }
                out.toString(Charsets.UTF_8.name())
            }
            parseContent(responseText)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IOException) {
            null
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun parseContent(responseJson: String): String? = try {
        JSONObject(responseJson)
            .optJSONArray("choices")?.optJSONObject(0)
            ?.optJSONObject("message")?.optString("content")
            ?.trim()?.takeIf { it.isNotEmpty() }
    } catch (_: Exception) {
        null
    }

    private fun parseDiscovery(text: String): List<Pair<String, String>> {
        val arrayText = text.substring(text.indexOf('['), text.lastIndexOf(']') + 1)
        if (arrayText.isBlank() || !arrayText.startsWith("[")) return emptyList()
        return try {
            val array = JSONArray(arrayText)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val title = useful(item.optString("title"))
                    val artist = useful(item.optString("artist"))
                    if (title != null && artist != null) add(title to artist)
                }
            }.distinctBy { (t, a) -> "${t.lowercase()}/ ${a.lowercase()}".replace(" ", "") }.take(8)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseMetadataGuess(text: String): WebMetadataGuess? {
        val first = text.indexOf('{')
        val last = text.lastIndexOf('}')
        if (first < 0 || last <= first) return null
        return try {
            val obj = JSONObject(text.substring(first, last + 1))
            fun field(name: String): String? = if (obj.isNull(name)) null else useful(obj.optString(name))
            val guess = WebMetadataGuess(
                title = field("title"),
                artist = field("artist"),
                album = field("album"),
                genre = field("genre")
            )
            guess.takeIf { it.title != null || it.artist != null || it.album != null || it.genre != null }
        } catch (_: Exception) {
            null
        }
    }

    private fun useful(value: String?): String? = value?.trim()?.takeIf {
        it.isNotEmpty() && !it.equals("null", ignoreCase = true) && !it.equals("unknown", ignoreCase = true)
    }

    private companion object {
        const val WEB_MODEL = "openai/gpt-oss-120b"
        const val MAX_RESPONSE_BYTES = 512 * 1024
    }
}
