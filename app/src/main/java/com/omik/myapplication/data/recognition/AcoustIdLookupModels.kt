package com.omik.myapplication.data.recognition

/** A single title suggestion returned by AcoustID and its linked MusicBrainz metadata. */
data class AcoustIdSuggestion(
    val title: String,
    val artist: String,
    val releaseGroup: String,
    /** MusicBrainz release-group type exactly as supplied, or "Inconnu" if unavailable. */
    val releaseGroupType: String,
    val score: Double,
    val sourceUrl: String? = null,
    val releaseGroupMbid: String? = null,
    /** Genre trouvé dans un catalogue après vérification, ou null si inconnu. */
    val genre: String? = null,
    /** Niveau de confiance affiché pour les propositions IA/web : Sûr, Probable ou Incertain. */
    val confidence: String? = null,
    /** Source détaillée (ex. domaine web ou catalogue). */
    val source: String? = null
)

/** Typed outcome: transport/service errors are values; coroutine cancellation still propagates. */
sealed class AcoustIdLookupResult {
    data class Success(val suggestions: List<AcoustIdSuggestion>) : AcoustIdLookupResult()
    data class Failure(val error: AcoustIdLookupError) : AcoustIdLookupResult()
}

data class AcoustIdLookupError(
    val kind: Kind,
    val message: String,
    /** Present when AcoustID supplies a numeric Retry-After header for HTTP 429. */
    val retryAfterSeconds: Long? = null
) {
    enum class Kind {
        INVALID_INPUT,
        WIFI_UNAVAILABLE,
        NETWORK,
        RATE_LIMITED,
        HTTP,
        SERVICE,
        MALFORMED_RESPONSE
    }
}

/** Parsing is deliberately implemented without Android or third-party JSON dependencies. */
internal object AcoustIdResponseParser {
    fun parse(json: String): AcoustIdLookupResult {
        val root = try {
            JsonReader(json).readDocument() as? JsonValue.ObjectValue
        } catch (_: JsonParseException) {
            null
        } ?: return malformed()

        val status = root.string("status")
        if (status != "ok") {
            val error = root.obj("error")
            val code = error?.value("code")?.asText()
            val detail = error?.string("message")
            val description = listOfNotNull(code, detail).joinToString(": ")
                .ifBlank { "Le service AcoustID a refusé la recherche." }
            return AcoustIdLookupResult.Failure(
                AcoustIdLookupError(AcoustIdLookupError.Kind.SERVICE, description)
            )
        }

        val results = root.array("results") ?: return malformed()
        val suggestions = buildList {
            for (result in results.values) {
                val resultObject = result as? JsonValue.ObjectValue ?: continue
                val score = resultObject.number("score")?.takeIf { it.isFinite() } ?: continue
                val recordings = resultObject.array("recordings")?.values
                if (recordings.isNullOrEmpty()) {
                    // Keep an AcoustID match visible even when MusicBrainz has no linked metadata.
                    add(AcoustIdSuggestion("Inconnu", "Inconnu", "Inconnu", "Inconnu", score))
                    continue
                }
                for (recordingValue in recordings) {
                    val recording = recordingValue as? JsonValue.ObjectValue ?: continue
                    val title = recording.string("title")?.takeIf { it.isNotBlank() } ?: "Inconnu"
                    val artistNames = recording.array("artists")?.values.orEmpty()
                        .mapNotNull { (it as? JsonValue.ObjectValue)?.string("name")?.takeIf(String::isNotBlank) }
                    val releaseGroups = recording.array("releasegroups")?.values.orEmpty()
                    if (releaseGroups.isEmpty()) {
                        add(
                            AcoustIdSuggestion(
                                title = title,
                                artist = artistNames.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Inconnu",
                                releaseGroup = "Inconnu",
                                releaseGroupType = "Inconnu",
                                score = score
                            )
                        )
                    } else {
                        for (groupValue in releaseGroups) {
                            val group = groupValue as? JsonValue.ObjectValue ?: continue
                            add(
                                AcoustIdSuggestion(
                                    title = title,
                                    artist = artistNames.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Inconnu",
                                    releaseGroup = group.string("title")?.takeIf { it.isNotBlank() } ?: "Inconnu",
                                    releaseGroupType = group.string("type")?.takeIf { it.isNotBlank() } ?: "Inconnu",
                                    score = score,
                                    sourceUrl = group.string("id")?.takeIf { it.isNotBlank() }
                                        ?.let { "https://musicbrainz.org/release-group/$it" },
                                    releaseGroupMbid = group.string("id")?.takeIf { it.isNotBlank() }
                                )
                            )
                        }
                    }
                }
            }
        }
        return AcoustIdLookupResult.Success(suggestions)
    }

    private fun malformed() = AcoustIdLookupResult.Failure(
        AcoustIdLookupError(
            AcoustIdLookupError.Kind.MALFORMED_RESPONSE,
            "La réponse reçue du service AcoustID est invalide."
        )
    )
}

internal sealed class JsonValue {
    data class ObjectValue(val values: Map<String, JsonValue>) : JsonValue() {
        fun value(name: String): JsonValue? = values[name]
        fun string(name: String): String? = value(name)?.asText()
        fun number(name: String): Double? = value(name)?.asNumber()
        fun obj(name: String): ObjectValue? = value(name) as? ObjectValue
        fun array(name: String): ArrayValue? = value(name) as? ArrayValue
    }

    data class ArrayValue(val values: List<JsonValue>) : JsonValue()
    data class StringValue(val value: String) : JsonValue()
    data class NumberValue(val value: Double) : JsonValue()
    data object OtherValue : JsonValue()

    fun asText(): String? = (this as? StringValue)?.value
    fun asNumber(): Double? = (this as? NumberValue)?.value
}

internal class JsonParseException : Exception()

/** Small strict JSON reader for response parsing; rejects trailing data and malformed escapes. */
internal class JsonReader(private val source: String) {
    private var index = 0

    fun readDocument(): JsonValue {
        skipWhitespace()
        val value = readValue()
        skipWhitespace()
        if (index != source.length) fail()
        return value
    }

    private fun readValue(): JsonValue {
        skipWhitespace()
        return when (peek()) {
            '{' -> readObject()
            '[' -> readArray()
            '"' -> JsonValue.StringValue(readString())
            't' -> { readLiteral("true"); JsonValue.OtherValue }
            'f' -> { readLiteral("false"); JsonValue.OtherValue }
            'n' -> { readLiteral("null"); JsonValue.OtherValue }
            '-', in '0'..'9' -> readNumber()
            else -> fail()
        }
    }

    private fun readObject(): JsonValue.ObjectValue {
        expect('{')
        skipWhitespace()
        val values = linkedMapOf<String, JsonValue>()
        if (peek() == '}') { index++; return JsonValue.ObjectValue(values) }
        while (true) {
            skipWhitespace()
            if (peek() != '"') fail()
            val key = readString()
            skipWhitespace()
            expect(':')
            values[key] = readValue()
            skipWhitespace()
            when (peek()) {
                ',' -> index++
                '}' -> { index++; return JsonValue.ObjectValue(values) }
                else -> fail()
            }
        }
    }

    private fun readArray(): JsonValue.ArrayValue {
        expect('[')
        skipWhitespace()
        val values = mutableListOf<JsonValue>()
        if (peek() == ']') { index++; return JsonValue.ArrayValue(values) }
        while (true) {
            values += readValue()
            skipWhitespace()
            when (peek()) {
                ',' -> index++
                ']' -> { index++; return JsonValue.ArrayValue(values) }
                else -> fail()
            }
        }
    }

    private fun readString(): String {
        expect('"')
        val result = StringBuilder()
        while (index < source.length) {
            val char = source[index++]
            when {
                char == '"' -> return result.toString()
                char == '\\' -> {
                    if (index >= source.length) fail()
                    when (val escaped = source[index++]) {
                        '"', '\\', '/' -> result.append(escaped)
                        'b' -> result.append('\b')
                        'f' -> result.append('\u000c')
                        'n' -> result.append('\n')
                        'r' -> result.append('\r')
                        't' -> result.append('\t')
                        'u' -> {
                            if (index + 4 > source.length) fail()
                            val code = source.substring(index, index + 4).toIntOrNull(16) ?: fail()
                            result.append(code.toChar())
                            index += 4
                        }
                        else -> fail()
                    }
                }
                char < ' ' -> fail()
                else -> result.append(char)
            }
        }
        fail()
    }

    private fun readNumber(): JsonValue.NumberValue {
        val start = index
        if (peek() == '-') index++
        when {
            peek() == '0' -> index++
            peek() in '1'..'9' -> while (peek() in '0'..'9') index++
            else -> fail()
        }
        if (peek() == '.') {
            index++
            if (peek() !in '0'..'9') fail()
            while (peek() in '0'..'9') index++
        }
        if (peek() == 'e' || peek() == 'E') {
            index++
            if (peek() == '+' || peek() == '-') index++
            if (peek() !in '0'..'9') fail()
            while (peek() in '0'..'9') index++
        }
        val number = source.substring(start, index).toDoubleOrNull() ?: fail()
        return JsonValue.NumberValue(number)
    }

    private fun readLiteral(literal: String) {
        if (!source.startsWith(literal, index)) fail()
        index += literal.length
    }

    private fun expect(char: Char) {
        if (peek() != char) fail()
        index++
    }

    private fun peek(): Char = source.getOrNull(index) ?: '\u0000'
    private fun skipWhitespace() { while (peek() == ' ' || peek() == '\n' || peek() == '\r' || peek() == '\t') index++ }
    private fun fail(): Nothing = throw JsonParseException()
}
