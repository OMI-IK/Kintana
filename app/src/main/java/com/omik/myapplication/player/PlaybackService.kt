package com.omik.myapplication.player

import android.app.PendingIntent
import android.content.Intent
import android.media.audiofx.Equalizer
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
    private val equalizers = mutableMapOf<ExoPlayer, Equalizer>()
    private val equalizerSessionIds = mutableMapOf<ExoPlayer, Int>()
    private var equalizerEnabled = false
    private var equalizerBandsDb = List(5) { 0f }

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
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaSession.Builder(this, activePlayer)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
    }

    private fun buildPlayer(handleAudioFocus: Boolean): ExoPlayer {
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, handleAudioFocus)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .apply { setSeekParameters(SeekParameters.EXACT) }
        player.addListener(object : androidx.media3.common.Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                attachEqualizer(player, audioSessionId)
            }
        })
        attachEqualizer(player, player.audioSessionId)
        return player
    }

    /** Applies the same five-band curve to both decks, including a deck prepared for crossfade. */
    fun setEqualizerSettings(enabled: Boolean, bandsDb: List<Float>) {
        equalizerEnabled = enabled
        equalizerBandsDb = (bandsDb.take(5) + List((5 - bandsDb.size).coerceAtLeast(0)) { 0f })
            .map { it.coerceIn(-12f, 12f) }
        if (::activePlayer.isInitialized) attachEqualizer(activePlayer, activePlayer.audioSessionId)
        if (::inactivePlayer.isInitialized) attachEqualizer(inactivePlayer, inactivePlayer.audioSessionId)
        applyEqualizerToAll()
    }

    private fun attachEqualizer(player: ExoPlayer, sessionId: Int) {
        if (sessionId <= 0) return
        if (equalizerSessionIds[player] == sessionId && equalizers[player] != null) {
            applyEqualizer(equalizers[player]!!)
            return
        }
        equalizers.remove(player)?.runCatching { release() }
        equalizerSessionIds.remove(player)
        val effect = runCatching { Equalizer(0, sessionId) }.getOrNull() ?: return
        equalizers[player] = effect
        equalizerSessionIds[player] = sessionId
        applyEqualizer(effect)
    }

    private fun applyEqualizerToAll() {
        equalizers.values.toList().forEach(::applyEqualizer)
    }

    private fun applyEqualizer(effect: Equalizer) {
        runCatching {
            val targetsHz = floatArrayOf(60f, 250f, 1_000f, 4_000f, 16_000f)
            val range = effect.bandLevelRange
            for (band in 0 until effect.numberOfBands.toInt()) {
                val centerHz = effect.getCenterFreq(band.toShort()).toFloat() / 1_000f
                val db = interpolateBand(centerHz, targetsHz, equalizerBandsDb)
                val millibels = (db * 100f).toInt().coerceIn(range[0].toInt(), range[1].toInt())
                effect.setBandLevel(band.toShort(), millibels.toShort())
            }
            effect.enabled = equalizerEnabled
        }
    }

    private fun interpolateBand(frequencyHz: Float, targetsHz: FloatArray, valuesDb: List<Float>): Float {
        if (frequencyHz <= targetsHz.first()) return valuesDb.first()
        if (frequencyHz >= targetsHz.last()) return valuesDb.last()
        for (index in 0 until targetsHz.lastIndex) {
            val low = targetsHz[index]
            val high = targetsHz[index + 1]
            if (frequencyHz in low..high) {
                val portion = (frequencyHz - low) / (high - low)
                return valuesDb[index] + (valuesDb[index + 1] - valuesDb[index]) * portion
            }
        }
        return 0f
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
        attachEqualizer(incoming, incoming.audioSessionId)
        attachEqualizer(outgoing, outgoing.audioSessionId)
        return true
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onDestroy() {
        equalizers.values.forEach { runCatching { it.release() } }
        equalizers.clear()
        equalizerSessionIds.clear()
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
