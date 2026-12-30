package com.omik.myapplication.data.recognition

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class LlmProvider(val label: String, val openAiCompatible: Boolean) {
    OPENROUTER("OpenRouter", true),
    GROQ("Groq", true),
    OPENAI("OpenAI", true),
    ANTHROPIC("Claude (Anthropic)", false),
    GOOGLE("Google Gemini", false)
}

/**
 * Route unique pour les tâches texte confiées aux LLM.
 *
 * Une seule clé est collée : le fournisseur est reconnu par le préfixe, puis la
 * clé est validée sur le endpoint « modèles » de ce seul fournisseur (elle n'est
 * jamais essayée ailleurs). Les modèles sont classés par notre propre priorité —
 * gratuits d'abord quand le fournisseur les déclare, puis capacité — et reclassés
 * à chaque appel à partir de la liste encore disponible : si un modèle disparaît
 * (ex. famille Llama chez Groq), le suivant prend la relève automatiquement.
 * Les tâches audio restent spécialisées (Whisper), car un modèle texte ne
 * transcrit pas de son ; la recherche web n'est demandée qu'aux fournisseurs qui
 * déclarent la supporter.
 */
object LlmRouter {

    fun detectProvider(rawKey: String): LlmProvider? {
        val key = rawKey.trim()
        return when {
            key.startsWith("sk-or-") -> LlmProvider.OPENROUTER
            key.startsWith("gsk_") -> LlmProvider.GROQ
            key.startsWith("sk-ant-") -> LlmProvider.ANTHROPIC
            key.startsWith("AIza") -> LlmProvider.GOOGLE
            key.startsWith("sk-") -> LlmProvider.OPENAI
            else -> null
        }
    }

    private fun modelsUrl(provider: LlmProvider): String = when (provider) {
        LlmProvider.OPENROUTER -> "https://openrouter.ai/api/v1/models"
        LlmProvider.GROQ -> "https://api.groq.com/openai/v1/models"
        LlmProvider.OPENAI -> "https://api.openai.com/v1/models"
        LlmProvider.ANTHROPIC -> "https://api.anthropic.com/v1/models"
        LlmProvider.GOOGLE -> "https://generativelanguage.googleapis.com/v1beta/models"
    }

    private fun chatUrl(provider: LlmProvider): String = when (provider) {
        LlmProvider.OPENROUTER -> "https://openrouter.ai/api/v1/chat/completions"
        LlmProvider.GROQ -> "https://api.groq.com/openai/v1/chat/completions"
        LlmProvider.OPENAI -> "https://api.openai.com/v1/chat/completions"
        else -> throw IllegalArgumentException("Fournisseur non compatible chat direct : $provider")
    }

    /** Modèles de repli classés (gratuits/économiques d'abord), si l'annuaire en direct échoue. */
    private fun curatedModels(provider: LlmProvider): List<String> = when (provider) {
        LlmProvider.OPENROUTER -> listOf(
            "google/gemini-2.0-flash-exp:free", "deepseek/deepseek-chat-v3.1:free",
            "meta-llama/llama-3.3-70b-instruct:free", "openai/gpt-4o-mini", "deepseek/deepseek-chat-v3.1"
        )
        LlmProvider.GROQ -> listOf(
            "llama-3.1-8b-instant", "llama-3.3-70b-versatile", "openai/gpt-oss-20b", "openai/gpt-oss-120b"
        )
        LlmProvider.OPENAI -> listOf("gpt-4o-mini", "gpt-4o")
        LlmProvider.ANTHROPIC -> listOf("claude-haiku-4-5", "claude-sonnet-4-5")
        LlmProvider.GOOGLE -> listOf("gemini-2.0-flash", "gemini-2.0-flash-lite", "gemini-1.5-pro")
    }

    suspend fun validateKey(provider: LlmProvider, apiKey: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val connection = (URL(modelsUrl(provider)).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/json")
                when (provider) {
                    LlmProvider.ANTHROPIC -> {
                        setRequestProperty("x-api-key", apiKey)
                        setRequestProperty("anthropic-version", "2023-06-01")
                    }
                    LlmProvider.GOOGLE -> setRequestProperty("x-goog-api-key", apiKey)
                    else -> setRequestProperty("Authorization", "Bearer $apiKey")
                }
            }
            val code = connection.responseCode
            connection.disconnect()
            code in 200..299
        }.getOrDefault(false)
    }

    /**
     * Classement vivant : récupère les modèles encore servis par le fournisseur.
     * OpenRouter déclare ses prix, donc les modèles à 0 $ passent devant ; les
     * autres gardent l'ordre de notre catalogue curaté. Groq/Google ne déclarent
     * pas toujours la gratuité : on y classe par capacité connue.
     */
    suspend fun rankedModels(provider: LlmProvider, apiKey: String): List<String> {
        val live = fetchModelIds(provider, apiKey)
        if (live.isEmpty()) return curatedModels(provider)
        if (provider == LlmProvider.OPENROUTER) {
            val free = fetchFreeOpenRouterModels(apiKey)
            val curated = curatedModels(provider)
            return (free + curated + live).distinct()
        }
        val curated = curatedModels(provider)
        return (curated.filter { it in live } + live).distinct().ifEmpty { curated }
    }

    private suspend fun fetchModelIds(provider: LlmProvider, apiKey: String): List<String> = withContext(Dispatchers.IO) {
        runCatching {
            val body = httpGet(modelsUrl(provider), provider, apiKey) ?: return@runCatching emptyList()
            Regex("\"id\"\\s*:\\s*\"([^\"]+)\"").findAll(body).map { it.groupValues[1] }.toList()
        }.getOrDefault(emptyList())
    }

    private suspend fun fetchFreeOpenRouterModels(apiKey: String): List<String> = withContext(Dispatchers.IO) {
        runCatching {
            val body = httpGet(modelsUrl(LlmProvider.OPENROUTER), LlmProvider.OPENROUTER, apiKey) ?: return@runCatching emptyList()
            // Blocs "pricing" dont le prix d'entrée est nul : capturés par modèle.
            Regex("\"id\"\\s*:\\s*\"([^\"]+)\"[\\s\\S]{0,400}?\"prompt\"\\s*:\\s*\"0\"").findAll(body)
                .map { it.groupValues[1] }.toList()
        }.getOrDefault(emptyList())
    }

    private fun httpGet(url: String, provider: LlmProvider, apiKey: String): String? {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
            when (provider) {
                LlmProvider.ANTHROPIC -> {
                    setRequestProperty("x-api-key", apiKey)
                    setRequestProperty("anthropic-version", "2023-06-01")
                }
                LlmProvider.GOOGLE -> setRequestProperty("x-goog-api-key", apiKey)
                else -> setRequestProperty("Authorization", "Bearer $apiKey")
            }
        }
        return try {
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                input.copyTo(out)
                out.toString("UTF-8")
            }
        } catch (_: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Appel texte avec repli : essaie les modèles classés dans l'ordre jusqu'à ce
     * que l'un réponde. [needsWebSearch] n'ajoute la recherche que chez OpenRouter
     * (plugin `web`), seul des nôtres à la déclarer côté API chat compatible.
     */
    suspend fun chatText(
        provider: LlmProvider,
        apiKey: String,
        prompt: String,
        needsWebSearch: Boolean = false
    ): String? {
        if (!provider.openAiCompatible) return null
        val candidates = rankedModels(provider, apiKey)
        for (model in candidates) {
            val answer = chatWithModel(provider, apiKey, model, prompt, needsWebSearch)
            if (!answer.isNullOrBlank()) return answer
        }
        return null
    }

    private suspend fun chatWithModel(
        provider: LlmProvider,
        apiKey: String,
        model: String,
        prompt: String,
        needsWebSearch: Boolean
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val escaped = prompt.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
            val plugins = if (needsWebSearch && provider == LlmProvider.OPENROUTER) {
                ",\"plugins\":[{\"id\":\"web\"}]"
            } else {
                ""
            }
            val payload = "{\"model\":\"$model\",\"messages\":[{\"role\":\"user\",\"content\":\"$escaped\"}]$plugins,\"temperature\":0.2}"
            val connection = (URL(chatUrl(provider)).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 60_000
                doOutput = true
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("Content-Type", "application/json")
            }
            connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            if (connection.responseCode !in 200..299) {
                connection.disconnect()
                return@runCatching null
            }
            val body = connection.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                input.copyTo(out)
                out.toString("UTF-8")
            }
            connection.disconnect()
            Regex("\"content\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").find(body)?.groupValues?.get(1)
                ?.replace("\\n", "\n")?.replace("\\\"", "\"")?.replace("\\\\", "\\")
        }.getOrNull()
    }

    /** Extrait les champs d'une réponse JSON de métadonnées sans fournisseur JSON externe. */
    fun parseMetadataFields(text: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        for (name in listOf("title", "artist", "album", "genre", "releaseType", "source", "confidence")) {
            val value = Regex("\"$name\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").find(text)?.groupValues?.get(1)
                ?.trim()?.replace("\\\"", "\"")?.replace("\\\\", "\\")
            if (!value.isNullOrBlank() && !value.equals("null", ignoreCase = true)) result[name] = value
        }
        return result
    }
}

/** Coffre unique de la clé LLM (fournisseur + clé chiffrés, jamais sauvegardés). */
class LlmKeyVault(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun hasKey(): Boolean = preferences.contains(PROVIDER) && preferences.contains(CIPHER_TEXT) && preferences.contains(IV_TEXT)

    @Synchronized
    fun provider(): LlmProvider? = runCatching {
        LlmProvider.valueOf(preferences.getString(PROVIDER, null) ?: return null)
    }.getOrNull()

    @Synchronized
    fun save(provider: LlmProvider, apiKey: String): Boolean {
        val normalized = apiKey.trim()
        if (normalized.isEmpty() || normalized.length > MAX_KEY_LENGTH) return false
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val ciphertext = cipher.doFinal(normalized.toByteArray(Charsets.UTF_8))
            preferences.edit()
                .putString(PROVIDER, provider.name)
                .putString(IV_TEXT, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
                .putString(CIPHER_TEXT, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
                .commit()
        } catch (_: Exception) {
            false
        }
    }

    @Synchronized
    fun read(): String? {
        val encodedIv = preferences.getString(IV_TEXT, null) ?: return null
        val encodedCiphertext = preferences.getString(CIPHER_TEXT, null) ?: return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateKey(),
                GCMParameterSpec(GCM_TAG_BITS, Base64.decode(encodedIv, Base64.DEFAULT))
            )
            cipher.doFinal(Base64.decode(encodedCiphertext, Base64.DEFAULT))
                .toString(Charsets.UTF_8).takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun delete(): Boolean {
        val removed = preferences.edit().clear().commit()
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            keyStore.deleteEntry(KEY_ALIAS)
            removed
        } catch (_: Exception) {
            removed
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val PREFS_NAME = "kintana_llm_secret"
        const val PROVIDER = "provider"
        const val CIPHER_TEXT = "ciphertext"
        const val IV_TEXT = "iv"
        const val KEY_ALIAS = "kintana_llm_api_key_v1"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        const val MAX_KEY_LENGTH = 512
    }
}
