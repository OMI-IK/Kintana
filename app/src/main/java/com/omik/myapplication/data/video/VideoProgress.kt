package com.omik.myapplication.data.video

data class VideoProgress(val videoId: Long, val positionMs: Long, val updatedAt: Long)

/** A finished video must not reappear as a partially watched video. */
fun resumablePosition(positionMs: Long, durationMs: Long, ended: Boolean): Long {
    val position = positionMs.coerceAtLeast(0L)
    return if (ended || (durationMs > 0L && position >= durationMs)) 0L else position
}

fun videoProgressFraction(positionMs: Long, durationMs: Long): Float =
    if (positionMs <= 0L || durationMs <= 0L) 0f
    else (positionMs.toDouble() / durationMs.toDouble()).coerceIn(0.0, 1.0).toFloat()
