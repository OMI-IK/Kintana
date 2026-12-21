package com.omik.myapplication.data.backup

import com.omik.myapplication.data.settings.PreferencesKintana
import com.omik.myapplication.ui.theme.ThemeMode
import java.math.BigDecimal

/** Format local autonome, destiné à être transporté ultérieurement par un autre composant. */
data class KintanaBackupDocument(
    val exportedAtEpochMs: Long,
    val preferences: BackupPreferences,
    val ratings: List<BackupRating>
)

data class BackupPreferences(
    val themeMode: String,
    val crossfadeActif: Boolean,
    val crossfadeDureeSec: Int,
    val ponderationNotes: Float,
    val antiRepetition: Boolean,
    val decouvertePrioritaire: Boolean
) {
    internal fun toSnapshot(): PreferencesKintana.Snapshot = PreferencesKintana.Snapshot(
        themeMode = ThemeMode.valueOf(themeMode),
        crossfadeActif = crossfadeActif,
        crossfadeDureeSec = crossfadeDureeSec,
        ponderationNotes = ponderationNotes,
        antiRepetition = antiRepetition,
        decouvertePrioritaire = decouvertePrioritaire
    )

    companion object {
        fun from(snapshot: PreferencesKintana.Snapshot) = BackupPreferences(
            themeMode = snapshot.themeMode.name,
            crossfadeActif = snapshot.crossfadeActif,
            crossfadeDureeSec = snapshot.crossfadeDureeSec,
            ponderationNotes = snapshot.ponderationNotes,
            antiRepetition = snapshot.antiRepetition,
            decouvertePrioritaire = snapshot.decouvertePrioritaire
        )
    }
}

data class BackupRating(
    val sourceMediaStoreId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val rating: Float,
    val timestampEpochMs: Long
)

class InvalidKintanaBackupException(message: String, cause: Throwable? = null) :
    IllegalArgumentException(message, cause)

/** JSON versionné strictement décodé avant toute opération de restauration. */
object KintanaBackupFormat {
    const val FORMAT_NAME = "kintana-local-backup"
    const val CURRENT_VERSION = 1
    private const val MAX_JSON_CHARS = 16 * 1024 * 1024
    private const val MAX_RATINGS = 100_000

    fun encode(document: KintanaBackupDocument): String {
        validate(document)
        val out = StringBuilder()
        out.append('{')
        out.append("\"format\":").append(quote(FORMAT_NAME)).append(',')
        out.append("\"version\":").append(CURRENT_VERSION).append(',')
        out.append("\"exportedAtEpochMs\":").append(document.exportedAtEpochMs).append(',')
        out.append("\"preferences\":{")
        out.append("\"themeMode\":").append(quote(document.preferences.themeMode)).append(',')
        out.append("\"crossfadeActif\":").append(document.preferences.crossfadeActif).append(',')
        out.append("\"crossfadeDureeSec\":").append(document.preferences.crossfadeDureeSec).append(',')
        out.append("\"ponderationNotes\":").append(document.preferences.ponderationNotes).append(',')
        out.append("\"antiRepetition\":").append(document.preferences.antiRepetition).append(',')
        out.append("\"decouvertePrioritaire\":").append(document.preferences.decouvertePrioritaire)
        out.append("},\"ratings\":[")
        document.ratings.forEachIndexed { index, rating ->
            if (index > 0) out.append(',')
            out.append('{')
            out.append("\"sourceMediaStoreId\":").append(rating.sourceMediaStoreId).append(',')
            out.append("\"title\":").append(quote(rating.title)).append(',')
            out.append("\"artist\":").append(quote(rating.artist)).append(',')
            out.append("\"album\":").append(quote(rating.album)).append(',')
            out.append("\"durationMs\":").append(rating.durationMs).append(',')
            out.append("\"rating\":").append(rating.rating).append(',')
            out.append("\"timestampEpochMs\":").append(rating.timestampEpochMs)
            out.append('}')
        }
        return out.append("]}").toString()
    }

    fun decode(json: String): KintanaBackupDocument {
        if (json.length > MAX_JSON_CHARS) fail("Backup trop volumineux")
        try {
            val root = JsonParser(json).parse().asObject("racine")
            if (root.required("format").asString("format") != FORMAT_NAME) fail("Format de backup inconnu")
            val version = root.required("version").asLong("version")
            if (version != CURRENT_VERSION.toLong()) {
                fail("Version de backup non prise en charge: $version (attendue: $CURRENT_VERSION)")
            }
            val exportedAt = root.required("exportedAtEpochMs").asLong("exportedAtEpochMs")
            val p = root.required("preferences").asObject("preferences")
            val preferences = BackupPreferences(
                themeMode = p.required("themeMode").asString("preferences.themeMode"),
                crossfadeActif = p.required("crossfadeActif").asBoolean("preferences.crossfadeActif"),
                crossfadeDureeSec = p.required("crossfadeDureeSec").asLong("preferences.crossfadeDureeSec").toIntExact("crossfadeDureeSec"),
                ponderationNotes = p.required("ponderationNotes").asFloat("preferences.ponderationNotes"),
                antiRepetition = p.required("antiRepetition").asBoolean("preferences.antiRepetition"),
                decouvertePrioritaire = p.required("decouvertePrioritaire").asBoolean("preferences.decouvertePrioritaire")
            )
            val ratingValues = root.required("ratings").asArray("ratings")
            if (ratingValues.size > MAX_RATINGS) fail("Trop de notes dans le backup")
            val ratings = ratingValues.mapIndexed { index, value ->
                val obj = value.asObject("ratings[$index]")
                BackupRating(
                    sourceMediaStoreId = obj.required("sourceMediaStoreId").asLong("sourceMediaStoreId"),
                    title = obj.required("title").asString("title"),
                    artist = obj.required("artist").asString("artist"),
                    album = obj.required("album").asString("album"),
                    durationMs = obj.required("durationMs").asLong("durationMs"),
                    rating = obj.required("rating").asFloat("rating"),
                    timestampEpochMs = obj.required("timestampEpochMs").asLong("timestampEpochMs")
                )
            }
            return KintanaBackupDocument(exportedAt, preferences, ratings).also(::validate)
        } catch (e: InvalidKintanaBackupException) {
            throw e
        } catch (e: Exception) {
            throw InvalidKintanaBackupException("Backup JSON invalide: ${e.message ?: "erreur de format"}", e)
        }
    }

    private fun validate(document: KintanaBackupDocument) {
        if (document.exportedAtEpochMs < 0) fail("Date d'export négative")
        val p = document.preferences
        if (runCatching { ThemeMode.valueOf(p.themeMode) }.isFailure) fail("Thème inconnu: ${p.themeMode}")
        if (p.crossfadeDureeSec !in 2..12) fail("Durée de fondu hors limites")
        if (!p.ponderationNotes.isFinite() || p.ponderationNotes !in 0f..2f) fail("Pondération hors limites")
        if (document.ratings.size > MAX_RATINGS) fail("Trop de notes dans le backup")
        val sourceIds = HashSet<Long>()
        for ((index, r) in document.ratings.withIndex()) {
            if (r.sourceMediaStoreId <= 0) fail("ID MediaStore invalide à l'entrée $index")
            if (!sourceIds.add(r.sourceMediaStoreId)) fail("ID MediaStore dupliqué: ${r.sourceMediaStoreId}")
            if (r.title.isBlank() || r.artist.isBlank() || r.album.isBlank()) fail("Métadonnées d'identité incomplètes à l'entrée $index")
            if (r.durationMs < 0) fail("Durée invalide à l'entrée $index")
            if (r.timestampEpochMs < 0) fail("Date de note invalide à l'entrée $index")
            val halfSteps = r.rating * 2f
            if (!r.rating.isFinite() || r.rating !in 0.5f..5f || kotlin.math.abs(halfSteps - halfSteps.toInt()) > 0.0001f) {
                fail("Note invalide à l'entrée $index")
            }
        }
    }

    private fun quote(value: String): String = buildString {
        append('"')
        value.forEach { c ->
            when (c) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (c < ' ') append("\\u%04x".format(c.code)) else append(c)
            }
        }
        append('"')
    }

    private fun fail(message: String): Nothing = throw InvalidKintanaBackupException(message)

    private fun Any?.asObject(where: String): Map<String, Any?> = this as? Map<String, Any?>
        ?: fail("$where doit être un objet")
    private fun Any?.asArray(where: String): List<Any?> = this as? List<Any?>
        ?: fail("$where doit être un tableau")
    private fun Map<String, Any?>.required(key: String): Any? = this[key] ?: fail("Champ manquant: $key")
    private fun Any?.asString(where: String): String = this as? String ?: fail("$where doit être une chaîne")
    private fun Any?.asBoolean(where: String): Boolean = this as? Boolean ?: fail("$where doit être booléen")
    private fun Any?.asLong(where: String): Long = try {
        (this as? JsonNumber)?.raw?.let { BigDecimal(it).longValueExact() } ?: fail("$where doit être un entier")
    } catch (_: ArithmeticException) { fail("$where doit être un entier valide") }
    private fun Any?.asFloat(where: String): Float = try {
        val value = (this as? JsonNumber)?.raw?.toFloat() ?: fail("$where doit être un nombre")
        if (value.isFinite()) value else fail("$where doit être fini")
    } catch (_: NumberFormatException) { fail("$where doit être un nombre valide") }
    private fun Long.toIntExact(where: String): Int = if (this in Int.MIN_VALUE..Int.MAX_VALUE) toInt() else fail("$where hors limites")
}

private data class JsonNumber(val raw: String)

/** Petit parseur JSON autonome pour que le codec reste utilisable en tests JVM sans org.json Android. */
private class JsonParser(private val input: String) {
    private var index = 0

    fun parse(): Any? {
        skipWhitespace()
        val value = readValue()
        skipWhitespace()
        if (index != input.length) error("caractères après la valeur JSON")
        return value
    }

    private fun readValue(): Any? {
        skipWhitespace()
        if (index >= input.length) error("fin inattendue")
        return when (input[index]) {
            '{' -> readObject()
            '[' -> readArray()
            '"' -> readString()
            't' -> { literal("true"); true }
            'f' -> { literal("false"); false }
            'n' -> { literal("null"); null }
            '-', in '0'..'9' -> readNumber()
            else -> error("valeur JSON invalide à $index")
        }
    }

    private fun readObject(): Map<String, Any?> {
        index++
        skipWhitespace()
        val result = LinkedHashMap<String, Any?>()
        if (consume('}')) return result
        while (true) {
            skipWhitespace()
            if (index >= input.length || input[index] != '"') error("clé JSON attendue")
            val key = readString()
            if (result.containsKey(key)) error("clé JSON dupliquée: $key")
            skipWhitespace()
            expect(':')
            result[key] = readValue()
            skipWhitespace()
            if (consume('}')) return result
            expect(',')
        }
    }

    private fun readArray(): List<Any?> {
        index++
        skipWhitespace()
        val result = ArrayList<Any?>()
        if (consume(']')) return result
        while (true) {
            result += readValue()
            skipWhitespace()
            if (consume(']')) return result
            expect(',')
        }
    }

    private fun readString(): String {
        expect('"')
        val out = StringBuilder()
        while (index < input.length) {
            val c = input[index++]
            when {
                c == '"' -> return out.toString()
                c == '\\' -> {
                    if (index >= input.length) error("échappement incomplet")
                    when (val escaped = input[index++]) {
                        '"', '\\', '/' -> out.append(escaped)
                        'b' -> out.append('\b')
                        'f' -> out.append('\u000C')
                        'n' -> out.append('\n')
                        'r' -> out.append('\r')
                        't' -> out.append('\t')
                        'u' -> {
                            if (index + 4 > input.length) error("échappement unicode incomplet")
                            val code = input.substring(index, index + 4).toIntOrNull(16) ?: error("échappement unicode invalide")
                            out.append(code.toChar())
                            index += 4
                        }
                        else -> error("échappement invalide")
                    }
                }
                c < ' ' -> error("caractère de contrôle dans une chaîne")
                else -> out.append(c)
            }
        }
        error("chaîne non terminée")
    }

    private fun readNumber(): JsonNumber {
        val start = index
        consume('-')
        if (consume('0')) {
            if (index < input.length && input[index].isDigit()) error("zéro initial interdit")
        } else {
            if (index >= input.length || input[index] !in '1'..'9') error("nombre invalide")
            while (index < input.length && input[index].isDigit()) index++
        }
        if (consume('.')) {
            if (index >= input.length || !input[index].isDigit()) error("fraction invalide")
            while (index < input.length && input[index].isDigit()) index++
        }
        if (index < input.length && (input[index] == 'e' || input[index] == 'E')) {
            index++
            if (index < input.length && (input[index] == '+' || input[index] == '-')) index++
            if (index >= input.length || !input[index].isDigit()) error("exposant invalide")
            while (index < input.length && input[index].isDigit()) index++
        }
        return JsonNumber(input.substring(start, index))
    }

    private fun literal(value: String) {
        if (!input.startsWith(value, index)) error("valeur JSON invalide à $index")
        index += value.length
    }

    private fun expect(c: Char) {
        if (index >= input.length || input[index] != c) error("'$c' attendu à $index")
        index++
    }

    private fun consume(c: Char): Boolean {
        if (index < input.length && input[index] == c) { index++; return true }
        return false
    }

    private fun skipWhitespace() {
        while (index < input.length) {
            when (input[index]) {
                ' ', '\n', '\r', '\t' -> index++
                else -> return
            }
        }
    }
}
