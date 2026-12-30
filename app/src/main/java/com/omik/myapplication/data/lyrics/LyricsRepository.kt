package com.omik.myapplication.data.lyrics

import com.omik.myapplication.data.model.LyricsLine
import com.omik.myapplication.data.model.LyricsUiState
import com.omik.myapplication.data.model.Song
import java.io.File

/**
 * Recherche et analyse des paroles.
 *
 * Priorité :
 *  1. fichier .lrc / .txt placé à côté du fichier audio (paroles synchronisées possibles) ;
 *  2. paroles saisies manuellement et stockées dans la base KINTANA.
 */
object LyricsRepository {

    private val LRC_TIMESTAMP_REGEX = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val LRC_METADATA_REGEX = Regex(
        """^\[(ar|ti|al|by|offset|re|ve|length|lang|tool):.*]$""",
        RegexOption.IGNORE_CASE
    )

    /** Indique si le contenu contient au moins un horodatage LRC exploitable. */
    fun contientHorodatagesLrc(contenu: String?): Boolean {
        if (contenu.isNullOrBlank()) return false
        return contenu.lineSequence().any { brute ->
            LRC_TIMESTAMP_REGEX.containsMatchIn(brute) &&
                LRC_TIMESTAMP_REGEX.replace(brute, "").trim().isNotEmpty()
        }
    }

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
                if (f.isFile && f.canRead()) return f.readText()
            }

            dossier.listFiles()
                ?.firstOrNull {
                    it.isFile &&
                        it.nameWithoutExtension.equals(base, ignoreCase = true) &&
                        it.extension.lowercase() in setOf("lrc", "txt") &&
                        it.canRead()
                }
                ?.readText()
        } catch (_: Exception) {
            null
        }
    }

    fun analyser(contenu: String?, source: LyricsUiState.Source): LyricsUiState {
        if (contenu.isNullOrBlank()) return LyricsUiState.Vide

        val regex = LRC_TIMESTAMP_REGEX
        val lignes = mutableListOf<LyricsLine>()
        var synchronisees = false

        contenu.lineSequence().forEach { brute ->
            val correspondances = regex.findAll(brute).toList()
            val texte = regex.replace(brute, "").trim()

            if (correspondances.isNotEmpty()) {
                synchronisees = true
                if (texte.isNotEmpty()) {
                    correspondances.forEach { m ->
                        lignes += LyricsLine(
                            timeMs = horodatageMs(m),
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

    /**
     * Extrait les lignes éditables pour la synchronisation pas à pas.
     * Les balises de métadonnées LRC ([ar:...], [offset:...]) sont ignorées ;
     * une ligne sans horodatage reçoit timeMs = -1.
     */
    fun lignesEdition(contenu: String?): List<LyricsLine> {
        if (contenu.isNullOrBlank()) return emptyList()
        val lignes = mutableListOf<LyricsLine>()
        contenu.lineSequence().forEach { brute ->
            val trimmed = brute.trim()
            if (trimmed.isEmpty() || LRC_METADATA_REGEX.matches(trimmed)) return@forEach
            val correspondances = LRC_TIMESTAMP_REGEX.findAll(brute).toList()
            val texte = LRC_TIMESTAMP_REGEX.replace(brute, "").trim()
            if (texte.isEmpty()) return@forEach
            if (correspondances.isEmpty()) {
                lignes += LyricsLine(timeMs = -1L, text = texte)
            } else {
                correspondances.forEach { m ->
                    lignes += LyricsLine(timeMs = horodatageMs(m), text = texte)
                }
            }
        }
        return lignes
    }

    /** Construit un contenu LRC à partir des lignes éditées (horodatées ou non). */
    fun formaterLrc(lignes: List<LyricsLine>): String = lignes
        .filter { it.text.isNotBlank() }
        .joinToString("\n") { ligne ->
            val texte = ligne.text.trim()
            if (ligne.timeMs >= 0L) "[${formaterTempsLrc(ligne.timeMs)}] $texte" else texte
        }

    fun formaterTempsLrc(timeMs: Long): String {
        val totalCentis = timeMs.coerceAtLeast(0L) / 10L
        val minutes = totalCentis / 6000L
        val secondes = (totalCentis % 6000L) / 100L
        val centis = totalCentis % 100L
        return String.format(java.util.Locale.US, "%02d:%02d.%02d", minutes, secondes, centis)
    }

    private fun horodatageMs(m: MatchResult): Long {
        val minutes = m.groupValues[1].toIntOrNull() ?: 0
        val secondes = m.groupValues[2].toIntOrNull() ?: 0
        val fraction = m.groupValues[3]
        val millis = if (fraction.isNotEmpty()) {
            fraction.padEnd(3, '0').take(3).toIntOrNull() ?: 0
        } else 0
        return minutes * 60_000L + secondes * 1_000L + millis
    }
}
