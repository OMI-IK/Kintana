package com.omik.myapplication.data.sync

import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

/**
 * Identité stable d'un morceau entre appareils.
 *
 * L'id MediaStore (`song_id`) est propre à chaque téléphone : impossible de rapprocher
 * les goûts de deux utilisateurs avec. La clé ci-dessous est un hash SHA-256 de
 * `titre | artiste | album | durée (s)` normalisés (minuscules, sans accents ni ponctuation),
 * même esprit que `SongIdentity` de l'ancien backup local — mais déterministe sur tous
 * les appareils sans jamais utiliser ni chemin, ni URI, ni id local.
 *
 * Les morceaux dont le titre/artiste/album est générique (« inconnu », etc.) n'ont pas de
 * clé : ils ne sont jamais synchronisés ni partagés (on ne devine pas une identité).
 */
object TrackKeys {

    fun keyFor(title: String, artist: String, album: String, durationMs: Long): String? {
        val t = normalize(title)
        val a = normalize(artist)
        val al = normalize(album)
        if (durationMs < 0L || t.isNullOrBlank() || a.isNullOrBlank() || al.isNullOrBlank()) return null
        if (t in GENERIC || a in GENERIC || al in GENERIC) return null
        val durationSec = (durationMs + 500L) / 1000L
        val raw = "$t|$a|$al|$durationSec"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun normalize(value: String): String? {
        val decomposed = Normalizer.normalize(value.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
        val stripped = decomposed.replace(Regex("\\p{Mn}+"), "")
        val cleaned = stripped.replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
        return cleaned.takeIf { it.isNotEmpty() }
    }

    private val GENERIC = setOf("inconnu", "artiste inconnu", "album inconnu", "unknown", "unknown artist", "unknown album")
}
