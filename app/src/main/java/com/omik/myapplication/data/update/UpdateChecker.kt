package com.omik.myapplication.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.omik.myapplication.BuildConfig
import com.omik.myapplication.data.network.NetworkAccessPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

/** Une nouvelle version publiée sur GitHub Releases. */
data class UpdateInfo(
    val versionName: String,
    val versionCode: Int,
    val apkUrl: String,
    val apkSha256: String? = null,
)

/**
 * Résultat explicite d'une vérification : « à jour » n'est jamais confondu
 * avec un échec réseau ou une vérification ignorée.
 */
sealed interface UpdateCheckOutcome {
    data class Available(val info: UpdateInfo) : UpdateCheckOutcome
    data object UpToDate : UpdateCheckOutcome
    data object Failed : UpdateCheckOutcome
    data object Skipped : UpdateCheckOutcome
}

/**
 * Vérifie les nouvelles versions sur GitHub Releases, télécharge l'APK
 * et prépare l'installation via l'installeur Android.
 */
class UpdateChecker(
    private val context: Context,
    private val networkPolicy: NetworkAccessPolicy = NetworkAccessPolicy(context),
) {

    private val prefs = context.getSharedPreferences("kintana_update", Context.MODE_PRIVATE)

    /**
     * Retourne la dernière version si elle est plus récente que l'application
     * installée. La vérification est limitée à une fois par [CHECK_INTERVAL_MS]
     * pour ménager la limite de requêtes GitHub.
     */
    suspend fun check(force: Boolean = false): UpdateCheckOutcome = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong(KEY_LAST_CHECK, 0L) < CHECK_INTERVAL_MS) {
            return@withContext UpdateCheckOutcome.Skipped
        }
        // Respecte le choix « Wi-Fi uniquement » comme les autres clients réseau.
        val network = networkPolicy.activeValidatedNetwork()
            ?: return@withContext UpdateCheckOutcome.Failed
        try {
            val connection = (network.openConnection(URL(LATEST_RELEASE_URL)) as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 60_000
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "KINTANA-Android")
            }
            try {
                if (connection.responseCode !in 200..299) {
                    Log.w(TAG, "GitHub a répondu ${connection.responseCode}")
                    return@withContext UpdateCheckOutcome.Failed
                }
                val raw = connection.inputStream.use { readBoundedText(it, MAX_JSON_BYTES) }
                    ?: return@withContext UpdateCheckOutcome.Failed
                val json = JSONObject(raw)
                prefs.edit().putLong(KEY_LAST_CHECK, now).apply()
                val tag = json.optString("tag_name").removePrefix("v")
                val code = versionCodeOf(tag)
                Log.i(
                    TAG,
                    "dernière version GitHub : $tag ($code), installée : " +
                        "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
                )
                // Tag illisible ou hors du schéma : ne jamais annoncer « à jour » à tort.
                if (code <= 0) return@withContext UpdateCheckOutcome.Failed
                if (code <= BuildConfig.VERSION_CODE) return@withContext UpdateCheckOutcome.UpToDate
                val assets = json.optJSONArray("assets")
                    ?: return@withContext UpdateCheckOutcome.Failed
                var fallback: UpdateInfo? = null
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name")
                    if (!name.endsWith(".apk", ignoreCase = true)) continue
                    val url = asset.optString("browser_download_url")
                    if (url.isBlank()) continue
                    if (!isAllowedDownloadUrl(url)) {
                        Log.w(TAG, "APK ignorée, hôte de téléchargement non autorisé : $url")
                        continue
                    }
                    val digest = asset.optString("digest")
                        .takeIf { it.startsWith("sha256:", ignoreCase = true) }
                        ?.substringAfter(':')
                        ?.lowercase(Locale.ROOT)
                        ?.takeIf { it.length == 64 }
                    val candidate = UpdateInfo(versionName = tag, versionCode = code, apkUrl = url, apkSha256 = digest)
                    if (name.equals("KINTANA-latest.apk", ignoreCase = true)) {
                        return@withContext UpdateCheckOutcome.Available(candidate)
                    }
                    if (fallback == null) fallback = candidate
                }
                fallback?.let { UpdateCheckOutcome.Available(it) }
                    ?: UpdateCheckOutcome.Failed
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            Log.w(TAG, "vérification impossible : ${e.message}")
            UpdateCheckOutcome.Failed
        }
    }

    /**
     * Télécharge l'APK dans le cache et retourne le fichier.
     *
     * L'URL est revalidée à chaque redirection, la taille est plafonnée et,
     * quand la release publie une empreinte SHA-256, elle est vérifiée avant
     * de rendre le fichier installable.
     */
    suspend fun download(
        info: UpdateInfo,
        onProgress: (Int) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        val safeVersion = info.versionName
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .take(80)
            .ifBlank { "latest" }
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File(dir, "KINTANA-$safeVersion.apk")
        val expected = info.apkSha256?.lowercase(Locale.ROOT)

        if (file.exists() && file.length() > 0L) {
            // Sans empreinte publiée, le cache n'est pas vérifiable : on le remplace.
            if (expected != null && sha256Of(file) == expected) {
                onProgress(100)
                return@withContext file
            }
            file.delete()
        }

        val tempFile = File(dir, "KINTANA-$safeVersion.apk.tmp")
        tempFile.delete()
        var connection: HttpURLConnection? = null
        try {
            connection = openValidatedConnection(info.apkUrl)
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("téléchargement impossible (${connection.responseCode})")
            }
            val total = connection.contentLengthLong
            if (total > MAX_APK_BYTES) throw IllegalStateException("APK trop volumineux")
            val digest = MessageDigest.getInstance("SHA-256")
            var done = 0L
            connection.inputStream.use { input ->
                tempFile.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        done += read
                        if (done > MAX_APK_BYTES) throw IllegalStateException("APK trop volumineux")
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        if (total > 0) onProgress((done * 100 / total).toInt().coerceIn(0, 100))
                    }
                }
            }
            if (done == 0L) throw IllegalStateException("téléchargement vide")
            if (total > 0 && done != total) {
                throw IllegalStateException("téléchargement incomplet ($done/$total octets)")
            }
            if (expected != null) {
                val actual = digest.digest().joinToString("") {
                    (it.toInt() and 0xFF).toString(16).padStart(2, '0')
                }
                if (actual != expected) {
                    throw IllegalStateException("l'APK téléchargée ne correspond pas à l'empreinte publiée")
                }
            } else {
                Log.w(TAG, "aucune empreinte SHA-256 publiée : intégrité de l'APK non vérifiée")
            }
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        } finally {
            connection?.disconnect()
        }
        if (file.exists()) file.delete()
        if (!tempFile.renameTo(file)) {
            tempFile.copyTo(file, overwrite = true)
            tempFile.delete()
        }
        // Ne conserve que l'APK courante dans le cache.
        dir.listFiles()
            ?.filter { it != file && (it.name.endsWith(".apk") || it.name.endsWith(".tmp")) }
            ?.forEach { it.delete() }
        file
    }

    /**
     * Ouvre une connexion HTTPS vers un hôte de téléchargement autorisé.
     * Les redirections sont suivies manuellement afin de revalider chaque cible,
     * et la politique réseau est revérifiée à chaque étape.
     */
    private fun openValidatedConnection(rawUrl: String): HttpURLConnection {
        var url = URL(rawUrl)
        repeat(MAX_REDIRECTS) {
            if (!isAllowedDownloadUrl(url.toString())) {
                throw IllegalStateException("hôte de téléchargement non autorisé : ${url.host}")
            }
            val network = networkPolicy.activeValidatedNetwork()
                ?: throw IllegalStateException("aucun réseau autorisé n’est disponible pour le téléchargement")
            val connection = network.openConnection(url) as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000
            connection.readTimeout = 60_000
            connection.setRequestProperty("User-Agent", "KINTANA-Android")
            if (connection.responseCode in 300..399) {
                val location = connection.getHeaderField("Location")
                    ?: throw IllegalStateException("redirection sans destination")
                connection.disconnect()
                url = URL(url, location)
            } else {
                return connection
            }
        }
        throw IllegalStateException("trop de redirections")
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

    private fun isAllowedDownloadUrl(raw: String): Boolean = runCatching {
        val url = URL(raw)
        url.protocol.equals("https", ignoreCase = true) &&
            url.host.lowercase(Locale.ROOT) in ALLOWED_DOWNLOAD_HOSTS
    }.getOrDefault(false)

    private fun readBoundedText(input: InputStream, maxBytes: Int): String? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (out.size() + read > maxBytes) return null
            out.write(buffer, 0, read)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") {
            (it.toInt() and 0xFF).toString(16).padStart(2, '0')
        }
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

        private const val MAX_JSON_BYTES = 1_048_576
        private const val MAX_APK_BYTES = 300L * 1024 * 1024
        private const val MAX_REDIRECTS = 5

        /** Hôtes légitimes d'une release GitHub (page puis stockage des assets). */
        private val ALLOWED_DOWNLOAD_HOSTS = setOf(
            "github.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com",
        )

        /** Préfixe numérique d'un tag, suffixe pré-release accepté. */
        private val VERSION_PATTERN = Regex("""^v?(\d+)\.(\d+)(?:\.(\d+))?""")

        /** major * 10000 doit tenir dans un Int. */
        private const val MAX_MAJOR = 214_748

        /** « 1.5.0 » → 10500 (même schéma que la CI : major×10000 + minor×100 + patch). */
        fun versionCodeOf(versionName: String): Int {
            val match = VERSION_PATTERN.find(versionName.trim()) ?: return 0
            val major = match.groupValues[1].toIntOrNull() ?: return 0
            val minor = match.groupValues[2].toIntOrNull() ?: return 0
            val patch = match.groupValues[3].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
            if (major > MAX_MAJOR || minor !in 0..99 || patch !in 0..99) {
                Log.w(TAG, "version ignorée, incompatible avec le schéma de versionCode : $versionName")
                return 0
            }
            return major * 10000 + minor * 100 + patch
        }
    }
}
