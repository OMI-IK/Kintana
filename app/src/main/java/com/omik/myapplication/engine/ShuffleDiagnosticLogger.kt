package com.omik.myapplication.engine

import android.content.Context
import android.util.Log
import com.omik.myapplication.BuildConfig
import com.omik.myapplication.data.model.Song
import org.json.JSONObject
import java.io.File
import java.util.Locale

/** A draw record contains aggregate rating counts only; never serialize Song identity or metadata. */
data class ShuffleDrawDiagnostic(
    val mode: String,
    val activeQueue: Boolean,
    val weighted: Boolean,
    val antiRepetition: Boolean,
    val libraryByRating: Map<String, Int>,
    val activeQueueByRating: Map<String, Int>,
    val outsideActiveQueueByRating: Map<String, Int>,
    val candidatePoolByRating: Map<String, Int>,
    val excludedCurrentByRating: Map<String, Int>,
    val excludedRecentTrackByRating: Map<String, Int>,
    val excludedRecentArtistByRating: Map<String, Int>,
    val eligibleByRating: Map<String, Int>,
    val selectedRating: String?,
    val selectedWeight: Double?,
    val recentTrackFilterRelaxed: Boolean = false,
    val recentArtistFilterRelaxed: Boolean = false
)

/** Temporary diagnostic output: app-private no-backup file and local logcat only; no network calls. */
internal object ShuffleDiagnosticLogger {
    const val LOG_TAG = "KintanaShuffleDiag"
    const val FILE_NAME = "kintana_shuffle_diagnostic.log"
    private const val MAX_FILE_BYTES = 512 * 1024L
    private const val MAX_RETAINED_LINES = 1_000
    private val lock = Any()

    private val ratingBuckets: List<String> = listOf("unrated") + (1..10).map {
        String.format(Locale.US, "%.1f", it / 2f)
    }

    fun ratingCounts(songs: Iterable<Song>): Map<String, Int> {
        val counts = ratingBuckets.associateWithTo(linkedMapOf()) { 0 }
        for (song in songs) {
            val bucket = if (!song.isRated) "unrated" else {
                String.format(Locale.US, "%.1f", song.demiEtoiles / 2f)
            }
            counts[bucket] = (counts[bucket] ?: 0) + 1
        }
        return counts
    }

    fun zeroRatingCounts(): Map<String, Int> = ratingBuckets.associateWithTo(linkedMapOf()) { 0 }

    fun record(context: Context, diagnostic: ShuffleDrawDiagnostic) {
        if (!BuildConfig.DIAGNOSTICS_ENABLED) return

        val excluded = JSONObject()
            .put("currentTrack", JSONObject(diagnostic.excludedCurrentByRating))
            .put("recentTrack", JSONObject(diagnostic.excludedRecentTrackByRating))
            .put("recentArtist", JSONObject(diagnostic.excludedRecentArtistByRating))
        val relaxed = JSONObject()
            .put("recentTrack", diagnostic.recentTrackFilterRelaxed)
            .put("recentArtist", diagnostic.recentArtistFilterRelaxed)
        val record = JSONObject()
            .put("timeMs", System.currentTimeMillis())
            .put("mode", diagnostic.mode)
            .put("activeQueue", diagnostic.activeQueue)
            .put("weighted", diagnostic.weighted)
            .put("antiRepetition", diagnostic.antiRepetition)
            .put("libraryByRating", JSONObject(diagnostic.libraryByRating))
            .put("activeQueueByRating", JSONObject(diagnostic.activeQueueByRating))
            .put("outsideActiveQueueByRating", JSONObject(diagnostic.outsideActiveQueueByRating))
            .put("candidatePoolByRating", JSONObject(diagnostic.candidatePoolByRating))
            .put("excludedByReason", excluded)
            .put("filterRelaxed", relaxed)
            .put("eligibleByRating", JSONObject(diagnostic.eligibleByRating))
            .put("selectedRating", diagnostic.selectedRating ?: JSONObject.NULL)
            .put("selectedWeight", diagnostic.selectedWeight ?: JSONObject.NULL)
            .toString()

        val appContext = context.applicationContext
        synchronized(lock) {
            runCatching {
                val file = File(appContext.noBackupFilesDir, FILE_NAME)
                if (file.exists() && file.length() + record.length + 1 > MAX_FILE_BYTES) {
                    val retained = file.readLines().takeLast(MAX_RETAINED_LINES - 1)
                    file.writeText(if (retained.isEmpty()) "" else retained.joinToString("\n", postfix = "\n"))
                }
                file.appendText(record + "\n")
            }.onFailure {
                Log.w(LOG_TAG, "local_log_write_failed")
            }
        }
        Log.i(LOG_TAG, record)
    }

    fun recordDirectChoice(
        context: Context,
        mode: String,
        library: List<Song>,
        queue: List<Song>,
        activeQueue: Boolean,
        selected: Song,
        antiRepetition: Boolean
    ) {
        if (!BuildConfig.DIAGNOSTICS_ENABLED) return
        val candidates = (if (activeQueue) queue else library).distinctBy { it.id }
        val fullLibrary = library.distinctBy { it.id }
        val candidateIds = candidates.mapTo(mutableSetOf()) { it.id }
        val outsideQueue = if (activeQueue) fullLibrary.filter { it.id !in candidateIds } else emptyList()
        val zero = zeroRatingCounts()
        record(
            context,
            ShuffleDrawDiagnostic(
                mode = mode,
                activeQueue = activeQueue,
                weighted = false,
                antiRepetition = antiRepetition,
                libraryByRating = ratingCounts(fullLibrary),
                activeQueueByRating = if (activeQueue) ratingCounts(candidates) else zero,
                outsideActiveQueueByRating = ratingCounts(outsideQueue),
                candidatePoolByRating = ratingCounts(candidates),
                excludedCurrentByRating = zero,
                excludedRecentTrackByRating = zero,
                excludedRecentArtistByRating = zero,
                eligibleByRating = ratingCounts(candidates),
                selectedRating = ratingBucket(selected),
                selectedWeight = null
            )
        )
    }

    fun ratingBucket(song: Song): String = if (!song.isRated) "unrated" else {
        String.format(Locale.US, "%.1f", song.demiEtoiles / 2f)
    }
}
