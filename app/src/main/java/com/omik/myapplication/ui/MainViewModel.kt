package com.omik.myapplication.ui

import android.app.Application
import android.app.Activity
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import android.content.Intent
import android.content.ServiceConnection
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.media.MediaScannerConnection
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.omik.myapplication.data.db.KintanaDb
import com.omik.myapplication.data.sync.FirestoreSyncRepository
import com.omik.myapplication.data.lyrics.LyricsRepository
import com.omik.myapplication.data.lyrics.RemoteLyricsLookup
import com.omik.myapplication.data.lyrics.RemoteLyricsRepository
import com.omik.myapplication.data.network.NetworkAccessPolicy
import com.omik.myapplication.data.metadata.AudioFileRenamer
import com.omik.myapplication.data.metadata.AudioTagWriter
import com.omik.myapplication.data.metadata.MetadataNormalization
import com.omik.myapplication.data.metadata.ReleaseType
import com.omik.myapplication.data.metadata.MediaStoreWritePermission
import com.omik.myapplication.data.media.AudioExtractor
import com.omik.myapplication.data.metadata.RingtoneInstaller
import com.omik.myapplication.data.model.LyricsUiState
import com.omik.myapplication.data.model.MediaSortOrder
import com.omik.myapplication.data.model.MediaViewMode
import com.omik.myapplication.BuildConfig
import com.omik.myapplication.data.model.ModeLecture
import com.omik.myapplication.data.model.ModeRepetition
import com.omik.myapplication.data.model.PlaybackCycleMode
import com.omik.myapplication.data.model.ContentClassification
import com.omik.myapplication.data.model.CustomCategory
import com.omik.myapplication.data.model.Playlist
import com.omik.myapplication.data.model.Song
import com.omik.myapplication.data.model.isHalfStarReviewDue
import com.omik.myapplication.data.model.Video
import com.omik.myapplication.data.model.sortSongs
import com.omik.myapplication.data.model.sortVideos
import com.omik.myapplication.data.recognition.AcoustIdClientConfig
import com.omik.myapplication.data.recognition.AcoustIdLookupClient
import com.omik.myapplication.data.recognition.AcoustIdLookupResult
import com.omik.myapplication.data.recognition.AcoustIdSuggestion
import com.omik.myapplication.data.recognition.MetadataSuggestionUpdate
import com.omik.myapplication.data.recognition.GeminiAudioAnalyzer
import com.omik.myapplication.data.recognition.GeminiAudioResult
import com.omik.myapplication.data.recognition.GeminiKeyVault
import com.omik.myapplication.data.recognition.GroqAudioAnalyzer
import com.omik.myapplication.data.recognition.GroqAudioResult
import com.omik.myapplication.data.recognition.GroqKeyVault
import com.omik.myapplication.data.recognition.GroqRouting
import com.omik.myapplication.data.recognition.LlmKeyVault
import com.omik.myapplication.data.recognition.LlmProvider
import com.omik.myapplication.data.recognition.LlmRouter
import com.omik.myapplication.data.recognition.WebMetadataGuess
import com.omik.myapplication.data.recognition.LocalChromaprintFingerprinter
import com.omik.myapplication.data.recognition.MetadataQuality
import com.omik.myapplication.data.recognition.CoverArtArchiveClient
import com.omik.myapplication.data.recognition.MusicBrainzLookupClient
import com.omik.myapplication.data.recognition.MusicBrainzResult
import com.omik.myapplication.data.online.OnlineCatalogClient
import com.omik.myapplication.data.online.OnlineSuggestion
import com.omik.myapplication.data.online.OnlineSuggestionFilter
import com.omik.myapplication.data.recognition.GroqWebSearchClient
import com.omik.myapplication.data.scanner.LibraryDiff
import com.omik.myapplication.data.scanner.MediaStoreScanner
import com.omik.myapplication.data.scanner.SongSignature
import com.omik.myapplication.data.settings.LanguagePreference
import com.omik.myapplication.data.settings.PreferencesKintana
import com.omik.myapplication.data.video.VideoResumeRepository
import com.omik.myapplication.engine.HomeFeed
import com.omik.myapplication.engine.HomeRecommendationEngine
import com.omik.myapplication.engine.OrchestrateurLecture
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.util.Calendar
import java.util.UUID
import com.omik.myapplication.engine.CrossfadeGuard
import com.omik.myapplication.engine.FadeProgress
import com.omik.myapplication.engine.QueuePlayback
import com.omik.myapplication.engine.QueuePlaybackState
import com.omik.myapplication.player.QueueControlHandoff
import com.omik.myapplication.player.PlaybackService
import com.omik.myapplication.ui.theme.ThemeMode
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class PropositionIdentification(
    val songId: Long,
    val titreActuel: String,
    val suggestions: List<AcoustIdSuggestion>,
    val sourceLabel: String = "AcoustID",
    val explication: String = "Correspondance par empreinte audio."
)

/** Proposition de la fonctionnalité « Permets-moi d'en douter » (peut corriger aussi le titre). */
data class DoubtProposal(
    val songId: Long,
    val currentTitle: String,
    val currentArtist: String,
    val currentAlbum: String,
    val currentGenre: String,
    val proposedTitle: String,
    val proposedArtist: String,
    val proposedAlbum: String,
    val proposedGenre: String,
    val source: String,
    val confidence: String,
    val currentArtworkUri: Uri? = null,
    val proposedArtworkUrl: String? = null,
    /** Type détecté par le LLM (single/album), indépendant de l'album : les deux peuvent coexister. */
    val proposedReleaseType: ReleaseType? = null,
    val currentReleaseType: ReleaseType? = null
) {
    val hasChanges: Boolean
        get() = proposedTitle.trim() != currentTitle.trim() ||
            proposedArtist.trim() != currentArtist.trim() ||
            proposedAlbum.trim() != currentAlbum.trim() ||
            proposedGenre.trim() != currentGenre.trim() ||
            !proposedArtworkUrl.isNullOrBlank() ||
            (proposedReleaseType != null && proposedReleaseType != currentReleaseType)
}

data class IdentifiedMetadataTagWrite(
    val songId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val sourcePath: String?,
    val contentUri: Uri?,
    val artworkPath: String?,
    val renameFileToTitle: Boolean = false
)

private data class IdentifiedMetadataWriteOutcome(
    val tagResult: AudioTagWriter.Result,
    val renameResult: AudioFileRenamer.Result? = null,
    val renameRequested: Boolean = false
)

private const val SYNC_TIMEOUT_MS = 90_000L

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val db = KintanaDb.getInstance(application)
    private val scanner = MediaStoreScanner(application)
    private val orchestrateur = OrchestrateurLecture(application)
    private val preferences = PreferencesKintana(application)
    private val networkPolicy = NetworkAccessPolicy(application, preferences)
    private val videoResumeRepository = VideoResumeRepository.getInstance(application)
    private val acoustId = AcoustIdLookupClient(application, networkPolicy)
    private val groqVault = GroqKeyVault(application)
    private val groqAnalyzer = GroqAudioAnalyzer(application, networkPolicy)
    private val geminiVault = GeminiKeyVault(application)
    private val geminiAnalyzer = GeminiAudioAnalyzer(application, networkPolicy)
    private val musicBrainz = MusicBrainzLookupClient(application, networkPolicy)
    private val coverArtArchive = CoverArtArchiveClient(application, networkPolicy)
    private val onlineCatalog = OnlineCatalogClient(application, networkPolicy)
    private val groqWeb = GroqWebSearchClient(application, networkPolicy)
    val decouverteEnLigneActif = preferences.decouverteEnLigneActif
    val groqProxyConfigured: Boolean = GroqRouting.isProxyConfigured(BuildConfig.GROQ_PROXY_URL)
    private val _groqAccountSignedIn = MutableStateFlow(false)
    private val _groqKeyConfigured = MutableStateFlow(groqVault.hasKey())
    val groqKeyConfigured = _groqKeyConfigured.asStateFlow()
    private val _geminiKeyConfigured = MutableStateFlow(geminiVault.hasKey())
    val geminiKeyConfigured = _geminiKeyConfigured.asStateFlow()

    private val llmVault = LlmKeyVault(application)
    private val _llmProvider = MutableStateFlow(llmVault.provider())
    val llmProvider = _llmProvider.asStateFlow()
    private val _llmKeyConfigured = MutableStateFlow(llmVault.hasKey())
    val llmKeyConfigured = _llmKeyConfigured.asStateFlow()
    private val connectivity = application.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val _reseauAutorise = MutableStateFlow(networkPolicy.hasAllowedNetwork())
    private val reseauAutorise = _reseauAutorise.asStateFlow()
    private var wifiCallbackInscrit = false
    private val wifiCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { actualiserReseauAutorise() }
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            actualiserReseauAutorise()
        }
        override fun onLost(network: Network) { actualiserReseauAutorise() }
    }
    private val recherchesTerminees = mutableSetOf<Long>()
    private val recherchesGroqTerminees = mutableSetOf<Long>()
    private val recherchesGeminiTerminees = mutableSetOf<Long>()
    private var dernierEnvoiAcoustIdMs = 0L
    private val _propositionIdentification = MutableStateFlow<PropositionIdentification?>(null)
    val propositionIdentification = _propositionIdentification.asStateFlow()

    // « Permets-moi d'en douter » : vérification quotidienne critique des titres et métadonnées
    val douteActif = preferences.douteActif
    private val _doubtProposal = MutableStateFlow<DoubtProposal?>(null)
    val doubtProposal = _doubtProposal.asStateFlow()
    @Volatile private var doubtCheckRunning = false

    // Actualisation manuelle (pull-to-refresh) et détection de nouveautés
    private val _bibliothequeEnActualisation = MutableStateFlow(false)
    val bibliothequeEnActualisation = _bibliothequeEnActualisation.asStateFlow()
    private val _nouveauxIds = MutableStateFlow<Set<Long>>(emptySet())
    val nouveauxIds = _nouveauxIds.asStateFlow()

    /** Vrai dès que la bibliothèque (cache puis scan) est disponible pour l'interface. */
    private val _bibliothequePrete = MutableStateFlow(false)
    val bibliothequePrete = _bibliothequePrete.asStateFlow()
    private val bibliothequeMutex = Mutex()

    // Découverte en ligne (suggestions + extraits de 30 s) — persistées et renouvelées chaque jour
    private val _suggestionsEnLigne = MutableStateFlow<List<OnlineSuggestion>>(
        OnlineSuggestionFilter.decodeJson(preferences.getOnlineSuggestionsCache())
    )
    val suggestionsEnLigne = _suggestionsEnLigne.asStateFlow()
    private val _suggestionsEnLigneChargement = MutableStateFlow(false)
    val suggestionsEnLigneChargement = _suggestionsEnLigneChargement.asStateFlow()
    private val _extraitEnCoursKey = MutableStateFlow<String?>(null)
    val extraitEnCoursKey = _extraitEnCoursKey.asStateFlow()
    private val _extraitEnLecture = MutableStateFlow(false)
    val extraitEnLecture = _extraitEnLecture.asStateFlow()
    private var previewPlayer: ExoPlayer? = null
    private var suggestionsEnLigneJob: Job? = null
    // --- Synchronisation Firestore (compte KINTANA, consentement explicite) ---
    private val firestoreSync = FirestoreSyncRepository(application, db, preferences)
    @Volatile private var cloudUid: String? = null
    val onboardingSeenVersion = preferences.onboardingSeenVersion
    val cloudSyncActif = preferences.cloudSyncActif
    val partageCommunauteActif = preferences.partageCommunauteActif
    val derniereSynchroMs = preferences.derniereSynchroMs
    private val _synchronisationEnCours = MutableStateFlow(false)
    val synchronisationEnCours = _synchronisationEnCours.asStateFlow()
    private val _messageSynchro = MutableStateFlow<String?>(null)
    val messageSynchro = _messageSynchro.asStateFlow()
    private val _recommandationsCommunaute = MutableStateFlow<List<Song>>(emptyList())
    val recommandationsCommunaute = _recommandationsCommunaute.asStateFlow()

    fun setOnboardingSeenVersion(version: Int) = preferences.setOnboardingSeenVersion(version)

    fun setCloudSyncActif(actif: Boolean) {
        preferences.setCloudSyncActif(actif)
        if (actif) synchroniserCloud()
    }

    fun setPartageCommunauteActif(actif: Boolean) {
        preferences.setPartageCommunauteActif(actif)
        if (actif && preferences.cloudSyncActif.value) synchroniserCloud()
    }

    /** Appelé par MainActivity quand la session Firebase change (uid null = déconnecté). */
    fun setCloudUid(uid: String?) {
        cloudUid = uid
        if (uid != null && preferences.cloudSyncActif.value) synchroniserCloud()
    }

    fun synchroniserCloud() {
        val uid = cloudUid ?: run {
            publierMessageSynchro("Connectez le compte KINTANA pour synchroniser.")
            return
        }
        // Hors ligne, les écritures Firestore resteraient en attente indéfiniment
        // (bouton bloqué sur « Synchronisation en cours » et relances réseau en boucle).
        if (!networkPolicy.hasAllowedNetwork()) {
            _messageSynchro.value = "Hors ligne : la synchronisation se fera dès qu’une connexion réseau autorisée sera disponible. Les données locales restent intactes."
            return
        }
        if (_synchronisationEnCours.value) return
        _synchronisationEnCours.value = true
        viewModelScope.launch {
            try {
                val result = withTimeoutOrNull(SYNC_TIMEOUT_MS) {
                    firestoreSync.sync(uid, _songs.value, preferences.partageCommunauteActif.value)
                }
                if (result == null) {
                    publierMessageSynchro("La synchronisation n’a pas abouti à temps. Vérifiez la connexion puis réessayez. Les données locales restent intactes.")
                    return@launch
                }
                if (result.ok) {
                    preferences.setDerniereSynchroMs(System.currentTimeMillis())
                    val recs = withTimeoutOrNull(SYNC_TIMEOUT_MS) {
                        firestoreSync.recommandationsCommunautaires(uid, _songs.value)
                    }.orEmpty()
                    if (recs.isNotEmpty()) {
                        _recommandationsCommunaute.value = recs
                        preferences.saveCommunityRecIdsCache(recs.map { it.id }, currentDayKey())
                    }
                    rechargerBibliotheque()
                }
                publierMessageSynchro(result.message)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                publierMessageSynchro("Synchronisation impossible pour le moment. Les données locales restent intactes.")
            } finally {
                _synchronisationEnCours.value = false
            }
        }
    }

    private fun publierMessageSynchro(message: String) {
        _messageSynchro.value = message
        _uiMessages.tryEmit(message)
    }

    // Réglages persistants
    val themeMode = preferences.themeMode
    val languagePreference = preferences.languagePreference
    val profileDisplayName = preferences.profileDisplayName
    val profilePhotoUri = preferences.profilePhotoUri
    val crossfadeActif = preferences.crossfadeActif
    val crossfadeDureeSec = preferences.crossfadeDureeSec
    val equalizerEnabled = preferences.equalizerEnabled
    val equalizerBandsDb = preferences.equalizerBandsDb
    val ponderationNotes = preferences.ponderationNotes
    val antiRepetition = preferences.antiRepetition
    val decouvertePrioritaire = preferences.decouvertePrioritaire
    val identificationAuto = preferences.identificationAuto
    val groqAudioActif = preferences.groqAudioActif
    val geminiAudioActif = preferences.geminiAudioActif
    val donneesMobilesAutorisees = preferences.donneesMobilesAutorisees
    val musicSortOrder = preferences.musicSortOrder
    val videoSortOrder = preferences.videoSortOrder
    val musicViewMode = preferences.musicViewMode
    val videoViewMode = preferences.videoViewMode
    val recentVideoIds = preferences.recentVideoIds
    val videoOpenedAt = preferences.videoOpenedAt
    val favoriteVideoIds = preferences.favoriteVideoIds
    val videoModuleEnabled = preferences.videoModuleEnabled
    val videoResumes = videoResumeRepository.progress

    // Bibliothèque
    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs = _songs.asStateFlow()

    private val _videos = MutableStateFlow<List<Video>>(emptyList())
    val videos = _videos.asStateFlow()

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists = _playlists.asStateFlow()

    private val _customCategories = MutableStateFlow<List<CustomCategory>>(emptyList())
    val customCategories = _customCategories.asStateFlow()

    private val _playlistSelectionnee = MutableStateFlow<Playlist?>(null)
    val playlistSelectionnee = _playlistSelectionnee.asStateFlow()

    private val _songsPlaylistSelectionnee = MutableStateFlow<List<Song>>(emptyList())
    val songsPlaylistSelectionnee = _songsPlaylistSelectionnee.asStateFlow()

    // Lecture audio
    private val _currentSong = MutableStateFlow<Song?>(null)
    val currentSong = _currentSong.asStateFlow()

    private val _sleepTimerRemainingSeconds = MutableStateFlow<Int?>(null)
    val sleepTimerRemainingSeconds = _sleepTimerRemainingSeconds.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying = _isPlaying.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0L)
    val currentPositionMs = _currentPositionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs = _durationMs.asStateFlow()

    private val _modeLecture = MutableStateFlow(ModeLecture.SELON_MES_NOTES)
    val modeLecture = _modeLecture.asStateFlow()

    private val _modeRepetition = MutableStateFlow(ModeRepetition.DESACTIVEE)
    val modeRepetition = _modeRepetition.asStateFlow()
    private var modeLectureChoisiAvantConnexion = false
    private var repetitionChoisieAvantConnexion = false

    // Navigation
    private val _currentTab = MutableStateFlow(0) // 0 Accueil, 1 Musique, 2 Vidéos, 3 Mes notes, 4 Paramètres
    val currentTab = _currentTab.asStateFlow()
    private var tabAvantParametres = 0

    // Accueil intelligent 100 % local (calculé hors thread UI)
    val homeFeed: StateFlow<HomeFeed> by lazy {
        combine(_songs, _playlists, _currentSong.map { it?.id }.distinctUntilChanged()) { liste, pls, _ ->
            Triple(liste, pls, db.getRecentSongIds(30))
        }.map { (liste, pls, recents) ->
            HomeRecommendationEngine.build(
                songs = liste,
                playlists = pls,
                recentSongIds = recents,
                nowMs = System.currentTimeMillis(),
                hourOfDay = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
            )
        }.flowOn(Dispatchers.Default)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = HomeFeed(
                    greeting = HomeRecommendationEngine.greetingForHour(
                        Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                    )
                )
            )
    }

    private val _selectedSubTab = MutableStateFlow(0) // Titres, Albums, Artistes, Genres, Playlists
    val selectedSubTab = _selectedSubTab.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    private val _isNowPlayingExpanded = MutableStateFlow(false)
    val isNowPlayingExpanded = _isNowPlayingExpanded.asStateFlow()

    private val _uiMessages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val uiMessages = _uiMessages.asSharedFlow()

    // File d'attente
    private val _queue = MutableStateFlow<List<Song>>(emptyList())
    val queue = _queue.asStateFlow()

    private val _queueIndex = MutableStateFlow(-1)
    val queueIndex = _queueIndex.asStateFlow()

    private val _queueLabel = MutableStateFlow("File d'attente")
    val queueLabel = _queueLabel.asStateFlow()
    private val _manualQueueActive = MutableStateFlow(false)
    val manualQueueActive = _manualQueueActive.asStateFlow()

    /** IDs déjà lus dans le cycle courant (permet au compteur intelligent de décroître comme Spotify). */
    private val _playedIdsInCycle = MutableStateFlow<Set<Long>>(emptySet())
    val playedIdsInCycle = _playedIdsInCycle.asStateFlow()

    val remainingQueueCount: StateFlow<Int> by lazy {
        combine(_queue, _queueIndex, _modeRepetition, _playedIdsInCycle, _manualQueueActive) { q, idx, rep, played, _ ->
            when {
                q.isEmpty() -> 0
                // Boucles : le cycle complet reste affiché, rien n'est consommé.
                rep == ModeRepetition.REPETER_FILE || rep == ModeRepetition.REPETER_MORCEAU ->
                    q.distinctBy { it.id }.size
                played.isEmpty() ->
                    if (idx in q.indices) q.size - idx else q.size
                else -> {
                    // Chansons non encore consommées + chanson en cours (déjà marquée) :
                    // 91 au départ, 90 une fois la première chanson terminée.
                    val unplayed = q.distinctBy { it.id }.count { it.id !in played }
                    val courante = q.getOrNull(idx)
                    val avecCourante = unplayed + if (courante != null && courante.id in played) 1 else 0
                    avecCourante.coerceIn(0, q.size)
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    }

    /**
     * Point unique de consommation du cycle : appelé à chaque démarrage effectif
     * d'une chanson (lecture normale, crossfade commité, synchronisation depuis
     * le service détaché). En boucle sur un morceau, rien n'est consommé.
     */
    private fun marquerDansCycle(song: Song) {
        if (_modeRepetition.value == ModeRepetition.REPETER_MORCEAU) return
        if (_queue.value.none { it.id == song.id }) return
        if (song.id !in _playedIdsInCycle.value) {
            _playedIdsInCycle.value = _playedIdsInCycle.value + song.id
        }
    }

    // Paroles
    private val _lyrics = MutableStateFlow<LyricsUiState>(LyricsUiState.Vide)
    val lyrics = _lyrics.asStateFlow()

    private val _rawLyrics = MutableStateFlow("")
    val rawLyrics = _rawLyrics.asStateFlow()

    // Vidéos
    private val _currentVideo = MutableStateFlow<Video?>(null)
    val currentVideo = _currentVideo.asStateFlow()

    private val _isVideoPlaying = MutableStateFlow(false)
    val isVideoPlaying = _isVideoPlaying.asStateFlow()

    private val _videoPositionMs = MutableStateFlow(0L)
    val videoPositionMs = _videoPositionMs.asStateFlow()

    private val _videoDurationMs = MutableStateFlow(0L)
    val videoDurationMs = _videoDurationMs.asStateFlow()

    private val _videoError = MutableStateFlow<String?>(null)
    val videoError = _videoError.asStateFlow()
    private val _videoRepeat = MutableStateFlow(false)
    val videoRepeat = _videoRepeat.asStateFlow()
    private val _videoPlaybackSpeed = MutableStateFlow(1f)
    val videoPlaybackSpeed = _videoPlaybackSpeed.asStateFlow()
    private val _videoAudioOnly = MutableStateFlow(false)
    val videoAudioOnly = _videoAudioOnly.asStateFlow()
    private val _videoQueue = MutableStateFlow<List<Video>>(emptyList())
    val videoQueue = _videoQueue.asStateFlow()
    private val _videoPlayer = MutableStateFlow<ExoPlayer?>(null)
    val videoPlayer = _videoPlayer.asStateFlow()
    private var externalSubtitleUri: Uri? = null
    private var externalSubtitleVideoId: Long? = null
    private data class VideoStartRequest(
        val video: Video,
        val positionMs: Long,
        val startPlayback: Boolean,
        val audioOnly: Boolean
    )
    private var videoStartJob: Job? = null
    private var pendingVideoStart: VideoStartRequest? = null
    private var videoRequestGeneration = 0L
    private var videoForeground = true

    // Examen mensuel (0,5 étoile)
    private val _examenMensuelActif = MutableStateFlow(false)
    val examenMensuelActif = _examenMensuelActif.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var playbackService: PlaybackService? = null
    private val queueControlHandoff = QueueControlHandoff()
    private val controller: ExoPlayer? get() = playbackService?.currentPlayer
    private var serviceLie = false
    private var lecteurObserve: ExoPlayer? = null
    private var listenerLecteur: Player.Listener? = null
    private var listenerEntrant: Player.Listener? = null
    private val transitionGuard = CrossfadeGuard()
    private var revisionFile = 0L
    private var crossfadeTicket: CrossfadeGuard.Ticket? = null
    private var pollingJob: Job? = null
    private var videoPollingJob: Job? = null
    private var lyricsJob: Job? = null
    private var crossfadePreparationJob: Job? = null
    private var crossfadeFadeJob: Job? = null
    private var nextSongJob: Job? = null
    private var sleepTimerJob: Job? = null

    /** Évite d'enregistrer plusieurs fois l'écoute à 50 % pour la même piste. */
    private var ecoute50Comptabilisee = false

    /** Identifiant de la dernière piste finalisée (historique / insistance). */
    private var chansonFinaliseeId: Long? = null

    /** Morceau demandé avant que le MediaController soit connecté. */
    private var morceauEnAttente: Song? = null
    private var positionAudioEnAttenteMs = 0L
    private var lectureAudioEnAttente = true
    private var lastAudioResumeWriteAtMs = 0L
    private var lastVideoResumeWriteAtMs = 0L

    private var crossfadeTarget: Song? = null
    private var crossfadeReadyToCommit = false
    private var crossfadeAttemptMediaId: String? = null
    private var queueRestored = false
    private val ratingRefreshTokens = mutableMapOf<Long, Long>()

    private val connexionService = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val service = (binder as? PlaybackService.LocalBinder)?.service
            if (service == null) {
                return
            }
            playbackService = service
            service.onActivePlayerSwapped = {
                // Le fondu détaché permute la platine de la MediaSession sans passer par
                // validerCrossfade() : réobserver le lecteur actif évite que l'écran reste
                // figé sur l'ancien titre alors que la notification avance.
                val actuel = service.currentPlayer
                if (lecteurObserve !== actuel) observerLecteur(actuel)
                synchroniserEtatDepuisControleur(ajouterPisteAbsenteALaFile = !service.detachedQueueActive)
            }
            val modesDetaches = service.detachedPlaybackModes()
            val fileDejaChoisie = queueControlHandoff.isUiOwnershipRequested
            if (queueRestored && !fileDejaChoisie) adopterFileDuService(service)
            queueControlHandoff.onServiceConnected { service.returnQueueControlToUi() }
            if (modesDetaches != null && !fileDejaChoisie) {
                if (!modeLectureChoisiAvantConnexion) _modeLecture.value = modesDetaches.first
                if (!repetitionChoisieAvantConnexion) _modeRepetition.value = modesDetaches.second
            }
            if (!service.detachedQueueActive) brancherCommandesNotification(service)
            service.setEqualizerSettings(preferences.equalizerEnabled.value, preferences.equalizerBandsDb.value)
            val lecteur = service.currentPlayer
            lecteur.currentMediaItem?.mediaId?.let { transitionGuard.startOccurrence(it) }
            observerLecteur(lecteur)
            val enAttente = morceauEnAttente
            synchroniserEtatDepuisControleur(ajouterPisteAbsenteALaFile = enAttente == null)
            if (enAttente != null) {
                morceauEnAttente = null
                _queue.value.indexOfLast { it.id == enAttente.id }
                    .takeIf { it >= 0 }
                    ?.let { _queueIndex.value = it }
                lecteurMorceau(enAttente, positionAudioEnAttenteMs, lectureAudioEnAttente)
            }
            pendingVideoStart?.let { request ->
                pendingVideoStart = null
                demarrerVideoDansService(request)
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            annulerCrossfade()
            playbackService?.onActivePlayerSwapped = null
            playbackService?.setNotificationPlaybackCallbacks(null, null)
            lecteurObserve?.let { lecteur -> listenerLecteur?.let(lecteur::removeListener) }
            lecteurObserve = null
            listenerLecteur = null
            playbackService = null
            arreterPollingPosition()
            arreterPollingVideo()
            _videoPlayer.value = null
            _isVideoPlaying.value = false
        }
    }

    private fun brancherCommandesNotification(service: PlaybackService) {
        service.setNotificationPlaybackCallbacks(
            onPrevious = { jouerPrecedente() },
            onNext = { jouerSuivante() },
            onSeekRelative = { offset ->
                val player = service.currentPlayer
                if (player.isCurrentMediaItemSeekable && player.currentPosition >= 0L) {
                    val target = (player.currentPosition + offset).coerceAtLeast(0L)
                    val duration = player.duration
                    seekTo(if (duration != C.TIME_UNSET && duration >= 0L) target.coerceAtMost(duration) else target)
                }
            }
        )
    }

    private fun adopterFileDuService(service: PlaybackService) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            viewModelScope.launch(Dispatchers.Main.immediate) { adopterFileDuService(service) }
            return
        }
        val snapshot = service.detachedQueueSnapshot() ?: return
        val songsById = _songs.value.associateBy { it.id }
        _queue.value = snapshot.songs.map { songsById[it.id] ?: it }
        _queueIndex.value = snapshot.index
        _queueLabel.value = snapshot.label
        _manualQueueActive.value = snapshot.manual
        demanderControleFileUI()
    }

    private val videoListener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (playWhenReady) mettreMusiqueEnPausePourVideo() else sauvegarderPositionVideo()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _isVideoPlaying.value = isPlaying
            if (isPlaying) demarrerPollingVideo() else {
                sauvegarderPositionVideo()
                arreterPollingVideo()
            }
        }

        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK) sauvegarderPositionVideo()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState != Player.STATE_ENDED) return
            sauvegarderPositionVideo(ended = true)
            val player = _videoPlayer.value ?: return
            if (_videoRepeat.value) {
                player.seekTo(0L)
                player.play()
            } else jouerVideoSuivante()
        }

        override fun onPlayerError(error: PlaybackException) {
            _videoError.value = messageErreurVideo(error)
            _isVideoPlaying.value = false
        }
    }

    init {
        observerPersistanceFile()
        initialiserMediaController()
        chargerBibliothequeAuDemarrage()
        rechargerPlaylists()
        try {
            connectivity?.registerDefaultNetworkCallback(wifiCallback)
            wifiCallbackInscrit = connectivity != null
            actualiserReseauAutorise()
        } catch (_: SecurityException) {
            _reseauAutorise.value = false
        }
        observerIdentification()
        observerRenouvellementQuotidien()
    }

    private fun currentDayKey(): String =
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date())

    /**
     * Renouvelle automatiquement une fois par jour (si Internet disponible) :
     * - les découvertes en ligne et suggestions famille (sans jamais les vider) ;
     * - la vérification « Permets-moi d'en douter » (en priorisant les titres ajoutés récemment).
     */
    private fun observerRenouvellementQuotidien() {
        viewModelScope.launch {
            combine(
                reseauAutorise,
                _songs.map { it.size }.distinctUntilChanged(),
                combine(_groqKeyConfigured, _groqAccountSignedIn) { cle, signed ->
                    cle || (groqProxyConfigured && signed)
                },
                decouverteEnLigneActif
            ) { reseau, count, groqReady, decouverte ->
                Triple(reseau && count > 0, groqReady, decouverte)
            }.collectLatest { (ready, groqReady, decouverte) ->
                if (!ready) return@collectLatest
                val today = currentDayKey()
                if (decouverte && preferences.getOnlineSuggestionsDay() != today) {
                    withTimeoutOrNull(90_000L) { actualiserSuggestionsEnLigneInterne() }
                }
                val uid = cloudUid
                if (uid != null && preferences.cloudSyncActif.value && preferences.getCommunityRecDay() != today) {
                    val recs = withTimeoutOrNull(SYNC_TIMEOUT_MS) {
                        runCatching {
                            firestoreSync.recommandationsCommunautaires(uid, _songs.value)
                        }.getOrDefault(emptyList())
                    }.orEmpty()
                    if (recs.isNotEmpty()) {
                        _recommandationsCommunaute.value = recs
                        preferences.saveCommunityRecIdsCache(recs.map { it.id }, today)
                    }
                }
                if (preferences.douteActif.value && groqReady && preferences.getDoubtLastRunDay() != today) {
                    delay(4_000L)
                    verifierDouteMaintenant(song = null, automatic = true)
                }
            }
        }
    }

    private fun actualiserReseauAutorise() {
        _reseauAutorise.value = networkPolicy.hasAllowedNetwork()
    }

    private fun observerPersistanceFile() {
        viewModelScope.launch {
            combine(_queue, _queueIndex, _queueLabel) { songs, index, label -> Triple(songs, index, label) }
                .combine(_manualQueueActive) { state, manualQueue -> state to manualQueue }
                .collect { (state, manualQueue) ->
                val (songs, index, label) = state
                if (queueRestored) {
                    preferences.savePlaybackQueueSnapshot(songs.map { it.id }, index, label, manualQueue)
                }
            }
        }
    }

    private suspend fun restaurerFileDepuisPreferences(library: List<Song>) {
        if (queueRestored) return
        val snapshot = preferences.getPlaybackQueueSnapshot()
        val current = _currentSong.value
        // Un scan vide peut être temporaire (permission ou bibliothèque en cours de chargement).
        // Ne réduisons pas l'instantané à la seule piste encore fournie par le MediaSession.
        if (library.isEmpty() && snapshot != null) return
        val hasLiveQueue = _queue.value.isNotEmpty()
        val restored = QueuePlayback.restoreFromSnapshot(
            state = QueuePlaybackState(_queue.value, _queueIndex.value),
            persistedSongIds = snapshot?.songIds.orEmpty(),
            persistedCurrentIndex = snapshot?.currentIndex ?: -1,
            library = library,
            currentSong = current
        )

        _queue.value = restored.songs
        _queueIndex.value = restored.currentIndex
        _queueLabel.value = when {
            hasLiveQueue -> _queueLabel.value
            snapshot != null -> snapshot.label
            restored.songs.isNotEmpty() -> "En cours"
            else -> "File d'attente"
        }
        _manualQueueActive.value = if (hasLiveQueue) _manualQueueActive.value else snapshot?.manualQueue ?: false
        queueRestored = true
        withContext(Dispatchers.Main.immediate) {
            playbackService?.let { service ->
                if (!queueControlHandoff.isUiOwnershipRequested) adopterFileDuService(service)
                if (!service.detachedQueueActive) brancherCommandesNotification(service)
            }
        }
        preferences.savePlaybackQueueSnapshot(
            _queue.value.map { it.id }, _queueIndex.value, _queueLabel.value, _manualQueueActive.value
        )
    }

    /** Resynchronise l’écran avec la session Android quand l’activité revient au premier plan. */
    fun onActivityResumed() {
        videoForeground = true
        val player = playbackService?.currentPlayer ?: return
        if (lecteurObserve !== player) observerLecteur(player)
        synchroniserEtatDepuisControleur()
        val songId = player.currentMediaItem?.mediaId?.substringBefore(':')?.toLongOrNull()
            ?: _currentSong.value?.id
            ?: return
        rafraichirNoteDepuisBase(songId)
    }

    /** Pas de son vidéo hors écran; l'instance reste disponible au retour au premier plan. */
    fun onActivityStopped(changingConfigurations: Boolean) {
        if (changingConfigurations) return
        videoForeground = false
        pendingVideoStart = pendingVideoStart?.copy(startPlayback = false)
        sauvegarderPositionVideo()
        _videoPlayer.value?.pause()
    }

    private fun rafraichirNoteDepuisBase(songId: Long) {
        val token = ratingRefreshTokens[songId] ?: 0L
        viewModelScope.launch {
            val rating = withContext(Dispatchers.IO) { db.getRating(songId) }
            if (ratingRefreshTokens[songId] != token || _currentSong.value?.id != songId) return@launch
            appliquerNoteEnMemoire(songId, rating)
        }
    }

    private fun invaliderLectureNoteEnCours(songId: Long) {
        ratingRefreshTokens[songId] = (ratingRefreshTokens[songId] ?: 0L) + 1L
    }

    private fun appliquerNoteEnMemoire(songId: Long, rating: Float, ratingTimestampMs: Long? = null) {
        fun applyRating(song: Song): Song = if (song.id != songId) song else song.copy(
            rating = rating,
            ratingUpdatedAtMs = when {
                rating <= 0f -> 0L
                ratingTimestampMs != null -> ratingTimestampMs
                else -> song.ratingUpdatedAtMs
            },
        )

        _songs.value = _songs.value.map(::applyRating)
        _queue.value = _queue.value.map(::applyRating)
        _songsPlaylistSelectionnee.value = _songsPlaylistSelectionnee.value.map(::applyRating)
        if (_currentSong.value?.id == songId) {
            _currentSong.value = _currentSong.value?.let(::applyRating)
        }
        verifierExamenMensuel(_songs.value)
    }

    /** Empreinte locale d'abord; puis Groq (rapide) si activé, avec secours Gemini si nécessaire. */
    private fun observerIdentification() {
        viewModelScope.launch {
            val flagsFlow = combine(
                identificationAuto,
                groqAudioActif,
                geminiAudioActif,
                combine(_groqKeyConfigured, _groqAccountSignedIn) { cle, signedIn ->
                    cle || (groqProxyConfigured && signedIn)
                },
                geminiKeyConfigured
            ) { acoustIdActif, groqActif, geminiActif, groqReady, geminiCle ->
                IdentificationFlags(acoustIdActif, groqActif, geminiActif, groqReady, geminiCle)
            }
            combine(
                _currentSong.map { it?.id }.distinctUntilChanged(),
                reseauAutorise,
                flagsFlow
            ) { id, reseau, flags ->
                IdentificationTrigger(
                    songId = id,
                    acoustIdActif = flags.acoustIdActif,
                    groqActif = flags.groqActif,
                    geminiActif = flags.geminiActif,
                    reseauAutorise = reseau,
                    groqKeyConfigured = flags.groqKeyConfigured,
                    geminiKeyConfigured = flags.geminiKeyConfigured
                )
            }.collectLatest { trigger ->
                val id = trigger.songId
                if (((!trigger.acoustIdActif && !trigger.groqActif && !trigger.geminiActif && !decouverteEnLigneActif.value) || id == null)) {
                    _propositionIdentification.value = null
                    return@collectLatest
                }
                if (_propositionIdentification.value?.songId != id) _propositionIdentification.value = null
                if (!trigger.reseauAutorise) return@collectLatest
                val song = _currentSong.value?.takeIf { it.id == id } ?: return@collectLatest
                val manquants = MetadataQuality.inspect(song.title, song.artist, song.album, song.path, song.genre)
                if (!manquants.any) return@collectLatest
                // Le genre seul peut être complété via les catalogues même si AcoustID/Groq/Gemini ont déjà été essayés.
                val acoustIdDejaFait = !trigger.acoustIdActif || id in recherchesTerminees
                val groqDejaFait = !trigger.groqActif || !trigger.groqKeyConfigured || id in recherchesGroqTerminees
                val geminiDejaFait = !trigger.geminiActif || !trigger.geminiKeyConfigured || id in recherchesGeminiTerminees
                if (acoustIdDejaFait && groqDejaFait && geminiDejaFait && manquants.anyCore) return@collectLatest

                // Genre seul manquant : catalogues d'abord, puis recherche web Groq si disponible.
                if (!manquants.anyCore && manquants.genre) {
                    val depuisCatalogue = if (identificationAuto.value) {
                        onlineCatalog.lookupExact(song.title, song.artist)?.genre
                    } else null
                    val genreTrouve = depuisCatalogue ?: run {
                        val groqPretGenre = groqKeyConfigured.value || (groqProxyConfigured && _groqAccountSignedIn.value)
                        if (groqPretGenre && decouverteEnLigneActif.value) {
                            val cle = if (groqKeyConfigured.value) withContext(Dispatchers.IO) { groqVault.read() } else null
                            runCatching { groqWeb.suggestMetadata(song.title, song.artist, song.album, cle) }
                                .getOrNull()?.genre
                        } else null
                    }
                    if (!genreTrouve.isNullOrBlank() && _currentSong.value?.id == id) {
                        _propositionIdentification.value = PropositionIdentification(
                            songId = id,
                            titreActuel = song.title,
                            suggestions = listOf(
                                AcoustIdSuggestion(
                                    title = "Inconnu", artist = "Inconnu", releaseGroup = "Inconnu",
                                    releaseGroupType = "Inconnu", score = 0.0, genre = genreTrouve
                                )
                            ),
                            sourceLabel = "Catalogue musical",
                            explication = "Genre proposé depuis un catalogue vérifié. Vérifiez avant d’appliquer."
                        )
                    }
                    return@collectLatest
                }

                try {
                    if (trigger.acoustIdActif && id !in recherchesTerminees) {
                        try {
                            _uiMessages.tryEmit("Identification acoustique en cours…")
                            val empreinte = LocalChromaprintFingerprinter(getApplication()).fingerprint(song)
                            currentCoroutineContext().ensureActive()
                            if (!identificationAuto.value || !acoustId.hasAllowedNetwork() || _currentSong.value?.id != id) return@collectLatest
                            // AcoustID autorise au plus trois requêtes par seconde.
                            val attente = (dernierEnvoiAcoustIdMs + 400L - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                            if (attente > 0L) delay(attente)
                            currentCoroutineContext().ensureActive()
                            if (!identificationAuto.value || !acoustId.hasAllowedNetwork() || _currentSong.value?.id != id) return@collectLatest
                            dernierEnvoiAcoustIdMs = SystemClock.elapsedRealtime()
                            when (val resultat = acoustId.lookup(empreinte.encodedFingerprint, empreinte.durationSeconds, AcoustIdClientConfig.CLIENT_KEY)) {
                                is AcoustIdLookupResult.Success -> {
                                    recherchesTerminees.add(id)
                                    val suggestions = enrichirGenre(resultat.suggestions
                                        .filter { it.score >= 0.6 && (
                                            (manquants.title && it.title != "Inconnu") ||
                                                (manquants.artist && it.artist != "Inconnu") ||
                                                (manquants.album && it.releaseGroup != "Inconnu") ||
                                                manquants.genre
                                            ) }
                                        .sortedByDescending { it.score }
                                        .distinctBy { Triple(it.title, it.artist, it.releaseGroup) }
                                        .take(5), song)
                                        .filter {
                                            (manquants.title && it.title != "Inconnu") ||
                                                (manquants.artist && it.artist != "Inconnu") ||
                                                (manquants.album && it.releaseGroup != "Inconnu") ||
                                                (manquants.genre && !it.genre.isNullOrBlank())
                                        }
                                    if (suggestions.isNotEmpty() && _currentSong.value?.id == id && identificationAuto.value) {
                                        val meilleurScore = (suggestions.first().score * 100).toInt()
                                        _uiMessages.tryEmit("Titre identifié — confiance $meilleurScore %.")
                                        _propositionIdentification.value = PropositionIdentification(id, song.title, suggestions)
                                        return@collectLatest
                                    }
                                }
                                is AcoustIdLookupResult.Failure -> Unit // L'IA facultative peut prendre le relais.
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            // Si l'empreinte ou le décodeur échoue, Groq / Gemini restent indépendants.
                        } catch (_: LinkageError) {
                            _uiMessages.tryEmit("L’empreinte musicale n’est pas disponible sur cet appareil.")
                        }
                    }

                    // Groq en priorité : clé personnelle directe, ou proxy Cloudflare (modèle Bazary) avec compte connecté.
                    val groqCanRun = groqKeyConfigured.value || (groqProxyConfigured && _groqAccountSignedIn.value)
                    if (groqAudioActif.value && groqCanRun && id !in recherchesGroqTerminees) {
                        if (!groqAnalyzer.hasAllowedNetwork() || _currentSong.value?.id != id) return@collectLatest
                        val groqKey = if (groqKeyConfigured.value) withContext(Dispatchers.IO) { groqVault.read() } else null
                        val uri = song.contentUri
                        if (uri != null) {
                            val mime = getApplication<Application>().contentResolver.getType(uri)
                                ?: song.path?.let(::mimeDepuisNom)
                            when (val analyseGroq = groqAnalyzer.analyze(uri, mime, groqKey)) {
                                is GroqAudioResult.Failure -> {
                                    recherchesGroqTerminees.add(id)
                                }
                                is GroqAudioResult.Success -> {
                                    recherchesGroqTerminees.add(id)
                                    currentCoroutineContext().ensureActive()
                                    if (!groqAudioActif.value || _currentSong.value?.id != id || !groqAnalyzer.hasAllowedNetwork()) return@collectLatest
                                    when (val catalogue = musicBrainz.lookup(analyseGroq.guess)) {
                                        is MusicBrainzResult.Failure -> Unit
                                        is MusicBrainzResult.Success -> {
                                            val candidats = enrichirGenre(catalogue.matches.mapNotNull { match ->
                                                val titre = if (manquants.title) match.title else "Inconnu"
                                                val artiste = if (manquants.artist) match.artist else "Inconnu"
                                                val album = if (manquants.album) match.album else "Inconnu"
                                                if (titre == "Inconnu" && artiste == "Inconnu" && album == "Inconnu") null
                                                else AcoustIdSuggestion(
                                                    title = titre,
                                                    artist = artiste,
                                                    releaseGroup = album,
                                                    releaseGroupType = match.releaseType,
                                                    score = 0.0,
                                                    sourceUrl = match.url,
                                                    releaseGroupMbid = match.releaseGroupMbid
                                                )
                                            }, song)
                                            .filter {
                                                it.title != "Inconnu" || it.artist != "Inconnu" ||
                                                    it.releaseGroup != "Inconnu" || !it.genre.isNullOrBlank()
                                            }
                                            if (candidats.isNotEmpty() && _currentSong.value?.id == id && groqAudioActif.value) {
                                                _propositionIdentification.value = PropositionIdentification(
                                                    id,
                                                    song.title,
                                                    candidats,
                                                    sourceLabel = "Groq + MusicBrainz",
                                                    explication = "Groq a transcrit un extrait et proposé une identification; MusicBrainz a fourni ces fiches de catalogue. Vérifiez avant d’appliquer."
                                                )
                                                return@collectLatest
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (geminiAudioActif.value && geminiKeyConfigured.value && id !in recherchesGeminiTerminees &&
                        geminiAnalyzer.hasAllowedNetwork() && _currentSong.value?.id == id
                    ) {
                        val key = withContext(Dispatchers.IO) { geminiVault.read() }
                        val uri = song.contentUri
                        if (key != null && uri != null) {
                            val mime = getApplication<Application>().contentResolver.getType(uri)
                                ?: song.path?.let(::mimeDepuisNom)
                            when (val analyse = geminiAnalyzer.analyze(uri, mime, key)) {
                                is GeminiAudioResult.Failure -> Unit
                                is GeminiAudioResult.Success -> {
                                    recherchesGeminiTerminees.add(id)
                                    currentCoroutineContext().ensureActive()
                                    if (geminiAudioActif.value && _currentSong.value?.id == id && geminiAnalyzer.hasAllowedNetwork()) {
                                        when (val catalogue = musicBrainz.lookup(analyse.guess)) {
                                            is MusicBrainzResult.Failure -> Unit
                                            is MusicBrainzResult.Success -> {
                                                val candidats = enrichirGenre(catalogue.matches.mapNotNull { match ->
                                                    val titre = if (manquants.title) match.title else "Inconnu"
                                                    val artiste = if (manquants.artist) match.artist else "Inconnu"
                                                    val album = if (manquants.album) match.album else "Inconnu"
                                                    if (titre == "Inconnu" && artiste == "Inconnu" && album == "Inconnu") null
                                                    else AcoustIdSuggestion(
                                                        title = titre,
                                                        artist = artiste,
                                                        releaseGroup = album,
                                                        releaseGroupType = match.releaseType,
                                                        score = 0.0,
                                                        sourceUrl = match.url,
                                                        releaseGroupMbid = match.releaseGroupMbid,
                                                        confidence = "Probable",
                                                        source = "Gemini + MusicBrainz"
                                                    )
                                                }, song)
                                                .filter {
                                                    it.title != "Inconnu" || it.artist != "Inconnu" ||
                                                        it.releaseGroup != "Inconnu" || !it.genre.isNullOrBlank()
                                                }
                                                if (candidats.isNotEmpty() && _currentSong.value?.id == id && geminiAudioActif.value) {
                                                    _propositionIdentification.value = PropositionIdentification(
                                                        id,
                                                        song.title,
                                                        candidats,
                                                        sourceLabel = "Gemini + MusicBrainz",
                                                        explication = "Gemini a proposé une identification à partir de l’audio; MusicBrainz a fourni ces fiches de catalogue. Vérifiez avant d’appliquer."
                                                    )
                                                    return@collectLatest
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Dernier recours pour chansons peu connues (notamment malgaches) :
                    // recherche web LLM Groq qui propose toujours une hypothèse avec source et confiance.
                    val groqWebReady = groqKeyConfigured.value || (groqProxyConfigured && _groqAccountSignedIn.value)
                    if (groqWebReady && groqWeb.hasAllowedNetwork() &&
                        id !in preferences.getDoubtVerifiedSongIds() && _currentSong.value?.id == id
                    ) {
                        val cle = if (groqKeyConfigured.value) withContext(Dispatchers.IO) { groqVault.read() } else null
                        val guess = runCatching {
                            groqWeb.suggestMetadata(song.title, song.artist, song.album, cle)
                        }.getOrNull()
                        if (guess != null && _currentSong.value?.id == id) {
                            val suggestion = AcoustIdSuggestion(
                                title = guess.title ?: song.title,
                                artist = guess.artist ?: song.artist,
                                releaseGroup = guess.album ?: song.album,
                                releaseGroupType = "Inconnu",
                                score = when (guess.confidence) {
                                    "Sûr" -> 0.9
                                    "Probable" -> 0.65
                                    else -> 0.35
                                },
                                genre = guess.genre,
                                confidence = guess.confidence,
                                source = guess.source
                            )
                            _uiMessages.tryEmit("Titre identifié — confiance : ${guess.confidence}.")
                            _propositionIdentification.value = PropositionIdentification(
                                songId = id,
                                titreActuel = song.title,
                                suggestions = listOf(suggestion),
                                sourceLabel = guess.source,
                                explication = "Recherche web IA (chansons peu connues / malgaches) · Confiance : ${guess.confidence}. Vérifiez avant d’appliquer."
                            )
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // La lecture reste indépendante de tout échec de service distant.
                }
            }
        }
    }

    private data class IdentificationFlags(
        val acoustIdActif: Boolean,
        val groqActif: Boolean,
        val geminiActif: Boolean,
        val groqKeyConfigured: Boolean,
        val geminiKeyConfigured: Boolean
    )

    private data class IdentificationTrigger(
        val songId: Long?,
        val acoustIdActif: Boolean,
        val groqActif: Boolean,
        val geminiActif: Boolean,
        val reseauAutorise: Boolean,
        val groqKeyConfigured: Boolean,
        val geminiKeyConfigured: Boolean
    )

    /** Complète le genre via les catalogues publics quand il manque, sans jamais écraser une valeur connue. */
    private suspend fun enrichirGenre(
        suggestions: List<AcoustIdSuggestion>,
        song: Song
    ): List<AcoustIdSuggestion> {
        if (suggestions.isEmpty()) return suggestions
        val genreManquant = MetadataQuality.inspect(song.title, song.artist, song.album, song.path, song.genre).genre
        if (!genreManquant) return suggestions
        return suggestions.map { suggestion ->
            if (!suggestion.genre.isNullOrBlank()) suggestion else {
                val titre = suggestion.title.takeIf { it != "Inconnu" } ?: song.title
                val artiste = suggestion.artist.takeIf { it != "Inconnu" } ?: song.artist
                val genre = runCatching { onlineCatalog.lookupExact(titre, artiste)?.genre }.getOrNull()
                if (genre.isNullOrBlank()) suggestion else suggestion.copy(genre = genre)
            }
        }
    }

    private fun mimeDepuisNom(path: String): String? = when (path.substringAfterLast('.', "").lowercase()) {
        "mp3" -> "audio/mpeg"
        "m4a", "mp4" -> "audio/m4a"
        "aac" -> "audio/aac"
        "ogg", "oga" -> "audio/ogg"
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        "aiff", "aif" -> "audio/aiff"
        "opus" -> "audio/opus"
        else -> null
    }

    fun setGroqAccountSignedIn(signedIn: Boolean) {
        _groqAccountSignedIn.value = signedIn
    }

    fun setGroqAudioActif(actif: Boolean) {
        val ready = _groqKeyConfigured.value || (groqProxyConfigured && _groqAccountSignedIn.value)
        if (actif && !ready) {
            _uiMessages.tryEmit(
                if (groqProxyConfigured) "Connectez-vous au Compte KINTANA ou ajoutez une clé Groq personnelle."
                else "Ajoutez d’abord votre clé Groq dans les réglages."
            )
            return
        }
        preferences.setGroqAudioActif(actif)
    }

    fun setGeminiAudioActif(actif: Boolean) {
        if (actif && !_geminiKeyConfigured.value) {
            _uiMessages.tryEmit("Ajoutez d’abord votre clé Gemini dans les réglages.")
            return
        }
        preferences.setGeminiAudioActif(actif)
    }

    fun setDonneesMobilesAutorisees(autorisees: Boolean) {
        preferences.setDonneesMobilesAutorisees(autorisees)
        actualiserReseauAutorise()
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        preferences.setEqualizerEnabled(enabled)
        appliquerReglagesEqualiseur()
    }

    fun setEqualizerBandDb(index: Int, valueDb: Float) {
        val bands = preferences.equalizerBandsDb.value.toMutableList()
        if (index !in bands.indices) return
        bands[index] = valueDb.coerceIn(-12f, 12f)
        preferences.setEqualizerBandsDb(bands)
        appliquerReglagesEqualiseur()
    }

    private fun appliquerReglagesEqualiseur() {
        playbackService?.setEqualizerSettings(
            preferences.equalizerEnabled.value,
            preferences.equalizerBandsDb.value
        )
    }

    /** Classement entièrement manuel; seules les étiquettes sont stockées localement. */
    fun classerManuellement(songIds: Set<Long>, classification: ContentClassification) {
        if (songIds.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            songIds.forEach { songId -> db.setContentClassification(songId, classification) }
            withContext(Dispatchers.Main) {
                _songs.value = _songs.value.map { song ->
                    if (song.id in songIds) song.copy(contentClassification = classification) else song
                }
                _uiMessages.tryEmit("Classement enregistré sur cet appareil; aucun audio n’a été envoyé.")
            }
        }
    }

    fun enregistrerCleGroq(cle: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val saved = groqVault.save(cle)
            withContext(Dispatchers.Main) {
                _groqKeyConfigured.value = saved && groqVault.hasKey()
                if (_groqKeyConfigured.value) recherchesGroqTerminees.clear()
                _uiMessages.tryEmit(
                    if (_groqKeyConfigured.value) "Clé Groq chiffrée et enregistrée uniquement sur cet appareil."
                    else "Impossible de protéger la clé avec le Keystore Android."
                )
            }
        }
    }

    fun supprimerCleGroq() {
        viewModelScope.launch(Dispatchers.IO) {
            val deleted = groqVault.delete()
            withContext(Dispatchers.Main) {
                _groqKeyConfigured.value = false
                preferences.setGroqAudioActif(false)
                recherchesGroqTerminees.clear()
                _uiMessages.tryEmit(
                    if (deleted) "Clé Groq supprimée de cet appareil; l’analyse audio Groq est désactivée."
                    else "La clé Groq a été désactivée, mais le nettoyage sécurisé n’a pas pu être confirmé."
                )
            }
        }
    }

    fun enregistrerCleGemini(cle: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val saved = geminiVault.save(cle)
            withContext(Dispatchers.Main) {
                _geminiKeyConfigured.value = saved && geminiVault.hasKey()
                _uiMessages.tryEmit(
                    if (_geminiKeyConfigured.value) "Clé Gemini chiffrée et enregistrée uniquement sur cet appareil."
                    else "Impossible de protéger la clé avec le Keystore Android."
                )
            }
        }
    }

    fun supprimerCleGemini() {
        viewModelScope.launch(Dispatchers.IO) {
            val deleted = geminiVault.delete()
            withContext(Dispatchers.Main) {
                _geminiKeyConfigured.value = false
                preferences.setGeminiAudioActif(false)
                _uiMessages.tryEmit(
                    if (deleted) "Clé Gemini supprimée de cet appareil; l’analyse audio Gemini est désactivée."
                    else "La clé Gemini a été désactivée, mais le nettoyage sécurisé n’a pas pu être confirmé."
                )
            }
        }
    }

    /**
     * Clé API unique : le fournisseur est reconnu au préfixe, la clé est validée
     * chez ce seul fournisseur, puis conservée chiffrée. Pour Groq et Google, la
     * clé alimente aussi les coffres historiques afin que l'analyse audio
     * spécialisée (Whisper/Gemini) continue de fonctionner.
     */
    fun enregistrerCleLlm(cle: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val provider = LlmRouter.detectProvider(cle)
            if (provider == null) {
                _uiMessages.tryEmit("Clé non reconnue : collez une clé OpenRouter, Groq, Claude, Google ou OpenAI.")
                return@launch
            }
            if (!LlmRouter.validateKey(provider, cle.trim())) {
                _uiMessages.tryEmit("Clé ${provider.label} refusée par le fournisseur.")
                return@launch
            }
            val saved = llmVault.save(provider, cle)
            if (provider == LlmProvider.GROQ) {
                groqVault.save(cle)
                _groqKeyConfigured.value = groqVault.hasKey()
            }
            if (provider == LlmProvider.GOOGLE) {
                geminiVault.save(cle)
                _geminiKeyConfigured.value = geminiVault.hasKey()
            }
            withContext(Dispatchers.Main) {
                _llmProvider.value = provider
                _llmKeyConfigured.value = saved && llmVault.hasKey()
                _uiMessages.tryEmit(
                    if (_llmKeyConfigured.value) "Clé ${provider.label} enregistrée sur cet appareil."
                    else "Impossible de protéger la clé avec le Keystore Android."
                )
            }
        }
    }

    fun supprimerCleLlm() {
        viewModelScope.launch(Dispatchers.IO) {
            llmVault.delete()
            withContext(Dispatchers.Main) {
                _llmProvider.value = null
                _llmKeyConfigured.value = false
                _uiMessages.tryEmit("Clé API supprimée de cet appareil.")
            }
        }
    }

    private suspend fun douteViaRouteur(target: Song): WebMetadataGuess? {
        val provider = _llmProvider.value?.takeIf { it.openAiCompatible } ?: return null
        val key = llmVault.read() ?: return null
        val prompt = """
            Tu es un vérificateur critique de métadonnées musicales (mode « Permets-moi d'en douter »).
            Examine cette chanson, y compris si c'est une chanson malgache, africaine ou peu connue :
            titre="${target.title.take(160)}", artiste="${target.artist.take(120)}", album="${target.album.take(160)}", genre="${target.genre.take(80)}".
            Vérifie si le TITRE, l'ARTISTE, l'ALBUM ou le GENRE semblent erronés ou incomplets.
            Propose TOUJOURS la meilleure correction probable (ou la version propre et exacte).
            Réponds UNIQUEMENT avec un objet JSON :
            {"title": "...", "artist": "...", "album": "...", "genre": "...", "releaseType": "single|album", "source": "...", "confidence": "sur|probable|incertain"}.
            "releaseType" : "single" si la chanson est sortie en single, "album" sinon ; il peut coexister avec un album.
            Aucun commentaire hors du JSON.
        """.trimIndent()
        val text = LlmRouter.chatText(provider, key, prompt, needsWebSearch = provider == LlmProvider.OPENROUTER) ?: return null
        val fields = LlmRouter.parseMetadataFields(text)
        if (fields.isEmpty()) return null
        return WebMetadataGuess(
            title = fields["title"],
            artist = fields["artist"],
            album = fields["album"],
            genre = fields["genre"],
            releaseType = fields["releaseType"]?.lowercase()?.takeIf { it == "single" || it == "album" },
            source = fields["source"] ?: provider.label,
            confidence = fields["confidence"]?.replaceFirstChar { it.uppercase() } ?: "Incertain"
        )
    }

    fun ignorerPropositionIdentification() {
        _propositionIdentification.value?.let { preferences.markDoubtSongVerified(it.songId) }
        _propositionIdentification.value = null
    }

    fun setDouteActif(actif: Boolean) {
        preferences.setDouteActif(actif)
    }

    /**
     * « Permets-moi d'en douter » : sélectionne en priorité les chansons nouvellement ajoutées
     * non encore vérifiées, interroge le LLM avec recherche web et propose une correction
     * complète (titre, artiste, album, genre) accompagnée de sa source et confiance.
     */
    fun verifierDouteMaintenant(song: Song? = null, automatic: Boolean = false) {
        if (doubtCheckRunning) return
        val groqReady = groqKeyConfigured.value || (groqProxyConfigured && _groqAccountSignedIn.value)
        val routeurPret = _llmKeyConfigured.value &&
            _llmProvider.value?.openAiCompatible == true && _llmProvider.value != LlmProvider.GROQ
        if (!groqReady && !routeurPret) {
            if (!automatic) _uiMessages.tryEmit("Connectez le Compte KINTANA ou ajoutez une clé API pour activer « Permets-moi d'en douter ».")
            return
        }
        if (!groqWeb.hasAllowedNetwork()) {
            if (!automatic) _uiMessages.tryEmit("Aucun réseau autorisé disponible pour la vérification.")
            return
        }
        val target = song ?: run {
            val verified = preferences.getDoubtVerifiedSongIds()
            val newIds = _nouveauxIds.value
            val unverified = _songs.value.filter { it.id !in verified }
            unverified.firstOrNull { it.id in newIds }
                ?: unverified.maxByOrNull { it.id }
        }
        if (target == null) {
            if (!automatic) _uiMessages.tryEmit("Toutes les chansons de la bibliothèque ont déjà été vérifiées.")
            return
        }
        doubtCheckRunning = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val cle = if (groqKeyConfigured.value) groqVault.read() else null
                val guess = if (routeurPret) douteViaRouteur(target) else groqWeb.doubtMetadata(
                    title = target.title,
                    artist = target.artist,
                    album = target.album,
                    genre = target.genre,
                    personalApiKey = cle
                )
                preferences.setDoubtLastRunDay(currentDayKey())
                if (guess != null) {
                    val proposedTitle = guess.title?.takeIf { it.isNotBlank() } ?: target.title
                    val proposedArtist = guess.artist?.takeIf { it.isNotBlank() } ?: target.artist
                    val proposedAlbum = guess.album?.takeIf { it.isNotBlank() } ?: target.album
                    val proposedGenre = guess.genre?.takeIf { it.isNotBlank() } ?: target.genre
                    val catalogHit = runCatching {
                        onlineCatalog.lookupExact(proposedTitle, proposedArtist)
                    }.getOrNull()
                    val proposedArtworkUrl = catalogHit?.artworkUrl
                        ?.takeIf { it.startsWith("https://") }
                        ?.replace("100x100bb", "600x600bb")
                    val proposal = DoubtProposal(
                        songId = target.id,
                        currentTitle = target.title,
                        currentArtist = target.artist,
                        currentAlbum = target.album,
                        currentGenre = target.genre,
                        proposedTitle = proposedTitle,
                        proposedArtist = proposedArtist,
                        proposedAlbum = proposedAlbum,
                        proposedGenre = proposedGenre,
                        source = guess.source,
                        confidence = guess.confidence,
                        currentArtworkUri = target.albumArtUri,
                        proposedArtworkUrl = proposedArtworkUrl,
                        proposedReleaseType = when (guess.releaseType) {
                            "single" -> ReleaseType.SINGLE
                            "album" -> ReleaseType.ALBUM
                            else -> null
                        },
                        currentReleaseType = target.releaseType
                    )
                    if (proposal.hasChanges) {
                        _doubtProposal.value = proposal
                    } else {
                        preferences.markDoubtSongVerified(target.id)
                        if (!automatic) {
                            _uiMessages.tryEmit("« ${target.title} » vérifiée — confiance : ${guess.confidence}.")
                        }
                    }
                } else {
                    if (!automatic) _uiMessages.tryEmit("Vérification web indisponible pour « ${target.title} ». Réessaie plus tard.")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (!automatic) _uiMessages.tryEmit("Erreur lors de la vérification de « ${target.title} ».")
            } finally {
                doubtCheckRunning = false
            }
        }
    }

    fun ignorerPropositionDoute() {
        _doubtProposal.value?.let { preferences.markDoubtSongVerified(it.songId) }
        _doubtProposal.value = null
    }

    /**
     * Vérification ponctuelle (hors scan) : le scan ne sonde plus les pochettes
     * MediaStore, il fournit l'URI ; on vérifie ici qu'elle est réellement lisible.
     */
    private fun pochetteLocaleDisponible(song: Song): Boolean {
        val coverPath = song.coverPath
        if (coverPath != null && File(coverPath).isFile) return true
        val uri = song.albumArtUri ?: return false
        if (uri.scheme == "file") return uri.path?.let { File(it).isFile } == true
        return runCatching {
            getApplication<Application>().contentResolver
                .openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        }.getOrDefault(false)
    }

    fun accepterPropositionDoute(
        onRequestMediaStoreWrite: ((IdentifiedMetadataTagWrite) -> Unit)? = null
    ) {
        val proposal = _doubtProposal.value ?: return
        _doubtProposal.value = null
        preferences.markDoubtSongVerified(proposal.songId)
        viewModelScope.launch {
            val song = (_songs.value + _queue.value + listOfNotNull(_currentSong.value))
                .firstOrNull { it.id == proposal.songId }
            val ancien = db.getAllMetadataOverrides()[proposal.songId]
            val nouveauTitre = proposal.proposedTitle.trim()
            val nouvelArtiste = MetadataNormalization.normalizeArtist(proposal.proposedArtist, _songs.value.map { it.artist })
            val nouvelAlbum = proposal.proposedAlbum.trim()
            val nouveauGenre = MetadataNormalization.normalizeGenre(proposal.proposedGenre, _songs.value.map { it.genre })
            val nouveauType = proposal.proposedReleaseType ?: ancien?.releaseType

            // 1. Sauvegarde locale immédiate + mise à jour instantanée de l'UI.
            db.setMetadataOverride(
                songId = proposal.songId,
                title = nouveauTitre,
                artist = nouvelArtiste,
                album = nouvelAlbum,
                genre = nouveauGenre,
                coverPath = ancien?.coverPath,
                releaseType = nouveauType
            )
            val transformer: (Song) -> Song = {
                if (it.id == proposal.songId) it.copy(
                    title = nouveauTitre,
                    titleManuallyEdited = nouveauTitre != proposal.currentTitle.trim() || it.titleManuallyEdited,
                    artist = nouvelArtiste,
                    album = nouvelAlbum,
                    genre = nouveauGenre,
                    releaseType = nouveauType
                ) else it
            }
            _songs.value = _songs.value.map(transformer)
            _queue.value = _queue.value.map(transformer)
            _songsPlaylistSelectionnee.value = _songsPlaylistSelectionnee.value.map(transformer)
            _currentSong.value = _currentSong.value?.let(transformer)
            _uiMessages.tryEmit("Correction appliquée dans KINTANA : « $nouveauTitre » (${proposal.source} · ${proposal.confidence}).")

            // 2. Télécharger et enregistrer la nouvelle pochette si proposée.
            var artworkPathFinal = ancien?.coverPath
            val artworkUrl = proposal.proposedArtworkUrl
            if (!artworkUrl.isNullOrBlank()) {
                val downloadedCover = telechargerPochetteCatalogue(artworkUrl)
                val savedCoverPath = downloadedCover?.let { enregistrerPochetteIdentifiee(proposal.songId, it) }
                if (savedCoverPath != null) {
                    artworkPathFinal = savedCoverPath
                    db.setMetadataOverride(
                        songId = proposal.songId,
                        title = nouveauTitre,
                        artist = nouvelArtiste,
                        album = nouvelAlbum,
                        genre = nouveauGenre,
                        coverPath = savedCoverPath,
                        releaseType = nouveauType
                    )
                    val coverUri = Uri.fromFile(File(savedCoverPath))
                    val coverTransformer: (Song) -> Song = {
                        if (it.id == proposal.songId) it.copy(
                            coverPath = savedCoverPath,
                            albumArtUri = coverUri
                        ) else it
                    }
                    _songs.value = _songs.value.map(coverTransformer)
                    _queue.value = _queue.value.map(coverTransformer)
                    _songsPlaylistSelectionnee.value = _songsPlaylistSelectionnee.value.map(coverTransformer)
                    _currentSong.value = _currentSong.value?.let(coverTransformer)
                }
            }

            // 3. Écriture réelle des tags dans le fichier audio (et renommage si le titre a changé).
            if (song != null) {
                val tagWrite = IdentifiedMetadataTagWrite(
                    songId = song.id,
                    title = nouveauTitre,
                    artist = nouvelArtiste,
                    album = nouvelAlbum,
                    genre = nouveauGenre,
                    sourcePath = song.path,
                    contentUri = song.contentUri,
                    artworkPath = artworkPathFinal,
                    renameFileToTitle = nouveauTitre.isNotEmpty() && nouveauTitre != song.title.trim()
                )
                val sourceFile = song.path?.let(::File)
                val canWriteDirectly = sourceFile != null && sourceFile.isFile && sourceFile.canRead() &&
                    sourceFile.canWrite() && sourceFile.parentFile?.canWrite() == true
                val mustRequestMediaStorePermission = MediaStoreWritePermission.isRequired(
                    Build.VERSION.SDK_INT,
                    tagWrite.contentUri?.scheme,
                    tagWrite.contentUri?.authority
                )
                if ((!canWriteDirectly || mustRequestMediaStorePermission) && onRequestMediaStoreWrite != null) {
                    onRequestMediaStoreWrite(tagWrite)
                    return@launch
                }
                val resultatEcriture = ecrireTagsIdentifies(tagWrite, allowMediaStoreWrite = false)
                val changements = buildList {
                    if (nouveauTitre != proposal.currentTitle.trim()) add("titre")
                    if (nouvelArtiste != proposal.currentArtist.trim()) add("artiste")
                    if (nouvelAlbum != proposal.currentAlbum.trim()) add("album")
                    if (nouveauGenre != proposal.currentGenre.trim()) add("genre")
                }.joinToString(", ").ifBlank { "métadonnées" }
                _uiMessages.tryEmit(messageEcritureIdentification(resultatEcriture, changements, ""))
            }
        }
    }

    fun appliquerPropositionIdentification(
        index: Int,
        onRequestMediaStoreWrite: ((IdentifiedMetadataTagWrite) -> Unit)? = null
    ) {
        val proposition = _propositionIdentification.value ?: return
        val suggestion = proposition.suggestions.getOrNull(index) ?: return
        _propositionIdentification.value = null
        viewModelScope.launch {
            val song = (_songs.value + _queue.value + listOfNotNull(_currentSong.value))
                .firstOrNull { it.id == proposition.songId } ?: return@launch
            val manque = MetadataQuality.inspect(song.title, song.artist, song.album, song.path, song.genre)
            val ancien = db.getAllMetadataOverrides()[song.id]
            // Une surcharge non vide est considérée comme un choix local explicite,
            // même si son texte ressemble au nom du fichier.
            val update = MetadataSuggestionUpdate.resolve(
                missing = manque,
                suggestion = suggestion,
                hasExplicitTitle = !ancien?.title.isNullOrBlank(),
                hasExplicitArtist = !ancien?.artist.isNullOrBlank(),
                hasExplicitAlbum = !ancien?.album.isNullOrBlank(),
                hasExplicitGenre = !ancien?.genre.isNullOrBlank()
            )
            // L'utilisateur vient de cliquer explicitement sur une suggestion affichée :
            // appliquer aussi tout champ utile (« != Inconnu ») qui diffère de la chanson
            // actuelle, sinon le clic paraît ne rien changer.
            fun usefulOrNull(value: String?): String? = value?.trim()
                ?.takeIf { it.isNotEmpty() && !it.equals("Inconnu", ignoreCase = true) }

            val titre = update.title ?: usefulOrNull(suggestion.title)
                ?.takeIf { it != song.title.trim() }
            val artiste = update.artist ?: usefulOrNull(suggestion.artist)
                ?.takeIf { it != song.artist.trim() }
            val album = update.album ?: usefulOrNull(suggestion.releaseGroup)
                ?.takeIf { it != song.album.trim() }
            val genreUpdate = update.genre ?: usefulOrNull(suggestion.genre)
                ?.takeIf { it != song.genre.trim() }

            val anciennePochetteExiste = ancien?.coverPath?.let { File(it).isFile } == true
            val pochetteManquante = !anciennePochetteExiste && !pochetteLocaleDisponible(song)

            if (titre == null && artiste == null && album == null && genreUpdate == null &&
                (!pochetteManquante || suggestion.releaseGroupMbid == null)
            ) {
                preferences.markDoubtSongVerified(song.id)
                _uiMessages.tryEmit("Aucune information différente à appliquer; vos données existantes sont conservées.")
                return@launch
            }

            // 1. Enregistrer et mettre à jour l'interface IMMÉDIATEMENT (sans attendre le téléchargement réseau de pochette).
            val titreFinal = titre ?: song.title
            val artisteFinal = artiste ?: song.artist
            val albumFinal = album ?: song.album
            val genreFinal = genreUpdate ?: song.genre
            val cheminPochetteInitial = ancien?.coverPath

            if (titre != null || artiste != null || album != null || genreUpdate != null) {
                db.setMetadataOverride(
                    songId = song.id,
                    title = titre ?: ancien?.title,
                    artist = artiste ?: ancien?.artist,
                    album = album ?: ancien?.album,
                    genre = genreUpdate ?: ancien?.genre,
                    coverPath = cheminPochetteInitial
                )
                val transformer: (Song) -> Song = {
                    if (it.id == song.id) it.copy(
                        title = titreFinal,
                        titleManuallyEdited = titre != null || it.titleManuallyEdited,
                        artist = artisteFinal,
                        album = albumFinal,
                        genre = genreFinal
                    ) else it
                }
                _songs.value = _songs.value.map(transformer)
                _queue.value = _queue.value.map(transformer)
                _songsPlaylistSelectionnee.value = _songsPlaylistSelectionnee.value.map(transformer)
                _currentSong.value = _currentSong.value?.let(transformer)
                preferences.markDoubtSongVerified(song.id)
            }

            val changements = buildList {
                if (titre != null) add("titre")
                if (artiste != null) add("artiste")
                if (album != null) add("album")
                if (genreUpdate != null) add("genre")
            }
            if (changements.isNotEmpty()) {
                _uiMessages.tryEmit("Mis à jour dans KINTANA : ${changements.joinToString(", ")}.")
            }

            // 2. Télécharger la pochette ensuite, sans bloquer la mise à jour du texte à l'écran.
            val telechargementPochette = if (pochetteManquante) {
                suggestion.releaseGroupMbid?.let { coverArtArchive.downloadFront(it) }
            } else null
            val nouvellePochette = telechargementPochette?.let { enregistrerPochetteIdentifiee(song.id, it) }
            val cheminPochette = nouvellePochette ?: cheminPochetteInitial

            if (nouvellePochette != null) {
                db.setMetadataOverride(
                    songId = song.id,
                    title = titre ?: ancien?.title,
                    artist = artiste ?: ancien?.artist,
                    album = album ?: ancien?.album,
                    genre = genreUpdate ?: ancien?.genre,
                    coverPath = nouvellePochette
                )
                val coverUri = Uri.fromFile(File(nouvellePochette))
                val coverTransformer: (Song) -> Song = {
                    if (it.id == song.id) it.copy(
                        coverPath = nouvellePochette,
                        albumArtUri = coverUri
                    ) else it
                }
                _songs.value = _songs.value.map(coverTransformer)
                _queue.value = _queue.value.map(coverTransformer)
                _songsPlaylistSelectionnee.value = _songsPlaylistSelectionnee.value.map(coverTransformer)
                _currentSong.value = _currentSong.value?.let(coverTransformer)
            }

            val tagWrite = IdentifiedMetadataTagWrite(
                songId = song.id,
                title = titreFinal,
                artist = artisteFinal,
                album = albumFinal,
                genre = genreFinal,
                sourcePath = song.path,
                contentUri = song.contentUri,
                artworkPath = cheminPochette,
                renameFileToTitle = titre != null && titre.trim() != song.title.trim()
            )
            val sourceFile = song.path?.let(::File)
            val canWriteDirectly = sourceFile != null && sourceFile.isFile && sourceFile.canRead() &&
                sourceFile.canWrite() && sourceFile.parentFile?.canWrite() == true
            val mustRequestMediaStorePermission = MediaStoreWritePermission.isRequired(
                Build.VERSION.SDK_INT,
                tagWrite.contentUri?.scheme,
                tagWrite.contentUri?.authority
            )
            if ((!canWriteDirectly || mustRequestMediaStorePermission) && onRequestMediaStoreWrite != null) {
                // La surcharge locale et la pochette privée sont déjà persistées avant l’autorisation Android.
                onRequestMediaStoreWrite(tagWrite)
                return@launch
            }

            val resultatEcriture = ecrireTagsIdentifies(tagWrite, allowMediaStoreWrite = false)
            val changementsFinaux = if (nouvellePochette != null) changements + "pochette" else changements
            val description = changementsFinaux.joinToString(", ").ifBlank { "métadonnées" }
            val notePochette = if (pochetteManquante && nouvellePochette == null) {
                " La pochette n’a pas pu être récupérée (réseau autorisé ou image indisponible)."
            } else ""
            _uiMessages.tryEmit(messageEcritureIdentification(resultatEcriture, description, notePochette))
        }
    }

    fun ecrireTagsIdentification(
        request: IdentifiedMetadataTagWrite,
        allowMediaStoreWrite: Boolean
    ) {
        viewModelScope.launch {
            val result = ecrireTagsIdentifies(request, allowMediaStoreWrite)
            withContext(Dispatchers.Main) {
                _uiMessages.tryEmit(messageEcritureIdentification(result, "métadonnées", ""))
            }
        }
    }

    private suspend fun ecrireTagsIdentifies(
        request: IdentifiedMetadataTagWrite,
        allowMediaStoreWrite: Boolean
    ): IdentifiedMetadataWriteOutcome {
        val source = request.sourcePath?.let(::File)
        val tagResult = withContext(Dispatchers.IO) {
            AudioTagWriter.writeSafely(
                context = getApplication<Application>(),
                source = source,
                contentUri = request.contentUri,
                allowMediaStoreWrite = allowMediaStoreWrite,
                title = request.title,
                artist = request.artist,
                album = request.album,
                genre = request.genre,
                artwork = request.artworkPath?.let(::File)
            )
        }
        val renameResult = if (tagResult == AudioTagWriter.Result.SUCCESS && request.renameFileToTitle) {
            withContext(Dispatchers.IO) {
                AudioFileRenamer.renameToTitle(
                    context = getApplication<Application>(),
                    source = source,
                    contentUri = request.contentUri,
                    title = request.title,
                    allowMediaStoreWrite = allowMediaStoreWrite
                )
            }
        } else null
        val renamedPath = renameResult
            ?.takeIf { it.status == AudioFileRenamer.Status.RENAMED }
            ?.newPath
        if (renamedPath != null) updateSongPathInMemory(request.songId, renamedPath)
        if (tagResult == AudioTagWriter.Result.SUCCESS) {
            val pathToScan = renamedPath ?: source?.absolutePath
            if (pathToScan != null) {
                MediaScannerConnection.scanFile(getApplication(), arrayOf(pathToScan), null, null)
            }
        }
        return IdentifiedMetadataWriteOutcome(tagResult, renameResult, request.renameFileToTitle)
    }

    private fun messageEcritureIdentification(
        outcome: IdentifiedMetadataWriteOutcome,
        changes: String,
        coverNote: String
    ): String {
        val prefix = "Mis à jour dans KINTANA : $changes. "
        val message = when (outcome.tagResult) {
            AudioTagWriter.Result.SUCCESS -> "Les tags du fichier audio, dont le titre, ont été écrits et vérifiés."
            AudioTagWriter.Result.PERMISSION_REQUIRED -> "L’autorisation Android n’a pas été accordée ou la demande n’a pas pu être affichée; les tags et le nom du fichier n’ont pas été modifiés. Les métadonnées restent dans KINTANA."
            AudioTagWriter.Result.UNSUPPORTED_FORMAT -> "Ce format ne permet pas l’écriture des tags; les métadonnées restent dans KINTANA et le fichier est intact."
            AudioTagWriter.Result.SOURCE_UNAVAILABLE -> "Le fichier source est inaccessible; les métadonnées restent dans KINTANA."
            AudioTagWriter.Result.WRITE_FAILED -> "L’écriture ou sa vérification a échoué; les métadonnées restent dans KINTANA et le fichier original a été préservé."
        }
        val renameNote = if (outcome.tagResult == AudioTagWriter.Result.SUCCESS) {
            messageRenommageAudio(outcome.renameResult, outcome.renameRequested)
        } else if (outcome.renameRequested) " Le fichier physique n’a pas été renommé." else ""
        return prefix + message + renameNote + coverNote
    }

    private fun messageRenommageAudio(
        result: AudioFileRenamer.Result?,
        requested: Boolean
    ): String {
        if (!requested) return ""
        return when (result?.status) {
            AudioFileRenamer.Status.RENAMED -> " Le fichier a aussi été renommé en « ${result.displayName.orEmpty()} »." +
                if (result.matchingLyricsSidecar) " Le fichier de paroles local .lrc/.txt garde son ancien nom; renommez-le avec le même nom de base pour que KINTANA le retrouve." else ""
            AudioFileRenamer.Status.ALREADY_MATCHED -> " Le nom physique du fichier correspond déjà au titre."
            AudioFileRenamer.Status.PERMISSION_REQUIRED -> " Les tags ont été vérifiés, mais Android n’a pas autorisé le renommage du nom physique."
            AudioFileRenamer.Status.SOURCE_UNAVAILABLE -> " Les tags ont été écrits, mais le fichier source n’a pas pu être renommé."
            AudioFileRenamer.Status.INVALID_TITLE -> " Les tags ont été écrits, mais ce titre ne peut pas servir de nom de fichier."
            AudioFileRenamer.Status.NAME_CONFLICT -> " Les tags ont été écrits, mais un fichier portant ce nom existe déjà; l’ancien nom est conservé."
            AudioFileRenamer.Status.FAILED -> " Les tags ont été écrits, mais le renommage du fichier a échoué; l’ancien nom est conservé."
            null -> " Le nom physique du fichier n’a pas été modifié."
        }
    }

    private fun updateSongPathInMemory(songId: Long, newPath: String) {
        val transformer: (Song) -> Song = { if (it.id == songId) it.copy(path = newPath) else it }
        _songs.value = _songs.value.map(transformer)
        _queue.value = _queue.value.map(transformer)
        _songsPlaylistSelectionnee.value = _songsPlaylistSelectionnee.value.map(transformer)
        _currentSong.value = _currentSong.value?.let(transformer)
    }

    private suspend fun telechargerPochetteCatalogue(
        url: String
    ): CoverArtArchiveClient.DownloadedCover? = withContext(Dispatchers.IO) {
        val network = networkPolicy.activeValidatedNetwork() ?: return@withContext null
        var connection: java.net.HttpURLConnection? = null
        try {
            val opened = network.openConnection(java.net.URL(url)) as? java.net.HttpURLConnection
                ?: return@withContext null
            connection = opened
            connection.requestMethod = "GET"
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.instanceFollowRedirects = true
            if (connection.responseCode !in 200..299) return@withContext null
            val contentType = connection.contentType?.lowercase().orEmpty()
            val extension = when {
                contentType.contains("png") || url.lowercase().contains(".png") -> "png"
                contentType.contains("webp") || url.lowercase().contains(".webp") -> "webp"
                else -> "jpg"
            }
            val bytes = connection.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8_192)
                while (true) {
                    val read = input.read(buf)
                    if (read < 0) break
                    if (out.size() + read > 5 * 1024 * 1024) return@withContext null
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            }
            if (bytes.isEmpty()) null else CoverArtArchiveClient.DownloadedCover(bytes, extension)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private suspend fun enregistrerPochetteIdentifiee(
        songId: Long,
        cover: CoverArtArchiveClient.DownloadedCover
    ): String? = withContext(Dispatchers.IO) {
        val directory = File(getApplication<Application>().filesDir, "covers")
        if (!directory.exists() && !directory.mkdirs()) return@withContext null
        val temporary = File(directory, "$songId-${System.currentTimeMillis()}.tmp")
        val destination = File(directory, "$songId-${System.currentTimeMillis()}.${cover.extension}")
        try {
            temporary.outputStream().use { it.write(cover.bytes) }
            if (temporary.length() == 0L || !temporary.renameTo(destination)) {
                temporary.delete()
                null
            } else destination.absolutePath
        } catch (cancelled: CancellationException) {
            temporary.delete()
            throw cancelled
        } catch (_: Exception) {
            temporary.delete()
            null
        }
    }

    /* =========================================================================
     * CONNEXION AU LECTEUR AUDIO
     * ========================================================================= */

    private fun initialiserMediaController() {
        val application = getApplication<Application>()
        // Keep a MediaController connected so MediaSessionService registers the session and
        // manages the notification. App commands use the same service players on the main looper.
        val token = SessionToken(application, ComponentName(application, PlaybackService::class.java))
        val mediaControllerFuture = MediaController.Builder(application, token).buildAsync()
        controllerFuture = mediaControllerFuture
        serviceLie = application.bindService(
            Intent(application, PlaybackService::class.java).setAction(PlaybackService.LOCAL_BIND_ACTION),
            connexionService,
            Context.BIND_AUTO_CREATE
        )
    }

    private fun observerLecteur(lecteur: ExoPlayer) {
        lecteurObserve?.let { ancien ->
            listenerLecteur?.let(ancien::removeListener)
        }
        lecteurObserve = lecteur
        val listener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (controller !== lecteur) return
                val entrant = playbackService?.sparePlayer
                if (crossfadeTarget != null && entrant != null) {
                    if (!playWhenReady) entrant.pause()
                    else if (crossfadeReadyToCommit && lecteur.isPlaying) entrant.play()
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (controller !== lecteur) return
                val sourceTerminee = lecteur.playbackState == Player.STATE_ENDED && crossfadeReadyToCommit
                val entrant = playbackService?.sparePlayer
                if (!sourceTerminee && crossfadeTarget != null && entrant != null) {
                    if (isPlaying && crossfadeReadyToCommit) entrant.play() else entrant.pause()
                }
                _isPlaying.value = isPlaying || (sourceTerminee && entrant?.isPlaying == true)
                if (isPlaying) {
                    synchroniserEtatDepuisControleur()
                    demarrerPollingPosition()
                } else if (!sourceTerminee) arreterPollingPosition()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (controller !== lecteur || mediaItem?.mediaId != lecteur.currentMediaItem?.mediaId) return
                if (mediaItem != null && transitionGuard.currentMediaId != mediaItem.mediaId) {
                    annulerCrossfade()
                    transitionGuard.startOccurrence(mediaItem.mediaId)
                    crossfadeAttemptMediaId = null
                }
                synchroniserEtatDepuisControleur(mediaItem)
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (controller !== lecteur || reason != Player.DISCONTINUITY_REASON_SEEK) return
                val mediaId = newPosition.mediaItem?.mediaId ?: return
                if (mediaId != lecteur.currentMediaItem?.mediaId || mediaId != transitionGuard.currentMediaId) return
                // Seeks from a notification, headset or another controller must invalidate
                // the same reservation as a seek from the app's own controls.
                annulerCrossfade()
                nextSongJob?.cancel()
                crossfadeAttemptMediaId = null
                // Seeking after an accepted end begins another pass through this item.
                // The source player's current state is checked again for every end callback.
                transitionGuard.startOccurrence(mediaId)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (controller !== lecteur || playbackState != Player.STATE_ENDED ||
                    lecteur.playbackState != Player.STATE_ENDED || playbackService?.detachedQueueActive == true) return
                val mediaId = lecteur.currentMediaItem?.mediaId ?: return
                gererFinDeMorceau(lecteur, mediaId)
            }
        }
        listenerLecteur = listener
        lecteur.addListener(listener)
        if (lecteur.isPlaying) demarrerPollingPosition()
    }

    /* =========================================================================
     * BIBLIOTHÈQUE
     * ========================================================================= */

    /**
     * Au démarrage : affiche immédiatement la bibliothèque en cache (si elle existe),
     * puis rafraîchit en arrière-plan depuis MediaStore sans bloquer l'interface.
     */
    private fun chargerBibliothequeAuDemarrage() {
        viewModelScope.launch(Dispatchers.IO) {
            bibliothequeMutex.withLock {
                val debutMs = SystemClock.elapsedRealtime()
                val cache = runCatching { db.getLibraryCache() }.getOrNull()
                if (cache != null && (cache.songs.isNotEmpty() || cache.videos.isNotEmpty())) {
                    appliquerBibliothequeEnCache(cache)
                    if (BuildConfig.DEBUG) {
                        Log.d(
                            "KintanaScan",
                            "cache bibliothèque: ${cache.songs.size} morceaux, ${cache.videos.size} vidéos en ${SystemClock.elapsedRealtime() - debutMs} ms"
                        )
                    }
                }
                _bibliothequePrete.value = true
                rechargerBibliothequeInterne()
            }
            _bibliothequePrete.value = true
        }
    }

    private suspend fun appliquerBibliothequeEnCache(cache: KintanaDb.LibraryCache) {
        val chansonsTriees = sortSongs(cache.songs, preferences.musicSortOrder.value)
        val videosTriees = sortVideos(cache.videos, preferences.videoSortOrder.value)
        _songs.value = chansonsTriees
        _videos.value = videosTriees
        if (_recommandationsCommunaute.value.isEmpty()) {
            val cachedIds = preferences.getCommunityRecIdsCache()
            if (cachedIds.isNotEmpty()) {
                val byId = chansonsTriees.associateBy { it.id }
                val restored = cachedIds.mapNotNull(byId::get)
                if (restored.isNotEmpty()) _recommandationsCommunaute.value = restored
            }
        }
        restaurerFileDepuisPreferences(chansonsTriees)
        _customCategories.value = db.getCustomCategories()
        restaurerFileVideo(videosTriees)
        verifierExamenMensuel(chansonsTriees)
        withContext(Dispatchers.Main) {
            demanderControleFileUI()
            restaurerDernieresLectures(chansonsTriees)
        }
    }

    fun rechargerBibliotheque() {
        viewModelScope.launch(Dispatchers.IO) {
            bibliothequeMutex.withLock { rechargerBibliothequeInterne() }
        }
    }

    /**
     * Actualisation demandée par l'utilisateur (pull-to-refresh) : relit MediaStore,
     * détecte nouveautés/modifications/retraits, puis actualise les suggestions en
     * ligne si ce consentement distinct est actif. Une seule à la fois, avec plafond de temps.
     */
    fun actualiserBibliothequeManuellement() {
        if (_bibliothequeEnActualisation.value) return
        viewModelScope.launch(Dispatchers.Main) {
            val diff = withTimeoutOrNull(60_000L) {
                bibliothequeMutex.withLock { rechargerBibliothequeInterne(forceScan = true) }
            }
            if (decouverteEnLigneActif.value && onlineCatalog.hasAllowedNetwork()) {
                withTimeoutOrNull(90_000L) { actualiserSuggestionsEnLigneInterne() }
            } else if (decouverteEnLigneActif.value) {
                _uiMessages.tryEmit("Suggestions en ligne indisponibles : aucun réseau autorisé (bibliothèque locale actualisée).")
            }
            _uiMessages.tryEmit(diff?.summaryMessage() ?: "Actualisation interrompue; la bibliothèque actuelle est conservée.")
        }
    }

    private suspend fun rechargerBibliothequeInterne(forceScan: Boolean = false): LibraryDiff = withContext(Dispatchers.IO) {
        val debutMs = SystemClock.elapsedRealtime()
        _bibliothequeEnActualisation.value = true
        try {
            val empreinte = scanner.empreinteBibliotheque()
            val empreinteConnue = runCatching { db.getLibraryFingerprint() }.getOrNull()
            if (!forceScan && empreinte != null && empreinte == empreinteConnue &&
                (_songs.value.isNotEmpty() || _videos.value.isNotEmpty())
            ) {
                if (BuildConfig.DEBUG) {
                    Log.d("KintanaScan", "scan ignoré : bibliothèque MediaStore inchangée (cache à jour)")
                }
                rechargerPlaylistsInterne()
                rafraichirPlaylistSelectionnee()
                return@withContext LibraryDiff()
            }
            val anciennesSigs = _songs.value.associate { it.id to it.signature() }
            val anciensVideoIds = _videos.value.map { it.id }.toSet()
            val premiereCharge = anciennesSigs.isEmpty() && anciensVideoIds.isEmpty()
            val nouvellesChansons = scanner.scanSongs()
            val chansonsParId = nouvellesChansons.associateBy { it.id }
            val chansonEnCours = _currentSong.value?.let { chansonsParId[it.id] ?: it }
            val chansonsAvecLectureEnCours = if (
                chansonEnCours != null && nouvellesChansons.none { it.id == chansonEnCours.id }
            ) nouvellesChansons + chansonEnCours else nouvellesChansons
            val chansonsTriees = sortSongs(chansonsAvecLectureEnCours, preferences.musicSortOrder.value)
            _songs.value = chansonsTriees
            if (_recommandationsCommunaute.value.isEmpty()) {
                val cachedIds = preferences.getCommunityRecIdsCache()
                if (cachedIds.isNotEmpty()) {
                    val byId = chansonsTriees.associateBy { it.id }
                    val restored = cachedIds.mapNotNull(byId::get)
                    if (restored.isNotEmpty()) _recommandationsCommunaute.value = restored
                }
            }
            if (chansonEnCours != null && _currentSong.value?.id == chansonEnCours.id) {
                _currentSong.value = chansonEnCours
            }
            _queue.value = _queue.value.map { chansonsParId[it.id] ?: it }
            restaurerFileDepuisPreferences(chansonsTriees)
            _customCategories.value = db.getCustomCategories()
            val videosTriees = sortVideos(scanner.scanVideos(), preferences.videoSortOrder.value)
            _videos.value = videosTriees
            runCatching { db.replaceLibraryCache(chansonsTriees, videosTriees, empreinte) }
            if (BuildConfig.DEBUG) {
                Log.d(
                    "KintanaScan",
                    "rechargerBibliotheque: ${chansonsTriees.size} morceaux, ${videosTriees.size} vidéos en ${SystemClock.elapsedRealtime() - debutMs} ms"
                )
            }
            restaurerFileVideo(videosTriees)
            verifierExamenMensuel(chansonsTriees)
            withContext(Dispatchers.Main) {
                demanderControleFileUI()
                restaurerDernieresLectures(chansonsTriees)
            }
            rechargerPlaylistsInterne()
            rafraichirPlaylistSelectionnee()
            if (premiereCharge) {
                LibraryDiff()
            } else {
                val diff = LibraryDiff.compute(
                    oldSongs = anciennesSigs,
                    newSongs = chansonsTriees.associate { it.id to it.signature() },
                    oldVideos = anciensVideoIds,
                    newVideos = videosTriees.map { it.id }.toSet()
                )
                if (diff.newSongIds.isNotEmpty()) {
                    _nouveauxIds.value = _nouveauxIds.value + diff.newSongIds
                }
                diff
            }
        } finally {
            _bibliothequeEnActualisation.value = false
        }
    }

    private fun Song.signature() = SongSignature(title, artist, album, genre, durationMs, path)

    fun marquerNouvellesVues() {
        _nouveauxIds.value = emptySet()
    }

    fun setDecouverteEnLigneActif(actif: Boolean) {
        preferences.setDecouverteEnLigneActif(actif)
        if (!actif) {
            suggestionsEnLigneJob?.cancel()
            arreterExtrait()
        } else if (onlineCatalog.hasAllowedNetwork()) {
            viewModelScope.launch { actualiserSuggestionsEnLigneInterne() }
        }
    }

    /** Rafraîchit les suggestions en ligne : Groq web (si prêt) d'abord, catalogues ensuite. */
    fun actualiserSuggestionsEnLigne() {
        if (!decouverteEnLigneActif.value) return
        viewModelScope.launch {
            withTimeoutOrNull(90_000L) { actualiserSuggestionsEnLigneInterne() }
        }
    }

    private suspend fun actualiserSuggestionsEnLigneInterne() = withContext(Dispatchers.IO) {
        if (!decouverteEnLigneActif.value || !onlineCatalog.hasAllowedNetwork()) return@withContext
        _suggestionsEnLigneChargement.value = true
        try {
            val locales = _songs.value
            val localKeys = locales.map { "${OnlineSuggestion.normalize(it.title)}|${OnlineSuggestion.normalize(it.artist)}" }.toSet()
            val profil = profilDecouverte(locales)
            val trouvees = mutableListOf<OnlineSuggestion>()

            val groqPret = groqKeyConfigured.value || (groqProxyConfigured && _groqAccountSignedIn.value)
            if (groqPret && profil.isNotBlank()) {
                val cle = if (groqKeyConfigured.value) withContext(Dispatchers.IO) { groqVault.read() } else null
                val idees = runCatching { groqWeb.suggestDiscovery(profil, cle) }.getOrDefault(emptyList())
                for ((titre, artiste) in idees) {
                    currentCoroutineContext().ensureActive()
                    onlineCatalog.lookupExact(titre, artiste)?.let {
                        trouvees += it.copy(reason = "Recherche web Groq")
                    }
                }
            }
            if (trouvees.isEmpty()) {
                for (artiste in artistesPreferes(locales)) {
                    currentCoroutineContext().ensureActive()
                    trouvees += onlineCatalog.searchByTerm(artiste, limit = 6)
                        .map { it.copy(reason = "Parce que vous écoutez $artiste") }
                }
                for (genre in genresPreferes(locales)) {
                    currentCoroutineContext().ensureActive()
                    trouvees += onlineCatalog.searchByTerm(genre, limit = 5)
                        .map { it.copy(reason = "Dans le genre $genre") }
                }
            }
            // Extrait disponible d'abord, puis déduplication stricte avec le local.
            // Une fois placées sur l'accueil, les découvertes ne sont jamais vidées si le réseau échoue.
            val triees = trouvees.sortedByDescending { it.previewUrl != null }
            val filtrees = OnlineSuggestionFilter.filter(triees, localKeys, limit = 12)
            if (filtrees.isNotEmpty()) {
                _suggestionsEnLigne.value = filtrees
                preferences.saveOnlineSuggestionsCache(
                    OnlineSuggestionFilter.encodeJson(filtrees),
                    currentDayKey()
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Hors ligne / catalogue inaccessible : les suggestions existantes sont conservées.
        } finally {
            _suggestionsEnLigneChargement.value = false
        }
    }

    private fun artistesPreferes(songs: List<Song>): List<String> = songs
        .filter { it.rating >= 4.0f }
        .groupingBy { it.artist.trim() }
        .eachCount()
        .entries
        .filter { it.key.isNotBlank() && !it.key.equals("Artiste inconnu", ignoreCase = true) }
        .sortedByDescending { it.value }
        .take(4)
        .map { it.key }

    private fun genresPreferes(songs: List<Song>): List<String> = songs
        .filter { it.rating >= 4.0f }
        .groupingBy { it.genre.trim() }
        .eachCount()
        .entries
        .filter { it.key.isNotBlank() && !it.key.equals("Genre inconnu", ignoreCase = true) }
        .sortedByDescending { it.value }
        .take(3)
        .map { it.key }

    private fun profilDecouverte(songs: List<Song>): String {
        val artistes = artistesPreferes(songs)
        val genres = genresPreferes(songs)
        val recents = songs.filter { it.playCount > 0 }
            .sortedByDescending { it.lastPlayed }.take(5)
            .map { "${it.artist} — ${it.title}" }
        return listOfNotNull(
            artistes.takeIf { it.isNotEmpty() }?.let { "Artistes préférés : ${it.joinToString(", ")}" },
            genres.takeIf { it.isNotEmpty() }?.let { "Genres préférés : ${it.joinToString(", ")}" },
            recents.takeIf { it.isNotEmpty() }?.let { "Écoutés récemment : ${it.joinToString("; ")}" }
        ).joinToString(". ")
    }

    /** Lecture/pause d'un extrait en ligne de 30 s, sans toucher à la file ni aux statistiques locales. */
    fun toggleExtrait(suggestion: OnlineSuggestion) {
        val url = suggestion.previewUrl
        if (url.isNullOrBlank()) {
            _uiMessages.tryEmit("Aucun extrait n’est disponible pour « ${suggestion.title} » dans ce catalogue.")
            return
        }
        val cle = suggestion.dedupKey
        val joueur = previewPlayer ?: ExoPlayer.Builder(getApplication<Application>()).build().also { player ->
            previewPlayer = player
            player.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_ENDED) {
                        _extraitEnLecture.value = false
                        _extraitEnCoursKey.value = null
                    }
                }
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (_extraitEnCoursKey.value != null) _extraitEnLecture.value = isPlaying
                }
            })
        }
        if (_extraitEnCoursKey.value == cle) {
            if (joueur.isPlaying) joueur.pause() else joueur.play()
            _extraitEnLecture.value = joueur.isPlaying
            return
        }
        // L'extrait met la lecture locale en pause ; il ne la relance jamais tout seul.
        controller?.pause()
        _isPlaying.value = false
        _videoPlayer.value?.pause()
        joueur.setMediaItem(MediaItem.fromUri(Uri.parse(url)))
        joueur.prepare()
        joueur.play()
        _extraitEnCoursKey.value = cle
        _extraitEnLecture.value = true
    }

    fun arreterExtrait() {
        previewPlayer?.stop()
        _extraitEnCoursKey.value = null
        _extraitEnLecture.value = false
    }

    private fun restaurerDernieresLectures(chansons: List<Song>) {
        if (_currentSong.value == null && controller?.currentMediaItem == null) {
            val snapshot = preferences.getAudioResumeSnapshot()
            val song = snapshot?.let { saved -> chansons.firstOrNull { it.id == saved.mediaId } }
            if (song != null) {
                val queueIndex = _queue.value.indexOfFirst { it.id == song.id }
                if (queueIndex >= 0) _queueIndex.value = queueIndex
                lecteurMorceau(song, snapshot.positionMs.coerceAtMost(song.durationMs.coerceAtLeast(0L)), startPlayback = false)
            }
        }
    }

    private fun verifierExamenMensuel(allSongs: List<Song>) {
        _examenMensuelActif.value = allSongs.any { it.isHalfStarReviewDue(System.currentTimeMillis()) }
    }

    /* =========================================================================
     * LECTURE AUDIO
     * ========================================================================= */

    fun playSong(song: Song) {
        val index = _songs.value.indexOfFirst { it.id == song.id }
        if (index >= 0) {
            playSongs(_songs.value, index, "Bibliothèque")
        } else {
            playSongs(listOf(song), 0, "Morceau")
        }
    }

    fun playSongs(listeSource: List<Song>, indexDepart: Int, libelle: String) {
        val liste = listeSource.distinctBy { it.id }
        if (liste.isEmpty()) return

        val depart = indexDepart.coerceIn(0, liste.lastIndex)
        val ordonnee = if (_modeLecture.value == ModeLecture.ALEATOIRE) {
            val choisie = liste[depart]
            listOf(choisie) + liste.filterNot { it.id == choisie.id }.shuffled()
        } else liste
        val departAjuste = if (_modeLecture.value == ModeLecture.ALEATOIRE) 0 else depart
        // En boucle, le cycle commence à la chanson choisie : les précédentes sont hors cycle.
        val boucle = _modeRepetition.value == ModeRepetition.REPETER_FILE
        val fileFinale = if (boucle) ordonnee.drop(departAjuste) else ordonnee
        val indexFinal = if (boucle) 0 else departAjuste

        invaliderReservationFile()
        _manualQueueActive.value = false
        _queue.value = fileFinale
        _queueIndex.value = indexFinal
        _queueLabel.value = libelle
        _playedIdsInCycle.value = when {
            boucle || _modeLecture.value == ModeLecture.SELON_MES_NOTES ->
                setOf(fileFinale[indexFinal].id)
            else -> fileFinale.take(indexFinal + 1).map { it.id }.toSet()
        }
        demanderControleFileUI()
        lecteurMorceau(fileFinale[indexFinal])
    }

    private fun demanderControleFileUI() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            viewModelScope.launch(Dispatchers.Main.immediate) { demanderControleFileUI() }
            return
        }
        queueControlHandoff.requestUiOwnership {
            playbackService?.returnQueueControlToUi()
        }
        playbackService?.let(::brancherCommandesNotification)
    }

    fun playRandomPlaylist(playlist: Playlist) {
        viewModelScope.launch(Dispatchers.IO) {
            val songsById = _songs.value.associateBy { it.id }
            val songs = db.getChansonsPlaylist(playlist.id).mapNotNull(songsById::get)
            if (songs.isEmpty()) {
                withContext(Dispatchers.Main) {
                    _uiMessages.tryEmit("Aucun morceau disponible dans cette playlist.")
                }
                return@launch
            }
            val index = songs.indices.random()
            withContext(Dispatchers.Main) {
                playSongs(songs, index, playlist.name)
            }
        }
    }

    private fun synchroniserEtatDepuisControleur(
        mediaItem: MediaItem? = controller?.currentMediaItem,
        ajouterPisteAbsenteALaFile: Boolean = true
    ) {
        val ctrl = controller ?: return
        val item = mediaItem ?: return
        if (item.mediaId != ctrl.currentMediaItem?.mediaId) return
        val id = item.mediaId.substringBefore(':').toLongOrNull() ?: return
        val chanson = _songs.value.firstOrNull { it.id == id }
            ?: _currentSong.value?.takeIf { it.id == id }
            ?: item.localConfiguration?.uri?.let { uri ->
                val metadata = item.mediaMetadata
                Song(
                    id = id,
                    title = metadata.title?.toString()?.takeIf { it.isNotBlank() } ?: "Lecture en cours",
                    artist = metadata.artist?.toString()?.takeIf { it.isNotBlank() } ?: "Artiste inconnu",
                    album = metadata.albumTitle?.toString()?.takeIf { it.isNotBlank() } ?: "Album inconnu",
                    durationMs = ctrl.duration.takeIf { it > 0 } ?: 0L,
                    contentUri = uri,
                    albumArtUri = metadata.artworkUri
                )
            } ?: return

        val ancienId = _currentSong.value?.id
        _currentSong.value = chanson
        if (_songs.value.none { it.id == chanson.id }) {
            _songs.value = _songs.value + chanson
        }
        if (queueRestored) {
            val indexDansFile = _queue.value.indexOfLast { it.id == chanson.id }
            if (indexDansFile < 0) {
                if (ajouterPisteAbsenteALaFile) {
                    val insertion = (_queueIndex.value + 1).coerceIn(0, _queue.value.size)
                    _queue.value = _queue.value.toMutableList().apply { add(insertion, chanson) }
                    _queueIndex.value = insertion
                    if (_queueLabel.value.isBlank()) _queueLabel.value = "En cours"
                }
            } else {
                _queueIndex.value = indexDansFile
            }
        }
        marquerDansCycle(chanson)
        _durationMs.value = ctrl.duration.takeIf { it > 0 } ?: chanson.durationMs
        _currentPositionMs.value = ctrl.currentPosition.coerceAtLeast(0)
        _isPlaying.value = ctrl.isPlaying

        if (ancienId != chanson.id) {
            ecoute50Comptabilisee = false
            chansonFinaliseeId = null
            chargerParoles(chanson)
        }
    }

    private fun lecteurMorceau(song: Song, startPositionMs: Long = 0L, startPlayback: Boolean = true) {
        val ancienne = _currentSong.value
        annulerCrossfade()
        nextSongJob?.cancel()
        crossfadeAttemptMediaId = null
        if (ancienne != null && ancienne.id != song.id) {
            saveAudioResume(ancienne.id, controller?.currentPosition ?: _currentPositionMs.value)
            finaliserChanson(ancienne)
        }
        sauvegarderPositionVideo()

        _currentSong.value = song
        marquerDansCycle(song)
        ecoute50Comptabilisee = false
        chansonFinaliseeId = null
        _isPlaying.value = startPlayback
        _durationMs.value = song.durationMs
        _currentPositionMs.value = startPositionMs.coerceAtLeast(0)
        saveAudioResume(song.id, startPositionMs)
        chargerParoles(song)

        if (startPlayback && _isVideoPlaying.value) _videoPlayer.value?.pause()

        val ctrl = controller
        if (ctrl == null) {
            morceauEnAttente = song
            positionAudioEnAttenteMs = startPositionMs.coerceAtLeast(0)
            lectureAudioEnAttente = startPlayback
            return
        }

        ctrl.volume = 1f
        val item = mediaItemPour(song)
        transitionGuard.startOccurrence(item.mediaId)
        ctrl.setMediaItem(item, startPositionMs.coerceAtLeast(0))
        ctrl.prepare()
        if (startPlayback) {
            ctrl.play()
            demarrerPollingPosition()
        } else {
            ctrl.pause()
            arreterPollingPosition()
        }
    }

    private fun mediaItemPour(song: Song): MediaItem {
        val display = song.displayMetadata()
        val defaultArtworkUri = Uri.parse(
            "android.resource://${getApplication<Application>().packageName}/drawable/ic_notification_default_disc"
        )
        return MediaItem.Builder()
            .setMediaId("${song.id}:${UUID.randomUUID()}")
            .setUri(song.contentUri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(display.title)
                    .setArtist(display.artist)
                    .setAlbumTitle(display.album)
                    .setArtworkUri(song.albumArtUri ?: defaultArtworkUri)
                    .build()
            )
            .build()
    }

    fun togglePlayPause() {
        val ctrl = controller ?: return
        if (ctrl.playbackState == Player.STATE_ENDED) {
            _currentSong.value?.let { lecteurMorceau(it) }
            return
        }
        if (ctrl.playWhenReady) ctrl.pause() else ctrl.play()
        _isPlaying.value = ctrl.playWhenReady
    }

    fun demarrerMinuteurSommeil(minutes: Int) {
        annulerMinuteurSommeil()
        val dureeSecondes = minutes.coerceIn(1, 180) * 60
        _sleepTimerRemainingSeconds.value = dureeSecondes
        sleepTimerJob = viewModelScope.launch {
            for (remaining in dureeSecondes downTo 1) {
                delay(1_000L)
                _sleepTimerRemainingSeconds.value = remaining - 1
            }
            annulerCrossfade()
            savePlaybackProgress()
            controller?.pause()
            playbackService?.sparePlayer?.pause()
            _videoPlayer.value?.pause()
            _isPlaying.value = false
            arreterPollingPosition()
            _sleepTimerRemainingSeconds.value = null
            sleepTimerJob = null
            _uiMessages.tryEmit("Minuteur terminé : la lecture est en pause.")
        }
    }

    fun annulerMinuteurSommeil() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _sleepTimerRemainingSeconds.value = null
    }

    fun seekTo(positionMs: Long) {
        playbackService?.takeIf { it.detachedQueueActive }?.let { service ->
            service.seekWhileDetached(positionMs)
            return
        }
        annulerCrossfade()
        crossfadeAttemptMediaId = null
        nextSongJob?.cancel()
        val ctrl = controller
        val song = _currentSong.value
        if (ctrl != null && song != null && ctrl.playbackState == Player.STATE_ENDED) {
            val playWhenReady = ctrl.playWhenReady
            val item = mediaItemPour(song)
            transitionGuard.startOccurrence(item.mediaId)
            ecoute50Comptabilisee = false
            chansonFinaliseeId = null
            ctrl.setMediaItem(item, positionMs.coerceAtLeast(0L))
            ctrl.prepare()
            if (playWhenReady) ctrl.play() else ctrl.pause()
        } else {
            ctrl?.seekTo(positionMs)
        }
        _currentPositionMs.value = positionMs
    }

    fun jouerSuivante(auto: Boolean = false) {
        playbackService?.takeIf { it.detachedQueueActive }?.let { service ->
            service.nextWhileDetached()
            return
        }
        annulerCrossfade()
        nextSongJob?.cancel()
        crossfadeAttemptMediaId = null
        val courante = _currentSong.value ?: return
        val file = _queue.value
        val index = _queueIndex.value
        if (_manualQueueActive.value) {
            val prochainIndex = QueuePlayback.nextIndex(
                file.size,
                index,
                repeatQueue = false,
                manualQueue = true
            )
            if (prochainIndex != null) {
                _queueIndex.value = prochainIndex
                lecteurMorceau(file[prochainIndex])
            } else if (auto) {
                _isPlaying.value = false
            }
            return
        }

        if (auto && _modeRepetition.value == ModeRepetition.REPETER_MORCEAU) {
            lecteurMorceau(courante)
            return
        }

        val repeterFile = _modeRepetition.value == ModeRepetition.REPETER_FILE

        if (repeterFile) {
            val prochainIndex = QueuePlayback.nextIndex(file.size, index, repeatQueue = true) ?: return
            if (prochainIndex == 0 && index != 0) _playedIdsInCycle.value = emptySet()
            _queueIndex.value = prochainIndex
            lecteurMorceau(file[prochainIndex])
            return
        }

        when (_modeLecture.value) {
            ModeLecture.DANS_LORDRE -> {
                val prochainIndex = QueuePlayback.nextIndex(file.size, index, repeatQueue = false)
                if (prochainIndex != null) {
                    _queueIndex.value = prochainIndex
                    lecteurMorceau(file[prochainIndex])
                } else if (auto) _isPlaying.value = false
            }

            ModeLecture.ALEATOIRE -> {
                val prochainIndex = QueuePlayback.nextIndex(file.size, index, repeatQueue = false)
                if (prochainIndex != null) {
                    _queueIndex.value = prochainIndex
                    lecteurMorceau(file[prochainIndex])
                } else if (auto) _isPlaying.value = false
            }

            ModeLecture.SELON_MES_NOTES -> {
                val pool = file.ifEmpty { _songs.value }.distinctBy { it.id }
                if (pool.isEmpty()) return
                val played = _playedIdsInCycle.value + courante.id
                val unplayed = QueuePlayback.remainingUnplayed(pool, played)
                if (unplayed.isEmpty()) {
                    // Toutes les chansons de la liste ont été lues sans boucle : on arrête.
                    _playedIdsInCycle.value = played
                    if (auto) _isPlaying.value = false
                    return
                }
                val modeDemande = _modeLecture.value
                val occurrence = transitionGuard.currentMediaId
                val revision = revisionFile
                nextSongJob?.cancel()
                nextSongJob = viewModelScope.launch {
                    val suivante = withContext(Dispatchers.IO) {
                        orchestrateur.choisirSuivante(
                            mode = modeDemande,
                            bibliotheque = unplayed,
                            chansonCourante = courante,
                            fileEnCours = file,
                            k = preferences.ponderationNotes.value.toDouble(),
                            antiRepetition = preferences.antiRepetition.value,
                            decouvertePrioritaire = preferences.decouvertePrioritaire.value
                        )
                    }
                    if (suivante == null || _currentSong.value?.id != courante.id ||
                        transitionGuard.currentMediaId != occurrence || revisionFile != revision ||
                        _modeLecture.value != modeDemande
                    ) return@launch

                    val etat = QueuePlayback.placeNext(
                        QueuePlaybackState(_queue.value, _queueIndex.value),
                        suivante,
                        courante.id
                    )
                    _queue.value = etat.songs
                    _queueIndex.value = etat.currentIndex
                    _playedIdsInCycle.value = played + suivante.id
                    lecteurMorceau(suivante)
                }
            }
        }
    }

    fun jouerPrecedente() {
        playbackService?.takeIf { it.detachedQueueActive }?.let { service ->
            service.previousWhileDetached()
            return
        }
        annulerCrossfade()
        nextSongJob?.cancel()
        crossfadeAttemptMediaId = null
        if (_currentPositionMs.value > 3_000) {
            seekTo(0)
            return
        }

        val file = _queue.value
        val index = _queueIndex.value
        when {
            index > 0 && index <= file.lastIndex -> {
                _queueIndex.value = index - 1
                lecteurMorceau(file[index - 1])
            }
            _modeRepetition.value == ModeRepetition.REPETER_FILE && file.isNotEmpty() -> {
                _queueIndex.value = file.lastIndex
                lecteurMorceau(file.last())
            }
            else -> seekTo(0)
        }
    }

    private fun gererFinDeMorceau(lecteur: ExoPlayer, mediaId: String) {
        if (controller !== lecteur || lecteur.currentMediaItem?.mediaId != mediaId ||
            transitionGuard.currentMediaId != mediaId || lecteur.playbackState != Player.STATE_ENDED) return
        val ticket = crossfadeTicket
        if (crossfadeReadyToCommit && ticket != null && basculerVersMorceauFondu(ticket)) return
        // One accepted end event per occurrence, including successive plays of the same song.
        if (!transitionGuard.claimEnd(mediaId)) return
        val courante = _currentSong.value ?: return
        finaliserChanson(courante)
        annulerCrossfade()
        jouerSuivante(auto = true)
    }

    private fun finaliserChanson(song: Song) {
        if (chansonFinaliseeId == song.id) return
        chansonFinaliseeId = song.id
        viewModelScope.launch(Dispatchers.IO) {
            orchestrateur.finaliserMorceau(song)
        }
    }

    /**
     * [ratingTimestampMs] permet d'annuler une modification en restaurant l'horodatage d'origine
     * (utile pour l'examen mensuel des 0,5★) ; null date la modification à maintenant.
     */
    fun setRating(songId: Long, rating: Float, ratingTimestampMs: Long? = null) {
        invaliderLectureNoteEnCours(songId)
        val now = System.currentTimeMillis()
        val timestampMs = when {
            // Une suppression est horodatée pour être propagée sans faire revenir la note.
            rating <= 0f -> now
            ratingTimestampMs != null -> ratingTimestampMs
            else -> now
        }
        viewModelScope.launch(Dispatchers.IO) {
            db.setRating(songId, rating, timestampMs)
            // Mise à jour immédiate de l'interface, sans attendre le réseau.
            withContext(Dispatchers.Main) { appliquerNoteEnMemoire(songId, rating, timestampMs) }
            // Synchro immédiate de la note si le cloud est activé (échec silencieux : la synchro complète rattrapera).
            val uid = cloudUid
            if (uid != null && preferences.cloudSyncActif.value && networkPolicy.hasAllowedNetwork()) {
                val song = _songs.value.firstOrNull { it.id == songId }
                if (song != null) {
                    runCatching {
                        withTimeoutOrNull(20_000L) {
                            firestoreSync.pushRating(uid, song, rating, timestampMs, preferences.partageCommunauteActif.value)
                        }
                    }
                }
            }
        }
    }

    fun onAudioSongDeletionConfirmed(songId: Long) {
        invaliderLectureNoteEnCours(songId)
        viewModelScope.launch(Dispatchers.IO) {
            db.setRating(songId, 0f)
            withContext(Dispatchers.Main) {
                retirerDeLaFile(songId)
                appliquerNoteEnMemoire(songId, 0f, 0L)
            }
            rechargerBibliotheque()
        }
    }

    fun setModeLecture(mode: ModeLecture) {
        modeLectureChoisiAvantConnexion = true
        if (_modeLecture.value != mode) {
            invaliderReservationFile()
            if (mode == ModeLecture.ALEATOIRE && !_manualQueueActive.value && _queue.value.isNotEmpty()) {
                val index = _queueIndex.value
                if (index in _queue.value.indices && index < _queue.value.lastIndex) {
                    val file = _queue.value
                    _queue.value = file.take(index + 1) + file.drop(index + 1).shuffled()
                }
            }
        }
        _modeLecture.value = mode
    }

    fun setModeRepetition(mode: ModeRepetition) {
        repetitionChoisieAvantConnexion = true
        val ancien = _modeRepetition.value
        if (ancien != mode) {
            invaliderReservationFile()
            val index = _queueIndex.value
            when (mode) {
                ModeRepetition.REPETER_FILE -> {
                    // La chanson en cours devient la première du cycle bouclé ;
                    // les précédentes sortent du cycle (elles restent jouables via Précédent en boucle).
                    if (index in _queue.value.indices && index > 0) {
                        _queue.value = _queue.value.drop(index)
                        _queueIndex.value = 0
                    }
                    _currentSong.value?.let { _playedIdsInCycle.value = setOf(it.id) }
                }
                ModeRepetition.DESACTIVEE -> {
                    if (ancien == ModeRepetition.REPETER_FILE && index > 0) {
                        // En quittant la boucle, les chansons du cycle déjà jouées sont consommées.
                        _playedIdsInCycle.value = _playedIdsInCycle.value +
                            _queue.value.take(index).map { it.id }
                    }
                }
                ModeRepetition.REPETER_MORCEAU -> Unit // Rien n'est consommé tant que cette chanson boucle.
            }
        }
        _modeRepetition.value = mode
    }

    fun cyclerModeRepetition() {
        setModeRepetition(_modeRepetition.value.suivant())
    }

    fun setPlaybackCycleMode(mode: PlaybackCycleMode) {
        setModeRepetition(mode.repetition)
        setModeLecture(mode.lecture)
    }

    /* =========================================================================
     * FILE D'ATTENTE
     * ========================================================================= */

    fun ajouterFileAttente(song: Song) {
        val courante = _currentSong.value
        if (courante?.id == song.id) return
        val file = _queue.value
        if (_manualQueueActive.value && file.any { it.id == song.id }) return

        val lecteurTermine = controller?.playbackState == Player.STATE_ENDED
        if (courante == null || lecteurTermine) {
            invaliderReservationFile()
            _manualQueueActive.value = true
            _queue.value = listOf(song)
            _queueIndex.value = 0
            _queueLabel.value = "File personnalisée"
            lecteurMorceau(song)
            return
        }

        val etat = QueuePlayback.addManually(
            state = QueuePlaybackState(file, _queueIndex.value),
            currentSong = courante,
            song = song,
            manualQueueActive = _manualQueueActive.value
        )
        invaliderReservationFile()
        _manualQueueActive.value = true
        _queue.value = etat.songs
        _queueIndex.value = etat.currentIndex
        _queueLabel.value = "File personnalisée"
    }

    fun lireEnsuite(song: Song) {
        if (_currentSong.value?.id == song.id) return
        val file = _queue.value.toMutableList()
        val existant = file.indexOfFirst { it.id == song.id }
        invaliderReservationFile()
        if (existant >= 0) file.removeAt(existant)
        if (_currentSong.value == null) {
            file.add(0, song)
            _queue.value = file
            _queueIndex.value = 0
            _queueLabel.value = "File d'attente"
            lecteurMorceau(song)
            return
        }
        if (existant >= 0 && existant < _queueIndex.value) _queueIndex.value--
        val insertion = (_queueIndex.value + 1).coerceIn(0, file.size)
        file.add(insertion, song)
        _queue.value = file
    }

    fun retirerDeLaFile(songId: Long): Boolean {
        val index = _queue.value.indexOfFirst { it.id == songId }
        if (index < 0 || songId == _currentSong.value?.id) return false
        val etat = QueuePlayback.remove(QueuePlaybackState(_queue.value, _queueIndex.value), index)
            ?: return false
        invaliderReservationFile()
        _queue.value = etat.songs
        _queueIndex.value = etat.currentIndex
        return true
    }

    fun restaurerDansLaFile(song: Song, index: Int) {
        val etat = QueuePlayback.restore(QueuePlaybackState(_queue.value, _queueIndex.value), song, index)
        if (etat.songs != _queue.value) invaliderReservationFile()
        _queue.value = etat.songs
        _queueIndex.value = etat.currentIndex
    }

    fun deplacerDansLaFile(from: Int, to: Int) {
        val etat = QueuePlayback.move(QueuePlaybackState(_queue.value, _queueIndex.value), from, to)
        if (etat.songs != _queue.value) invaliderReservationFile()
        _queue.value = etat.songs
        _queueIndex.value = etat.currentIndex
    }

    fun viderFile() {
        invaliderReservationFile()
        val courante = _currentSong.value
        if (courante == null) {
            _queue.value = emptyList()
            _queueIndex.value = -1
            _manualQueueActive.value = false
            _playedIdsInCycle.value = emptySet()
        } else {
            _queue.value = listOf(courante)
            _queueIndex.value = 0
            _playedIdsInCycle.value = setOf(courante.id)
        }
    }

    fun jouerDepuisFile(index: Int) {
        val file = _queue.value
        if (index !in file.indices) return
        _queueIndex.value = index
        _playedIdsInCycle.value = _playedIdsInCycle.value + file[index].id
        lecteurMorceau(file[index])
    }

    /* =========================================================================
     * PLAYLISTS
     * ========================================================================= */

    private suspend fun rechargerPlaylistsInterne() {
        _playlists.value = db.getPlaylistsAvecCompte()
        val selection = _playlistSelectionnee.value ?: return
        val miseAJour = _playlists.value.firstOrNull { it.id == selection.id }
        _playlistSelectionnee.value = miseAJour
        if (miseAJour == null) {
            _songsPlaylistSelectionnee.value = emptyList()
        } else {
            rafraichirPlaylistSelectionnee()
        }
    }

    fun rechargerPlaylists() {
        viewModelScope.launch(Dispatchers.IO) { rechargerPlaylistsInterne() }
    }

    fun creerPlaylist(nom: String) {
        val propre = nom.trim()
        if (propre.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            db.creerPlaylist(propre)
            rechargerPlaylistsInterne()
        }
    }

    fun creerCategoriePersonnalisee(nom: String) {
        val propre = nom.trim()
        if (propre.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val nouvelle = db.creerCategoriePersonnalisee(propre)
            val categories = db.getCustomCategories()
            withContext(Dispatchers.Main) {
                _customCategories.value = categories
                if (nouvelle == null) {
                    _uiMessages.tryEmit("Cette catégorie existe déjà ou son nom est invalide.")
                } else {
                    _uiMessages.tryEmit("Catégorie « ${nouvelle.name} » créée sur cet appareil.")
                }
            }
        }
    }

    fun creerPlaylistEtAjouter(nom: String, song: Song) {
        val propre = nom.trim()
        if (propre.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val id = db.creerPlaylist(propre)
            db.ajouterChansonPlaylist(id, song.id)
            rechargerPlaylistsInterne()
        }
    }

    fun renommerPlaylist(playlistId: Long, nouveauNom: String) {
        val propre = nouveauNom.trim()
        if (propre.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            db.renommerPlaylist(playlistId, propre)
            rechargerPlaylistsInterne()
        }
    }

    fun supprimerPlaylist(playlistId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            db.supprimerPlaylist(playlistId)
            if (_playlistSelectionnee.value?.id == playlistId) {
                _playlistSelectionnee.value = null
                _songsPlaylistSelectionnee.value = emptyList()
            }
            rechargerPlaylistsInterne()
        }
    }

    fun ouvrirPlaylist(playlist: Playlist) {
        _playlistSelectionnee.value = playlist
        _songsPlaylistSelectionnee.value = emptyList()
        viewModelScope.launch(Dispatchers.IO) { rafraichirPlaylistSelectionnee() }
    }

    fun fermerPlaylist() {
        _playlistSelectionnee.value = null
        _songsPlaylistSelectionnee.value = emptyList()
    }

    private suspend fun rafraichirPlaylistSelectionnee() {
        val playlist = _playlistSelectionnee.value ?: return
        val ids = db.getChansonsPlaylist(playlist.id)
        val parId = _songs.value.associateBy { it.id }
        _songsPlaylistSelectionnee.value = ids.mapNotNull { parId[it] }
        val compte = _playlists.value.firstOrNull { it.id == playlist.id }
        if (compte != null) _playlistSelectionnee.value = compte
    }

    fun ajouterSongPlaylist(playlistId: Long, song: Song) {
        viewModelScope.launch(Dispatchers.IO) {
            db.ajouterChansonPlaylist(playlistId, song.id)
            rechargerPlaylistsInterne()
        }
    }

    fun retirerSongPlaylist(playlistId: Long, songId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            db.retirerChansonPlaylist(playlistId, songId)
            rechargerPlaylistsInterne()
        }
    }

    /* =========================================================================
     * MÉTADONNÉES ET PAROLES
     * ========================================================================= */

    fun modifierMetadonnees(
        songId: Long,
        titre: String,
        artiste: String,
        album: String,
        genre: String,
        artworkUri: Uri? = null,
        allowMediaStoreWrite: Boolean = false,
        writeAudioTags: Boolean = true,
        onLocalSave: (() -> Unit)? = null,
        renameFileToTitle: Boolean = false,
        releaseType: ReleaseType? = null,
        releaseTypeModifie: Boolean = false
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val ancienneSurcharge = db.getAllMetadataOverrides()[songId]
            // Normalisation : une seule écriture par genre et par artiste dans toute la bibliothèque.
            val artisteNormalise = MetadataNormalization.normalizeArtist(artiste, _songs.value.map { it.artist })
            val genreNormalise = MetadataNormalization.normalizeGenre(genre, _songs.value.map { it.genre })
            val typeSortieEffectif = if (releaseTypeModifie) releaseType else ancienneSurcharge?.releaseType
            val nouveauCheminPochette = artworkUri?.let { copierPochettePrivee(songId, it) }
            val cheminPochette = nouveauCheminPochette ?: ancienneSurcharge?.coverPath
            db.setMetadataOverride(
                songId = songId,
                title = titre.trim().takeIf { it.isNotEmpty() },
                artist = artisteNormalise.takeIf { it.isNotEmpty() },
                album = album.trim().takeIf { it.isNotEmpty() },
                genre = genreNormalise.takeIf { it.isNotEmpty() },
                coverPath = cheminPochette,
                releaseType = typeSortieEffectif
            )
            val chansonSource = (_songs.value + _queue.value + listOfNotNull(_currentSong.value))
                .firstOrNull { it.id == songId }
            val titreEffectif = titre.trim().ifBlank { chansonSource?.title.orEmpty() }
            val artisteEffectif = artisteNormalise.ifBlank { chansonSource?.artist.orEmpty() }
            val albumEffectif = album.trim().ifBlank { chansonSource?.album.orEmpty() }
            val genreEffectif = genreNormalise.ifBlank { chansonSource?.genre.orEmpty() }
            val fichierSource = chansonSource?.path?.let(::File)
            val titrePhysiqueChange = renameFileToTitle ||
                (chansonSource != null && titre.trim().isNotEmpty() && titre.trim() != chansonSource.title.trim())
            val transformer: (Song) -> Song = {
                if (it.id == songId) {
                    it.copy(
                        title = titre.trim().ifEmpty { it.title },
                        artist = artisteNormalise.ifEmpty { it.artist },
                        titleManuallyEdited = titre.trim().isNotEmpty() || it.titleManuallyEdited,
                        artistManuallyEdited = artisteNormalise.isNotEmpty() || it.artistManuallyEdited,
                        album = album.trim().ifEmpty { it.album },
                        genre = genreNormalise.ifEmpty { it.genre },
                        releaseType = typeSortieEffectif,
                        coverPath = cheminPochette,
                        albumArtUri = cheminPochette?.let { chemin -> Uri.fromFile(File(chemin)) } ?: it.albumArtUri
                    )
                } else it
            }
            withContext(Dispatchers.Main) {
                _songs.value = _songs.value.map(transformer)
                _queue.value = _queue.value.map(transformer)
                _songsPlaylistSelectionnee.value = _songsPlaylistSelectionnee.value.map(transformer)
                _currentSong.value = _currentSong.value?.let(transformer)
                onLocalSave?.invoke()
            }

            val resultatEcriture = if (writeAudioTags) {
                AudioTagWriter.writeSafely(
                    context = getApplication<Application>(),
                    source = fichierSource,
                    contentUri = chansonSource?.contentUri,
                    allowMediaStoreWrite = allowMediaStoreWrite,
                    title = titreEffectif,
                    artist = artisteEffectif,
                    album = albumEffectif,
                    genre = genreEffectif,
                    artwork = cheminPochette?.let(::File)
                )
            } else null
            val resultatRenommage = if (resultatEcriture == AudioTagWriter.Result.SUCCESS && titrePhysiqueChange) {
                AudioFileRenamer.renameToTitle(
                    context = getApplication<Application>(),
                    source = fichierSource,
                    contentUri = chansonSource?.contentUri,
                    title = titreEffectif,
                    allowMediaStoreWrite = allowMediaStoreWrite
                )
            } else null
            val cheminRenomme = resultatRenommage
                ?.takeIf { it.status == AudioFileRenamer.Status.RENAMED }
                ?.newPath
            if (resultatEcriture == AudioTagWriter.Result.SUCCESS) {
                // Rescan the file tags without replacing the user's in-memory metadata or UI state.
                val pathToScan = cheminRenomme ?: fichierSource?.absolutePath
                if (pathToScan != null) MediaScannerConnection.scanFile(getApplication(), arrayOf(pathToScan), null, null)
            }
            withContext(Dispatchers.Main) {
                if (cheminRenomme != null) updateSongPathInMemory(songId, cheminRenomme)
                val messageEcriture = when (resultatEcriture) {
                    null -> "Modifications enregistrées dans KINTANA; l’écriture du fichier dépend de l’autorisation Android."
                    AudioTagWriter.Result.SUCCESS -> "Les tags du fichier audio, dont le titre, ont été écrits et vérifiés."
                    AudioTagWriter.Result.PERMISSION_REQUIRED -> "L’autorisation Android n’a pas été accordée ou la demande n’a pas pu être affichée; les tags et le nom du fichier n’ont pas été modifiés. Vos métadonnées restent dans KINTANA."
                    AudioTagWriter.Result.UNSUPPORTED_FORMAT -> "Ce format audio n'est pas pris en charge par l'écriture de tags de KINTANA. Les changements restent dans l'application; l'original est intact."
                    AudioTagWriter.Result.SOURCE_UNAVAILABLE -> "Le fichier source n'est pas accessible en écriture depuis KINTANA. Les changements restent dans l'application; l'original est intact."
                    AudioTagWriter.Result.WRITE_FAILED -> "L’écriture ou sa validation des tags a échoué. Les métadonnées restent dans KINTANA; le fichier original et son nom sont conservés."
                }
                val noteRenommage = if (resultatEcriture == AudioTagWriter.Result.SUCCESS) {
                    messageRenommageAudio(resultatRenommage, titrePhysiqueChange)
                } else if (resultatEcriture != null && titrePhysiqueChange) {
                    " Le fichier physique n’a pas été renommé."
                } else ""
                val messagePochette = if (artworkUri != null && nouveauCheminPochette == null) {
                    " La nouvelle pochette n'a pas pu être copiée."
                } else ""
                _uiMessages.tryEmit(messageEcriture + noteRenommage + messagePochette)
            }
        }
    }

    private fun copierPochettePrivee(songId: Long, uri: Uri): String? {
        val resolver = getApplication<Application>().contentResolver
        val extension = when (resolver.getType(uri)?.lowercase()) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            else -> "jpg"
        }
        val dossier = File(getApplication<Application>().filesDir, "covers")
        if (!dossier.exists() && !dossier.mkdirs()) return null
        val temporaire = File(dossier, "$songId-${System.currentTimeMillis()}.tmp")
        val destination = File(dossier, "$songId-${System.currentTimeMillis()}.$extension")
        return try {
            val entree = resolver.openInputStream(uri) ?: return null
            entree.use { input -> FileOutputStream(temporaire).use { output -> input.copyTo(output) } }
            if (temporaire.length() == 0L || !temporaire.renameTo(destination)) {
                temporaire.delete()
                null
            } else destination.absolutePath
        } catch (_: Exception) {
            temporaire.delete()
            null
        }
    }

    /** Studio → Outils : convertit l'audio d'une vidéo en vrai MP3 (encodeur LAME embarqué) vers Musique/KINTANA. */
    fun convertirVideoEnAudio(video: Video) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiMessages.tryEmit("Conversion MP3 de « ${video.title} »…")
            val app = getApplication<Application>()
            val nomPropre = video.title.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "audio" }
            val temporaire = File(app.cacheDir, "converted-$nomPropre.mp3").apply { parentFile?.mkdirs() }
            val ok = AudioExtractor.extractToMp3(
                context = app,
                videoUri = video.contentUri,
                destination = temporaire,
                title = video.title,
                artist = null
            )
            if (!ok) {
                temporaire.delete()
                _uiMessages.tryEmit("Conversion impossible : aucune piste audio MP3 n'a pu être produite.")
                return@launch
            }
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, "$nomPropre.mp3")
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                put(MediaStore.Audio.Media.TITLE, video.title)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/KINTANA")
                }
            }
            val uri = app.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            val copie = uri != null && app.contentResolver.openOutputStream(uri)?.use { out ->
                temporaire.inputStream().use { input -> input.copyTo(out) }
                true
            } == true
            temporaire.delete()
            _uiMessages.tryEmit(
                if (copie) "MP3 créé : « $nomPropre » (Musique/KINTANA)."
                else "Conversion MP3 terminée mais copie impossible dans Musique/KINTANA."
            )
            if (copie) rechargerBibliotheque()
        }
    }

    fun reinitialiserMetadonnees(songId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            db.clearMetadataOverride(songId)
            val nouvelles = scanner.scanSongs()
            runCatching { db.replaceLibraryCache(nouvelles, _videos.value, scanner.empreinteBibliotheque()) }
            val parId = nouvelles.associateBy { it.id }
            launch(Dispatchers.Main) {
                _songs.value = nouvelles
                _queue.value = _queue.value.map { parId[it.id] ?: it }
                _songsPlaylistSelectionnee.value = _songsPlaylistSelectionnee.value.map { parId[it.id] ?: it }
                _currentSong.value = _currentSong.value?.let { parId[it.id] ?: it }
            }
        }
    }

    fun chargerParoles(song: Song) {
        lyricsJob?.cancel()
        _lyrics.value = LyricsUiState.Chargement
        _rawLyrics.value = ""
        lyricsJob = viewModelScope.launch(Dispatchers.IO) {
            val contenuManuel = db.getLyrics(song.id)?.takeIf { it.isNotBlank() }
            val contenuFichier = if (contenuManuel == null) LyricsRepository.chargerContenuFichier(song) else null
            val contenu = contenuManuel ?: contenuFichier
            val source = if (contenuManuel != null) {
                LyricsUiState.Source.MANUELLE
            } else if (contenuFichier != null) {
                LyricsUiState.Source.FICHIER
            } else {
                LyricsUiState.Source.MANUELLE
            }
            val etat = LyricsRepository.analyser(contenu, source)
            launch(Dispatchers.Main) {
                _rawLyrics.value = contenu ?: ""
                _lyrics.value = etat
            }
        }
    }

    fun chercherParolesEnLigne(song: Song) {
        lyricsJob?.cancel()
        val etatPrecedent = _lyrics.value
        val contenuPrecedent = _rawLyrics.value
        _lyrics.value = LyricsUiState.Chargement
        lyricsJob = viewModelScope.launch(Dispatchers.IO) {
            val resultat = RemoteLyricsRepository.chercher(song)
            withContext(Dispatchers.Main) {
                if (_currentSong.value?.id != song.id) return@withContext
                when (resultat) {
                    is RemoteLyricsLookup.Found -> {
                        val etat = LyricsRepository.analyser(
                            resultat.content,
                            LyricsUiState.Source.EN_LIGNE
                        )
                        _rawLyrics.value = resultat.content
                        _lyrics.value = etat
                        if (etat == LyricsUiState.Vide) {
                            _uiMessages.tryEmit("LRCLIB n’a pas trouvé de paroles exploitables pour ce morceau.")
                        }
                    }
                    RemoteLyricsLookup.NotFound,
                    RemoteLyricsLookup.Failed -> {
                        val groqReady = groqKeyConfigured.value || (groqProxyConfigured && _groqAccountSignedIn.value)
                        val webGuess = if (groqReady && groqWeb.hasAllowedNetwork()) {
                            val cle = if (groqKeyConfigured.value) withContext(Dispatchers.IO) { groqVault.read() } else null
                            runCatching { groqWeb.searchLyrics(song.title, song.artist, song.album, cle) }.getOrNull()
                        } else null
                        if (webGuess != null) {
                            val etat = LyricsRepository.analyser(webGuess.lyrics, LyricsUiState.Source.EN_LIGNE)
                            if (etat != LyricsUiState.Vide) {
                                _rawLyrics.value = webGuess.lyrics
                                _lyrics.value = etat
                                _uiMessages.tryEmit("Paroles proposées (${webGuess.source} · confiance : ${webGuess.confidence}) — vérifiez avant d’enregistrer.")
                                return@withContext
                            }
                        }
                        _rawLyrics.value = contenuPrecedent
                        _lyrics.value = etatPrecedent
                        _uiMessages.tryEmit(
                            if (resultat == RemoteLyricsLookup.NotFound) {
                                "Aucune correspondance fiable de paroles trouvée en ligne."
                            } else {
                                "La recherche de paroles en ligne a échoué. Vérifie ta connexion puis réessaie."
                            }
                        )
                    }
                    RemoteLyricsLookup.RateLimited -> {
                        _rawLyrics.value = contenuPrecedent
                        _lyrics.value = etatPrecedent
                        _uiMessages.tryEmit("La recherche de paroles est temporairement limitée. Réessaie plus tard.")
                    }
                }
            }
        }
    }

    fun enregistrerParolesEnLigne(songId: Long) {
        val contenu = _rawLyrics.value
        if (contenu.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            db.setLyrics(songId, contenu)
            val courante = _currentSong.value
            withContext(Dispatchers.Main) {
                if (courante?.id == songId) chargerParoles(courante)
                _uiMessages.tryEmit("Paroles enregistrées sur cet appareil.")
            }
        }
    }

    fun enregistrerParoles(songId: Long, contenu: String) {
        viewModelScope.launch(Dispatchers.IO) {
            if (contenu.isBlank()) {
                db.supprimerLyrics(songId)
            } else {
                db.setLyrics(songId, contenu)
            }
            val courante = _currentSong.value
            if (courante?.id == songId) chargerParoles(courante)
        }
    }

    fun chargerParolesBrutes(song: Song, onCharge: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val contenuManuel = db.getLyrics(song.id)?.takeIf { it.isNotBlank() }
            val contenu = contenuManuel ?: LyricsRepository.chargerContenuFichier(song) ?: ""
            launch(Dispatchers.Main) { onCharge(contenu) }
        }
    }

    /* =========================================================================
     * VIDÉOS
     * ========================================================================= */

    private fun restaurerFileVideo(videos: List<Video>) {
        // A zero-result scan can be transient while Android is still asking for media permission.
        if (videos.isEmpty() || _videoQueue.value.isNotEmpty()) return
        val restored = preferences.getVideoQueueIds().mapNotNull { id -> videos.firstOrNull { it.id == id } }
        _videoQueue.value = restored
        if (restored.size != preferences.getVideoQueueIds().size) preferences.saveVideoQueueIds(restored.map { it.id })
    }

    fun ajouterVideoFile(video: Video) {
        val updated = (_videoQueue.value + video).distinctBy { it.id }
        _videoQueue.value = updated
        preferences.saveVideoQueueIds(updated.map { it.id })
        _uiMessages.tryEmit("« ${video.title} » ajouté à la file vidéo.")
    }

    fun viderFileVideo() {
        _videoQueue.value = emptyList()
        preferences.saveVideoQueueIds(emptyList())
        _uiMessages.tryEmit("File vidéo vidée; la file musicale n’a pas été modifiée.")
    }

    fun toggleFavoriVideo(video: Video) {
        preferences.toggleVideoFavorite(video.id)
        _uiMessages.tryEmit(if (video.id in preferences.favoriteVideoIds.value) "Vidéo ajoutée aux favoris." else "Vidéo retirée des favoris.")
    }

    fun lireToutesLesVideosDepuis(video: Video, recordHistory: Boolean = true) {
        val index = _videos.value.indexOfFirst { it.id == video.id }
        if (index < 0) return
        val queue = _videos.value.drop(index)
        _videoQueue.value = queue
        preferences.saveVideoQueueIds(queue.map { it.id })
        playVideo(video, startPositionMs = 0L, recordHistory = recordHistory)
    }

    fun playVideoAsAudio(video: Video, recordHistory: Boolean = true) {
        demanderVideo(video, null, true, recordHistory, audioOnly = true)
    }

    fun chargerSousTitres(uri: Uri) {
        val video = _currentVideo.value ?: return
        externalSubtitleUri = uri
        externalSubtitleVideoId = video.id
        val player = _videoPlayer.value
        val position = player?.currentPosition ?: _videoPositionMs.value
        val wasPlaying = player?.playWhenReady == true
        demanderVideo(video, position, wasPlaying, recordHistory = false, audioOnly = _videoAudioOnly.value)
        _uiMessages.tryEmit("Sous-titres chargés pour « ${video.title} ».")
    }

    fun playVideo(video: Video, startPositionMs: Long? = null, startPlayback: Boolean = true, recordHistory: Boolean = true) {
        demanderVideo(video, startPositionMs, startPlayback, recordHistory, audioOnly = false)
    }

    private fun mettreMusiqueEnPausePourVideo() {
        annulerCrossfade()
        nextSongJob?.cancel()
        if (morceauEnAttente != null) lectureAudioEnAttente = false
        _currentSong.value?.let { song -> saveAudioResume(song.id, controller?.currentPosition ?: _currentPositionMs.value) }
        controller?.pause()
        playbackService?.sparePlayer?.pause()
        _isPlaying.value = false
    }

    private fun demanderVideo(video: Video, startPositionMs: Long?, startPlayback: Boolean, recordHistory: Boolean, audioOnly: Boolean) {
        if (!videoModuleEnabled.value) return
        val previous = _currentVideo.value
        val player = _videoPlayer.value
        val previousPosition = if (previous?.id == video.id && player?.currentMediaItem?.mediaId == "video-${video.id}") player.currentPosition else null
        sauvegarderPositionVideo()
        player?.pause()
        videoStartJob?.cancel()
        pendingVideoStart = null
        val generation = ++videoRequestGeneration
        _currentVideo.value = video
        _videoAudioOnly.value = audioOnly
        if (recordHistory) preferences.recordVideoOpened(video.id)
        _videoError.value = null
        _videoDurationMs.value = video.durationMs
        _videoPositionMs.value = 0L
        // L'ouverture de l'écran vidéo suspend toujours la musique, y compris
        // pour une reprise restaurée ou une vidéo ouverte en pause.
        mettreMusiqueEnPausePourVideo()
        videoStartJob = viewModelScope.launch {
            val saved = try {
                startPositionMs ?: previousPosition ?: videoResumeRepository.positionFor(video.id)
            } catch (_: Exception) {
                _videoError.value = "La position enregistrée n’a pas pu être chargée ; lecture depuis le début."
                0L
            }
            if (generation != videoRequestGeneration) return@launch
            val position = saved.coerceAtLeast(0L).let { if (video.durationMs > 0L) it.coerceAtMost(video.durationMs) else it }
            if (startPositionMs == 0L) videoResumeRepository.save(video.id, 0L, video.durationMs)
            val request = VideoStartRequest(video, position, startPlayback, audioOnly)
            if (playbackService == null) pendingVideoStart = request else demarrerVideoDansService(request)
        }
    }

    private fun demarrerVideoDansService(request: VideoStartRequest) {
        val service = playbackService ?: return
        if (_currentVideo.value?.id != request.video.id) return
        val player = _videoPlayer.value ?: service.acquireVideoPlayer().also {
            _videoPlayer.value = it
            it.addListener(videoListener)
        }
        val subtitle = externalSubtitleUri?.takeIf { externalSubtitleVideoId == request.video.id }?.let { uri ->
            MediaItem.SubtitleConfiguration.Builder(uri)
                .setMimeType(getApplication<Application>().contentResolver.getType(uri) ?: MimeTypes.APPLICATION_SUBRIP)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .setLanguage("und")
                .build()
        }
        val item = MediaItem.Builder()
            .setMediaId("video-${request.video.id}")
            .setUri(request.video.contentUri)
            .apply {
                request.video.mimeType?.let { setMimeType(it) }
                if (subtitle != null) setSubtitleConfigurations(listOf(subtitle))
            }
            .setMediaMetadata(MediaMetadata.Builder().setTitle(request.video.title).build())
            .build()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, request.audioOnly).build()
        player.setMediaItem(item, request.positionMs)
        _videoPositionMs.value = request.positionMs
        player.setPlaybackSpeed(_videoPlaybackSpeed.value)
        player.prepare()
        if (request.startPlayback && videoForeground) player.play() else player.pause()
    }

    fun playVideoFromStart(video: Video, recordHistory: Boolean = true) = playVideo(video, startPositionMs = 0L, startPlayback = true, recordHistory = recordHistory)

    fun toggleVideoPlayPause() {
        val player = _videoPlayer.value ?: return
        if (player.isPlaying) player.pause() else player.play()
    }

    fun seekVideoTo(positionMs: Long) {
        _videoPlayer.value?.seekTo(positionMs.coerceAtLeast(0L))
        _videoPositionMs.value = positionMs.coerceAtLeast(0L)
        sauvegarderPositionVideo()
    }

    fun setVideoRepeat(enabled: Boolean) {
        _videoRepeat.value = enabled
    }

    fun setVideoAudioOnly(enabled: Boolean) {
        _videoAudioOnly.value = enabled
        _videoPlayer.value?.let { player ->
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, enabled).build()
        }
    }

    fun setVideoPlaybackSpeed(speed: Float) {
        val accepted = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).minBy { kotlin.math.abs(it - speed) }
        _videoPlaybackSpeed.value = accepted
        _videoPlayer.value?.setPlaybackSpeed(accepted)
    }

    fun jouerVideoSuivante() {
        val videos = _videoQueue.value.ifEmpty { _videos.value }
        if (videos.isEmpty()) return
        val index = videos.indexOfFirst { it.id == _currentVideo.value?.id }
        val suivant = if (index < 0 || index + 1 >= videos.size) {
            if (_videoRepeat.value) videos.first() else return
        } else videos[index + 1]
        playVideo(suivant, startPositionMs = 0L)
    }

    fun jouerVideoPrecedente() {
        val videos = _videoQueue.value.ifEmpty { _videos.value }
        if (videos.isEmpty()) return
        val index = videos.indexOfFirst { it.id == _currentVideo.value?.id }
        val precedent = if (index <= 0) {
            if (_videoRepeat.value) videos.last() else return
        } else videos[index - 1]
        playVideo(precedent, startPositionMs = 0L)
    }

    private fun saveAudioResume(mediaId: Long, positionMs: Long) {
        preferences.saveAudioResume(mediaId, positionMs)
    }

    private fun sauvegarderPositionVideo(ended: Boolean = false) {
        val video = _currentVideo.value ?: return
        val player = _videoPlayer.value ?: return
        if (player.currentMediaItem?.mediaId != "video-${video.id}") return
        val position = player.currentPosition.coerceAtLeast(0L)
        val duration = player.duration.takeIf { it > 0L } ?: video.durationMs
        _videoPositionMs.value = position
        _videoDurationMs.value = duration
        videoResumeRepository.save(video.id, position, duration, ended || player.playbackState == Player.STATE_ENDED)
    }

    /** Capture avant release; l'écriture Room continue dans le scope de l'application. */
    fun fermerLecteurVideo() {
        videoRequestGeneration++
        videoStartJob?.cancel()
        videoStartJob = null
        pendingVideoStart = null
        sauvegarderPositionVideo()
        arreterPollingVideo()
        _videoPlayer.value?.let { player ->
            player.removeListener(videoListener)
            player.pause()
            player.clearVideoSurface()
        }
        _videoPlayer.value = null
        playbackService?.releaseVideoPlayer()
        _currentVideo.value = null
        _isVideoPlaying.value = false
        _videoPositionMs.value = 0L
        _videoDurationMs.value = 0L
        _videoError.value = null
    }

    fun savePlaybackProgress() {
        _currentSong.value?.let { song ->
            val player = controller
            val activeId = player?.currentMediaItem?.mediaId?.substringBefore(':')?.toLongOrNull()
            val position = if (activeId == song.id) player?.currentPosition ?: _currentPositionMs.value else _currentPositionMs.value
            saveAudioResume(song.id, position)
        }
        sauvegarderPositionVideo()
    }

    fun effacerErreurVideo() {
        _videoError.value = null
    }

    private fun messageErreurVideo(error: PlaybackException): String {
        val titre = _currentVideo.value?.title ?: "Cette vidéo"
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED -> {
                "« $titre » utilise un format vidéo qui n'est pas pris en charge par l'appareil. Essayez un autre fichier ou convertissez-le en MP4/H.264."
            }
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> {
                "Le fichier « $titre » est introuvable. Il a peut-être été déplacé ou supprimé."
            }
            PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> {
                "KINTANA n'a pas l'autorisation de lire « $titre ». Vérifiez l'accès aux vidéos."
            }
            else -> {
                "Impossible de lire « $titre ». Le format n'est peut-être pas pris en charge ou le fichier est endommagé."
            }
        }
    }

    private fun demarrerPollingVideo() {
        if (videoPollingJob?.isActive == true) return
        videoPollingJob = viewModelScope.launch(Dispatchers.Main) {
            while (isActive) {
                val player = _videoPlayer.value ?: break
                _videoPositionMs.value = player.currentPosition.coerceAtLeast(0)
                if (player.duration > 0) _videoDurationMs.value = player.duration
                val now = SystemClock.elapsedRealtime()
                if (now - lastVideoResumeWriteAtMs >= 1_500L) {
                    sauvegarderPositionVideo()
                    lastVideoResumeWriteAtMs = now
                }
                delay(500)
            }
        }
    }

    private fun arreterPollingVideo() {
        videoPollingJob?.cancel()
        videoPollingJob = null
    }

    /* =========================================================================
     * NAVIGATION ET RÉGLAGES
     * ========================================================================= */

    fun selectTab(tab: Int) {
        if (tab == 2 && !videoModuleEnabled.value) return
        _currentTab.value = tab
    }

    fun setVideoModuleEnabled(enabled: Boolean) {
        preferences.setVideoModuleEnabled(enabled)
        if (!enabled) {
            fermerLecteurVideo()
            if (_currentTab.value == 2) _currentTab.value = 1
        }
    }

    fun ouvrirParametres() {
        if (_currentTab.value in 0..3) tabAvantParametres = _currentTab.value
        _currentTab.value = 4
    }

    fun fermerParametres() {
        _currentTab.value = tabAvantParametres.coerceIn(0, 3)
    }

    fun selectSubTab(subTab: Int) {
        _selectedSubTab.value = subTab
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setNowPlayingExpanded(expanded: Boolean) {
        _isNowPlayingExpanded.value = expanded
    }

    fun ouvrirMiniLecteurDepuisNotification() {
        selectTab(1)
        setNowPlayingExpanded(false)
    }

    fun setAsRingtone(song: Song) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching { RingtoneInstaller.install(getApplication(), song) }
            withContext(Dispatchers.Main) {
                val message = result.fold(
                    { "« ${song.title} » est maintenant la sonnerie d’appel." },
                    { error -> "Impossible de définir la sonnerie : ${error.message ?: "fichier inaccessible"}" }
                )
                _uiMessages.tryEmit(message)
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) = preferences.setThemeMode(mode)

    fun setLanguagePreference(language: LanguagePreference) = preferences.setLanguagePreference(language)

    fun setProfileDisplayName(name: String) = preferences.setProfileDisplayName(name)

    fun setProfilePhotoUri(uri: String?) = preferences.setProfilePhotoUri(uri)

    fun setMusicSortOrder(order: MediaSortOrder) {
        preferences.setMusicSortOrder(order)
        _songs.value = sortSongs(_songs.value, order)
    }

    fun setVideoSortOrder(order: MediaSortOrder) {
        preferences.setVideoSortOrder(order)
        _videos.value = sortVideos(_videos.value, order)
    }

    fun setMusicViewMode(mode: MediaViewMode) = preferences.setMusicViewMode(mode)
    fun setVideoViewMode(mode: MediaViewMode) = preferences.setVideoViewMode(mode)

    fun setCrossfadeActif(actif: Boolean) {
        preferences.setCrossfadeActif(actif)
        if (!actif) {
            annulerCrossfade()
            crossfadeAttemptMediaId = null
        }
    }

    fun setCrossfadeDureeSec(secondes: Int) = preferences.setCrossfadeDureeSec(secondes)

    fun setIdentificationAuto(actif: Boolean) = preferences.setIdentificationAuto(actif)

    fun setPonderationNotes(valeur: Float) = preferences.setPonderationNotes(valeur)

    fun setAntiRepetition(actif: Boolean) = preferences.setAntiRepetition(actif)

    fun setDecouvertePrioritaire(actif: Boolean) = preferences.setDecouvertePrioritaire(actif)
    /* =========================================================================
     * POSITION, FONDU ET FIN DE PISTE
     * ========================================================================= */

    private fun demarrerPollingPosition() {
        if (pollingJob?.isActive == true) return
        pollingJob = viewModelScope.launch(Dispatchers.Main) {
            while (isActive) {
                controller?.let { ctrl ->
                    _currentPositionMs.value = ctrl.currentPosition.coerceAtLeast(0)
                    if (ctrl.duration > 0) _durationMs.value = ctrl.duration
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastAudioResumeWriteAtMs >= 1_500L) {
                        _currentSong.value?.let { saveAudioResume(it.id, _currentPositionMs.value) }
                        lastAudioResumeWriteAtMs = now
                    }

                    val duree = _durationMs.value
                    val position = _currentPositionMs.value

                    if (!ecoute50Comptabilisee && duree > 0 && position >= duree / 2) {
                        ecoute50Comptabilisee = true
                        _currentSong.value?.let { current ->
                            viewModelScope.launch(Dispatchers.IO) {
                                orchestrateur.enregistrerEcoute50Pourcent(current)
                                launch(Dispatchers.Main) {
                                    _songs.value = _songs.value.map {
                                        if (it.id == current.id) {
                                            it.copy(
                                                playCount = it.playCount + 1,
                                                lastPlayed = System.currentTimeMillis()
                                            )
                                        } else it
                                    }
                                }
                            }
                        }
                    }

                    verifierCrossfade(position, duree)
                }
                delay(300)
            }
        }
    }

    private fun arreterPollingPosition() {
        pollingJob?.cancel()
        pollingJob = null
    }

    private fun invaliderReservationFile() {
        revisionFile++
        nextSongJob?.cancel()
        annulerCrossfade()
        crossfadeAttemptMediaId = null
    }

    private fun verifierCrossfade(position: Long, duree: Long) {
        if (playbackService?.detachedQueueActive == true) return
        if (!crossfadeActif.value) {
            if (crossfadeTicket != null) annulerCrossfade()
            return
        }
        val source = controller ?: return
        val courante = _currentSong.value ?: return
        val mediaId = source.currentMediaItem?.mediaId ?: return
        if (duree <= 0 || !source.isPlaying || transitionGuard.currentMediaId != mediaId ||
            crossfadeTicket != null || crossfadeAttemptMediaId == mediaId || nextSongJob?.isActive == true) return
        val dureeConfiguree = crossfadeDureeSec.value.coerceIn(1, 12) * 1_000L
        if (duree - position > dureeConfiguree) return
        crossfadeAttemptMediaId = mediaId
        if (!_manualQueueActive.value && _modeRepetition.value == ModeRepetition.REPETER_MORCEAU) return
        val ticket = transitionGuard.reserve(mediaId, revisionFile) ?: return
        crossfadeTicket = ticket
        val mode = _modeLecture.value
        val repetition = _modeRepetition.value
        val file = _queue.value.toList()
        val index = _queueIndex.value
        val pool = file.ifEmpty { _songs.value }.distinctBy { it.id }
        val k = preferences.ponderationNotes.value.toDouble()
        val anti = preferences.antiRepetition.value
        val decouverte = preferences.decouvertePrioritaire.value
        crossfadePreparationJob = viewModelScope.launch(Dispatchers.Main) {
            try {
                val suivante = if (_manualQueueActive.value || mode != ModeLecture.SELON_MES_NOTES || repetition == ModeRepetition.REPETER_FILE) {
                    QueuePlayback.nextIndex(
                        file.size,
                        index,
                        repeatQueue = !_manualQueueActive.value && repetition == ModeRepetition.REPETER_FILE,
                        manualQueue = _manualQueueActive.value
                    )?.let { file[it] }
                } else withContext(Dispatchers.IO) {
                    orchestrateur.choisirSuivante(mode, pool, courante, file, k, anti, decouverte)
                }
                if (!reservationValide(ticket, source)) return@launch
                if (suivante == null || (suivante.id == courante.id && repetition != ModeRepetition.REPETER_FILE)) {
                    annulerCrossfade()
                    return@launch
                }
                if (suivante.contentUri == null) {
                    _uiMessages.tryEmit("Crossfade non appliqué : le fichier suivant n'est pas accessible.")
                    annulerCrossfade()
                    return@launch
                }
                val entrant = playbackService?.sparePlayer ?: run { annulerCrossfade(); return@launch }
                crossfadeTarget = suivante
                val erreur = object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_ENDED && reservationValide(ticket, source)) {
                            _uiMessages.tryEmit("Crossfade interrompu : le morceau suivant est trop court pour ce fondu.")
                            annulerCrossfade()
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        if (reservationValide(ticket, source)) {
                            _uiMessages.tryEmit("Crossfade impossible : le fichier suivant ne peut pas être décodé. Lecture normale conservée.")
                            annulerCrossfade()
                        }
                    }
                }
                listenerEntrant = erreur
                entrant.addListener(erreur)
                entrant.volume = 0f
                entrant.setMediaItem(mediaItemPour(suivante))
                entrant.prepare()
                // Preload without playing: the beginning of the incoming track must not be consumed silently.
                val pret = withTimeoutOrNull(8_000L) {
                    while (entrant.playbackState != Player.STATE_READY && reservationValide(ticket, source)) delay(50)
                    entrant.playbackState == Player.STATE_READY
                } ?: false
                if (!reservationValide(ticket, source)) return@launch
                if (!pret) {
                    _uiMessages.tryEmit("Crossfade non appliqué : le titre suivant n'a pas pu être préchargé à temps.")
                    annulerCrossfade()
                    return@launch
                }
                // A pause during preparation retains the reservation and the prepared incoming track.
                while (!source.isPlaying && source.playbackState != Player.STATE_ENDED && reservationValide(ticket, source)) delay(50)
                if (!reservationValide(ticket, source) || source.playbackState == Player.STATE_ENDED) return@launch
                val restant = source.duration - source.currentPosition
                val dureeEntrante = entrant.duration.takeIf { it > 0L } ?: dureeConfiguree
                val dureeFondu = minOf(dureeConfiguree, restant.coerceAtLeast(0L), dureeEntrante)
                if (dureeFondu < 250L) {
                    _uiMessages.tryEmit("Crossfade non appliqué : il reste trop peu de temps pour ce fondu.")
                    annulerCrossfade()
                    return@launch
                }
                crossfadeReadyToCommit = true
                entrant.play()
                crossfadeFadeJob = viewModelScope.launch(Dispatchers.Main) {
                    val progression = FadeProgress(dureeFondu)
                    var precedent = source.currentPosition
                    while (reservationValide(ticket, source)) {
                        // Playback position does not advance while paused or buffering.
                        val maintenant = source.currentPosition
                        val niveau = progression.advance(maintenant - precedent, source.isPlaying && entrant.isPlaying)
                        precedent = maintenant
                        source.volume = 1f - niveau
                        entrant.volume = niveau
                        if (niveau >= 1f) { basculerVersMorceauFondu(ticket); return@launch }
                        delay(25)
                    }
                }
            } catch (annulation: CancellationException) {
                throw annulation
            } catch (_: Exception) {
                if (reservationValide(ticket, source)) {
                    _uiMessages.tryEmit("Crossfade non appliqué : le second lecteur est indisponible. Lecture normale conservée.")
                    annulerCrossfade()
                }
            }
        }
    }

    private fun reservationValide(ticket: CrossfadeGuard.Ticket, source: ExoPlayer): Boolean =
        crossfadeTicket == ticket && transitionGuard.isValid(ticket, revisionFile) &&
            controller === source && source.currentMediaItem?.mediaId == ticket.sourceMediaId

    private fun basculerVersMorceauFondu(ticket: CrossfadeGuard.Ticket): Boolean {
        val service = playbackService ?: return false
        val source = service.currentPlayer
        val entrant = service.sparePlayer
        val suivante = crossfadeTarget ?: return false
        val incomingId = entrant.currentMediaItem?.mediaId ?: return false
        if (!reservationValide(ticket, source) || !crossfadeReadyToCommit ||
            entrant.playbackState != Player.STATE_READY) return false
        if (!transitionGuard.commit(ticket, revisionFile, incomingId)) return false

        val ancienne = _currentSong.value
        ancienne?.let(::finaliserChanson)
        val ancienIndex = _queueIndex.value
        val etat = QueuePlayback.placeNext(QueuePlaybackState(_queue.value, _queueIndex.value), suivante, ancienne?.id)
        _queue.value = etat.songs
        _queueIndex.value = etat.currentIndex
        if (_modeRepetition.value == ModeRepetition.REPETER_FILE && etat.currentIndex == 0 && ancienIndex != 0) {
            _playedIdsInCycle.value = emptySet()
        }
        marquerDansCycle(suivante)
        crossfadePreparationJob?.cancel()
        crossfadePreparationJob = null
        crossfadeFadeJob?.cancel()
        crossfadeFadeJob = null
        listenerEntrant?.let(entrant::removeListener)
        listenerEntrant = null
        crossfadeTicket = null
        crossfadeTarget = null
        crossfadeReadyToCommit = false
        crossfadeAttemptMediaId = null
        // Detach before stopping the old deck: its late end events cannot advance the new occurrence.
        listenerLecteur?.let(source::removeListener)
        lecteurObserve = null
        listenerLecteur = null
        if (!service.swapPlayers()) {
            // Defensive fallback, with no claim that an audible transfer was seamless.
            transitionGuard.startOccurrence(ticket.sourceMediaId)
            observerLecteur(source)
            lecteurMorceau(suivante)
            return true
        }
        _currentSong.value = suivante
        ecoute50Comptabilisee = false
        chansonFinaliseeId = null
        chargerParoles(suivante)
        observerLecteur(service.currentPlayer)
        synchroniserEtatDepuisControleur()
        if (service.currentPlayer.isPlaying) demarrerPollingPosition()
        return true
    }

    private fun annulerCrossfade() {
        crossfadePreparationJob?.cancel()
        crossfadePreparationJob = null
        crossfadeFadeJob?.cancel()
        crossfadeFadeJob = null
        transitionGuard.cancel()
        crossfadeTicket = null
        crossfadeReadyToCommit = false
        crossfadeTarget = null
        val service = playbackService
        service?.sparePlayer?.let { entrant ->
            listenerEntrant?.let(entrant::removeListener)
            if (!service.detachedQueueActive) {
                entrant.pause()
                entrant.volume = 0f
                entrant.stop()
                entrant.clearMediaItems()
            }
        }
        listenerEntrant = null
        if (service?.detachedQueueActive != true) controller?.volume = 1f
    }

    override fun onCleared() {
        runCatching { previewPlayer?.release() }
        previewPlayer = null
        if (playbackService?.detachedQueueActive != true) savePlaybackProgress()
        fermerLecteurVideo()
        if (wifiCallbackInscrit) runCatching { connectivity?.unregisterNetworkCallback(wifiCallback) }
        arreterPollingPosition()
        arreterPollingVideo()
        crossfadePreparationJob?.cancel()
        annulerCrossfade()
        annulerMinuteurSommeil()
        lyricsJob?.cancel()
        nextSongJob?.cancel()
        lecteurObserve?.let { lecteur -> listenerLecteur?.let(lecteur::removeListener) }
        val snapshot = preferences.getPlaybackQueueSnapshot()
        var queuePourService = _queue.value
        if (queuePourService.isEmpty()) {
            queuePourService = snapshot?.songIds.orEmpty().mapNotNull { id -> _songs.value.firstOrNull { it.id == id } }
        }
        val courante = _currentSong.value
        if (courante != null && queuePourService.none { it.id == courante.id }) {
            queuePourService = queuePourService + courante
        }
        if (queuePourService.isNotEmpty() && playbackService?.detachedQueueActive != true) {
            val indexCourant = courante?.let { song -> queuePourService.indexOfLast { it.id == song.id } }
                ?.takeIf { it >= 0 }
                ?: snapshot?.currentIndex
                ?: _queueIndex.value.coerceAtLeast(0)
            playbackService?.takeOverQueue(
                queue = queuePourService.map(::mediaItemPour),
                songs = queuePourService,
                library = _songs.value,
                currentIndex = indexCourant,
                label = _queueLabel.value.ifBlank { snapshot?.label ?: "File d’attente" },
                repeatTrack = _modeRepetition.value == ModeRepetition.REPETER_MORCEAU,
                repeatQueue = _modeRepetition.value == ModeRepetition.REPETER_FILE,
                manualQueue = _manualQueueActive.value,
                mode = _modeLecture.value,
                weight = preferences.ponderationNotes.value.toDouble(),
                antiRepeat = preferences.antiRepetition.value,
                discoveryFirst = preferences.decouvertePrioritaire.value
            )
        }
        playbackService?.onActivePlayerSwapped = null
        playbackService?.setNotificationPlaybackCallbacks(null, null)
        if (serviceLie) getApplication<Application>().unbindService(connexionService)
        playbackService = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
    }
}
