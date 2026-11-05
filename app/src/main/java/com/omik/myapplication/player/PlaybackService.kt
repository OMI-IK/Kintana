package com.omik.myapplication.player

import android.app.PendingIntent
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.omik.myapplication.MainActivity

class PlaybackService : MediaSessionService() {

    companion object {
        const val LOCAL_BIND_ACTION = "com.omik.myapplication.player.LOCAL_BIND"
    }

    inner class LocalBinder : Binder() {
        val service: PlaybackService
            get() = this@PlaybackService
    }

    private val localBinder = LocalBinder()
    private lateinit var activePlayer: ExoPlayer
    private lateinit var inactivePlayer: ExoPlayer
    private lateinit var audioAttributes: AudioAttributes
    private var mediaSession: MediaSession? = null

    val currentPlayer: ExoPlayer
        get() = activePlayer

    val sparePlayer: ExoPlayer
        get() = inactivePlayer

    override fun onBind(intent: Intent?): IBinder? {
        return if (intent?.action == LOCAL_BIND_ACTION) localBinder else super.onBind(intent)
    }

    override fun onCreate() {
        super.onCreate()

        audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        activePlayer = buildPlayer(handleAudioFocus = true)
        inactivePlayer = buildPlayer(handleAudioFocus = false)

        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaSession.Builder(this, activePlayer)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
    }

    private fun buildPlayer(handleAudioFocus: Boolean): ExoPlayer {
        return ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, handleAudioFocus)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .apply { setSeekParameters(SeekParameters.EXACT) }
    }

    /**
     * Makes the already-playing spare player the session player without changing its
     * playback position, media item, or playWhenReady state. Returns false off-main-thread
     * or if the service/session is not ready.
     */
    fun swapPlayers(): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) return false
        val session = mediaSession ?: return false
        if (!::activePlayer.isInitialized || !::inactivePlayer.isInitialized) return false

        val outgoing = activePlayer
        val incoming = inactivePlayer
        if (outgoing === incoming) return false

        // Publish the new roles and session player before clearing the old session player.
        incoming.volume = 1f
        session.setPlayer(incoming)
        activePlayer = incoming
        inactivePlayer = outgoing

        // Release the old focus request before enabling automatic focus handling on the
        // incoming player. This avoids two simultaneous requests during an overlap; the
        // incoming playback itself is not stopped, paused, sought, or re-prepared here.
        outgoing.setAudioAttributes(audioAttributes, false)
        outgoing.stop()
        outgoing.clearMediaItems()
        outgoing.volume = 0f
        incoming.setAudioAttributes(audioAttributes, true)
        return true
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null

        if (::activePlayer.isInitialized) activePlayer.release()
        if (::inactivePlayer.isInitialized &&
            (!::activePlayer.isInitialized || inactivePlayer !== activePlayer)
        ) {
            inactivePlayer.release()
        }
        super.onDestroy()
    }
}
