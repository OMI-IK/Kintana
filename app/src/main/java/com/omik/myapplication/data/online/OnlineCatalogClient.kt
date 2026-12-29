package com.omik.myapplication.data.online

import android.content.Context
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
import java.net.URLEncoder
import java.util.Locale

/** Morceau proposé par un catalogue en ligne, absent de la bibliothèque locale. */
data class OnlineSuggestion(
    val title: String,
    val artist: String,
    val album: String? = null,
    val genre: String? = null,
    /** Extrait officiel court (environ 30 s) fourni par le catalogue, ou null. */
    val previewUrl: String? = null,
    val artworkUrl: String? = null,
    val pageUrl: String? = null,
    val sourceLabel: String,
    /** Raison courte affichée sur la carte (goût local, recherche web…). */
    val reason: String? = null
) {
    /** Clé de déduplication stable entre sources. */
    val dedupKey: String get() = "${normalize(title)}|${normalize(artist)}"

    companion object {
        fun normalize(text: String): String =
            text.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
    }
}

/**
 * Catalogues publics gratuits sans clé : iTunes Search et Deezer.
 * Chaque requête reste liée au réseau validé autorisé par [NetworkAccessPolicy] ;
 * aucun basculement de réseau n'est tenté. Les extraits de 30 s sont lus en flux
 * par le lecteur, jamais téléchargés dans la bibliothèque.
 */
class OnlineCatalogClient(
    context: Context,
    private val networkPolicy: NetworkAccessPolicy = NetworkAccessPolicy(context)
) {
    fun hasAllowedNetwork(): Boolean = networkPolicy.hasAllowedNetwork()

    suspend fun searchByTerm(term: String, limit: Int = 12): List<OnlineSuggestion> =
        withContext(Dispatchers.IO) {
            currentCoroutineContext().ensureActive()
            val clean = term.replace(Regex("\\s+"), " ").trim().take(120)
            if (clean.isBlank()) return@withContext emptyList()
            val network = networkPolicy.activeValidatedNetwork() ?: return@withContext emptyList()
            val out = mutableListOf<OnlineSuggestion>()
            out += runCatching { searchItunes(network, clean, limit) }.getOrDefault(emptyList())
            currentCoroutineContext().ensureActive()
            if (networkPolicy.isAllowed(network)) {
                out += runCatching { searchDeezer(network, clean, limit) }.getOrDefault(emptyList())
            }
            out.distinctBy { it.dedupKey }.take(limit)
        }

    /** Recherche exacte titre + artiste, utilisée pour vérifier une idée Groq web et compléter le genre. */
    suspend fun lookupExact(title: String, artist: String): OnlineSuggestion? =
        withContext(Dispatchers.IO) {
            currentCoroutineContext().ensureActive()
            val term = "$artist $title".trim()
            if (term.isBlank()) return@withContext null
            searchByTerm(term, limit = 8)
                .firstOrNull {
                    OnlineSuggestion.normalize(it.title) == OnlineSuggestion.normalize(title) &&
                        OnlineSuggestion.normalize(it.artist).contains(OnlineSuggestion.normalize(artist).take(4))
                }
                ?: searchByTerm(term, limit = 4).firstOrNull {
                    OnlineSuggestion.normalize(it.title).contains(OnlineSuggestion.normalize(title).take(6))
                }
        }

    private fun searchItunes(network: android.net.Network, term: String, limit: Int): List<OnlineSuggestion> {
        val url = URL(
            "https://itunes.apple.com/search?term=${enc(term)}&media=music&entity=song" +
                "&limit=${limit.coerceIn(1, 25)}&country=FR&lang=fr_fr"
        )
        val json = getJson(network, url) ?: return emptyList()
        val results: JSONArray = JSONObject(json).optJSONArray("results") ?: return emptyList()
        return buildList {
            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val title = item.optString("trackName").trim()
                val artist = item.optString("artistName").trim()
                if (title.isBlank() || artist.isBlank()) continue
                add(
                    OnlineSuggestion(
                        title = title,
                        artist = artist,
                        album = item.optString("collectionName").trim().takeIf { it.isNotBlank() },
                        genre = item.optString("primaryGenreName").trim().takeIf { it.isNotBlank() },
                        previewUrl = item.optString("previewUrl").trim().takeIf { it.startsWith("https://") },
                        artworkUrl = item.optString("artworkUrl100").trim().takeIf { it.isNotBlank() },
                        pageUrl = item.optString("trackViewUrl").trim().takeIf { it.isNotBlank() },
                        sourceLabel = "iTunes"
                    )
                )
            }
        }
    }

    private fun searchDeezer(network: android.net.Network, term: String, limit: Int): List<OnlineSuggestion> {
        val url = URL("https://api.deezer.com/search?q=${enc(term)}&limit=${limit.coerceIn(1, 25)}")
        val json = getJson(network, url) ?: return emptyList()
        val data: JSONArray = JSONObject(json).optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val title = item.optString("title").trim()
                val artist = item.optJSONObject("artist")?.optString("name")?.trim().orEmpty()
                if (title.isBlank() || artist.isBlank()) continue
                add(
                    OnlineSuggestion(
                        title = title,
                        artist = artist,
                        album = item.optJSONObject("album")?.optString("title")?.trim()?.takeIf { it.isNotBlank() },
                        genre = null,
                        previewUrl = item.optString("preview").trim().takeIf { it.startsWith("https://") },
                        artworkUrl = item.optJSONObject("album")?.optString("cover_medium")?.trim()?.takeIf { it.isNotBlank() },
                        pageUrl = item.optString("link").trim().takeIf { it.isNotBlank() },
                        sourceLabel = "Deezer"
                    )
                )
            }
        }
    }

    private fun getJson(network: android.net.Network, url: URL): String? {
        var connection: java.net.HttpURLConnection? = null
        return try {
            val opened = network.openConnection(url)
            if (opened !is java.net.HttpURLConnection) return null
            connection = opened
            connection.requestMethod = "GET"
            connection.connectTimeout = 12_000
            connection.readTimeout = 15_000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", USER_AGENT)
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.use { input ->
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

    private fun enc(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

    private companion object {
        const val USER_AGENT = "KINTANA/1.4 (https://github.com/OMI-IK/Kintana)"
        const val MAX_RESPONSE_BYTES = 1_048_576
    }
}

/** Déduplication et exclusion des titres déjà présents localement. */
object OnlineSuggestionFilter {
    fun filter(
        suggestions: List<OnlineSuggestion>,
        localKeys: Set<String>,
        limit: Int = 12
    ): List<OnlineSuggestion> = suggestions
        .filter { it.dedupKey !in localKeys }
        .distinctBy { it.dedupKey }
        .take(limit)

    fun encodeJson(suggestions: List<OnlineSuggestion>): String {
        val array = JSONArray()
        suggestions.forEach { s ->
            array.put(
                JSONObject()
                    .put("title", s.title)
                    .put("artist", s.artist)
                    .put("album", s.album ?: JSONObject.NULL)
                    .put("genre", s.genre ?: JSONObject.NULL)
                    .put("previewUrl", s.previewUrl ?: JSONObject.NULL)
                    .put("artworkUrl", s.artworkUrl ?: JSONObject.NULL)
                    .put("pageUrl", s.pageUrl ?: JSONObject.NULL)
                    .put("sourceLabel", s.sourceLabel)
                    .put("reason", s.reason ?: JSONObject.NULL)
            )
        }
        return array.toString()
    }

    fun decodeJson(json: String?): List<OnlineSuggestion> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    val artist = obj.optString("artist").trim()
                    if (title.isBlank() || artist.isBlank()) continue
                    fun opt(name: String): String? = if (obj.isNull(name)) null else obj.optString(name).trim().takeIf { it.isNotBlank() }
                    add(
                        OnlineSuggestion(
                            title = title,
                            artist = artist,
                            album = opt("album"),
                            genre = opt("genre"),
                            previewUrl = opt("previewUrl"),
                            artworkUrl = opt("artworkUrl"),
                            pageUrl = opt("pageUrl"),
                            sourceLabel = opt("sourceLabel") ?: "En ligne",
                            reason = opt("reason")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
