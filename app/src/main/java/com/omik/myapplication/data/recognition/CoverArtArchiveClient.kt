package com.omik.myapplication.data.recognition

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** Downloads public cover art only over the currently validated Wi-Fi network. */
class CoverArtArchiveClient(context: Context) {
    private val connectivity = context.applicationContext
        .getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    data class DownloadedCover(val bytes: ByteArray, val extension: String)

    suspend fun downloadFront(releaseGroupMbid: String): DownloadedCover? = withContext(Dispatchers.IO) {
        if (!MBID_REGEX.matches(releaseGroupMbid)) return@withContext null
        val manager = connectivity ?: return@withContext null
        val network = manager.activeNetwork ?: return@withContext null
        if (!validatedWifi(manager, network)) return@withContext null

        var url = URL("https://coverartarchive.org/release-group/$releaseGroupMbid/front-500")
        repeat(MAX_REDIRECTS + 1) { redirectCount ->
            currentCoroutineContext().ensureActive()
            if (!validatedWifi(manager, network) || !isAllowedHost(url)) return@withContext null

            var connection: HttpsURLConnection? = null
            var redirect: URL? = null
            try {
                val opened = network.openConnection(url)
                if (opened !is HttpsURLConnection) return@withContext null
                connection = opened
                connection.requestMethod = "GET"
                connection.connectTimeout = CONNECT_TIMEOUT_MS
                connection.readTimeout = READ_TIMEOUT_MS
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.setRequestProperty("Accept", "image/avif,image/webp,image/png,image/jpeg")
                connection.setRequestProperty("User-Agent", "KINTANA/1.3 (music library cover lookup)")

                val status = connection.responseCode
                currentCoroutineContext().ensureActive()
                if (status in 200..299) {
                    val mime = connection.contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
                    if (!mime.startsWith("image/")) return@withContext null
                    val bytes = connection.inputStream.use { input ->
                        val output = ByteArrayOutputStream()
                        val buffer = ByteArray(8_192)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            if (output.size() + count > MAX_IMAGE_BYTES) return@withContext null
                            output.write(buffer, 0, count)
                        }
                        output.toByteArray()
                    }
                    if (bytes.isEmpty()) return@withContext null
                    val extension = when (mime) {
                        "image/png" -> "png"
                        "image/webp" -> "webp"
                        "image/avif" -> "avif"
                        else -> "jpg"
                    }
                    return@withContext DownloadedCover(bytes, extension)
                }

                if (status !in REDIRECT_STATUSES || redirectCount >= MAX_REDIRECTS) return@withContext null
                val location = connection.getHeaderField("Location") ?: return@withContext null
                redirect = URL(url, location)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: IOException) {
                return@withContext null
            } catch (_: SecurityException) {
                return@withContext null
            } catch (_: Exception) {
                return@withContext null
            } finally {
                connection?.disconnect()
            }
            url = redirect ?: return@withContext null
        }
        null
    }

    private fun validatedWifi(manager: ConnectivityManager, network: Network): Boolean =
        manager.getNetworkCapabilities(network)?.let {
            it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                it.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } == true

    private fun isAllowedHost(url: URL): Boolean {
        if (!url.protocol.equals("https", ignoreCase = true)) return false
        val host = url.host.lowercase()
        return host == "coverartarchive.org" || host == "www.coverartarchive.org" ||
            host == "archive.org" || host.endsWith(".archive.org")
    }

    private companion object {
        val MBID_REGEX = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
        val REDIRECT_STATUSES = setOf(301, 302, 303, 307, 308)
        const val MAX_REDIRECTS = 4
        const val MAX_IMAGE_BYTES = 5 * 1024 * 1024
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 15_000
    }
}
