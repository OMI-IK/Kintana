package com.omik.myapplication

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.omik.myapplication.data.model.Song
import com.omik.myapplication.ui.MainViewModel
import com.omik.myapplication.ui.components.AddToPlaylistDialog
import com.omik.myapplication.ui.components.KintanaBottomNavBar
import com.omik.myapplication.ui.components.LyricsEditDialog
import com.omik.myapplication.ui.components.MetadataEditDialog
import com.omik.myapplication.ui.components.MiniPlayerBar
import com.omik.myapplication.ui.components.QueueBottomSheet
import com.omik.myapplication.ui.screens.EcranEnCours
import com.omik.myapplication.ui.screens.EcranEnCoursActions
import com.omik.myapplication.ui.screens.EcranMusique
import com.omik.myapplication.ui.screens.EcranNotes
import com.omik.myapplication.ui.screens.EcranParametres
import com.omik.myapplication.ui.screens.EcranVideo
import com.omik.myapplication.ui.theme.KintanaNoirFond
import com.omik.myapplication.ui.theme.KintanaNoirSurface
import com.omik.myapplication.ui.theme.KintanaNoirBordure
import com.omik.myapplication.ui.theme.KintanaOr
import com.omik.myapplication.ui.theme.KintanaBlanc
import com.omik.myapplication.ui.theme.KintanaGrisTexte
import com.omik.myapplication.ui.theme.KintanaTheme
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class PendingMetadataEdit(
    val songId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val artworkUri: Uri?
)

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions.values.any { it }
        if (granted) {
            viewModel.rechargerBibliotheque()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val driveResolutionLauncher = viewModel.driveAuthorizationManager
            .registerResolutionLauncher(this) { outcome ->
                viewModel.onDriveAuthorizationResult(outcome)
            }
        viewModel.setDriveResolutionRequester { request -> driveResolutionLauncher.launch(request) }

        setContent {
            val themeMode by viewModel.themeMode.collectAsState()
            KintanaTheme(themeMode = themeMode) {
                var afficherEcranDemarrage by remember { mutableStateOf(true) }
                LaunchedEffect(Unit) {
                    delay(1_400L)
                    afficherEcranDemarrage = false
                    delay(150L)
                    demanderPermissions()
                }
                if (afficherEcranDemarrage) {
                    KintanaSplashScreen()
                } else {
                    KintanaApp(viewModel = viewModel)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onActivityResumed()
    }

    private fun demanderPermissions() {
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.READ_MEDIA_VIDEO
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        val allGranted = permissions.all {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }

        if (!allGranted) {
            permissionLauncher.launch(permissions)
        } else {
            viewModel.rechargerBibliotheque()
        }
    }
}

@Composable
private fun KintanaSplashScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF7F3EA))
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(R.drawable.kintana_wordmark),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .widthIn(max = 340.dp)
                .fillMaxWidth()
                .aspectRatio(1509f / 494f)
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.slogan),
            modifier = Modifier.fillMaxWidth(),
            color = Color(0xFF111B27),
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun KintanaApp(viewModel: MainViewModel) {
    val activity = LocalContext.current as? Activity
    val songs by viewModel.songs.collectAsState()
    val videos by viewModel.videos.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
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
    val selectedSubTab by viewModel.selectedSubTab.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val isNowPlayingExpanded by viewModel.isNowPlayingExpanded.collectAsState()

    val queue by viewModel.queue.collectAsState()
    val queueIndex by viewModel.queueIndex.collectAsState()
    val queueLabel by viewModel.queueLabel.collectAsState()
    val lyrics by viewModel.lyrics.collectAsState()

    val currentVideo by viewModel.currentVideo.collectAsState()
    val isVideoPlaying by viewModel.isVideoPlaying.collectAsState()
    val videoPositionMs by viewModel.videoPositionMs.collectAsState()
    val videoDurationMs by viewModel.videoDurationMs.collectAsState()
    val videoError by viewModel.videoError.collectAsState()

    val themeMode by viewModel.themeMode.collectAsState()
    val crossfadeActif by viewModel.crossfadeActif.collectAsState()
    val crossfadeDureeSec by viewModel.crossfadeDureeSec.collectAsState()
    val equalizerEnabled by viewModel.equalizerEnabled.collectAsState()
    val equalizerBandsDb by viewModel.equalizerBandsDb.collectAsState()
    val identificationAuto by viewModel.identificationAuto.collectAsState()
    val geminiAudioActif by viewModel.geminiAudioActif.collectAsState()
    val geminiKeyConfigured by viewModel.geminiKeyConfigured.collectAsState()
    val propositionIdentification by viewModel.propositionIdentification.collectAsState()
    val compteGoogle by viewModel.googleAccountEmail.collectAsState()
    val sauvegardeEnCours by viewModel.sauvegardeEnCours.collectAsState()
    val messageSauvegarde by viewModel.messageSauvegarde.collectAsState()

    val drawerState = androidx.compose.material3.rememberDrawerState(
        initialValue = androidx.compose.material3.DrawerValue.Closed
    )
    val uiScope = rememberCoroutineScope()
    var afficherAPropos by remember { mutableStateOf(false) }
    val ouvrirTiroirProfil: () -> Unit = { uiScope.launch { drawerState.open() } }

    var songMetadonnees by remember { mutableStateOf<Song?>(null) }
    var pochetteSelectionnee by remember(songMetadonnees?.id) { mutableStateOf<Uri?>(null) }
    var songPourPlaylist by remember { mutableStateOf<Song?>(null) }
    var songPourParoles by remember { mutableStateOf<Song?>(null) }
    var parolesInitiales by remember { mutableStateOf("") }
    var fileOuverte by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) pochetteSelectionnee = uri }
    var pendingMetadataEdit by remember { mutableStateOf<PendingMetadataEdit?>(null) }
    val mediaStoreWriteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val pending = pendingMetadataEdit
        pendingMetadataEdit = null
        pending?.let {
            viewModel.modifierMetadonnees(
                songId = it.songId,
                titre = it.title,
                artiste = it.artist,
                album = it.album,
                genre = it.genre,
                artworkUri = it.artworkUri,
                allowMediaStoreWrite = result.resultCode == Activity.RESULT_OK
            )
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.uiMessages.collect { message -> snackbarHostState.showSnackbar(message) }
    }

    fun ouvrirEditionParoles(song: Song) {
        songPourParoles = song
        parolesInitiales = ""
        viewModel.chargerParolesBrutes(song.id) { contenu -> parolesInitiales = contenu }
    }

    BackHandler(enabled = isNowPlayingExpanded) {
        viewModel.setNowPlayingExpanded(false)
    }
    BackHandler(enabled = currentTab == 3) {
        viewModel.fermerParametres()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(KintanaNoirFond)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            scrimColor = Color.Black.copy(alpha = 0.62f),
            drawerContent = {
                ModalDrawerSheet(drawerContainerColor = KintanaNoirSurface) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 28.dp)
                    ) {
                        Text("KINTANA", color = KintanaOr, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(5.dp))
                        Text("L’aléatoire qui connaît tes goûts.", color = KintanaGrisTexte, fontSize = 12.sp)
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(KintanaNoirBordure))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                uiScope.launch {
                                    drawerState.close()
                                    viewModel.ouvrirParametres()
                                }
                            }
                            .padding(horizontal = 22.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.Icon(Icons.Default.Person, contentDescription = null, tint = KintanaOr)
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text("Compte de sauvegarde Drive", color = KintanaBlanc, fontSize = 15.sp)
                            Text(
                                text = compteGoogle ?: "Connexion Google à configurer dans Réglages",
                                color = KintanaGrisTexte,
                                fontSize = 11.sp
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                uiScope.launch {
                                    drawerState.close()
                                    viewModel.ouvrirParametres()
                                }
                            }
                            .padding(horizontal = 22.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.Icon(Icons.Default.Settings, contentDescription = null, tint = KintanaOr)
                        Spacer(Modifier.width(16.dp))
                        Text("Réglages", color = KintanaBlanc, fontSize = 15.sp)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                uiScope.launch { drawerState.close() }
                                afficherAPropos = true
                            }
                            .padding(horizontal = 22.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.Icon(Icons.Default.Info, contentDescription = null, tint = KintanaOr)
                        Spacer(Modifier.width(16.dp))
                        Text("À propos", color = KintanaBlanc, fontSize = 15.sp)
                    }
                }
            }
        ) {
        Scaffold(
            containerColor = KintanaNoirFond,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(KintanaNoirFond)
                ) {
                    if (currentSong != null && !isNowPlayingExpanded) {
                        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            MiniPlayerBar(
                                song = currentSong!!,
                                isPlaying = isPlaying,
                                onPlayPauseClick = { viewModel.togglePlayPause() },
                                onClick = { viewModel.setNowPlayingExpanded(true) }
                            )
                        }
                    }

                    KintanaBottomNavBar(
                        selectedTab = currentTab,
                        onTabSelected = { viewModel.selectTab(it) }
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (currentTab) {
                    0 -> EcranMusique(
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
                        onRefresh = { viewModel.rechargerBibliotheque() },
                        onOpenSettings = ouvrirTiroirProfil,
                        onClassifyManually = { ids, classification ->
                            viewModel.classerManuellement(ids, classification)
                        }
                    )

                    1 -> EcranVideo(
                        videos = videos,
                        currentVideo = currentVideo,
                        isPlaying = isVideoPlaying,
                        currentPositionMs = videoPositionMs,
                        durationMs = videoDurationMs,
                        errorMessage = videoError,
                        player = viewModel.videoPlayer,
                        onVideoClick = { viewModel.playVideo(it) },
                        onPlayPauseClick = { viewModel.toggleVideoPlayPause() },
                        onPreviousClick = { viewModel.jouerVideoPrecedente() },
                        onNextClick = { viewModel.jouerVideoSuivante() },
                        onSeekTo = { viewModel.seekVideoTo(it) },
                        onOpenSettings = ouvrirTiroirProfil
                    )

                    2 -> EcranNotes(
                        songs = songs,
                        onSongClick = { viewModel.playSong(it) },
                        onRatingChange = { songId, rating -> viewModel.setRating(songId, rating) },
                        onOpenSettings = ouvrirTiroirProfil
                    )

                    else -> EcranParametres(
                        themeMode = themeMode,
                        crossfadeActif = crossfadeActif,
                        crossfadeDureeSec = crossfadeDureeSec,
                        equalizerEnabled = equalizerEnabled,
                        equalizerBandsDb = equalizerBandsDb,
                        identificationAuto = identificationAuto,
                        geminiAudioActif = geminiAudioActif,
                        geminiKeyConfigured = geminiKeyConfigured,
                        totalSongs = songs.size,
                        totalAlbums = songs.map { it.album }.distinct().size,
                        totalArtistes = songs.map { it.artist }.distinct().size,
                        totalGenres = songs.map { it.genre }.distinct().size,
                        totalVideos = videos.size,
                        totalPlaylists = playlists.size,
                        totalNotes = songs.count { it.isRated },
                        totalNonNotes = songs.count { !it.isRated },
                        onThemeChange = { viewModel.setThemeMode(it) },
                        onCrossfadeToggle = { viewModel.setCrossfadeActif(it) },
                        onCrossfadeDureeChange = { viewModel.setCrossfadeDureeSec(it) },
                        onEqualizerEnabledChange = { viewModel.setEqualizerEnabled(it) },
                        onEqualizerBandChange = { index, db -> viewModel.setEqualizerBandDb(index, db) },
                        onIdentificationAutoChange = { viewModel.setIdentificationAuto(it) },
                        onGeminiAudioChange = { viewModel.setGeminiAudioActif(it) },
                        onSaveGeminiKey = { viewModel.enregistrerCleGemini(it) },
                        onDeleteGeminiKey = { viewModel.supprimerCleGemini() },
                        onRefresh = { viewModel.rechargerBibliotheque() },
                        onBackClick = { viewModel.fermerParametres() },
                        compteGoogle = compteGoogle,
                        sauvegardeEnCours = sauvegardeEnCours,
                        messageSauvegarde = messageSauvegarde,
                        onConnexionGoogle = { activity?.let(viewModel::connecterGoogle) },
                        onDeconnexionGoogle = { viewModel.deconnecterGoogle() },
                        onSauvegarderDrive = { viewModel.sauvegarderSurDrive() },
                        onRestaurerDrive = { viewModel.restaurerDepuisDrive() }
                    )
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
                nombreFile = queue.size,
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
                    onQueueClick = { fileOuverte = true },
                    onLireEnsuite = { viewModel.lireEnsuite(it) },
                    onAjouterFile = { viewModel.ajouterFileAttente(it) },
                    onAjouterPlaylist = { songPourPlaylist = it },
                    onModifierMetadonnees = { songMetadonnees = it },
                    onModifierParoles = { ouvrirEditionParoles(it) },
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

    if (afficherAPropos) {
        AlertDialog(
            onDismissRequest = { afficherAPropos = false },
            title = { Text("À propos de KINTANA", color = KintanaOr, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        "KINTANA organise et lit votre bibliothèque musicale locale, même hors ligne. Vos fichiers restent sur l’appareil.\n\nL’aléatoire qui connaît tes goûts.",
                        color = KintanaBlanc
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Notez vos morceaux pour guider la lecture intelligente; les titres non notés restent dans le mélange. Vous pouvez aussi gérer la file, les paroles, les catégories Podcast/Classique/Instrumental, le fondu enchaîné et l’égaliseur.",
                        color = KintanaBlanc
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Les corrections manuelles de titre, artiste, album, genre et pochette sont écrites dans les tags du fichier lorsque le format et les autorisations Android le permettent.",
                        color = KintanaBlanc
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "La reconnaissance musicale est facultative. AcoustID reçoit une empreinte audio, pas le fichier; Gemini est une option séparée qui peut envoyer l’audio après consentement, sur Wi-Fi validé.",
                        color = KintanaBlanc
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "La connexion Google sert actuellement aux sauvegardes manuelles de notes et de préférences dans Drive; les fichiers audio et les corrections locales de métadonnées ne sont pas inclus. Un compte KINTANA complet est une évolution future.",
                        color = KintanaBlanc
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { afficherAPropos = false }) { Text("Fermer", color = KintanaOr) }
            },
            containerColor = KintanaNoirSurface
        )
    }

    val proposition = propositionIdentification
    if (proposition != null && currentTab != 3 && songMetadonnees == null &&
        songPourPlaylist == null && songPourParoles == null && !fileOuverte
    ) {
        AlertDialog(
            onDismissRequest = { viewModel.ignorerPropositionIdentification() },
            title = { Text("Morceau identifié ?") },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Text("Pour « ${proposition.titreActuel} », choisissez une proposition à vérifier. Une chanson peut figurer sur plusieurs disques. Seuls les champs incomplets dans KINTANA seront remplis ; le fichier audio restera intact.")
                    Text("Source : ${proposition.sourceLabel}. ${proposition.explication}")
                    proposition.suggestions.forEachIndexed { index, suggestion ->
                        val type = when (suggestion.releaseGroupType) {
                            "Album" -> "Album"
                            "Single" -> "Single"
                            "Inconnu" -> "Type inconnu"
                            else -> suggestion.releaseGroupType
                        }
                        val evidence = if (proposition.sourceLabel == "AcoustID") {
                            "Correspondance par empreinte : ${(suggestion.score * 100).toInt().coerceIn(0, 100)} %"
                        } else "Fiche catalogue MusicBrainz — proposition IA à confirmer"
                        TextButton(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { viewModel.appliquerPropositionIdentification(index) }
                        ) {
                            Text("${suggestion.title} — ${suggestion.artist}\n$type : ${suggestion.releaseGroup}\n$evidence")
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
            onPickArtwork = {
                photoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onDismiss = { songMetadonnees = null },
            onSave = { titre, artiste, album, genre, artworkUri ->
                val source = song.path?.let(::File)
                val sourceInscriptible = source?.let {
                    it.isFile && it.canWrite() && it.parentFile?.canWrite() == true
                } == true
                val mediaUri = song.contentUri?.takeIf {
                    it.scheme == "content" && it.authority == "media"
                }
                val payload = PendingMetadataEdit(song.id, titre, artiste, album, genre, artworkUri)
                val writeRequest = if (
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !sourceInscriptible && mediaUri != null
                ) {
                    activity?.let { currentActivity ->
                        runCatching { MediaStore.createWriteRequest(currentActivity.contentResolver, listOf(mediaUri)) }.getOrNull()
                    }
                } else null

                if (writeRequest != null) {
                    pendingMetadataEdit = payload
                    val launched = runCatching {
                        mediaStoreWriteLauncher.launch(IntentSenderRequest.Builder(writeRequest.intentSender).build())
                    }.isSuccess
                    if (!launched) {
                        pendingMetadataEdit = null
                        viewModel.modifierMetadonnees(song.id, titre, artiste, album, genre, artworkUri)
                    }
                } else {
                    viewModel.modifierMetadonnees(song.id, titre, artiste, album, genre, artworkUri)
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
        LyricsEditDialog(
            titreMorceau = song.title,
            contenuInitial = parolesInitiales,
            onDismiss = { songPourParoles = null },
            onSave = { contenu ->
                viewModel.enregistrerParoles(song.id, contenu)
            }
        )
    }

    if (fileOuverte) {
        QueueBottomSheet(
            file = queue,
            indexCourant = queueIndex,
            libelle = queueLabel,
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
