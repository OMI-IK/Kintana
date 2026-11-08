package com.omik.myapplication.player

import android.app.PendingIntent
import android.content.Intent
import android.media.audiofx.Equalizer
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.omik.myapplication.MainActivity
import com.omik.myapplication.data.settings.PreferencesKintana
import com.omik.myapplication.engine.FadeProgress
import com.omik.myapplication.engine.QueuePlayback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    companion object {
        const val LOCAL_BIND_ACTION = "com.omik.myapplication.player.LOCAL_BIND"
        const val ACTION_OPEN_NOTIFICATION_RATING = "com.omik.myapplication.action.RATE_CURRENT_TRACK"
        private const val ACTION_NOTIFICATION_PREVIOUS = "com.omik.myapplication.action.NOTIFICATION_PREVIOUS"
        private const val ACTION_NOTIFICATION_NEXT = "com.omik.myapplication.action.NOTIFICATION_NEXT"
        private const val ACTION_NOTIFICATION_SEEK_BACK = "com.omik.myapplication.action.NOTIFICATION_SEEK_BACK"
        private const val ACTION_NOTIFICATION_SEEK_FORWARD = "com.omik.myapplication.action.NOTIFICATION_SEEK_FORWARD"
        private const val NOTIFICATION_SEEK_INCREMENT_MS = 10_000L
    }

    inner class LocalBinder : Binder() {
        val service: PlaybackService
            get() = this@PlaybackService
    }

    private val localBinder = LocalBinder()
    private lateinit var activePlayer: ExoPlayer
    private lateinit var inactivePlayer: ExoPlayer
    private var videoPlayer: ExoPlayer? = null
    private lateinit var audioAttributes: AudioAttributes
    private var mediaSession: MediaSession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val playbackPreferences by lazy { PreferencesKintana(this) }
    private var detachedQueue: List<MediaItem>? = null
    private var detachedQueueIndex = -1
    private var detachedQueueLabel = "File d’attente"
    private var detachedQueueIsManual = false
    private var detachedRepeatTrack = false
    private var detachedRepeatQueue = false
    private var detachedEndHandledMediaId: String? = null
    private var detachedCrossfadeJob: Job? = null
    private var detachedCrossfadeAttemptMediaId: String? = null
    private var detachedCrossfadeSourceMediaId: String? = null
    private var detachedCrossfadeTargetIndex: Int? = null
    private var detachedCrossfadeReady = false
    private val equalizers = mutableMapOf<ExoPlayer, Equalizer>()
    private val equalizerSessionIds = mutableMapOf<ExoPlayer, Int>()
    private var equalizerEnabled = false
    private var equalizerBandsDb = List(5) { 0f }
    private var notificationPreviousCallback: (() -> Unit)? = null
    private var notificationNextCallback: (() -> Unit)? = null

    private val notificationPreviousCommand = SessionCommand(ACTION_NOTIFICATION_PREVIOUS, Bundle.EMPTY)
    private val notificationNextCommand = SessionCommand(ACTION_NOTIFICATION_NEXT, Bundle.EMPTY)
    private val notificationSeekBackCommand = SessionCommand(ACTION_NOTIFICATION_SEEK_BACK, Bundle.EMPTY)
    private val notificationSeekForwardCommand = SessionCommand(ACTION_NOTIFICATION_SEEK_FORWARD, Bundle.EMPTY)
    // Android System UI fixes play/pause, previous, and next as its first three slots.
    private val notificationButtonPreferences = listOf(
        CommandButton.Builder(CommandButton.ICON_PREVIOUS)
            .setDisplayName("Précédent")
            .setSessionCommand(notificationPreviousCommand)
            .setSlots(CommandButton.SLOT_BACK)
            .build(),
        CommandButton.Builder(CommandButton.ICON_SKIP_BACK_10)
            .setDisplayName("Retour 10 s")
            .setSessionCommand(notificationSeekBackCommand)
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build(),
        CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_10)
            .setDisplayName("Avance 10 s")
            .setSessionCommand(notificationSeekForwardCommand)
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build(),
        CommandButton.Builder(CommandButton.ICON_NEXT)
            .setDisplayName("Suivant")
            .setSessionCommand(notificationNextCommand)
            .setSlots(CommandButton.SLOT_FORWARD)
            .build()
    )

    private val mediaSessionCallback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val result = MediaSession.ConnectionResult.AcceptedResultBuilder(session)
            if (session.isMediaNotificationController(controller)) {
                val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                    .add(notificationPreviousCommand)
                    .add(notificationNextCommand)
                    .add(notificationSeekBackCommand)
                    .add(notificationSeekForwardCommand)
                    .build()
                result
                    .setAvailableSessionCommands(sessionCommands)
                    .setMediaButtonPreferences(notificationButtonPreferences)
            }
            return result.build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                ACTION_NOTIFICATION_PREVIOUS -> {
                    val callback = notificationPreviousCallback
                    if (callback != null) callback() else jouerPrecedentDansFileDetachee()
                }
                ACTION_NOTIFICATION_NEXT -> {
                    val callback = notificationNextCallback
                    if (callback != null) callback() else jouerSuivantDansFileDetachee()
                }
                ACTION_NOTIFICATION_SEEK_BACK -> seekRelative(session.player, -NOTIFICATION_SEEK_INCREMENT_MS)
                ACTION_NOTIFICATION_SEEK_FORWARD -> seekRelative(session.player, NOTIFICATION_SEEK_INCREMENT_MS)
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    val currentPlayer: ExoPlayer
        get() = activePlayer

    val sparePlayer: ExoPlayer
        get() = inactivePlayer

    val detachedQueueActive: Boolean
        get() = detachedQueue != null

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
            .setCallback(mediaSessionCallback)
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

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) gererFinDeFileDetachee(player)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (player !== activePlayer || detachedQueue == null || mediaItem == null) return
                detachedCrossfadeAttemptMediaId = null
                detachedQueueIndex = indexDansFileDetachee(mediaItem.mediaId)
                    .takeIf { it >= 0 } ?: detachedQueueIndex
                enregistrerPositionFileDetachee(mediaItem.mediaId, player.currentPosition)
            }
        })
        attachEqualizer(player, player.audioSessionId)
        return player
    }

    private fun seekRelative(player: Player, offsetMs: Long) {
        if (!player.isCurrentMediaItemSeekable) return
        val currentPositionMs = player.currentPosition
        if (currentPositionMs < 0L) return
        val targetPositionMs = (currentPositionMs + offsetMs).coerceAtLeast(0L)
        val durationMs = player.duration
        player.seekTo(
            if (durationMs != C.TIME_UNSET && durationMs >= 0L) {
                targetPositionMs.coerceAtMost(durationMs)
            } else {
                targetPositionMs
            }
        )
    }

    /** Vidéo hors MediaSession musicale : une instance au maximum, créée à la demande. */
    fun acquireVideoPlayer(): ExoPlayer = videoPlayer ?: ExoPlayer.Builder(this)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
            true
        )
        .setHandleAudioBecomingNoisy(true)
        .build()
        .also { videoPlayer = it }

    /** La fermeture de l'écran vidéo libère ses décodeurs sans toucher aux deux platines musicales. */
    fun releaseVideoPlayer() {
        videoPlayer?.release()
        videoPlayer = null
    }

    fun setNotificationPlaybackCallbacks(onPrevious: (() -> Unit)?, onNext: (() -> Unit)?) {
        notificationPreviousCallback = onPrevious
        notificationNextCallback = onNext
    }

    /** Transfers queue ownership to the service as the UI ViewModel is cleared. */
    fun takeOverQueue(
        queue: List<MediaItem>,
        currentIndex: Int,
        label: String,
        repeatTrack: Boolean,
        repeatQueue: Boolean,
        manualQueue: Boolean = false
    ) {
        arreterCrossfadeDetache()
        if (queue.isEmpty()) {
            detachedQueue = null
            detachedQueueIndex = -1
            detachedQueueIsManual = false
            return
        }
        detachedQueue = queue.toList()
        val currentMediaId = activePlayer.currentMediaItem?.mediaId
        val matchingIndex = currentMediaId?.let(::indexDansFileDetachee) ?: -1
        detachedQueueIndex = (matchingIndex.takeIf { it >= 0 } ?: currentIndex)
            .coerceIn(0, queue.lastIndex)
        detachedQueueLabel = label.ifBlank { "File d’attente" }
        detachedQueueIsManual = manualQueue
        detachedRepeatTrack = repeatTrack && !manualQueue
        detachedRepeatQueue = repeatQueue && !manualQueue
        detachedEndHandledMediaId = null
        enregistrerInstantaneFileDetachee()
        demarrerSurveillanceCrossfadeDetachee()
    }

    private fun demarrerSurveillanceCrossfadeDetachee() {
        if (detachedCrossfadeJob?.isActive == true) return
        detachedCrossfadeJob = serviceScope.launch {
            while (isActive && detachedQueue != null) {
                val source = activePlayer
                val sourceMediaId = source.currentMediaItem?.mediaId
                val windowMs = playbackPreferences.crossfadeDureeSec.value.coerceIn(2, 12) * 1_000L
                val repeatTrackBlocksFade = detachedRepeatTrack && !detachedQueueIsManual
                if (sourceMediaId == null || !source.isPlaying || !playbackPreferences.crossfadeActif.value ||
                    repeatTrackBlocksFade || detachedCrossfadeAttemptMediaId == sourceMediaId
                ) {
                    delay(200L)
                    continue
                }

                val duration = source.duration
                if (duration <= 0L || duration - source.currentPosition > windowMs) {
                    delay(150L)
                    continue
                }

                val queue = detachedQueue ?: break
                val nextIndex = QueuePlayback.nextIndex(
                    queue.size,
                    detachedQueueIndex,
                    repeatQueue = detachedRepeatQueue,
                    manualQueue = detachedQueueIsManual
                )
                val nextItem = nextIndex?.let(queue::getOrNull)
                if (nextIndex == null || nextItem == null || nextItem.mediaId == sourceMediaId) {
                    detachedCrossfadeAttemptMediaId = sourceMediaId
                    delay(200L)
                    continue
                }

                detachedCrossfadeAttemptMediaId = sourceMediaId
                preparerCrossfadeDetache(source, sourceMediaId, nextItem, nextIndex, windowMs)
            }
        }
    }

    private suspend fun preparerCrossfadeDetache(
        source: ExoPlayer,
        sourceMediaId: String,
        nextItem: MediaItem,
        nextIndex: Int,
        windowMs: Long
    ) {
        val entrant = inactivePlayer
        nettoyerPlatinesCrossfadeDetache()
        entrant.volume = 0f
        entrant.setMediaItem(nextItem)
        entrant.prepare()

        val pret = withTimeoutOrNull(8_000L) {
            while (isActive && correspondanceCrossfadeDetacheValide(source, sourceMediaId, nextItem, nextIndex)) {
                if (entrant.playbackState == Player.STATE_READY) return@withTimeoutOrNull true
                delay(50L)
            }
            false
        } ?: false
        if (!pret || !correspondanceCrossfadeDetacheValide(source, sourceMediaId, nextItem, nextIndex)) {
            nettoyerPlatinesCrossfadeDetache()
            return
        }

        while (!source.isPlaying && source.playbackState != Player.STATE_ENDED &&
            correspondanceCrossfadeDetacheValide(source, sourceMediaId, nextItem, nextIndex)
        ) {
            delay(50L)
        }
        if (!correspondanceCrossfadeDetacheValide(source, sourceMediaId, nextItem, nextIndex) ||
            source.playbackState == Player.STATE_ENDED
        ) {
            nettoyerPlatinesCrossfadeDetache()
            return
        }

        val remainingMs = (source.duration - source.currentPosition).coerceAtLeast(0L)
        val incomingDurationMs = entrant.duration.takeIf { it > 0L } ?: windowMs
        val fadeDurationMs = minOf(windowMs, remainingMs, incomingDurationMs)
        if (fadeDurationMs < 250L) {
            nettoyerPlatinesCrossfadeDetache()
            return
        }

        detachedCrossfadeSourceMediaId = sourceMediaId
        detachedCrossfadeTargetIndex = nextIndex
        detachedCrossfadeReady = true
        var committed = false
        try {
            entrant.play()
            val progress = FadeProgress(fadeDurationMs)
            var previousPosition = source.currentPosition
            while (correspondanceCrossfadeDetacheValide(source, sourceMediaId, nextItem, nextIndex)) {
                if (source.playbackState == Player.STATE_ENDED) {
                    committed = terminerCrossfadeDetache(source, sourceMediaId, nextItem, nextIndex)
                    return
                }
                if (entrant.playbackState == Player.STATE_IDLE || entrant.playbackState == Player.STATE_ENDED) return
                if (!source.isPlaying) {
                    entrant.pause()
                    delay(25L)
                    continue
                }
                if (!entrant.isPlaying) entrant.play()

                val currentPosition = source.currentPosition
                val fraction = progress.advance(
                    currentPosition - previousPosition,
                    bothPlaying = source.isPlaying && entrant.isPlaying
                )
                previousPosition = currentPosition
                source.volume = 1f - fraction
                entrant.volume = fraction
                if (fraction >= 1f) {
                    committed = terminerCrossfadeDetache(source, sourceMediaId, nextItem, nextIndex)
                    return
                }
                delay(25L)
            }
        } finally {
            if (!committed && source === activePlayer && source.currentMediaItem?.mediaId == sourceMediaId) {
                nettoyerPlatinesCrossfadeDetache()
            }
        }
    }

    private fun correspondanceCrossfadeDetacheValide(
        source: ExoPlayer,
        sourceMediaId: String,
        nextItem: MediaItem,
        nextIndex: Int
    ): Boolean = source === activePlayer &&
        source.currentMediaItem?.mediaId == sourceMediaId &&
        detachedQueue?.getOrNull(nextIndex)?.mediaId == nextItem.mediaId

    private fun terminerCrossfadeDetache(
        source: ExoPlayer,
        sourceMediaId: String,
        nextItem: MediaItem,
        nextIndex: Int
    ): Boolean {
        if (!detachedCrossfadeReady || detachedCrossfadeSourceMediaId != sourceMediaId ||
            detachedCrossfadeTargetIndex != nextIndex ||
            !correspondanceCrossfadeDetacheValide(source, sourceMediaId, nextItem, nextIndex)
        ) return false

        detachedQueueIndex = nextIndex
        detachedEndHandledMediaId = null
        detachedCrossfadeReady = false
        detachedCrossfadeSourceMediaId = null
        detachedCrossfadeTargetIndex = null
        detachedCrossfadeAttemptMediaId = null
        if (swapPlayers()) {
            enregistrerPositionFileDetachee(nextItem.mediaId, activePlayer.currentPosition)
            return true
        }

        nettoyerPlatinesCrossfadeDetache()
        lancerElementFileDetachee(nextIndex)
        return true
    }

    private fun arreterCrossfadeDetache() {
        detachedCrossfadeJob?.cancel()
        detachedCrossfadeJob = null
        detachedCrossfadeAttemptMediaId = null
        nettoyerPlatinesCrossfadeDetache()
    }

    private fun nettoyerPlatinesCrossfadeDetache() {
        detachedCrossfadeReady = false
        detachedCrossfadeSourceMediaId = null
        detachedCrossfadeTargetIndex = null
        if (::inactivePlayer.isInitialized && (!::activePlayer.isInitialized || inactivePlayer !== activePlayer)) {
            runCatching {
                inactivePlayer.pause()
                inactivePlayer.volume = 0f
                inactivePlayer.stop()
                inactivePlayer.clearMediaItems()
            }
        }
        if (::activePlayer.isInitialized) activePlayer.volume = 1f
    }

    /** The foreground UI resumes queue management; it will send a fresh snapshot on exit. */
    fun returnQueueControlToUi() {
        arreterCrossfadeDetache()
        detachedQueue = null
        detachedQueueIndex = -1
        detachedQueueIsManual = false
        detachedEndHandledMediaId = null
    }

    private fun gererFinDeFileDetachee(player: ExoPlayer) {
        if (player !== activePlayer) return
        val queue = detachedQueue ?: return
        val current = player.currentMediaItem ?: return
        if (detachedEndHandledMediaId == current.mediaId) return
        detachedEndHandledMediaId = current.mediaId
        val crossfadeIndex = detachedCrossfadeTargetIndex
        val crossfadeItem = crossfadeIndex?.let(queue::getOrNull)
        if (detachedCrossfadeReady && detachedCrossfadeSourceMediaId == current.mediaId &&
            crossfadeIndex != null && crossfadeItem != null &&
            terminerCrossfadeDetache(player, current.mediaId, crossfadeItem, crossfadeIndex)
        ) return
        if (detachedRepeatTrack && !detachedQueueIsManual) {
            detachedCrossfadeAttemptMediaId = null
            detachedEndHandledMediaId = null
            player.seekTo(0L)
            player.play()
            enregistrerPositionFileDetachee(current.mediaId, 0L)
            return
        }
        val nextIndex = QueuePlayback.nextIndex(
            queue.size,
            detachedQueueIndex,
            repeatQueue = detachedRepeatQueue,
            manualQueue = detachedQueueIsManual
        ) ?: run {
            enregistrerInstantaneFileDetachee()
            return
        }
        lancerElementFileDetachee(nextIndex)
    }

    private fun jouerSuivantDansFileDetachee() {
        val queue = detachedQueue ?: return
        val nextIndex = QueuePlayback.nextIndex(
            queue.size,
            detachedQueueIndex,
            repeatQueue = detachedRepeatQueue,
            manualQueue = detachedQueueIsManual
        ) ?: return
        lancerElementFileDetachee(nextIndex)
    }

    private fun jouerPrecedentDansFileDetachee() {
        val player = activePlayer
        if (player.currentPosition > 3_000L) {
            player.seekTo(0L)
            if (player.playbackState == Player.STATE_ENDED) {
                player.prepare()
                player.play()
            }
            return
        }
        val queue = detachedQueue ?: return
        val previousIndex = when {
            detachedQueueIndex > 0 -> detachedQueueIndex - 1
            detachedRepeatQueue -> queue.lastIndex
            else -> return
        }
        lancerElementFileDetachee(previousIndex)
    }

    private fun lancerElementFileDetachee(index: Int) {
        val queue = detachedQueue ?: return
        val item = queue.getOrNull(index) ?: return
        val player = activePlayer
        nettoyerPlatinesCrossfadeDetache()
        detachedCrossfadeAttemptMediaId = null
        detachedQueueIndex = index
        detachedEndHandledMediaId = null
        player.setMediaItem(item)
        player.prepare()
        player.play()
        enregistrerPositionFileDetachee(item.mediaId, 0L)
    }

    private fun indexDansFileDetachee(mediaId: String): Int {
        val songId = mediaId.substringBefore(':')
        return detachedQueue.orEmpty().indexOfLast { it.mediaId.substringBefore(':') == songId }
    }

    private fun enregistrerInstantaneFileDetachee() {
        val queue = detachedQueue ?: return
        val songIds = queue.mapNotNull { it.mediaId.substringBefore(':').toLongOrNull() }
        if (songIds.size != queue.size) return
        playbackPreferences.savePlaybackQueueSnapshot(
            songIds,
            detachedQueueIndex,
            detachedQueueLabel,
            manualQueue = detachedQueueIsManual
        )
    }

    private fun enregistrerPositionFileDetachee(mediaId: String, positionMs: Long) {
        val songId = mediaId.substringBefore(':').toLongOrNull() ?: return
        playbackPreferences.saveAudioResume(songId, positionMs)
        enregistrerInstantaneFileDetachee()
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
        arreterCrossfadeDetache()
        serviceScope.cancel()
        releaseVideoPlayer()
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
