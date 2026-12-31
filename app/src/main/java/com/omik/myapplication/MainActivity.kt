package com.omik.myapplication

import android.Manifest
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.ActivityNotFoundException
import android.util.Rational
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.IntentSenderRequest
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Scaffold
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.activity.compose.LocalActivity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.omik.myapplication.data.model.Song
import com.omik.myapplication.data.model.Video
import com.omik.myapplication.data.model.MediaSortOrder
import com.omik.myapplication.data.model.MediaViewMode
import com.omik.myapplication.data.model.ModeRepetition
import com.omik.myapplication.engine.QueuePlayback
import com.omik.myapplication.data.metadata.MediaStoreWritePermission
import com.omik.myapplication.ui.IdentifiedMetadataTagWrite
import com.omik.myapplication.ui.MainViewModel
import com.omik.myapplication.ui.AccountViewModel
import com.omik.myapplication.player.PlaybackService
import com.omik.myapplication.ui.components.AddToPlaylistDialog
import com.omik.myapplication.ui.components.KintanaBottomNavBar
import com.omik.myapplication.ui.components.KintanaPullRefresh
import com.omik.myapplication.ui.components.LocalKintanaBottomPadding
import com.omik.myapplication.ui.components.LyricsEditDialog
import com.omik.myapplication.ui.components.MetadataEditDialog
import com.omik.myapplication.ui.components.MiniPlayerBar
import com.omik.myapplication.ui.components.KintanaProfileAvatar
import com.omik.myapplication.ui.components.KintanaProfileDrawerContent
import com.omik.myapplication.ui.components.KintanaAccountDialog
import com.omik.myapplication.ui.components.QueueBottomSheet
import com.omik.myapplication.ui.QueuePresentation
import com.omik.myapplication.ui.screens.EcranAccueil
import com.omik.myapplication.ui.screens.EcranEnCours
import com.omik.myapplication.ui.screens.EcranAccueil
import com.omik.myapplication.ui.screens.EcranEnCoursActions
import com.omik.myapplication.ui.screens.EcranLangue
import com.omik.myapplication.ui.screens.EcranLecteurVideo
import com.omik.myapplication.ui.screens.EcranMusique
import com.omik.myapplication.ui.screens.EcranNotes
import com.omik.myapplication.ui.screens.EcranParametres
import com.omik.myapplication.ui.screens.EcranVideo
import com.omik.myapplication.ui.screens.KintanaSplashScreen
import com.omik.myapplication.ui.theme.KintanaAtmosphere
import com.omik.myapplication.ui.theme.KintanaFondEcran
import com.omik.myapplication.ui.theme.KintanaNoirFond
import com.omik.myapplication.ui.theme.KintanaNoirSurface
import com.omik.myapplication.ui.theme.KintanaNoirBordure
import com.omik.myapplication.ui.theme.KintanaOr
import com.omik.myapplication.ui.theme.KintanaBlanc
import com.omik.myapplication.ui.theme.KintanaGrisTexte
import com.omik.myapplication.ui.theme.KintanaRougeSuppression
import com.omik.myapplication.ui.i18n.LocalKintanaStrings
import com.omik.myapplication.ui.i18n.stringsFor
import com.omik.myapplication.ui.theme.KintanaTheme
import com.omik.myapplication.ui.update.UpdatePrompt
import com.omik.myapplication.ui.whatsnew.WhatsNewAutoPopup
import com.omik.myapplication.ui.components.OnboardingAutoAssistant
import com.omik.myapplication.ui.components.OnboardingAssistantDialog
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private data class PendingMetadataEdit(
    val songId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val renameFileToTitle: Boolean = false,
    val releaseType: com.omik.myapplication.data.metadata.ReleaseType? = null
)

private data class StatistiquesBibliotheque(
    val totalSongs: Int,
    val totalAlbums: Int,
    val totalArtistes: Int,
    val totalGenres: Int,
    val totalVideos: Int,
    val totalPlaylists: Int,
    val totalNotes: Int,
    val totalNonNotes: Int
)

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val accountViewModel: AccountViewModel by viewModels { AccountViewModel.factory(application) }
    private var scanBibliothequeLancee = false
    private var notificationLaunchDetected by mutableStateOf(false)
    /** Incrémenté à chaque demande explicite : notification de mise à jour ou Réglages. */
    private var updateRequest by mutableStateOf(0)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (audioPermissionAccordee()) {
            scanBibliothequeLancee = true
            viewModel.rechargerBibliotheque()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        scanBibliothequeLancee = audioPermissionAccordee()

        val ouvertureNotation = intent?.action == PlaybackService.ACTION_OPEN_NOTIFICATION_RATING
        val ouvertureDepuisNotification = intent?.action == PlaybackService.ACTION_OPEN_FROM_MEDIA_NOTIFICATION
        notificationLaunchDetected = ouvertureNotation ||
            ouvertureDepuisNotification
        if (intent?.getBooleanExtra(EXTRA_CHECK_UPDATE, false) == true) updateRequest++
        if (ouvertureNotation) viewModel.ouvrirMiniLecteurDepuisNotification()

        setContent {
            val themeMode by viewModel.themeMode.collectAsState()
            val languagePreference by viewModel.languagePreference.collectAsState()
            val localizedStrings = remember(languagePreference) { stringsFor(languagePreference) }
            val splashSongs by viewModel.songs.collectAsState()
            androidx.compose.runtime.CompositionLocalProvider(LocalKintanaStrings provides localizedStrings) {
            KintanaTheme(themeMode = themeMode) {
                var afficherEcranDemarrage by rememberSaveable {
                    mutableStateOf(
                        shouldShowLaunchSplash(
                            isFreshLaunch = savedInstanceState == null,
                            isNotificationLaunch = notificationLaunchDetected
                        )
                    )
                }
                var permissionsDemandeesAuLancement by remember { mutableStateOf(false) }
                LaunchedEffect(afficherEcranDemarrage, notificationLaunchDetected) {
                    if (!afficherEcranDemarrage) return@LaunchedEffect
                    if (notificationLaunchDetected) {
                        afficherEcranDemarrage = false
                        return@LaunchedEffect
                    }
                    // Laisse l'animation de marque se dérouler un court instant, puis
                    // ferme le splash dès que la bibliothèque en cache est prête.
                    delay(SPLASH_MIN_DISPLAY_MS)
                    withTimeoutOrNull(SPLASH_MAX_DISPLAY_MS - SPLASH_MIN_DISPLAY_MS) {
                        viewModel.bibliothequePrete.first { it }
                    }
                    afficherEcranDemarrage = false
                }
                LaunchedEffect(afficherEcranDemarrage) {
                    if (!afficherEcranDemarrage && !permissionsDemandeesAuLancement) {
                        permissionsDemandeesAuLancement = true
                        demanderPermissions()
                    }
                }
                Crossfade(
                    targetState = afficherEcranDemarrage,
                    animationSpec = tween(durationMillis = 300),
                    label = "kintana-launch-transition"
                ) { afficherSplash ->
                    if (afficherSplash) {
                        KintanaSplashScreen(songs = splashSongs)
                    } else {
                        Box(modifier = Modifier.fillMaxSize()) {
                            KintanaNavigation(
                                viewModel = viewModel,
                                accountViewModel = accountViewModel,
                                onCheckUpdate = { updateRequest++ },
                                fromNotificationLaunch = notificationLaunchDetected,
                            )
                            val onboardingVu by viewModel.onboardingSeenVersion.collectAsState()
                            val assistantTermine = onboardingVu >= com.omik.myapplication.data.settings.PreferencesKintana.ONBOARDING_VERSION
                            WhatsNewAutoPopup(enabled = assistantTermine)
                            UpdatePrompt(
                                updateRequest = updateRequest,
                                onResult = { latest ->
                                    if (latest == null && updateRequest > 0) {
                                        Toast.makeText(
                                            this@MainActivity,
                                            "KINTANA ${BuildConfig.VERSION_NAME} est à jour.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            )
                        }
                    }
                }
            }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == PlaybackService.ACTION_OPEN_FROM_MEDIA_NOTIFICATION) {
            notificationLaunchDetected = true
        }
        if (intent.action == PlaybackService.ACTION_OPEN_NOTIFICATION_RATING) {
            notificationLaunchDetected = true
            viewModel.ouvrirMiniLecteurDepuisNotification()
        }
        if (intent.getBooleanExtra(EXTRA_CHECK_UPDATE, false)) {
            updateRequest++
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onActivityResumed()
    }

    override fun onStop() {
        viewModel.onActivityStopped(isChangingConfigurations)
        viewModel.savePlaybackProgress()
        super.onStop()
    }

    private fun demanderPermissions() {
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.POST_NOTIFICATIONS
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        val allGranted = permissions.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }

        if (!allGranted) {
            permissionLauncher.launch(permissions)
        } else if (!scanBibliothequeLancee) {
            scanBibliothequeLancee = true
            viewModel.rechargerBibliotheque()
        }
    }

    private fun audioPermissionAccordee(): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }

    companion object {
        const val EXTRA_CHECK_UPDATE = "check_update"
    }
}

private enum class VideoOpenMode { PLAY, AUDIO, ALL, RESTART, SUBTITLES }

@Composable
private fun KintanaNavigation(viewModel: MainViewModel, accountViewModel: AccountViewModel, onCheckUpdate: () -> Unit, fromNotificationLaunch: Boolean = false) {
    val navController = rememberNavController()
    val activity = LocalActivity.current
    val subtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { activity?.contentResolver?.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            viewModel.chargerSousTitres(uri)
        }
    }
    NavHost(navController = navController, startDestination = "library") {
        composable("library") {
            KintanaApp(viewModel = viewModel, accountViewModel = accountViewModel, onCheckUpdate = onCheckUpdate, fromNotificationLaunch = fromNotificationLaunch, onOpenVideo = { video, mode, saveHistory ->
                when (mode) {
                    VideoOpenMode.PLAY -> viewModel.playVideo(video, recordHistory = saveHistory)
                    VideoOpenMode.AUDIO -> viewModel.playVideoAsAudio(video, saveHistory)
                    VideoOpenMode.ALL -> viewModel.lireToutesLesVideosDepuis(video, saveHistory)
                    VideoOpenMode.RESTART -> viewModel.playVideoFromStart(video, saveHistory)
                    VideoOpenMode.SUBTITLES -> viewModel.playVideo(video, startPlayback = false, recordHistory = saveHistory)
                }
                navController.navigate("video_player/${video.id}") { launchSingleTop = true }
                if (mode == VideoOpenMode.SUBTITLES) subtitlePicker.launch(arrayOf("text/*", "application/x-subrip", "application/octet-stream"))
            })
        }
        composable("video_player/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
            val videos by viewModel.videos.collectAsState()
            val currentVideo by viewModel.currentVideo.collectAsState()
            val player by viewModel.videoPlayer.collectAsState()
            val videoError by viewModel.videoError.collectAsState()
            val audioOnly by viewModel.videoAudioOnly.collectAsState()
            val repeat by viewModel.videoRepeat.collectAsState()
            val speed by viewModel.videoPlaybackSpeed.collectAsState()
            val positionMs by viewModel.videoPositionMs.collectAsState()
            val durationMs by viewModel.videoDurationMs.collectAsState()
            val isPlaying by viewModel.isVideoPlaying.collectAsState()
            val enabled by viewModel.videoModuleEnabled.collectAsState()
            val selectedId = entry.savedStateHandle.get<Long>("currentVideoId") ?: entry.arguments?.getLong("id")
            LaunchedEffect(enabled, videos, currentVideo, selectedId) {
                if (!enabled) {
                    viewModel.fermerLecteurVideo()
                    navController.popBackStack()
                } else if (currentVideo == null && videos.isNotEmpty()) {
                    val restored = videos.firstOrNull { it.id == selectedId }
                    if (restored != null) viewModel.playVideo(restored, startPlayback = false, recordHistory = false)
                    else navController.popBackStack()
                }
            }
            LaunchedEffect(currentVideo?.id) {
                currentVideo?.id?.let { entry.savedStateHandle["currentVideoId"] = it }
            }
            EcranLecteurVideo(
                video = currentVideo, player = player, error = videoError,
                audioOnly = audioOnly, repeat = repeat, playbackSpeed = speed,
                positionMs = positionMs, durationMs = durationMs, isPlaying = isPlaying,
                onClose = { viewModel.fermerLecteurVideo(); navController.popBackStack() },
                onPrevious = viewModel::jouerVideoPrecedente,
                onNext = viewModel::jouerVideoSuivante,
                onTogglePlayPause = viewModel::toggleVideoPlayPause,
                onSeekTo = viewModel::seekVideoTo,
                onSetRepeat = viewModel::setVideoRepeat,
                onSetAudioOnly = viewModel::setVideoAudioOnly,
                onSetSpeed = viewModel::setVideoPlaybackSpeed,
                onStartSleepTimer = viewModel::demarrerMinuteurSommeil,
                onClearQueue = viewModel::viderFileVideo,
                onEnterPictureInPicture = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        activity?.enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build())
                    }
                }
            )
        }
    }
}

@Composable
private fun KintanaApp(viewModel: MainViewModel, accountViewModel: AccountViewModel, onCheckUpdate: () -> Unit, fromNotificationLaunch: Boolean, onOpenVideo: (Video, VideoOpenMode, Boolean) -> Unit) {
    val activity = LocalActivity.current
    val accountState by accountViewModel.state.collectAsState()
    val songs by viewModel.songs.collectAsState()
    val videos by viewModel.videos.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    // L'écran Réglages affiche ces totaux : les calculer une seule fois évite
    // quatre parcours de la bibliothèque à chaque recomposition.
    val statistiquesBibliotheque = remember(songs, videos, playlists) {
        StatistiquesBibliotheque(
            totalSongs = songs.size,
            totalAlbums = songs.map { it.album }.distinct().size,
            totalArtistes = songs.map { it.artist }.distinct().size,
            totalGenres = songs.map { it.genre }.distinct().size,
            totalVideos = videos.size,
            totalPlaylists = playlists.size,
            totalNotes = songs.count { it.isRated },
            totalNonNotes = songs.count { !it.isRated }
        )
    }
    val customCategories by viewModel.customCategories.collectAsState()
    val playlistSelectionnee by viewModel.playlistSelectionnee.collectAsState()
    val songsPlaylistSelectionnee by viewModel.songsPlaylistSelectionnee.collectAsState()

    val currentSong by viewModel.currentSong.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val currentPositionMs by viewModel.currentPositionMs.collectAsState()
    val durationMs by viewModel.durationMs.collectAsState()
    val modeLecture by viewModel.modeLecture.collectAsState()
    val modeRepetition by viewModel.modeRepetition.collectAsState()
    val sleepTimerRemainingSeconds by viewModel.sleepTimerRemainingSeconds.collectAsState()

    val currentTab by viewModel.currentTab.collectAsState()
    val homeFeed by viewModel.homeFeed.collectAsState()
    val selectedSubTab by viewModel.selectedSubTab.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val isNowPlayingExpanded by viewModel.isNowPlayingExpanded.collectAsState()

    val queue by viewModel.queue.collectAsState()
    val queueIndex by viewModel.queueIndex.collectAsState()
    val queueLabel by viewModel.queueLabel.collectAsState()
    val manualQueueActive by viewModel.manualQueueActive.collectAsState()
    val remainingQueueCount by viewModel.remainingQueueCount.collectAsState()
    val tiragePondereActif = QueuePlayback.usesWeightedDraw(
        mode = modeLecture,
        manualQueue = manualQueueActive,
        repeatQueue = modeRepetition == ModeRepetition.REPETER_FILE
    )
    val nombreCandidats = remainingQueueCount
    val lyrics by viewModel.lyrics.collectAsState()

    val videoResumes by viewModel.videoResumes.collectAsState()
    val videoModuleEnabled by viewModel.videoModuleEnabled.collectAsState()
    val musicSortOrder by viewModel.musicSortOrder.collectAsState()
    val videoSortOrder by viewModel.videoSortOrder.collectAsState()
    val musicViewMode by viewModel.musicViewMode.collectAsState()
    val videoViewMode by viewModel.videoViewMode.collectAsState()
    val recentVideoIds by viewModel.recentVideoIds.collectAsState()
    val videoOpenedAt by viewModel.videoOpenedAt.collectAsState()
    val favoriteVideoIds by viewModel.favoriteVideoIds.collectAsState()
    val videoQueue by viewModel.videoQueue.collectAsState()

    val themeMode by viewModel.themeMode.collectAsState()
    val languagePreference by viewModel.languagePreference.collectAsState()
    val profileDisplayName by viewModel.profileDisplayName.collectAsState()
    val profilePhotoUri by viewModel.profilePhotoUri.collectAsState()
    val crossfadeActif by viewModel.crossfadeActif.collectAsState()
    val crossfadeDureeSec by viewModel.crossfadeDureeSec.collectAsState()
    val equalizerEnabled by viewModel.equalizerEnabled.collectAsState()
    val equalizerBandsDb by viewModel.equalizerBandsDb.collectAsState()
    val identificationAuto by viewModel.identificationAuto.collectAsState()
    val groqAudioActif by viewModel.groqAudioActif.collectAsState()
    val geminiAudioActif by viewModel.geminiAudioActif.collectAsState()
    val donneesMobilesAutorisees by viewModel.donneesMobilesAutorisees.collectAsState()
    val decouverteEnLigneActif by viewModel.decouverteEnLigneActif.collectAsState()
    val bibliothequeEnActualisation by viewModel.bibliothequeEnActualisation.collectAsState()
    val suggestionsEnLigne by viewModel.suggestionsEnLigne.collectAsState()
    val extraitEnCoursKey by viewModel.extraitEnCoursKey.collectAsState()
    val extraitEnLecture by viewModel.extraitEnLecture.collectAsState()
    val nouveauxIds by viewModel.nouveauxIds.collectAsState()
    val groqKeyConfigured by viewModel.groqKeyConfigured.collectAsState()
    val geminiKeyConfigured by viewModel.geminiKeyConfigured.collectAsState()
    val llmKeyConfigured by viewModel.llmKeyConfigured.collectAsState()
    val llmProvider by viewModel.llmProvider.collectAsState()
    LaunchedEffect(accountState.account?.uid) {
        viewModel.setGroqAccountSignedIn(accountState.account != null)
        viewModel.setCloudUid(accountState.account?.uid)
    }
    val recommandationsCommunaute by viewModel.recommandationsCommunaute.collectAsState()
    val cloudSyncActif by viewModel.cloudSyncActif.collectAsState()
    val partageCommunauteActif by viewModel.partageCommunauteActif.collectAsState()
    val synchronisationEnCours by viewModel.synchronisationEnCours.collectAsState()
    val messageSynchro by viewModel.messageSynchro.collectAsState()
    val derniereSynchroMs by viewModel.derniereSynchroMs.collectAsState()
    val propositionIdentification by viewModel.propositionIdentification.collectAsState()
    val doubtProposal by viewModel.doubtProposal.collectAsState()
    val douteActif by viewModel.douteActif.collectAsState()

    val drawerState = androidx.compose.material3.rememberDrawerState(
        initialValue = androidx.compose.material3.DrawerValue.Closed
    )
    val uiScope = rememberCoroutineScope()
    var afficherPageLangue by rememberSaveable { mutableStateOf(false) }
    var afficherAPropos by remember { mutableStateOf(false) }
    var afficherProfilUtilisateur by remember { mutableStateOf(false) }
    var afficherCompteKintana by remember { mutableStateOf(false) }
    var afficherAide by remember { mutableStateOf(false) }
    var afficherConfidentialite by remember { mutableStateOf(false) }
    var afficherAssistant by remember { mutableStateOf(false) }
    var nomProfilSaisi by rememberSaveable { mutableStateOf("") }
    val ouvrirTiroirProfil: () -> Unit = { uiScope.launch { drawerState.open() } }

    var songMetadonnees by remember { mutableStateOf<Song?>(null) }
    var pochetteSelectionnee by remember(songMetadonnees?.id) { mutableStateOf<Uri?>(null) }
    var songPourPlaylist by remember { mutableStateOf<Song?>(null) }
    var songPourParoles by remember { mutableStateOf<Song?>(null) }
    var songPourSonnerie by remember { mutableStateOf<Song?>(null) }
    var parolesInitiales by remember { mutableStateOf("") }
    var fileOuverte by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val ringtoneSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        val selectedSong = songPourSonnerie
        songPourSonnerie = null
        val currentActivity = activity
        if (selectedSong != null && currentActivity != null && Settings.System.canWrite(currentActivity)) {
            viewModel.setAsRingtone(selectedSong)
        } else if (selectedSong != null) {
            uiScope.launch { snackbarHostState.showSnackbar("Autorisation de modification des paramètres système non accordée; la sonnerie n’a pas changé.") }
        }
    }
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) pochetteSelectionnee = uri }
    val profilePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val oldUri = profilePhotoUri?.let(Uri::parse)
            val host = activity
            uiScope.launch {
                val savedUri = withContext(Dispatchers.IO) {
                    runCatching {
                        val app = host?.applicationContext ?: error("Application indisponible")
                        val dir = File(app.filesDir, "profile").apply { mkdirs() }
                        val target = File(dir, "avatar-${System.currentTimeMillis()}.img")
                        val input = app.contentResolver.openInputStream(uri) ?: error("Photo inaccessible")
                        input.use { source -> target.outputStream().use { sink -> source.copyTo(sink) } }
                        check(target.length() > 0L) { "Photo vide" }
                        Uri.fromFile(target).toString()
                    }.getOrNull()
                }
                if (savedUri != null) {
                    viewModel.setProfilePhotoUri(savedUri)
                    oldUri?.takeIf { it.scheme == "file" && it.path?.contains("/profile/avatar-") == true }
                        ?.path?.let { oldPath -> withContext(Dispatchers.IO) { runCatching { File(oldPath).delete() } } }
                } else snackbarHostState.showSnackbar("KINTANA n’a pas pu enregistrer cette photo dans son espace local.")
            }
        }
    }
    var pendingMetadataEdit by remember { mutableStateOf<PendingMetadataEdit?>(null) }
    var pendingIdentifiedTagWrite by remember { mutableStateOf<IdentifiedMetadataTagWrite?>(null) }
    var pendingAudioDelete by remember { mutableStateOf<Song?>(null) }
    val deleteVideoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) viewModel.rechargerBibliotheque()
    }
    val deleteAudioLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val deletedSong = pendingAudioDelete
        pendingAudioDelete = null
        if (result.resultCode == Activity.RESULT_OK && deletedSong != null) {
            viewModel.onAudioSongDeletionConfirmed(deletedSong.id)
            uiScope.launch { snackbarHostState.showSnackbar("Chanson supprimée de l’appareil.") }
        } else if (deletedSong != null) {
            uiScope.launch { snackbarHostState.showSnackbar("Suppression annulée ; la chanson est conservée.") }
        }
    }
    val mediaStoreWriteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val pending = pendingMetadataEdit
        pendingMetadataEdit = null
        val pendingIdentification = pendingIdentifiedTagWrite
        pendingIdentifiedTagWrite = null
        pending?.let {
            if (result.resultCode == Activity.RESULT_OK) {
                // The local override and private cover have already been saved before this system prompt.
                // Pass no artwork URI so the saved cover is reused instead of copied again.
                viewModel.modifierMetadonnees(
                    songId = it.songId,
                    titre = it.title,
                    artiste = it.artist,
                    album = it.album,
                    genre = it.genre,
                    allowMediaStoreWrite = true,
                    renameFileToTitle = it.renameFileToTitle,
                    releaseType = it.releaseType,
                    releaseTypeModifie = true
                )
            } else {
                uiScope.launch {
                    snackbarHostState.showSnackbar("Titre et pochette conservés dans KINTANA; les tags et le nom du fichier audio n’ont pas été modifiés.")
                }
            }
        }
        if (pendingIdentification != null) {
            if (result.resultCode == Activity.RESULT_OK) {
                viewModel.ecrireTagsIdentification(pendingIdentification, allowMediaStoreWrite = true)
            } else {
                uiScope.launch {
                    snackbarHostState.showSnackbar("Les métadonnées restent enregistrées dans KINTANA; les tags et le nom du fichier audio n’ont pas été modifiés.")
                }
            }
        }
    }

    val requestDeleteSong: (Song) -> Unit = { song ->
        when {
            viewModel.currentSong.value?.id == song.id -> {
                uiScope.launch {
                    snackbarHostState.showSnackbar("Arrêtez d’abord la lecture de cette chanson.")
                }
            }
            Build.VERSION.SDK_INT < Build.VERSION_CODES.R -> {
                uiScope.launch {
                    snackbarHostState.showSnackbar(
                        "La suppression sécurisée des chansons nécessite Android 11 ou plus récent."
                    )
                }
            }
            song.contentUri == null ||
                song.contentUri.scheme != "content" ||
                song.contentUri.authority != "media" -> {
                uiScope.launch {
                    snackbarHostState.showSnackbar(
                        "Le fichier audio ne peut pas être supprimé depuis cet écran."
                    )
                }
            }
            else -> {
                try {
                    val request = MediaStore.createDeleteRequest(
                        activity?.contentResolver ?: error("Activité indisponible"),
                        listOf(song.contentUri),
                    )
                    pendingAudioDelete = song
                    deleteAudioLauncher.launch(
                        IntentSenderRequest.Builder(request.intentSender).build()
                    )
                } catch (_: SecurityException) {
                    pendingAudioDelete = null
                    uiScope.launch {
                        snackbarHostState.showSnackbar(
                            "Android n’a pas autorisé la demande de suppression."
                        )
                    }
                } catch (_: IllegalArgumentException) {
                    pendingAudioDelete = null
                    uiScope.launch {
                        snackbarHostState.showSnackbar(
                            "Android n’a pas reconnu ce fichier audio."
                        )
                    }
                } catch (_: ActivityNotFoundException) {
                    pendingAudioDelete = null
                    uiScope.launch {
                        snackbarHostState.showSnackbar(
                            "Android n’a pas pu ouvrir la confirmation de suppression."
                        )
                    }
                } catch (error: IllegalStateException) {
                    pendingAudioDelete = null
                    uiScope.launch {
                        snackbarHostState.showSnackbar(
                            error.message ?: "KINTANA n’a pas pu ouvrir la confirmation Android."
                        )
                    }
                }
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.uiMessages.collect { message -> snackbarHostState.showSnackbar(message) }
    }

    fun ouvrirEditionParoles(song: Song) {
        songPourParoles = song
        parolesInitiales = ""
        viewModel.chargerParolesBrutes(song) { contenu -> parolesInitiales = contenu }
    }

    BackHandler(enabled = isNowPlayingExpanded) {
        viewModel.setNowPlayingExpanded(false)
    }
    BackHandler(enabled = currentTab == 4) {
        viewModel.fermerParametres()
    }
    BackHandler(enabled = afficherPageLangue) {
        afficherPageLangue = false
    }
    val appVersion = BuildConfig.VERSION_NAME
    fun closeProfileDrawer() {
        uiScope.launch { drawerState.close() }
    }
    fun openProfileEditor() {
        nomProfilSaisi = profileDisplayName
        closeProfileDrawer()
        afficherProfilUtilisateur = true
    }
    fun openAppSettings() {
        closeProfileDrawer()
        viewModel.ouvrirParametres()
    }
    fun openNotificationSettings() {
        closeProfileDrawer()
        val host = activity ?: return
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, host.packageName)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${host.packageName}"))
        }
        runCatching { host.startActivity(intent) }.onFailure {
            uiScope.launch { snackbarHostState.showSnackbar("Les réglages de notification Android n’ont pas pu être ouverts.") }
        }
    }
    fun openLanguage() {
        closeProfileDrawer()
        afficherPageLangue = true
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(KintanaNoirFond)
    ) {
        KintanaAtmosphere(Modifier.fillMaxSize())
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            scrimColor = Color.Black.copy(alpha = 0.62f),
            drawerContent = {
                ModalDrawerSheet(drawerContainerColor = KintanaNoirSurface) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    KintanaProfileDrawerContent(
                        displayName = profileDisplayName,
                        photoUri = profilePhotoUri,
                        accountEmail = accountState.account?.email,
                        appVersion = appVersion,
                        onEditProfile = ::openProfileEditor,
                        onAccount = {
                            closeProfileDrawer()
                            afficherCompteKintana = true
                        },
                        onSettings = ::openAppSettings,
                        onNotifications = ::openNotificationSettings,
                        onLanguage = ::openLanguage,
                        onHelp = {
                            closeProfileDrawer()
                            afficherAide = true
                        },
                        onPrivacy = {
                            closeProfileDrawer()
                            afficherConfidentialite = true
                        },
                        onAbout = {
                            closeProfileDrawer()
                            afficherAPropos = true
                        },
                        onOnboarding = {
                            closeProfileDrawer()
                            afficherAssistant = true
                        }
                    )
                    }
                }
            }
        ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Scaffold(
            containerColor = KintanaFondEcran,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!afficherPageLangue) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val chansonMiniLecteur = currentSong
                    if (chansonMiniLecteur != null && !isNowPlayingExpanded) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            KintanaNoirSurface.copy(alpha = 0.85f)
                                        )
                                    )
                                )
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            MiniPlayerBar(
                                song = chansonMiniLecteur,
                                isPlaying = isPlaying,
                                onPlayPauseClick = { viewModel.togglePlayPause() },
                                onRatingChange = { rating -> viewModel.setRating(chansonMiniLecteur.id, rating) },
                                onClick = { viewModel.setNowPlayingExpanded(true) }
                            )
                        }
                    }

                    KintanaBottomNavBar(
                        selectedTab = currentTab,
                        onTabSelected = { viewModel.selectTab(it) },
                        videoEnabled = videoModuleEnabled
                    )
                }
                }
            }
        ) { innerPadding ->
            val currentDirection = LocalLayoutDirection.current
            val dynamicBottomPadding = innerPadding.calculateBottomPadding()
            CompositionLocalProvider(LocalKintanaBottomPadding provides dynamicBottomPadding) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = innerPadding.calculateTopPadding(),
                        start = innerPadding.calculateStartPadding(currentDirection),
                        end = innerPadding.calculateEndPadding(currentDirection)
                    )
            ) {
                if (afficherPageLangue) {
                    EcranLangue(
                        languagePreference = languagePreference,
                        onLanguageChange = viewModel::setLanguagePreference,
                        onBackClick = { afficherPageLangue = false }
                    )
                } else when (currentTab) {
                    0 -> KintanaPullRefresh(
                        isRefreshing = bibliothequeEnActualisation,
                        onRefresh = { viewModel.actualiserBibliothequeManuellement() },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        EcranAccueil(
                            feed = homeFeed,
                            profilePhotoUri = profilePhotoUri,
                            displayName = profileDisplayName.ifBlank { accountState.account?.displayName.orEmpty() },
                            onOpenSettings = ouvrirTiroirProfil,
                            onPlaySongs = { liste, index, libelle ->
                                viewModel.playSongs(liste, index, libelle)
                            },
                            onOpenMusicLibrary = { viewModel.selectTab(1) },
                            onlineSuggestions = suggestionsEnLigne,
                            extraitEnCoursKey = extraitEnCoursKey,
                            extraitEnLecture = extraitEnLecture,
                            onToggleExtrait = { viewModel.toggleExtrait(it) },
                            communityRecommendations = recommandationsCommunaute,
                            onOpenSuggestion = { suggestion ->
                                suggestion.pageUrl?.let { url ->
                                    runCatching {
                                        activity?.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }
                                }
                            },
                            videos = videos,
                            videoResumes = videoResumes,
                            recentVideoIds = recentVideoIds,
                            favoriteVideoIds = favoriteVideoIds,
                            videoModuleEnabled = videoModuleEnabled,
                            onVideoClick = { video -> onOpenVideo(video, VideoOpenMode.PLAY, true) },
                            onOpenVideosTab = { viewModel.selectTab(2) }
                        )
                    }

                    1 -> KintanaPullRefresh(
                        isRefreshing = bibliothequeEnActualisation,
                        onRefresh = { viewModel.actualiserBibliothequeManuellement() },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        EcranMusique(
                        songs = songs,
                        selectedSubTab = selectedSubTab,
                        searchQuery = searchQuery,
                        playlists = playlists,
                        customCategories = customCategories,
                        playlistSelectionnee = playlistSelectionnee,
                        songsPlaylistSelectionnee = songsPlaylistSelectionnee,
                        onSubTabSelected = { viewModel.selectSubTab(it) },
                        onSearchQueryChange = { viewModel.setSearchQuery(it) },
                        onPlaySongs = { liste, index, libelle ->
                            viewModel.playSongs(liste, index, libelle)
                        },
                        onPlayRandomPlaylist = { viewModel.playRandomPlaylist(it) },
                        onLireEnsuite = { viewModel.lireEnsuite(it) },
                        onAjouterFile = { viewModel.ajouterFileAttente(it) },
                        onAjouterPlaylist = { songPourPlaylist = it },
                        onModifierMetadonnees = { songMetadonnees = it },
                        onParoles = { ouvrirEditionParoles(it) },
                        onOuvrirPlaylist = { viewModel.ouvrirPlaylist(it) },
                        onFermerPlaylist = { viewModel.fermerPlaylist() },
                        onCreerPlaylist = { viewModel.creerPlaylist(it) },
                        onCreerCategorie = { viewModel.creerCategoriePersonnalisee(it) },
                        onRenommerPlaylist = { id, nom -> viewModel.renommerPlaylist(id, nom) },
                        onSupprimerPlaylist = { viewModel.supprimerPlaylist(it) },
                        onRetirerDePlaylist = { playlistId, songId ->
                            viewModel.retirerSongPlaylist(playlistId, songId)
                        },
                        onRefresh = { viewModel.actualiserBibliothequeManuellement() },
                        onOpenSettings = ouvrirTiroirProfil,
                        onClassifyManually = { ids, classification ->
                            viewModel.classerManuellement(ids, classification)
                        },
                        sortOrder = musicSortOrder,
                        viewMode = musicViewMode,
                        onSortOrderChange = { viewModel.setMusicSortOrder(it) },
                        onViewModeChange = { viewModel.setMusicViewMode(it) },
                        onSetRingtone = { songPourSonnerie = it },
                        onDeleteSong = requestDeleteSong,
                        profilePhotoUri = profilePhotoUri,
                        nouveauxIds = nouveauxIds
                        )
                    }

                    2 -> KintanaPullRefresh(
                        isRefreshing = bibliothequeEnActualisation,
                        onRefresh = { viewModel.actualiserBibliothequeManuellement() },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        EcranVideo(
                        videos = videos,
                        resumePositions = videoResumes,
                        onVideoClick = { video, saveHistory -> onOpenVideo(video, VideoOpenMode.PLAY, saveHistory) },
                        onPlayAsAudio = { video, saveHistory -> onOpenVideo(video, VideoOpenMode.AUDIO, saveHistory) },
                        onPlayAllFrom = { video, saveHistory -> onOpenVideo(video, VideoOpenMode.ALL, saveHistory) },
                        onQueueVideo = { viewModel.ajouterVideoFile(it) },
                        onToggleFavorite = { viewModel.toggleFavoriVideo(it) },
                        onChooseSubtitles = { video -> onOpenVideo(video, VideoOpenMode.SUBTITLES, true) },
                        onDeleteVideo = { video ->
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                runCatching {
                                    val currentActivity = activity ?: return@runCatching
                                    val request = MediaStore.createDeleteRequest(currentActivity.contentResolver, listOf(video.contentUri))
                                    deleteVideoLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
                                }.onFailure { uiScope.launch { snackbarHostState.showSnackbar("Android n’a pas pu ouvrir la confirmation de suppression.") } }
                            } else {
                                uiScope.launch { snackbarHostState.showSnackbar("La suppression sécurisée des vidéos nécessite Android 11 ou plus récent.") }
                            }
                        },
                        onOpenSettings = ouvrirTiroirProfil,
                        sortOrder = videoSortOrder,
                        viewMode = videoViewMode,
                        recentVideoIds = recentVideoIds,
                        favoriteVideoIds = favoriteVideoIds,
                        videoQueueSize = videoQueue.size,
                        onSortOrderChange = { viewModel.setVideoSortOrder(it) },
                        onViewModeChange = { viewModel.setVideoViewMode(it) },
                        onRefresh = { viewModel.actualiserBibliothequeManuellement() },
                        onPlayFromStart = { video, saveHistory -> onOpenVideo(video, VideoOpenMode.RESTART, saveHistory) }
                        )
                    }

                    3 -> EcranNotes(
                        songs = songs,
                        onSongClick = { viewModel.playSong(it) },
                        onRatingChange = { songId, rating, ratingTimestampMs ->
                            viewModel.setRating(songId, rating, ratingTimestampMs)
                        },
                        onDeleteSong = requestDeleteSong,
                        onOpenSettings = ouvrirTiroirProfil,
                        profilePhotoUri = profilePhotoUri,
                        videos = videos,
                        recentVideoIds = recentVideoIds,
                        videoOpenedAt = videoOpenedAt,
                        videoResumes = videoResumes,
                        onVideoClick = { onOpenVideo(it, VideoOpenMode.PLAY, true) },
                        onEditLyrics = { ouvrirEditionParoles(it) },
                        onConvertVideo = { viewModel.convertirVideoEnAudio(it) }
                    )

                    else -> EcranParametres(
                        themeMode = themeMode,
                        crossfadeActif = crossfadeActif,
                        crossfadeDureeSec = crossfadeDureeSec,
                        equalizerEnabled = equalizerEnabled,
                        equalizerBandsDb = equalizerBandsDb,
                        identificationAuto = identificationAuto,
                        groqAudioActif = groqAudioActif,
                        geminiAudioActif = geminiAudioActif,
                        donneesMobilesAutorisees = donneesMobilesAutorisees,
                        groqKeyConfigured = groqKeyConfigured,
                        groqProxyConfigured = viewModel.groqProxyConfigured,
                        groqAccountSignedIn = accountState.account != null,
                        geminiKeyConfigured = geminiKeyConfigured,
                        videoModuleEnabled = videoModuleEnabled,
                        totalSongs = statistiquesBibliotheque.totalSongs,
                        totalAlbums = statistiquesBibliotheque.totalAlbums,
                        totalArtistes = statistiquesBibliotheque.totalArtistes,
                        totalGenres = statistiquesBibliotheque.totalGenres,
                        totalVideos = statistiquesBibliotheque.totalVideos,
                        totalPlaylists = statistiquesBibliotheque.totalPlaylists,
                        totalNotes = statistiquesBibliotheque.totalNotes,
                        totalNonNotes = statistiquesBibliotheque.totalNonNotes,
                        onThemeChange = { viewModel.setThemeMode(it) },
                        onCrossfadeToggle = { viewModel.setCrossfadeActif(it) },
                        onCrossfadeDureeChange = { viewModel.setCrossfadeDureeSec(it) },
                        onEqualizerEnabledChange = { viewModel.setEqualizerEnabled(it) },
                        onEqualizerBandChange = { index, db -> viewModel.setEqualizerBandDb(index, db) },
                        onIdentificationAutoChange = { viewModel.setIdentificationAuto(it) },
                        onGroqAudioChange = { viewModel.setGroqAudioActif(it) },
                        onGeminiAudioChange = { viewModel.setGeminiAudioActif(it) },
                        onDonneesMobilesChange = { viewModel.setDonneesMobilesAutorisees(it) },
                        decouverteEnLigneActif = decouverteEnLigneActif,
                        onDecouverteEnLigneChange = { viewModel.setDecouverteEnLigneActif(it) },
                        douteActif = douteActif,
                        onDouteActifChange = { viewModel.setDouteActif(it) },
                        onCheckDoubtNow = { viewModel.verifierDouteMaintenant() },
                        onVideoModuleEnabledChange = { viewModel.setVideoModuleEnabled(it) },
                        onSaveGroqKey = { viewModel.enregistrerCleGroq(it) },
                        onDeleteGroqKey = { viewModel.supprimerCleGroq() },
                        onSaveGeminiKey = { viewModel.enregistrerCleGemini(it) },
                        onDeleteGeminiKey = { viewModel.supprimerCleGemini() },
                        llmKeyConfigured = llmKeyConfigured,
                        llmProviderLabel = llmProvider?.label,
                        onSaveLlmKey = { viewModel.enregistrerCleLlm(it) },
                        onDeleteLlmKey = { viewModel.supprimerCleLlm() },
                        onRefresh = { viewModel.rechargerBibliotheque() },
                        onBackClick = { viewModel.fermerParametres() },
                        compteKintanaEmail = accountState.account?.email,
                        synchronisationEnCours = synchronisationEnCours,
                        messageSynchro = messageSynchro,
                        derniereSynchroMs = derniereSynchroMs,
                        cloudSyncActif = cloudSyncActif,
                        partageCommunauteActif = partageCommunauteActif,
                        onCloudSyncChange = { viewModel.setCloudSyncActif(it) },
                        onPartageCommunauteChange = { viewModel.setPartageCommunauteActif(it) },
                        onSynchroniserMaintenant = { viewModel.synchroniserCloud() },
                        onOpenAssistant = { afficherAssistant = true },
                        onCheckUpdate = onCheckUpdate
                    )
                }
            }
            }
        }
        }
        }
        }

        AnimatedVisibility(
            visible = isNowPlayingExpanded && currentSong != null,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it })
        ) {
            key(currentSong?.id) {
            EcranEnCours(
                song = currentSong,
                isPlaying = isPlaying,
                currentPositionMs = currentPositionMs,
                durationMs = durationMs,
                modeLecture = modeLecture,
                modeRepetition = modeRepetition,
                paroles = lyrics,
                nombreFile = remainingQueueCount,
                tiragePondereActif = tiragePondereActif,
                sleepTimerRemainingSeconds = sleepTimerRemainingSeconds,
                customCategories = customCategories,
                equalizerEnabled = equalizerEnabled,
                equalizerBandsDb = equalizerBandsDb,
                actions = EcranEnCoursActions(
                    onCloseClick = { viewModel.setNowPlayingExpanded(false) },
                    onPlayPauseClick = { viewModel.togglePlayPause() },
                    onPreviousClick = { viewModel.jouerPrecedente() },
                    onNextClick = { viewModel.jouerSuivante() },
                    onSeekTo = { viewModel.seekTo(it) },
                    onRatingChange = { newRating ->
                        currentSong?.let { viewModel.setRating(it.id, newRating) }
                    },
                    onModeLectureChange = { viewModel.setModeLecture(it) },
                    onCycleRepetition = { viewModel.cyclerModeRepetition() },
                    onPlaybackCycleModeChange = { viewModel.setPlaybackCycleMode(it) },
                    onQueueClick = { fileOuverte = true },
                    onLireEnsuite = { viewModel.lireEnsuite(it) },
                    onAjouterFile = { viewModel.ajouterFileAttente(it) },
                    onAjouterPlaylist = { songPourPlaylist = it },
                    onModifierMetadonnees = { songMetadonnees = it },
                    onModifierParoles = { ouvrirEditionParoles(it) },
                    onDouter = { viewModel.verifierDouteMaintenant(it) },
                    onChercherParolesEnLigne = { viewModel.chercherParolesEnLigne(it) },
                    onEnregistrerParolesEnLigne = { viewModel.enregistrerParolesEnLigne(it.id) },
                    onSetSleepTimer = { viewModel.demarrerMinuteurSommeil(it) },
                    onCancelSleepTimer = { viewModel.annulerMinuteurSommeil() },
                    onClassifySong = { song, classification ->
                        viewModel.classerManuellement(setOf(song.id), classification)
                    },
                    onEqualizerEnabledChange = { viewModel.setEqualizerEnabled(it) },
                    onEqualizerBandChange = { index, db -> viewModel.setEqualizerBandDb(index, db) }
                )
            )
            }
        }
    }

    if (afficherProfilUtilisateur) {
        AlertDialog(
            onDismissRequest = { afficherProfilUtilisateur = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KintanaProfileAvatar(photoUri = profilePhotoUri, sizeDp = 46.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Profil utilisateur", color = KintanaOr, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Ce profil reste sur cet appareil. Il ne crée pas de compte KINTANA.", color = KintanaGrisTexte)
                    OutlinedTextField(
                        value = nomProfilSaisi,
                        onValueChange = { nomProfilSaisi = it.take(40) },
                        singleLine = true,
                        label = { Text("Nom affiché") },
                        placeholder = { Text("Profil utilisateur") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            profilePhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) { Text("Choisir une photo") }
                        if (profilePhotoUri != null) {
                            TextButton(onClick = {
                                val old = Uri.parse(profilePhotoUri)
                                viewModel.setProfilePhotoUri(null)
                                if (old.scheme == "file" && old.path?.contains("/profile/avatar-") == true) {
                                    old.path?.let { path -> uiScope.launch(Dispatchers.IO) { runCatching { File(path).delete() } } }
                                }
                            }) { Text("Retirer") }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setProfileDisplayName(nomProfilSaisi)
                    afficherProfilUtilisateur = false
                }) { Text("Enregistrer", color = KintanaOr) }
            },
            dismissButton = {
                TextButton(onClick = { afficherProfilUtilisateur = false }) { Text("Annuler") }
            },
            containerColor = KintanaNoirSurface
        )
    }

    if (afficherAssistant) {
        OnboardingAssistantDialog(
            viewModel = viewModel,
            accountState = accountState,
            accountViewModel = accountViewModel,
            activity = activity,
            onDismiss = { afficherAssistant = false },
        )
    }

    if (afficherCompteKintana) {
        KintanaAccountDialog(
            state = accountState,
            viewModel = accountViewModel,
            activity = activity,
            onDismiss = { afficherCompteKintana = false }
        )
    }

    if (!fromNotificationLaunch) {
        OnboardingAutoAssistant(
            viewModel = viewModel,
            accountState = accountState,
            accountViewModel = accountViewModel,
            activity = activity,
        )
    }

    if (afficherAide) {
        AlertDialog(
            onDismissRequest = { afficherAide = false },
            title = { Text("Aide & support", color = KintanaOr, fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Bibliothèque vide ? Vérifie l’autorisation Musique et audio d’Android, puis actualise la bibliothèque.", color = KintanaBlanc)
                    Text("Lecture intelligente ? Note quelques titres : les notes aident KINTANA à guider le mélange.", color = KintanaBlanc)
                    Text("Sauvegarde ? Connecte le compte KINTANA, active la synchronisation dans Réglages, puis « Synchroniser maintenant ». Les fichiers audio ne sont pas copiés.", color = KintanaBlanc)
                    Text("Le fondu, l’égaliseur et l’identification facultative se trouvent dans Réglages.", color = KintanaBlanc)
                }
            },
            confirmButton = {
                TextButton(onClick = { afficherAide = false; viewModel.ouvrirParametres() }) { Text("Ouvrir les réglages", color = KintanaOr) }
            },
            dismissButton = { TextButton(onClick = { afficherAide = false }) { Text("Fermer") } },
            containerColor = KintanaNoirSurface
        )
    }

    if (afficherConfidentialite) {
        AlertDialog(
            onDismissRequest = { afficherConfidentialite = false },
            title = { Text("Conditions & confidentialité", color = KintanaOr, fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("KINTANA lit ta bibliothèque locale et fonctionne hors ligne. Les fichiers audio restent sur l’appareil.", color = KintanaBlanc)
                    Text("Le compte KINTANA e-mail/Google est facultatif. Si tu actives la synchronisation, notes, écoutes, playlists, paroles, métadonnées corrigées, catégories et préférences sont sauvegardées dans Firestore (compte famille) ; SQLite reste le cache hors ligne. Aucun fichier audio, chemin ou clé API n’est envoyé.", color = KintanaBlanc)
                    Text("Si tu acceptes le partage communautaire, seules tes notes et les titres/artistes sont visibles par les autres comptes famille pour calculer des recommandations sur l’appareil. Ni ton e-mail, ni tes paroles ne sont partagés.", color = KintanaBlanc)
                    Text("L’identification AcoustID, l’analyse Groq (prioritaire) et l’analyse audio Gemini (secours) sont facultatives et séparées; consulte leurs explications et active-les seulement dans Réglages si tu l’acceptes.", color = KintanaBlanc)
                    Text("Le nom et la photo du profil sont conservés localement dans les données privées de l’application.", color = KintanaBlanc)
                }
            },
            confirmButton = { TextButton(onClick = { afficherConfidentialite = false }) { Text("Compris", color = KintanaOr) } },
            containerColor = KintanaNoirSurface
        )
    }

    if (afficherAPropos) {
        val strings = LocalKintanaStrings.current
        AlertDialog(
            onDismissRequest = { afficherAPropos = false },
            title = { Text(strings.aboutTitle, color = KintanaOr, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(strings.aboutIntro, color = KintanaBlanc)
                    Spacer(Modifier.height(8.dp))
                    Text("${strings.versionPrefix} $appVersion", color = KintanaGrisTexte)
                    Spacer(Modifier.height(12.dp))
                    Text(strings.aboutFeatures, color = KintanaBlanc)
                    Spacer(Modifier.height(12.dp))
                    Text(strings.aboutTags, color = KintanaBlanc)
                    Spacer(Modifier.height(12.dp))
                    Text(strings.aboutRecognition, color = KintanaBlanc)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        strings.aboutCreator,
                        color = KintanaBlanc,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(strings.aboutCloudSync, color = KintanaBlanc)
                }
            },
            confirmButton = {
                TextButton(onClick = { afficherAPropos = false }) { Text(strings.close, color = KintanaOr) }
            },
            containerColor = KintanaNoirSurface
        )
    }

    val proposition = propositionIdentification
    if (proposition != null && currentTab != 4 && songMetadonnees == null &&
        songPourPlaylist == null && songPourParoles == null && !fileOuverte
    ) {
        AlertDialog(
            onDismissRequest = { viewModel.ignorerPropositionIdentification() },
            title = { Text("Morceau identifié ?") },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Text("Pour « ${proposition.titreActuel} », touchez une proposition pour l’appliquer immédiatement à la chanson. KINTANA l’enregistre d’abord localement, puis essaie d’écrire et de vérifier les tags du fichier; si le titre change, elle tente aussi de renommer le fichier. Android peut demander une autorisation. Si l’accès est refusé ou le format incompatible, les corrections restent dans KINTANA et le fichier n’est pas modifié.")
                    Text("Source : ${proposition.sourceLabel}. ${proposition.explication}")
                    proposition.suggestions.forEachIndexed { index, suggestion ->
                        val type = when (suggestion.releaseGroupType) {
                            "Album" -> "Album"
                            "Single" -> "Single"
                            "Inconnu" -> "Type inconnu"
                            else -> suggestion.releaseGroupType
                        }
                        val evidence = buildString {
                            val src = suggestion.source ?: proposition.sourceLabel
                            if (proposition.sourceLabel == "AcoustID") {
                                append("Correspondance par empreinte : ${(suggestion.score * 100).toInt().coerceIn(0, 100)} %")
                            } else {
                                append("Source : $src")
                                suggestion.confidence?.takeIf { it.isNotBlank() }?.let {
                                    append(" · Confiance : $it")
                                }
                            }
                        }
                        TextButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                viewModel.appliquerPropositionIdentification(index) { request ->
                                    val mediaUri = request.contentUri?.takeIf {
                                        it.scheme == "content" && it.authority == "media"
                                    }
                                    val mustRequestPermission = MediaStoreWritePermission.isRequired(
                                        Build.VERSION.SDK_INT,
                                        mediaUri?.scheme,
                                        mediaUri?.authority
                                    )
                                    val writeRequest = if (mustRequestPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                        activity?.let { currentActivity ->
                                            runCatching {
                                                MediaStore.createWriteRequest(currentActivity.contentResolver, listOf(mediaUri!!))
                                            }.getOrNull()
                                        }
                                    } else null

                                    if (writeRequest != null) {
                                        pendingIdentifiedTagWrite = request
                                        val launched = runCatching {
                                            mediaStoreWriteLauncher.launch(
                                                IntentSenderRequest.Builder(writeRequest.intentSender).build()
                                            )
                                        }.isSuccess
                                        if (!launched) {
                                            pendingIdentifiedTagWrite = null
                                            viewModel.ecrireTagsIdentification(request, allowMediaStoreWrite = false)
                                        }
                                    } else {
                                        viewModel.ecrireTagsIdentification(request, allowMediaStoreWrite = false)
                                    }
                                }
                            }
                        ) {
                            Text(
                                buildString {
                                    append("${suggestion.title} — ${suggestion.artist}\n$type : ${suggestion.releaseGroup}")
                                    suggestion.genre?.takeIf { it.isNotBlank() }?.let { append("\nGenre : $it") }
                                    append("\n$evidence")
                                }
                            )
                        }
                        suggestion.sourceUrl?.let { url ->
                            TextButton(
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    runCatching { activity?.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                }
                            ) { Text("Ouvrir la fiche MusicBrainz", color = KintanaNoirFond) }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.ignorerPropositionIdentification() }) { Text("Ignorer") }
            }
        )
    }

    songMetadonnees?.let { song ->
        MetadataEditDialog(
            titreInitial = song.title,
            artisteInitial = song.artist,
            albumInitial = song.album,
            genreInitial = song.genre,
            existingArtworkUri = song.albumArtUri,
            selectedArtworkUri = pochetteSelectionnee,
            existingGenres = songs.map { it.genre }.distinct(),
            existingArtists = songs.map { it.artist }.distinct(),
            releaseTypeInitial = song.releaseType,
            onPickArtwork = {
                photoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onDismiss = { songMetadonnees = null },
            onSave = { titre, artiste, album, genre, artworkUri, releaseType ->
                val typeSortie = releaseType
                val mediaUri = song.contentUri?.takeIf {
                    it.scheme == "content" && it.authority == "media"
                }
                val payload = PendingMetadataEdit(
                    songId = song.id,
                    title = titre,
                    artist = artiste,
                    album = album,
                    genre = genre,
                    renameFileToTitle = titre.trim().isNotEmpty() && titre.trim() != song.title.trim(),
                    releaseType = typeSortie
                )
                val mustRequestPermission = MediaStoreWritePermission.isRequired(
                    Build.VERSION.SDK_INT,
                    mediaUri?.scheme,
                    mediaUri?.authority
                )
                val writeRequest = if (mustRequestPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    activity?.let { currentActivity ->
                        runCatching { MediaStore.createWriteRequest(currentActivity.contentResolver, listOf(mediaUri!!)) }.getOrNull()
                    }
                } else null

                if (writeRequest != null) {
                    pendingMetadataEdit = payload
                    viewModel.modifierMetadonnees(
                        songId = song.id,
                        titre = titre,
                        artiste = artiste,
                        album = album,
                        genre = genre,
                        artworkUri = artworkUri,
                        writeAudioTags = false,
                        releaseType = typeSortie,
                        releaseTypeModifie = true,
                        onLocalSave = {
                            val launched = runCatching {
                                mediaStoreWriteLauncher.launch(IntentSenderRequest.Builder(writeRequest.intentSender).build())
                            }.isSuccess
                            if (!launched) {
                                pendingMetadataEdit = null
                                viewModel.modifierMetadonnees(
                                    song.id,
                                    titre,
                                    artiste,
                                    album,
                                    genre,
                                    renameFileToTitle = payload.renameFileToTitle,
                                    releaseType = typeSortie,
                                    releaseTypeModifie = true
                                )
                            }
                        }
                    )
                } else {
                    viewModel.modifierMetadonnees(song.id, titre, artiste, album, genre, artworkUri, releaseType = typeSortie, releaseTypeModifie = true)
                }
            },
            onReset = { viewModel.reinitialiserMetadonnees(song.id) }
        )
    }

    songPourPlaylist?.let { song ->
        AddToPlaylistDialog(
            playlists = playlists,
            onDismiss = { songPourPlaylist = null },
            onSelect = { playlist ->
                viewModel.ajouterSongPlaylist(playlist.id, song)
                songPourPlaylist = null
            },
            onCreer = { nom ->
                viewModel.creerPlaylistEtAjouter(nom, song)
            }
        )
    }

    songPourParoles?.let { song ->
        val estCourante = currentSong?.id == song.id
        LyricsEditDialog(
            titreMorceau = song.title,
            contenuInitial = parolesInitiales,
            onDismiss = { songPourParoles = null },
            onSave = { contenu ->
                viewModel.enregistrerParoles(song.id, contenu)
            },
            estChansonCourante = estCourante,
            positionMs = if (estCourante) currentPositionMs else 0L,
            dureeMs = if (estCourante) durationMs.takeIf { it > 0L } ?: song.durationMs else song.durationMs,
            enLecture = estCourante && isPlaying,
            onBasculerLecture = {
                if (currentSong?.id == song.id) {
                    viewModel.togglePlayPause()
                } else {
                    viewModel.playSong(song)
                }
            },
            onSeek = { position ->
                if (currentSong?.id == song.id) viewModel.seekTo(position)
            }
        )
    }

    songPourSonnerie?.let { song ->
        AlertDialog(
            onDismissRequest = { songPourSonnerie = null },
            containerColor = KintanaNoirSurface,
            title = { Text("Définir comme sonnerie ?", color = KintanaOr, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "La chanson « ${song.title} » sera copiée dans la collection Sonneries de l’appareil puis proposée comme sonnerie d’appel. Android peut demander l’autorisation de modifier ce réglage système.",
                    color = KintanaGrisTexte
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val currentActivity = activity
                    if (currentActivity == null) {
                        songPourSonnerie = null
                    } else if (Settings.System.canWrite(currentActivity)) {
                        songPourSonnerie = null
                        viewModel.setAsRingtone(song)
                    } else {
                        ringtoneSettingsLauncher.launch(
                            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${currentActivity.packageName}"))
                        )
                    }
                }) { Text("Continuer", color = KintanaOr, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { songPourSonnerie = null }) { Text("Annuler", color = KintanaGrisTexte) }
            }
        )
    }

    doubtProposal?.let { doubt ->
        AlertDialog(
            onDismissRequest = { viewModel.ignorerPropositionDoute() },
            containerColor = KintanaNoirSurface,
            title = { Text("Permets-moi d’en douter", color = KintanaOr, fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Source : ${doubt.source} · Confiance : ${doubt.confidence}",
                        color = KintanaOr,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (!doubt.proposedArtworkUrl.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            coil.compose.AsyncImage(
                                model = doubt.currentArtworkUri,
                                contentDescription = "Pochette actuelle",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(56.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(KintanaNoirBordure)
                            )
                            Text("→", color = KintanaOr, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            coil.compose.AsyncImage(
                                model = doubt.proposedArtworkUrl,
                                contentDescription = "Nouvelle pochette proposée",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(56.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(KintanaNoirBordure)
                            )
                            Text("Pochette", color = KintanaGrisTexte, fontSize = 11.sp)
                        }
                    }
                    if (doubt.proposedTitle != doubt.currentTitle) {
                        Text("Titre : « ${doubt.currentTitle} » → « ${doubt.proposedTitle} »", color = KintanaBlanc, fontSize = 13.sp)
                    }
                    if (doubt.proposedArtist != doubt.currentArtist) {
                        Text("Artiste : ${doubt.currentArtist} → ${doubt.proposedArtist}", color = KintanaBlanc, fontSize = 13.sp)
                    }
                    if (doubt.proposedAlbum != doubt.currentAlbum) {
                        Text("Album : ${doubt.currentAlbum} → ${doubt.proposedAlbum}", color = KintanaBlanc, fontSize = 13.sp)
                    }
                    if (doubt.proposedGenre != doubt.currentGenre) {
                        Text("Genre : ${doubt.currentGenre} → ${doubt.proposedGenre}", color = KintanaBlanc, fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.accepterPropositionDoute { request ->
                        val mediaUri = request.contentUri?.takeIf {
                            it.scheme == "content" && it.authority == "media"
                        }
                        val mustRequestPermission = MediaStoreWritePermission.isRequired(
                            Build.VERSION.SDK_INT,
                            mediaUri?.scheme,
                            mediaUri?.authority
                        )
                        val writeRequest = if (mustRequestPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            activity?.let { currentActivity ->
                                runCatching {
                                    MediaStore.createWriteRequest(currentActivity.contentResolver, listOf(mediaUri!!))
                                }.getOrNull()
                            }
                        } else null

                        if (writeRequest != null) {
                            pendingIdentifiedTagWrite = request
                            val launched = runCatching {
                                mediaStoreWriteLauncher.launch(
                                    IntentSenderRequest.Builder(writeRequest.intentSender).build()
                                )
                            }.isSuccess
                            if (!launched) {
                                pendingIdentifiedTagWrite = null
                                viewModel.ecrireTagsIdentification(request, allowMediaStoreWrite = false)
                            }
                        } else {
                            viewModel.ecrireTagsIdentification(request, allowMediaStoreWrite = false)
                        }
                    }
                }) {
                    Text("Accepter", color = KintanaOr, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.ignorerPropositionDoute() }) {
                    Text("Ignorer", color = KintanaGrisTexte)
                }
            }
        )
    }

    if (fileOuverte) {
        QueueBottomSheet(
            file = queue,
            indexCourant = queueIndex,
            libelle = queueLabel,
            tiragePondereActif = tiragePondereActif,
            modeLecture = modeLecture,
            modeRepetition = modeRepetition,
            manualQueueActive = manualQueueActive,
            remainingCount = remainingQueueCount,
            onDismiss = { fileOuverte = false },
            onSelect = { index ->
                viewModel.jouerDepuisFile(index)
                fileOuverte = false
            },
            onVider = { viewModel.viderFile() },
            onMove = { from, to -> viewModel.deplacerDansLaFile(from, to) },
            onRemove = { song -> viewModel.retirerDeLaFile(song.id) },
            onRestore = { song, index -> viewModel.restaurerDansLaFile(song, index) }
        )
    }
}
