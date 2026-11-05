package com.omik.myapplication.data.recognition

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Chiffre la clé Gemini avec une clé AES-GCM non exportable du Android Keystore. */
class GeminiKeyVault(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun hasKey(): Boolean = preferences.contains(CIPHER_TEXT) && preferences.contains(IV_TEXT)

    @Synchronized
    fun save(apiKey: String): Boolean {
        val normalized = apiKey.trim()
        if (normalized.isEmpty() || normalized.length > MAX_KEY_LENGTH) return false
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val ciphertext = cipher.doFinal(normalized.toByteArray(Charsets.UTF_8))
            preferences.edit()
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
            val cleartext = cipher.doFinal(Base64.decode(encodedCiphertext, Base64.DEFAULT))
            cleartext.toString(Charsets.UTF_8).takeIf { it.isNotBlank() }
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
            false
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
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val PREFS_NAME = "kintana_gemini_secret"
        const val CIPHER_TEXT = "ciphertext"
        const val IV_TEXT = "iv"
        const val KEY_ALIAS = "kintana_gemini_api_key_v1"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_BITS = 128
        const val MAX_KEY_LENGTH = 512
    }
}
