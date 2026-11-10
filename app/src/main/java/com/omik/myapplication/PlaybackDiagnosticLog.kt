package com.omik.myapplication

import android.util.Log
import androidx.media3.common.Player

/** Journaux temporaires de la variante diagnostic uniquement. */
object PlaybackDiagnosticLog {
    const val TAG = "KintanaPlaybackDiag"

    val enabled: Boolean
        get() = BuildConfig.DIAGNOSTICS_ENABLED

    fun event(name: String, details: String = "") {
        if (!enabled) return
        Log.i(TAG, if (details.isBlank()) name else "$name $details")
    }

    fun playWhenReadyChanged(playerRole: String, playWhenReady: Boolean, reason: Int) {
        event(
            "play_when_ready",
            "player=$playerRole value=$playWhenReady reason=${playWhenReadyReasonName(reason)}($reason)"
        )
    }

    fun playbackStateChanged(
        playerRole: String,
        state: Int,
        playWhenReady: Boolean,
        positionMs: Long,
        suppressionReason: Int
    ) {
        event(
            "playback_state",
            "player=$playerRole state=${playbackStateName(state)}($state) " +
                "playWhenReady=$playWhenReady positionMs=$positionMs " +
                "suppression=${suppressionReasonName(suppressionReason)}($suppressionReason)"
        )
    }

    fun suppressionReasonChanged(playerRole: String, reason: Int) {
        event("playback_suppression", "player=$playerRole reason=${suppressionReasonName(reason)}($reason)")
    }

    fun resumePosition(positionMs: Long, playRequested: Boolean) {
        event("resume_position", "startPositionMs=${positionMs.coerceAtLeast(0L)} playRequested=$playRequested")
    }

    fun playbackStateName(state: Int): String = when (state) {
        Player.STATE_IDLE -> "idle"
        Player.STATE_BUFFERING -> "buffering"
        Player.STATE_READY -> "ready"
        Player.STATE_ENDED -> "ended"
        else -> "unknown"
    }

    private fun playWhenReadyReasonName(reason: Int): String = when (reason) {
        Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST -> "user_request"
        Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> "audio_focus_loss"
        Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> "audio_becoming_noisy"
        Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE -> "remote"
        Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM -> "end_of_media_item"
        Player.PLAY_WHEN_READY_CHANGE_REASON_SUPPRESSED_TOO_LONG -> "suppressed_too_long"
        else -> "unknown"
    }

    private fun suppressionReasonName(reason: Int): String = when (reason) {
        Player.PLAYBACK_SUPPRESSION_REASON_NONE -> "none"
        Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS -> "transient_audio_focus_loss"
        Player.PLAYBACK_SUPPRESSION_REASON_UNSUITABLE_AUDIO_ROUTE -> "unsuitable_audio_route"
        Player.PLAYBACK_SUPPRESSION_REASON_UNSUITABLE_AUDIO_OUTPUT -> "unsuitable_audio_output"
        else -> "unknown"
    }
}
