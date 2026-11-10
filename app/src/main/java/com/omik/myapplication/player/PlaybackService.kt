package com.omik.myapplication.player

import android.app.ActivityManager
import android.app.PendingIntent
import android.content.Intent
import android.media.audiofx.Equalizer
import android.os.Binder
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.omik.myapplication.MainActivity
import com.omik.myapplication.PlaybackDiagnosticLog
import com.omik.myapplication.data.model.ModeLecture
import com.omik.myapplication.data.model.ModeRepetition
import com.omik.myapplication.data.model.Song
import com.omik.myapplication.data.settings.PreferencesKintana
import com.omik.myapplication.engine.FadeProgress
import com.omik.myapplication.engine.OrchestrateurLecture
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
        const val ACTION_OPEN_FROM_MEDIA_NOTIFICATION = "com.omik.myapplication.action.OPEN_FROM_MEDIA_NOTIFICATION"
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
    private val mainThreadHandler = Handler(Looper.getMainLooper())
    private var serviceCreatedAtElapsedMs = 0L
    private val playbackPreferences by lazy { PreferencesKintana(this) }
    private val detachedOrchestrator by lazy { OrchestrateurLecture(this) }
    private var detachedQueue: List<MediaItem>? = null
    private var detachedSongs: List<Song> = emptyList()
    private var detachedLibrary: List<Song> = emptyList()
    private var detachedQueueIndex = -1
    private var detachedQueueLabel = "File d’attente"
    private var detachedQueueIsManual = false
    private var detachedMode = ModeLecture.DANS_LORDRE
    private var detachedWeight = 1.0
    private var detachedAntiRepeat = true
    private var detachedDiscoveryFirst = true
    private var detachedRepeatTrack = false
    private var detachedRepeatQueue = false
    private var detachedEndHandledMediaId: String? = null
    private var detachedNextJob: Job? = null
    private var detachedGeneration = 0L
    private var detachedCrossfadeJob: Job? = null
    private var detachedCrossfadeAttemptMediaId: String? = null
    private var detachedCrossfadeSourceMediaId: String? = null
    private var detachedCrossfadeTargetIndex: Int? = null
    private var detachedCrossfadeReady = false
    private var detachedCrossfadeWeighted = false
    private val equalizers = mutableMapOf<ExoPlayer, Equalizer>()
    private val equalizerSessionIds = mutableMapOf<ExoPlayer, Int>()
    private var equalizerEnabled = false
    private var equalizerBandsDb = List(5) { 0f }
    private var notificationPreviousCallback: (() -> Unit)? = null
    private var notificationNextCallback: (() -> Unit)? = null
    private var notificationSeekCallback: ((Long) -> Unit)? = null

    private val notificationPreviousCommand = SessionCommand(ACTION_NOTIFICATION_PREVIOUS, Bundle.EMPTY)
    private val notificationNextCommand = SessionCommand(ACTION_NOTIFICATION_NEXT, Bundle.EMPTY)
    private val notificationSeekBackCommand = SessionCommand(ACTION_NOTIFICATION_SEEK_BACK, Bundle.EMPTY)
    private val notificationSeekForwardCommand = SessionCommand(ACTION_NOTIFICATION_SEEK_FORWARD, Bundle.EMPTY)
    private fun compactIndex(index: Int) = Bundle().apply {
        putInt(DefaultMediaNotificationProvider.COMMAND_KEY_COMPACT_VIEW_INDEX, index)
    }

    // Les surfaces Android récentes restent libres d'agencer leurs propres emplacements.
    private val notificationButtonPreferences = listOf(
        CommandButton.Builder(CommandButton.ICON_PREVIOUS)
            .setDisplayName("Précédent")
            .setSessionCommand(notificationPreviousCommand)
            .setSlots(CommandButton.SLOT_BACK)
            .setExtras(compactIndex(0))
            .build(),
        CommandButton.Builder(CommandButton.ICON_SKIP_BACK_10)
            .setDisplayName("Retour 10 s")
            .setSessionCommand(notificationSeekBackCommand)
            .setSlots(CommandButton.SLOT_BACK_SECONDARY, CommandButton.SLOT_OVERFLOW)
            .build(),
        CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_10)
            .setDisplayName("Avance 10 s")
            .setSessionCommand(notificationSeekForwardCommand)
            .setSlots(CommandButton.SLOT_FORWARD_SECONDARY, CommandButton.SLOT_OVERFLOW)
            .build(),
        CommandButton.Builder(CommandButton.ICON_NEXT)
            .setDisplayName("Suivant")
            .setSessionCommand(notificationNextCommand)
            .setSlots(CommandButton.SLOT_FORWARD)
            .setExtras(compactIndex(2))
            .build()
    )

    /** Android 11 utilise cet ordre, plutôt que l'ordre natif puis les actions personnalisées. */
    private inner class KintanaNotificationProvider : DefaultMediaNotificationProvider(this) {
        override fun getMediaButtons(
            session: MediaSession,
            playerCommands: Player.Commands,
            mediaButtonPreferences: ImmutableList<CommandButton>,
            showPauseButton: Boolean
        ): ImmutableList<CommandButton> {
            val buttons = mutableListOf<CommandButton>()
            fun addCustom(action: String) {
                mediaButtonPreferences.firstOrNull { it.sessionCommand?.customAction == action }
                    ?.let(buttons::add)
            }
            addCustom(ACTION_NOTIFICATION_PREVIOUS)
            addCustom(ACTION_NOTIFICATION_SEEK_BACK)
            if (playerCommands.contains(Player.COMMAND_PLAY_PAUSE)) {
                buttons.add(
                    CommandButton.Builder(if (showPauseButton) CommandButton.ICON_PAUSE else CommandButton.ICON_PLAY)
                        .setPlayerCommand(Player.COMMAND_PLAY_PAUSE)
                        .setDisplayName(if (showPauseButton) "Pause" else "Lecture")
                        .setExtras(compactIndex(1))
                        .build()
                )
            }
            addCustom(ACTION_NOTIFICATION_SEEK_FORWARD)
            addCustom(ACTION_NOTIFICATION_NEXT)
            return ImmutableList.copyOf(buttons)
        }
    }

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
                val playerCommands = MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                    .remove(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .remove(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .remove(Player.COMMAND_SEEK_TO_NEXT)
                    .remove(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .build()
                result
                    .setAvailableSessionCommands(sessionCommands)
                    .setAvailablePlayerCommands(playerCommands)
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
                ACTION_NOTIFICATION_SEEK_BACK -> seekDepuisNotification(session.player, -NOTIFICATION_SEEK_INCREMENT_MS)
                ACTION_NOTIFICATION_SEEK_FORWARD -> seekDepuisNotification(session.player, NOTIFICATION_SEEK_INCREMENT_MS)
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

    data class DetachedQueueSnapshot(val songs: List<Song>, val index: Int, val label: String, val manual: Boolean)

    fun detachedQueueSnapshot(): DetachedQueueSnapshot? {
        val queue = detachedQueue ?: return null
        if (queue.size != detachedSongs.size) return null
        return DetachedQueueSnapshot(detachedSongs.toList(), detachedQueueIndex, detachedQueueLabel, detachedQueueIsManual)
    }

    fun previousWhileDetached() = jouerPrecedentDansFileDetachee()
    fun nextWhileDetached() = jouerSuivantDansFileDetachee()

    fun seekWhileDetached(positionMs: Long) {
        if (detachedQueue == null || !activePlayer.isCurrentMediaItemSeekable) return
        detachedGeneration++
        detachedNextJob?.cancel()
        arreterCrossfadeDetache()
        val duration = activePlayer.duration
        val target = positionMs.coerceAtLeast(0L)
        activePlayer.seekTo(if (duration != C.TIME_UNSET && duration >= 0L) target.coerceAtMost(duration) else target)
        demarrerSurveillanceCrossfadeDetachee()
    }

    fun detachedPlaybackModes(): Pair<ModeLecture, ModeRepetition>? {
        if (detachedQueue == null) return null
        val repetition = when {
            detachedRepeatTrack -> ModeRepetition.REPETER_MORCEAU
            detachedRepeatQueue -> ModeRepetition.REPETER_FILE
            else -> ModeRepetition.DESACTIVEE
        }
        return detachedMode to repetition
    }

    override fun onBind(intent: Intent?): IBinder? {
        return if (intent?.action == LOCAL_BIND_ACTION) localBinder else super.onBind(intent)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val result = super.onStartCommand(intent, flags, startId)
        PlaybackDiagnosticLog.event(
            "service_start",
            "startId=$startId flags=$flags hasIntent=${intent != null} " +
                "playbackOngoing=$isPlaybackOngoing foreground=${foregroundStateForDiagnostics()}"
        )
        return result
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        PlaybackDiagnosticLog.event(
            "task_removed",
            "playbackOngoing=$isPlaybackOngoing foreground=${foregroundStateForDiagnostics()}"
        )
        super.onTaskRemoved(rootIntent)
    }

    override fun onCreate() {
        super.onCreate()
        serviceCreatedAtElapsedMs = SystemClock.elapsedRealtime()
        PlaybackDiagnosticLog.event("service_create", "foreground=${foregroundStateForDiagnostics()}")

        setMediaNotificationProvider(KintanaNotificationProvider())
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
                action = ACTION_OPEN_FROM_MEDIA_NOTIFICATION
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
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                PlaybackDiagnosticLog.playWhenReadyChanged(playerRole(player), playWhenReady, reason)
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                attachEqualizer(player, audioSessionId)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                PlaybackDiagnosticLog.playbackStateChanged(
                    playerRole(player),
                    playbackState,
                    player.playWhenReady,
                    player.currentPosition.coerceAtLeast(0L),
                    player.playbackSuppressionReason
                )
                if (playbackState == Player.STATE_ENDED) gererFinDeFileDetachee(player)
            }

            override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
                PlaybackDiagnosticLog.suppressionReasonChanged(playerRole(player), playbackSuppressionReason)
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

    private fun seekDepuisNotification(player: Player, offsetMs: Long) {
        val callback = notificationSeekCallback
        if (callback != null) {
            callback(offsetMs)
            return
        }
        if (detachedQueue != null) {
            detachedGeneration++
            detachedNextJob?.cancel()
            arreterCrossfadeDetache()
        }
        seekRelative(player, offsetMs)
        if (detachedQueue != null) demarrerSurveillanceCrossfadeDetachee()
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

    fun setNotificationPlaybackCallbacks(
        onPrevious: (() -> Unit)?,
        onNext: (() -> Unit)?,
        onSeekRelative: ((Long) -> Unit)? = null
    ) {
        notificationPreviousCallback = onPrevious
        notificationNextCallback = onNext
        notificationSeekCallback = onSeekRelative
    }

    /** Transfers queue ownership to the service as the UI ViewModel is cleared. */
    fun takeOverQueue(
        queue: List<MediaItem>,
        songs: List<Song>,
        library: List<Song>,
        currentIndex: Int,
        label: String,
        repeatTrack: Boolean,
        repeatQueue: Boolean,
        manualQueue: Boolean = false,
        mode: ModeLecture,
        weight: Double,
        antiRepeat: Boolean,
        discoveryFirst: Boolean
    ) {
        detachedGeneration++
        detachedNextJob?.cancel()
        detachedNextJob = null
        arreterCrossfadeDetache()
        if (queue.isEmpty() || queue.size != songs.size) {
            detachedQueue = null
            detachedSongs = emptyList()
            detachedLibrary = emptyList()
            detachedQueueIndex = -1
            detachedQueueIsManual = false
            return
        }
        detachedQueue = queue.toList()
        detachedSongs = songs.toList()
        detachedLibrary = library.toList()
        val currentMediaId = activePlayer.currentMediaItem?.mediaId
        val matchingIndex = currentMediaId?.let(::indexDansFileDetachee) ?: -1
        detachedQueueIndex = (matchingIndex.takeIf { it >= 0 } ?: currentIndex)
            .coerceIn(0, queue.lastIndex)
        detachedQueueLabel = label.ifBlank { "File d’attente" }
        detachedQueueIsManual = manualQueue
        detachedMode = mode
        detachedWeight = weight
        detachedAntiRepeat = antiRepeat
        detachedDiscoveryFirst = discoveryFirst
        detachedRepeatTrack = repeatTrack
        detachedRepeatQueue = repeatQueue
        detachedEndHandledMediaId = null
        enregistrerInstantaneFileDetachee()
        demarrerSurveillanceCrossfadeDetachee()
    }

    private data class ChoixDetache(val index: Int, val weighted: Boolean)

    /** Même priorité que l'interface : file manuelle, répétition de file, puis mode actif. */
    private suspend fun choisirSuivantDetache(source: ExoPlayer, sourceMediaId: String): ChoixDetache? {
        val queue = detachedQueue ?: return null
        val songs = detachedSongs
        val index = detachedQueueIndex
        val weighted = QueuePlayback.usesWeightedDraw(detachedMode, detachedQueueIsManual, detachedRepeatQueue)
        if (!weighted) {
            return QueuePlayback.nextIndex(queue.size, index, detachedRepeatQueue, detachedQueueIsManual)
                ?.let { ChoixDetache(it, false) }
        }
        val current = songs.getOrNull(index) ?: return null
        val selected = detachedOrchestrator.choisirSuivante(
            mode = detachedMode,
            bibliotheque = songs.distinctBy { it.id },
            chansonCourante = current,
            fileEnCours = songs,
            k = detachedWeight,
            antiRepetition = detachedAntiRepeat,
            decouvertePrioritaire = detachedDiscoveryFirst,
            diagnosticBibliotheque = detachedLibrary,
            fileActive = songs.isNotEmpty()
        ) ?: return null
        if (source !== activePlayer || source.currentMediaItem?.mediaId != sourceMediaId ||
            detachedQueue !== queue || detachedSongs !== songs || detachedQueueIndex != index
        ) return null
        return songs.indexOfFirst { it.id == selected.id }.takeIf { it >= 0 }
            ?.let { ChoixDetache(it, true) }
    }

    /** Reproduit le placement effectué par le ViewModel seulement au moment du changement. */
    private fun placerChoixPondere(index: Int): Int? {
        val queue = detachedQueue ?: return null
        val songs = detachedSongs
        val current = songs.getOrNull(detachedQueueIndex) ?: return null
        val selected = songs.getOrNull(index) ?: return null
        if (selected.id == current.id) return detachedQueueIndex
        val currentIndex = songs.indexOfFirst { it.id == current.id }
        val selectedIndex = songs.indexOfFirst { it.id == selected.id }
        val reorderedSongs = QueuePlayback.placeChosenAfterCurrent(songs, currentIndex, selectedIndex) ?: return null
        val reorderedItems = QueuePlayback.placeChosenAfterCurrent(queue, currentIndex, selectedIndex) ?: return null
        if (reorderedSongs.second != reorderedItems.second) return null
        detachedSongs = reorderedSongs.first
        detachedQueue = reorderedItems.first
        detachedQueueIndex = if (current.id == selected.id) reorderedSongs.second else reorderedSongs.second - 1
        return reorderedSongs.second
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

                val choice = choisirSuivantDetache(source, sourceMediaId)
                val nextItem = choice?.index?.let { detachedQueue?.getOrNull(it) }
                if (choice == null || nextItem == null ||
                    nextItem.mediaId.substringBefore(':') == sourceMediaId.substringBefore(':')
                ) {
                    detachedCrossfadeAttemptMediaId = sourceMediaId
                    delay(200L)
                    continue
                }

                detachedCrossfadeAttemptMediaId = sourceMediaId
                preparerCrossfadeDetache(source, sourceMediaId, nextItem, choice.index, choice.weighted, windowMs)
            }
        }
    }

    private suspend fun preparerCrossfadeDetache(
        source: ExoPlayer,
        sourceMediaId: String,
        nextItem: MediaItem,
        nextIndex: Int,
        weighted: Boolean,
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
        detachedCrossfadeWeighted = weighted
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

        val committedIndex = if (detachedCrossfadeWeighted) placerChoixPondere(nextIndex) ?: return false else nextIndex
        detachedQueueIndex = committedIndex
        detachedEndHandledMediaId = null
        detachedCrossfadeReady = false
        detachedCrossfadeSourceMediaId = null
        detachedCrossfadeTargetIndex = null
        detachedCrossfadeWeighted = false
        detachedCrossfadeAttemptMediaId = null
        if (swapPlayers()) {
            enregistrerPositionFileDetachee(nextItem.mediaId, activePlayer.currentPosition)
            return true
        }

        nettoyerPlatinesCrossfadeDetache()
        lancerElementFileDetachee(committedIndex)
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
        detachedCrossfadeWeighted = false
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
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainThreadHandler.post { returnQueueControlToUi() }
            return
        }
        detachedQueue = null
        detachedGeneration++
        detachedNextJob?.cancel()
        detachedNextJob = null
        arreterCrossfadeDetache()
        detachedSongs = emptyList()
        detachedLibrary = emptyList()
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
            arreterCrossfadeDetache()
            detachedCrossfadeAttemptMediaId = null
            detachedEndHandledMediaId = null
            player.seekTo(0L)
            player.play()
            enregistrerPositionFileDetachee(current.mediaId, 0L)
            demarrerSurveillanceCrossfadeDetachee()
            return
        }
        jouerSuivantDansFileDetachee()
    }

    private fun jouerSuivantDansFileDetachee() {
        if (detachedQueue == null) return
        val source = activePlayer
        val sourceMediaId = source.currentMediaItem?.mediaId ?: return
        val generation = ++detachedGeneration
        detachedNextJob?.cancel()
        arreterCrossfadeDetache()
        detachedNextJob = serviceScope.launch {
            try {
                val choice = choisirSuivantDetache(source, sourceMediaId)
                if (generation != detachedGeneration || source !== activePlayer ||
                    source.currentMediaItem?.mediaId != sourceMediaId
                ) return@launch
                val nextIndex = choice?.let { if (it.weighted) placerChoixPondere(it.index) else it.index }
                if (nextIndex != null) lancerElementFileDetachee(nextIndex)
                else enregistrerInstantaneFileDetachee()
            } finally {
                if (generation == detachedGeneration && detachedQueue != null) demarrerSurveillanceCrossfadeDetachee()
            }
        }
    }

    private fun jouerPrecedentDansFileDetachee() {
        val queue = detachedQueue ?: return
        detachedGeneration++
        detachedNextJob?.cancel()
        arreterCrossfadeDetache()
        val player = activePlayer
        try {
            if (player.currentPosition > 3_000L) {
                player.seekTo(0L)
                if (player.playbackState == Player.STATE_ENDED) {
                    player.prepare()
                    player.play()
                }
                return
            }
            val previousIndex = when {
                detachedQueueIndex > 0 -> detachedQueueIndex - 1
                detachedRepeatQueue -> queue.lastIndex
                else -> { player.seekTo(0L); return }
            }
            lancerElementFileDetachee(previousIndex)
        } finally {
            demarrerSurveillanceCrossfadeDetachee()
        }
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

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        PlaybackDiagnosticLog.event(
            "notification_update",
            "foregroundRequired=$startInForegroundRequired foreground=${foregroundStateForDiagnostics()}"
        )
        super.onUpdateNotification(session, startInForegroundRequired)
    }

    override fun onDestroy() {
        val positionMs = if (::activePlayer.isInitialized) activePlayer.currentPosition.coerceAtLeast(0L) else -1L
        val playWhenReady = if (::activePlayer.isInitialized) activePlayer.playWhenReady else false
        val playbackState = if (::activePlayer.isInitialized) {
            PlaybackDiagnosticLog.playbackStateName(activePlayer.playbackState)
        } else {
            "uninitialized"
        }
        val durationMs = if (serviceCreatedAtElapsedMs > 0L) {
            (SystemClock.elapsedRealtime() - serviceCreatedAtElapsedMs).coerceAtLeast(0L)
        } else {
            -1L
        }
        PlaybackDiagnosticLog.event(
            "service_destroy",
            "durationMs=$durationMs positionMs=$positionMs playWhenReady=$playWhenReady " +
                "playbackState=$playbackState foreground=${foregroundStateForDiagnostics()}"
        )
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

    private fun playerRole(player: ExoPlayer): String = when {
        ::activePlayer.isInitialized && player === activePlayer -> "active"
        ::inactivePlayer.isInitialized && player === inactivePlayer -> "inactive"
        else -> "unknown"
    }

    private fun foregroundStateForDiagnostics(): String {
        if (!PlaybackDiagnosticLog.enabled) return "disabled"
        return try {
            val runningService = getSystemService(ActivityManager::class.java)
                ?.getRunningServices(Int.MAX_VALUE)
                ?.firstOrNull {
                    it.service?.className == PlaybackService::class.java.name &&
                        it.service?.packageName == packageName
                }
            runningService?.foreground?.toString() ?: "unknown"
        } catch (_: Exception) {
            "unknown"
        }
    }
}
