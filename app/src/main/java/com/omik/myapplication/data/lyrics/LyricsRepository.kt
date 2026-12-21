package com.omik.myapplication.data.lyrics

import com.omik.myapplication.data.model.LyricsLine
import com.omik.myapplication.data.model.LyricsUiState
import com.omik.myapplication.data.model.Song
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Recherche et analyse des paroles.
 *
 * Priorité :
 *  1. fichier .lrc / .txt placé à côté du fichier audio (paroles synchronisées possibles) ;
 *  2. paroles saisies manuellement et stockées dans la base KINTANA.
 */
object LyricsRepository {

    /** Un fichier de paroles n'a aucune raison de dépasser cette taille. */
    private const val MAX_LYRICS_BYTES = 256 * 1024

    fun chargerContenuFichier(song: Song): String? {
        val chemin = song.path ?: return null
        return try {
            val fichier = File(chemin)
            val dossier = fichier.parentFile ?: return null
            val base = fichier.nameWithoutExtension

            // Recherche exacte puis insensible à la casse.
            val candidats = listOf(
                "$base.lrc", "$base.LRC", "$base.txt", "$base.TXT"
            )
            candidats.forEach { nom ->
                val f = File(dossier, nom)
                if (f.isFile && f.canRead()) return lireTexteBorne(f)
            }

            dossier.listFiles()
                ?.firstOrNull {
                    it.isFile &&
                        it.nameWithoutExtension.equals(base, ignoreCase = true) &&
                        it.extension.lowercase() in setOf("lrc", "txt") &&
                        it.canRead()
                }
                ?.let(::lireTexteBorne)
        } catch (_: Exception) {
            null
        }
    }

    /** Lit un fichier de paroles en refusant les fichiers trop volumineux (risque d'OOM). */
    private fun lireTexteBorne(fichier: File): String? = try {
        fichier.inputStream().use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (out.size() + read > MAX_LYRICS_BYTES) return null
                out.write(buffer, 0, read)
            }
            out.toString(Charsets.UTF_8.name())
        }
    } catch (_: Exception) {
        null
    }

    fun analyser(contenu: String?, source: LyricsUiState.Source): LyricsUiState {
        if (contenu.isNullOrBlank()) return LyricsUiState.Vide

        val regex = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
        val lignes = mutableListOf<LyricsLine>()
        var synchronisees = false

        contenu.lineSequence().forEach { brute ->
            val correspondances = regex.findAll(brute).toList()
            val texte = regex.replace(brute, "").trim()

            if (correspondances.isNotEmpty()) {
                synchronisees = true
                if (texte.isNotEmpty()) {
                    correspondances.forEach { m ->
                        val minutes = m.groupValues[1].toIntOrNull() ?: 0
                        val secondes = m.groupValues[2].toIntOrNull() ?: 0
                        val fraction = m.groupValues[3]
                        val millis = if (fraction.isNotEmpty()) {
                            fraction.padEnd(3, '0').take(3).toIntOrNull() ?: 0
                        } else 0
                        lignes += LyricsLine(
                            timeMs = minutes * 60_000L + secondes * 1_000L + millis,
                            text = texte
                        )
                    }
                }
            } else if (texte.isNotEmpty()) {
                lignes += LyricsLine(timeMs = -1L, text = texte)
            }
        }

        if (lignes.isEmpty()) return LyricsUiState.Vide

        val ordonnees = if (synchronisees) lignes.sortedBy { it.timeMs } else lignes
        return LyricsUiState.Disponible(
            lignes = ordonnees,
            synchronisees = synchronisees,
            source = source
        )
    }
}
