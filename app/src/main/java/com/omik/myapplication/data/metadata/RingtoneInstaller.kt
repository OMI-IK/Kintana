package com.omik.myapplication.data.metadata

import android.content.ContentValues
import android.content.Context
import android.media.RingtoneManager
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import com.omik.myapplication.data.model.Song
import java.io.File

/** Copies an explicitly selected local song into Android's ringtone collection. */
object RingtoneInstaller {
    fun install(context: Context, song: Song) {
        require(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "Le choix de sonnerie depuis KINTANA nécessite Android 10 ou une version ultérieure."
        }
        check(Settings.System.canWrite(context)) {
            "Autorisez KINTANA à modifier les paramètres système avant de définir la sonnerie."
        }
        val source = requireNotNull(song.contentUri) { "Le fichier audio n'est plus accessible." }
        val extension = song.path?.substringAfterLast('.', "")
            ?.lowercase()
            ?.takeIf { it.matches(Regex("[a-z0-9]{1,8}")) }
            ?: "mp3"
        val safeTitle = song.title.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifBlank { "Sonnerie" }
        val displayName = "$safeTitle.$extension"
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Audio.Media.TITLE, song.title)
            put(MediaStore.Audio.Media.MIME_TYPE, context.contentResolver.getType(source) ?: "audio/mpeg")
            put(MediaStore.Audio.Media.RELATIVE_PATH, "Ringtones/KINTANA")
            put(MediaStore.Audio.Media.IS_RINGTONE, 1)
            put(MediaStore.Audio.Media.IS_MUSIC, 0)
            put(MediaStore.Audio.Media.IS_NOTIFICATION, 0)
            put(MediaStore.Audio.Media.IS_ALARM, 0)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val destination = requireNotNull(resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)) {
            "Android n'a pas pu créer le fichier de sonnerie."
        }
        try {
            val input = requireNotNull(resolver.openInputStream(source)) { "Le fichier audio source ne peut pas être lu." }
            val output = requireNotNull(resolver.openOutputStream(destination, "w")) { "Le fichier de sonnerie ne peut pas être écrit." }
            input.use { inStream -> output.use { outStream -> inStream.copyTo(outStream) } }
            check(resolver.update(destination, ContentValues().apply {
                put(MediaStore.Audio.Media.IS_PENDING, 0)
            }, null, null) > 0) { "Android n'a pas finalisé le fichier de sonnerie." }
            RingtoneManager.setActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE, destination)
        } catch (error: Exception) {
            runCatching { resolver.delete(destination, null, null) }
            throw error
        }
    }
}
