package com.omik.myapplication

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
import com.omik.myapplication.ui.screens.EcranMusique
import com.omik.myapplication.ui.screens.EcranNotes
import com.omik.myapplication.ui.screens.EcranParametres
import com.omik.myapplication.ui.screens.EcranVideo
import com.omik.myapplication.ui.theme.KintanaNoirFond
import com.omik.myapplication.ui.theme.KintanaTheme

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

        demanderPermissions()

        setContent {
            val themeMode by viewModel.themeMode.collectAsState()
            KintanaTheme(themeMode = themeMode) {
                KintanaApp(viewModel = viewModel)
            }
        }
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
fun KintanaApp(viewModel: MainViewModel) {
    val songs by viewModel.songs.collectAsState()
    val videos by viewModel.videos.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val playlistSelectionnee by viewModel.playlistSelectionnee.collectAsState()
    val songsPlaylistSelectionnee by viewModel.songsPlaylistSelectionnee.collectAsState()

    val currentSong by viewModel.currentSong.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val currentPositionMs by viewModel.currentPositionMs.collectAsState()
    val durationMs by viewModel.durationMs.collectAsState()
    val modeLecture by viewModel.modeLecture.collectAsState()
    val modeRepetition by viewModel.modeRepetition.collectAsState()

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
                        onRenommerPlaylist = { id, nom -> viewModel.renommerPlaylist(id, nom) },
                        onSupprimerPlaylist = { viewModel.supprimerPlaylist(it) },
                        onRetirerDePlaylist = { playlistId, songId ->
                            viewModel.retirerSongPlaylist(playlistId, songId)
                        },
                        onRefresh = { viewModel.rechargerBibliotheque() },
                        onOpenSettings = { viewModel.ouvrirParametres() }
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
                        onOpenSettings = { viewModel.ouvrirParametres() }
                    )

                    2 -> EcranNotes(
                        songs = songs,
                        onSongClick = { viewModel.playSong(it) },
                        onRatingChange = { songId, rating -> viewModel.setRating(songId, rating) },
                        onOpenSettings = { viewModel.ouvrirParametres() }
                    )

                    else -> EcranParametres(
                        themeMode = themeMode,
                        crossfadeActif = crossfadeActif,
                        crossfadeDureeSec = crossfadeDureeSec,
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
                        onRefresh = { viewModel.rechargerBibliotheque() },
                        onBackClick = { viewModel.fermerParametres() }
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = isNowPlayingExpanded && currentSong != null,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it })
        ) {
            EcranEnCours(
                song = currentSong,
                isPlaying = isPlaying,
                currentPositionMs = currentPositionMs,
                durationMs = durationMs,
                modeLecture = modeLecture,
                modeRepetition = modeRepetition,
                paroles = lyrics,
                nombreFile = queue.size,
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
                onModifierParoles = { ouvrirEditionParoles(it) }
            )
        }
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
                viewModel.modifierMetadonnees(song.id, titre, artiste, album, genre, artworkUri)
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
            onVider = { viewModel.viderFile() }
        )
    }
}
