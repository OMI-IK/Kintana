package com.omik.myapplication.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.omik.myapplication.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Une nouvelle version publiée sur GitHub Releases. */
data class UpdateInfo(
    val versionName: String,
    val versionCode: Int,
    val apkUrl: String,
)

/**
 * Vérifie les nouvelles versions sur GitHub Releases, télécharge l'APK
 * et prépare l'installation via l'installeur Android.
 */
class UpdateChecker(private val context: Context) {

    private val prefs = context.getSharedPreferences("kintana_update", Context.MODE_PRIVATE)

    /**
     * Retourne la dernière version si elle est plus récente que l'application
     * installée, sinon null. La vérification est limitée à une fois par
     * [CHECK_INTERVAL_MS] pour ménager la limite de requêtes GitHub.
     */
    suspend fun check(force: Boolean = false): UpdateInfo? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong(KEY_LAST_CHECK, 0L) < CHECK_INTERVAL_MS) {
            return@withContext null
        }
        try {
            val connection = (URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 60_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "KINTANA-Android")
            }
            try {
                if (connection.responseCode !in 200..299) {
                    Log.w(TAG, "GitHub a répondu ${connection.responseCode}")
                    return@withContext null
                }
                val raw = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val json = JSONObject(raw)
                prefs.edit().putLong(KEY_LAST_CHECK, now).apply()
                val tag = json.optString("tag_name").removePrefix("v")
                val code = versionCodeOf(tag)
                Log.i(
                    TAG,
                    "dernière version GitHub : $tag ($code), installée : " +
                        "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
                )
                if (code <= BuildConfig.VERSION_CODE) return@withContext null
                val assets = json.optJSONArray("assets") ?: return@withContext null
                var fallbackUrl: String? = null
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name")
                    if (!name.endsWith(".apk", ignoreCase = true)) continue
                    val url = asset.optString("browser_download_url")
                    if (url.isBlank()) continue
                    if (name.equals("KINTANA-latest.apk", ignoreCase = true)) {
                        return@withContext UpdateInfo(versionName = tag, versionCode = code, apkUrl = url)
                    }
                    if (fallbackUrl == null) fallbackUrl = url
                }
                fallbackUrl?.let { UpdateInfo(versionName = tag, versionCode = code, apkUrl = it) }
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            Log.w(TAG, "vérification impossible : ${e.message}")
            null
        }
    }

    /** Télécharge l'APK dans le cache et retourne le fichier. */
    suspend fun download(
        info: UpdateInfo,
        onProgress: (Int) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File(dir, "KINTANA-${info.versionName}.apk")
        if (file.exists() && file.length() > 0L) {
            onProgress(100)
            return@withContext file
        }
        val tempFile = File(dir, "KINTANA-${info.versionName}.apk.tmp")
        if (tempFile.exists()) tempFile.delete()
        val connection = (URL(info.apkUrl).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 60_000
            setRequestProperty("User-Agent", "KINTANA-Android")
        }
        try {
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("téléchargement impossible (${connection.responseCode})")
            }
            val total = connection.contentLengthLong
            connection.inputStream.use { input ->
                tempFile.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        done += read
                        if (total > 0) onProgress((done * 100 / total).toInt().coerceIn(0, 100))
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
        if (file.exists()) file.delete()
        if (!tempFile.renameTo(file)) {
            tempFile.copyTo(file, overwrite = true)
            tempFile.delete()
        }
        file
    }

    /** Vrai si Android autorise déjà KINTANA à installer des APK. */
    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    /** Ouvre l'écran système où autoriser KINTANA à installer des applications. */
    fun openInstallSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /** Intent qui lance l'installeur Android sur l'APK téléchargée. */
    fun installIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /** Vrai si la boîte « mise à jour » doit être affichée pour cette version. */
    fun shouldPrompt(info: UpdateInfo): Boolean {
        val shownFor = prefs.getInt(KEY_PROMPTED_VERSION, 0)
        val shownAt = prefs.getLong(KEY_PROMPTED_AT, 0L)
        val recent = System.currentTimeMillis() - shownAt < PROMPT_INTERVAL_MS
        return info.versionCode != shownFor || !recent
    }

    fun markPrompted(info: UpdateInfo) {
        prefs.edit()
            .putInt(KEY_PROMPTED_VERSION, info.versionCode)
            .putLong(KEY_PROMPTED_AT, System.currentTimeMillis())
            .apply()
    }

    /** Vrai si une notification doit être affichée pour cette version. */
    fun shouldNotify(info: UpdateInfo): Boolean {
        if (info.versionCode <= prefs.getInt(KEY_NOTIFIED_VERSION, 0)) return false
        val promptedFor = prefs.getInt(KEY_PROMPTED_VERSION, 0)
        val promptedAt = prefs.getLong(KEY_PROMPTED_AT, 0L)
        val recentlyPrompted = promptedFor == info.versionCode &&
            System.currentTimeMillis() - promptedAt < PROMPT_INTERVAL_MS
        return !recentlyPrompted
    }

    fun markNotified(info: UpdateInfo) {
        prefs.edit().putInt(KEY_NOTIFIED_VERSION, info.versionCode).apply()
    }

    companion object {
        const val LATEST_RELEASE_URL = "https://api.github.com/repos/OMI-IK/Kintana/releases/latest"
        private const val CHECK_INTERVAL_MS = 12L * 60 * 60 * 1000 // 12 h
        private const val PROMPT_INTERVAL_MS = 24L * 60 * 60 * 1000 // 24 h
        private const val KEY_LAST_CHECK = "last_check"
        private const val KEY_PROMPTED_VERSION = "prompted_version"
        private const val KEY_PROMPTED_AT = "prompted_at"
        private const val KEY_NOTIFIED_VERSION = "notified_version"
        private const val TAG = "UpdateChecker"

        /** « 1.5.0 » → 10500 (même schéma que la CI : major×10000 + minor×100 + patch). */
        fun versionCodeOf(versionName: String): Int {
            val parts = versionName.trim().removePrefix("v").split(".")
            val major = parts.getOrNull(0)?.toIntOrNull() ?: return 0
            val minor = parts.getOrNull(1)?.toIntOrNull() ?: 0
            val patch = parts.getOrNull(2)?.toIntOrNull() ?: 0
            return major * 10000 + minor * 100 + patch
        }
    }
}
