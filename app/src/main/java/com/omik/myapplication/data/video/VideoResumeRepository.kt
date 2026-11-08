package com.omik.myapplication.data.video

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Application-scoped, ordered writes survive the closing of a screen or ViewModel. */
class VideoResumeRepository private constructor(context: Context) {
    private val app = context.applicationContext
    private val dao = VideoResumeDatabase.getInstance(app).videoResumeDao()
    private val dispatcher = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val ready = CompletableDeferred<Unit>()
    private val _progress = MutableStateFlow<List<VideoProgress>>(emptyList())
    val progress = _progress.asStateFlow()
    private var lastUpdatedAt = 0L

    init {
        scope.launch {
            try {
                // Import the one pre-refactor resume point once, without changing the music DB.
                val prefs = app.getSharedPreferences("kintana_settings", Context.MODE_PRIVATE)
                if (!prefs.getBoolean("video_resume_room_migrated", false)) {
                    val id = prefs.getLong("video_resume_media_id", -1L)
                    val position = prefs.getLong("video_resume_position_ms", 0L)
                    if (id >= 0L && position > 0L && dao.find(id) == null) {
                        dao.put(VideoResumeEntity(id, position, System.currentTimeMillis()))
                    }
                    check(prefs.edit().putBoolean("video_resume_room_migrated", true).commit())
                }
                refresh()
                ready.complete(Unit)
            } catch (error: Exception) {
                Log.e("VideoResume", "Impossible de charger les positions vidéo", error)
                ready.completeExceptionally(error)
            }
        }
    }

    suspend fun positionFor(videoId: Long): Long = withContext(dispatcher) {
        ready.await()
        _progress.value.firstOrNull { it.videoId == videoId }?.positionMs ?: 0L
    }

    /** Capture player state on the main thread before calling this method. */
    fun save(videoId: Long, positionMs: Long, durationMs: Long, ended: Boolean = false) {
        if (videoId < 0L) return
        val position = resumablePosition(positionMs, durationMs, ended)
        scope.launch {
            try {
                ready.await()
                if (position == 0L) {
                    dao.delete(videoId)
                } else {
                    lastUpdatedAt = maxOf(System.currentTimeMillis(), lastUpdatedAt + 1L)
                    dao.put(VideoResumeEntity(videoId, position, lastUpdatedAt))
                }
                refresh()
            } catch (error: Exception) {
                Log.e("VideoResume", "Impossible d’enregistrer la position vidéo", error)
            }
        }
    }

    private fun refresh() {
        val rows = dao.getAll()
        lastUpdatedAt = maxOf(lastUpdatedAt, rows.maxOfOrNull { it.updatedAt } ?: 0L)
        _progress.value = rows.map { VideoProgress(it.videoId, it.positionMs, it.updatedAt) }
    }

    companion object {
        @Volatile private var instance: VideoResumeRepository? = null
        fun getInstance(context: Context): VideoResumeRepository = instance ?: synchronized(this) {
            instance ?: VideoResumeRepository(context).also { instance = it }
        }
    }
}
