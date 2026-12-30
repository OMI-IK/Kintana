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
    val genre: String? = null,
    /** "single" ou "album" si le LLM le détecte ; indépendant du nom d'album (un single peut être dans un album). */
    val releaseType: String? = null,
    /** Source de la proposition (ex. "Groq web", "YouTube", "Wikipedia", etc.). */
    val source: String = "Recherche web Groq",
    /** Niveau de confiance : "Sûr", "Probable" ou "Incertain". */
    val confidence: String = "Incertain"
)

/** Proposition de paroles issue d'une recherche web Groq (chansons peu connues / malgaches). */
data class WebLyricsGuess(
    val lyrics: String,
    val source: String = "Recherche web Groq",
    val confidence: String = "Incertain"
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
            Un fichier musical local a ces informations possiblement incomplètes, mal orthographiées ou peu connues (y compris chansons malgaches, africaines ou indépendantes) :
            titre="${title.take(160)}", artiste="${artist.take(120)}", album="${album.take(160)}".
            Cherche activement sur le web (YouTube, Facebook, Wikipedia, Genius, Deezer, blogs musicaux malgaches, etc.) l'enregistrement correspondant.
            Tu DOIS toujours faire une meilleure proposition, même si tu n'es pas totalement certain.
            Réponds UNIQUEMENT avec un objet JSON :
            {"title": "...", "artist": "...", "album": "...", "genre": "...", "releaseType": "single|album", "source": "...", "confidence": "sur|probable|incertain"}.
            "releaseType" : "single" si la chanson est sortie en single, "album" sinon ; il peut coexister avec un nom d'album.
            - "genre" : un seul genre principal court (ex. "Salegy", "Tsapiky", "Afrobeat", "Rock", "Variété malgache").
            - "source" : nom du site ou catalogue où l'info a été trouvée (ex. "YouTube", "Wikipedia", "Recherche web Groq").
            - "confidence" : "sur" si confirmé par plusieurs sources fiables, "probable" si correspondance forte, "incertain" si c'est une hypothèse.
            Aucun commentaire hors du JSON.
        """.trimIndent()
        val text = askWeb(prompt, personalApiKey) ?: return@withContext null
        parseMetadataGuess(text)
    }

    /**
     * « Permets-moi d'en douter » : remet en question le titre, l'artiste, l'album
     * et le genre d'une chanson déjà enregistrée dans la bibliothèque.
     */
    suspend fun doubtMetadata(
        title: String,
        artist: String,
        album: String,
        genre: String,
        personalApiKey: String?
    ): WebMetadataGuess? = withContext(Dispatchers.IO) {
        val prompt = """
            Tu es un vérificateur critique de métadonnées musicales (mode « Permets-moi d'en douter »).
            Examine cette chanson, y compris si c'est une chanson malgache, africaine ou peu connue :
            titre="${title.take(160)}", artiste="${artist.take(120)}", album="${album.take(160)}", genre="${genre.take(80)}".
            Vérifie sur le web si le TITRE, l'ARTISTE, l'ALBUM ou le GENRE semblent erronés, inversés, mal orthographiés, pollués (ex. "(Official Video)", "mp3", nom de chaîne YouTube) ou incomplets.
            Propose TOUJOURS la meilleure correction probable (ou la version propre et exacte).
            Réponds UNIQUEMENT avec un objet JSON :
            {"title": "...", "artist": "...", "album": "...", "genre": "...", "releaseType": "single|album", "source": "...", "confidence": "sur|probable|incertain"}.
            "releaseType" : "single" si la chanson est sortie en single, "album" sinon ; il peut coexister avec un nom d'album.
            Aucun commentaire hors du JSON.
        """.trimIndent()
        val text = askWeb(prompt, personalApiKey) ?: return@withContext null
        parseMetadataGuess(text)
    }

    /**
     * Recherche web de paroles en secours de LRCLIB, en particulier pour les
     * chansons peu connues et malgaches.
     */
    suspend fun searchLyrics(
        title: String,
        artist: String,
        album: String,
        personalApiKey: String?
    ): WebLyricsGuess? = withContext(Dispatchers.IO) {
        val prompt = """
            Cherche sur le web les paroles de la chanson suivante (y compris chansons malgaches, africaines ou peu connues) :
            titre="${title.take(160)}", artiste="${artist.take(120)}", album="${album.take(160)}".
            Si tu trouves un texte ou des extraits plausibles, propose-les avec leur source et ton niveau de confiance.
            Réponds UNIQUEMENT avec un objet JSON :
            {"lyrics": "...", "source": "...", "confidence": "sur|probable|incertain"}.
            Aucun commentaire hors du JSON.
        """.trimIndent()
        val text = askWeb(prompt, personalApiKey) ?: return@withContext null
        parseLyricsGuess(text)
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
                genre = field("genre"),
                releaseType = field("releaseType")?.lowercase()?.takeIf { it == "single" || it == "album" },
                source = field("source") ?: "Recherche web Groq",
                confidence = normalizeConfidence(field("confidence"))
            )
            guess.takeIf { it.title != null || it.artist != null || it.album != null || it.genre != null }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseLyricsGuess(text: String): WebLyricsGuess? {
        val first = text.indexOf('{')
        val last = text.lastIndexOf('}')
        if (first < 0 || last <= first) return null
        return try {
            val obj = JSONObject(text.substring(first, last + 1))
            val lyrics = if (obj.isNull("lyrics")) null else useful(obj.optString("lyrics"))
            lyrics ?: return null
            val source = if (obj.isNull("source")) null else useful(obj.optString("source"))
            val confidence = if (obj.isNull("confidence")) null else useful(obj.optString("confidence"))
            WebLyricsGuess(
                lyrics = lyrics,
                source = source ?: "Recherche web Groq",
                confidence = normalizeConfidence(confidence)
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun useful(value: String?): String? = value?.trim()?.takeIf {
        it.isNotEmpty() && !it.equals("null", ignoreCase = true) && !it.equals("unknown", ignoreCase = true)
    }

    companion object {
        private const val WEB_MODEL = "openai/gpt-oss-120b"
        private const val MAX_RESPONSE_BYTES = 512 * 1024

        fun normalizeConfidence(raw: String?): String = when (raw?.trim()?.lowercase()) {
            "sur", "sûr", "high", "certain", "fort", "forte", "élevé", "eleve" -> "Sûr"
            "probable", "medium", "moyen", "moyenne", "likely" -> "Probable"
            else -> "Incertain"
        }
    }
}
