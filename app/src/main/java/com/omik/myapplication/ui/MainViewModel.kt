package com.omik.myapplication.ui

import android.app.Application
import android.content.ComponentName
import android.media.MediaScannerConnection
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.omik.myapplication.data.db.KintanaDb
import com.omik.myapplication.data.lyrics.LyricsRepository
import com.omik.myapplication.data.metadata.AudioTagWriter
import com.omik.myapplication.data.model.LyricsUiState
import com.omik.myapplication.data.model.ModeLecture
import com.omik.myapplication.data.model.ModeRepetition
import com.omik.myapplication.data.model.Playlist
import com.omik.myapplication.data.model.Song
import com.omik.myapplication.data.model.Video
import com.omik.myapplication.data.scanner.MediaStoreScanner
import com.omik.myapplication.data.settings.PreferencesKintana
import com.omik.myapplication.engine.OrchestrateurLecture
import com.omik.myapplication.player.PlaybackService
import com.omik.myapplication.ui.theme.ThemeMode
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val db = KintanaDb.getInstance(application)
    private val scanner = MediaStoreScanner(application)
    private val orchestrateur = OrchestrateurLecture(application)
    private val preferences = PreferencesKintana(application)

    // Réglages persistants
    val themeMode = preferences.themeMode
    val crossfadeActif = preferences.crossfadeActif
    val crossfadeDureeSec = preferences.crossfadeDureeSec
    val ponderationNotes = preferences.ponderationNotes
    val antiRepetition = preferences.antiRepetition
    val decouvertePrioritaire = preferences.decouvertePrioritaire

    // Bibliothèque
    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs = _songs.asStateFlow()

    private val _videos = MutableStateFlow<List<Video>>(emptyList())
    val videos = _videos.asStateFlow()

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists = _playlists.asStateFlow()

    private val _playlistSelectionnee = MutableStateFlow<Playlist?>(null)
    val playlistSelectionnee = _playlistSelectionnee.asStateFlow()

    private val _songsPlaylistSelectionnee = MutableStateFlow<List<Song>>(emptyList())
    val songsPlaylistSelectionnee = _songsPlaylistSelectionnee.asStateFlow()

    // Lecture audio
    private val _currentSong = MutableStateFlow<Song?>(null)
    val currentSong = _currentSong.asStateFlow()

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

    // Navigation
    private val _currentTab = MutableStateFlow(0) // 0 Musique, 1 Vidéos, 2 Mes notes, 3 Paramètres
    val currentTab = _currentTab.asStateFlow()
    private var tabAvantParametres = 0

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

    // Examen mensuel (0,5 étoile)
    private val _examenMensuelActif = MutableStateFlow(false)
    val examenMensuelActif = _examenMensuelActif.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var pollingJob: Job? = null
    private var videoPollingJob: Job? = null
    private var lyricsJob: Job? = null
    private var crossfadePreparationJob: Job? = null
    private var crossfadeFadeJob: Job? = null

    /** Évite d'enregistrer plusieurs fois l'écoute à 50 % pour la même piste. */
    private var ecoute50Comptabilisee = false

    /** Identifiant de la dernière piste finalisée (historique / insistance). */
    private var chansonFinaliseeId: Long? = null

    /** Morceau demandé avant que le MediaController soit connecté. */
    private var morceauEnAttente: Song? = null

    private var crossfadeTarget: Song? = null
    private var crossfadeReadyToCommit = false
    private var crossfadeAttemptTrackId: Long? = null

    private val crossfadePlayerDelegate = lazy {
        ExoPlayer.Builder(getApplication()).build().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                false
            )
            volume = 0f
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    val titre = crossfadeTarget?.title ?: "ce morceau"
                    _uiMessages.tryEmit(
                        "Crossfade impossible pour « $titre » : le décodeur n'a pas pu ouvrir ce format. Lecture normale conservée."
                    )
                    annulerCrossfade()
                }
            })
        }
    }
    private val crossfadePlayer: ExoPlayer by crossfadePlayerDelegate

    private val exoVideoPlayer: ExoPlayer by lazy {
        ExoPlayer.Builder(getApplication()).build().apply {
            addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    _isVideoPlaying.value = isPlaying
                    if (isPlaying) demarrerPollingVideo() else arreterPollingVideo()
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) jouerVideoSuivante()
                }

                override fun onPlayerError(error: PlaybackException) {
                    _videoError.value = messageErreurVideo(error)
                    _isVideoPlaying.value = false
                }
            })
        }
    }

    val videoPlayer: ExoPlayer get() = exoVideoPlayer

    init {
        initialiserMediaController()
        rechargerBibliotheque()
        rechargerPlaylists()
    }

    /* =========================================================================
     * CONNEXION AU LECTEUR AUDIO
     * ========================================================================= */

    private fun initialiserMediaController() {
        val sessionToken = SessionToken(
            getApplication(),
            ComponentName(getApplication(), PlaybackService::class.java)
        )
        controllerFuture = MediaController.Builder(getApplication(), sessionToken).buildAsync()
        controllerFuture?.addListener(
            {
                controller = controllerFuture?.get()
                controller?.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        _isPlaying.value = isPlaying
                        if (crossfadeTarget != null && crossfadePlayerDelegate.isInitialized()) {
                            if (isPlaying) crossfadePlayer.play() else crossfadePlayer.pause()
                        }
                        if (isPlaying) {
                            synchroniserEtatDepuisControleur()
                            demarrerPollingPosition()
                        } else arreterPollingPosition()
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        synchroniserEtatDepuisControleur(mediaItem)
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_ENDED) gererFinDeMorceau()
                    }
                })
                synchroniserEtatDepuisControleur()

                morceauEnAttente?.let { enAttente ->
                    morceauEnAttente = null
                    lecteurMorceau(enAttente)
                }
            },
            MoreExecutors.directExecutor()
        )
    }

    /* =========================================================================
     * BIBLIOTHÈQUE
     * ========================================================================= */

    fun rechargerBibliotheque() {
        viewModelScope.launch(Dispatchers.IO) {
            val nouvellesChansons = scanner.scanSongs()
            val chansonEnCours = _currentSong.value
            val chansonsAvecLectureEnCours = if (
                chansonEnCours != null && nouvellesChansons.none { it.id == chansonEnCours.id }
            ) nouvellesChansons + chansonEnCours else nouvellesChansons
            _songs.value = chansonsAvecLectureEnCours
            _videos.value = scanner.scanVideos()
            verifierExamenMensuel(chansonsAvecLectureEnCours)
            rechargerPlaylistsInterne()
            rafraichirPlaylistSelectionnee()
        }
    }

    private fun verifierExamenMensuel(allSongs: List<Song>) {
        _examenMensuelActif.value = allSongs.any { it.rating == 0.5f }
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
            liste.shuffled()
        } else liste
        val nouveauDepart = ordonnee.indexOfFirst { it.id == liste[depart].id }.coerceAtLeast(0)

        _queue.value = ordonnee
        _queueIndex.value = nouveauDepart
        _queueLabel.value = libelle
        lecteurMorceau(ordonnee[nouveauDepart])
    }

    private fun synchroniserEtatDepuisControleur(mediaItem: MediaItem? = controller?.currentMediaItem) {
        val ctrl = controller ?: return
        val item = mediaItem ?: return
        val id = item.mediaId.toLongOrNull() ?: return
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
        if (_queue.value.none { it.id == chanson.id }) {
            _queue.value = _queue.value + chanson
            _queueIndex.value = _queue.value.lastIndex
            if (_queueLabel.value.isBlank()) _queueLabel.value = "En cours"
        } else {
            _queueIndex.value = _queue.value.indexOfFirst { it.id == chanson.id }
        }
        _durationMs.value = ctrl.duration.takeIf { it > 0 } ?: chanson.durationMs
        _currentPositionMs.value = ctrl.currentPosition.coerceAtLeast(0)
        _isPlaying.value = ctrl.isPlaying
        if (ancienId != chanson.id) {
            ecoute50Comptabilisee = false
            chansonFinaliseeId = null
            chargerParoles(chanson)
        }
    }

    private fun lecteurMorceau(song: Song, startPositionMs: Long = 0L) {
        val ancienne = _currentSong.value
        annulerCrossfade()
        if (ancienne?.id != song.id) crossfadeAttemptTrackId = null
        if (ancienne != null && ancienne.id != song.id) {
            finaliserChanson(ancienne)
        }

        _currentSong.value = song
        ecoute50Comptabilisee = false
        chansonFinaliseeId = null
        _isPlaying.value = true
        _durationMs.value = song.durationMs
        _currentPositionMs.value = startPositionMs.coerceAtLeast(0)
        chargerParoles(song)

        if (_isVideoPlaying.value) exoVideoPlayer.pause()

        val ctrl = controller
        if (ctrl == null) {
            morceauEnAttente = song
            return
        }

        val item = MediaItem.Builder()
            .setMediaId(song.id.toString())
            .setUri(song.contentUri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(song.title)
                    .setArtist(song.artist)
                    .setAlbumTitle(song.album)
                    .setArtworkUri(song.albumArtUri)
                    .build()
            )
            .build()

        ctrl.volume = 1f
        ctrl.setMediaItem(item, startPositionMs.coerceAtLeast(0))
        ctrl.prepare()
        ctrl.play()
        demarrerPollingPosition()
    }

    fun togglePlayPause() {
        controller?.let {
            if (it.isPlaying) {
                it.pause()
                if (crossfadeTarget != null) crossfadePlayer.pause()
            } else {
                it.play()
                if (crossfadeTarget != null) crossfadePlayer.play()
            }
            _isPlaying.value = it.isPlaying
        }
    }

    fun seekTo(positionMs: Long) {
        annulerCrossfade()
        crossfadeAttemptTrackId = null
        controller?.seekTo(positionMs)
        _currentPositionMs.value = positionMs
    }

    fun jouerSuivante(auto: Boolean = false) {
        val courante = _currentSong.value ?: return

        if (auto && _modeRepetition.value == ModeRepetition.REPETER_MORCEAU) {
            seekTo(0)
            controller?.play()
            return
        }

        val file = _queue.value
        val index = _queueIndex.value

        when (_modeLecture.value) {
            ModeLecture.DANS_LORDRE -> {
                if (index + 1 < file.size) {
                    _queueIndex.value = index + 1
                    lecteurMorceau(file[index + 1])
                } else if (_modeRepetition.value == ModeRepetition.REPETER_FILE && file.isNotEmpty()) {
                    _queueIndex.value = 0
                    lecteurMorceau(file[0])
                } else if (auto) {
                    _isPlaying.value = false
                }
            }

            ModeLecture.ALEATOIRE,
            ModeLecture.SELON_MES_NOTES -> {
                val pool = when {
                    _modeRepetition.value == ModeRepetition.REPETER_FILE && file.isNotEmpty() -> file
                    _modeLecture.value == ModeLecture.SELON_MES_NOTES && _songs.value.isNotEmpty() -> _songs.value
                    file.size > 1 -> file
                    _songs.value.isNotEmpty() -> _songs.value
                    else -> listOf(courante)
                }
                if (pool.isEmpty()) return

                viewModelScope.launch(Dispatchers.IO) {
                    val suivante = orchestrateur.choisirSuivante(
                        mode = _modeLecture.value,
                        bibliotheque = pool,
                        chansonCourante = courante,
                        fileEnCours = file,
                        k = 1.0,
                        antiRepetition = true,
                        decouvertePrioritaire = true
                    )
                    if (suivante != null) {
                        launch(Dispatchers.Main) {
                            if (suivante.id == courante.id && pool.size == 1) {
                                seekTo(0)
                                controller?.play()
                            } else if (
                                _modeRepetition.value == ModeRepetition.REPETER_FILE &&
                                _queue.value.any { it.id == suivante.id }
                            ) {
                                _queueIndex.value = _queue.value.indexOfFirst { it.id == suivante.id }
                                lecteurMorceau(suivante)
                            } else {
                                val nouvelleFile = _queue.value + suivante
                                _queue.value = nouvelleFile
                                _queueIndex.value = nouvelleFile.lastIndex
                                lecteurMorceau(suivante)
                            }
                        }
                    }
                }
            }
        }
    }

    fun jouerPrecedente() {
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

    private fun gererFinDeMorceau() {
        val courante = _currentSong.value ?: return
        finaliserChanson(courante)

        if (crossfadeReadyToCommit && crossfadeTarget != null) {
            basculerVersMorceauFondu()
            return
        }
        if (crossfadeTarget != null) {
            _uiMessages.tryEmit("Crossfade non appliqué : le morceau suivant n'a pas fini de se précharger avant la fin du titre courant.")
        }
        annulerCrossfade()

        if (_modeRepetition.value == ModeRepetition.REPETER_MORCEAU) {
            seekTo(0)
            controller?.play()
            return
        }
        jouerSuivante(auto = true)
    }

    private fun finaliserChanson(song: Song) {
        if (chansonFinaliseeId == song.id) return
        chansonFinaliseeId = song.id
        viewModelScope.launch(Dispatchers.IO) {
            orchestrateur.finaliserMorceau(song)
        }
    }

    fun setRating(songId: Long, rating: Float) {
        viewModelScope.launch(Dispatchers.IO) {
            db.setRating(songId, rating)
            launch(Dispatchers.Main) {
                _songs.value = _songs.value.map {
                    if (it.id == songId) it.copy(rating = rating) else it
                }
                _queue.value = _queue.value.map {
                    if (it.id == songId) it.copy(rating = rating) else it
                }
                _songsPlaylistSelectionnee.value = _songsPlaylistSelectionnee.value.map {
                    if (it.id == songId) it.copy(rating = rating) else it
                }
                if (_currentSong.value?.id == songId) {
                    _currentSong.value = _currentSong.value?.copy(rating = rating)
                }
                verifierExamenMensuel(_songs.value)
            }
        }
    }

    fun setModeLecture(mode: ModeLecture) {
        if (_modeLecture.value != mode) {
            if (crossfadeTarget != null || crossfadePreparationJob?.isActive == true) annulerCrossfade()
            crossfadeAttemptTrackId = null
        }
        _modeLecture.value = mode
    }

    fun setModeRepetition(mode: ModeRepetition) {
        if (_modeRepetition.value != mode) {
            if (crossfadeTarget != null || crossfadePreparationJob?.isActive == true) annulerCrossfade()
            crossfadeAttemptTrackId = null
        }
        _modeRepetition.value = mode
    }

    fun cyclerModeRepetition() {
        setModeRepetition(_modeRepetition.value.suivant())
    }

    /* =========================================================================
     * FILE D'ATTENTE
     * ========================================================================= */

    fun ajouterFileAttente(song: Song) {
        val file = _queue.value
        if (file.none { it.id == song.id }) {
            _queue.value = file + song
            if (_queueIndex.value < 0) _queueIndex.value = 0
        }
    }

    fun lireEnsuite(song: Song) {
        val file = _queue.value.toMutableList()
        val existant = file.indexOfFirst { it.id == song.id }
        if (existant >= 0) file.removeAt(existant)
        if (_currentSong.value == null) {
            file.add(0, song)
            _queue.value = file
            _queueIndex.value = 0
            _queueLabel.value = "File d'attente"
            lecteurMorceau(song)
            return
        }
        val insertion = (_queueIndex.value + 1).coerceIn(0, file.size)
        file.add(insertion, song)
        _queue.value = file
    }

    fun retirerDeLaFile(songId: Long) {
        val file = _queue.value
        val index = file.indexOfFirst { it.id == songId }
        if (index < 0) return
        if (index == _queueIndex.value || songId == _currentSong.value?.id) return

        val nouvelle = file.toMutableList().apply { removeAt(index) }
        _queue.value = nouvelle
        if (index < _queueIndex.value) {
            _queueIndex.value = (_queueIndex.value - 1).coerceAtLeast(0)
        }
    }

    fun viderFile() {
        val courante = _currentSong.value
        if (courante == null) {
            _queue.value = emptyList()
            _queueIndex.value = -1
        } else {
            _queue.value = listOf(courante)
            _queueIndex.value = 0
        }
    }

    fun jouerDepuisFile(index: Int) {
        val file = _queue.value
        if (index !in file.indices) return
        _queueIndex.value = index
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
        artworkUri: Uri? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val ancienneSurcharge = db.getAllMetadataOverrides()[songId]
            val nouveauCheminPochette = artworkUri?.let { copierPochettePrivee(songId, it) }
            val cheminPochette = nouveauCheminPochette ?: ancienneSurcharge?.coverPath
            db.setMetadataOverride(
                songId = songId,
                title = titre.trim().takeIf { it.isNotEmpty() },
                artist = artiste.trim().takeIf { it.isNotEmpty() },
                album = album.trim().takeIf { it.isNotEmpty() },
                genre = genre.trim().takeIf { it.isNotEmpty() },
                coverPath = cheminPochette
            )
            val chansonSource = (_songs.value + _queue.value + listOfNotNull(_currentSong.value))
                .firstOrNull { it.id == songId }
            val titreEffectif = titre.trim().ifBlank { chansonSource?.title.orEmpty() }
            val artisteEffectif = artiste.trim().ifBlank { chansonSource?.artist.orEmpty() }
            val albumEffectif = album.trim().ifBlank { chansonSource?.album.orEmpty() }
            val genreEffectif = genre.trim().ifBlank { chansonSource?.genre.orEmpty() }
            val fichierSource = chansonSource?.path?.let(::File)
            val resultatEcriture = AudioTagWriter.writeSafely(
                source = fichierSource,
                title = titreEffectif,
                artist = artisteEffectif,
                album = albumEffectif,
                genre = genreEffectif,
                artwork = cheminPochette?.let(::File)
            )
            if (resultatEcriture == AudioTagWriter.Result.SUCCESS && fichierSource != null) {
                MediaScannerConnection.scanFile(
                    getApplication(),
                    arrayOf(fichierSource.absolutePath),
                    null
                ) { _, _ -> rechargerBibliotheque() }
            }
            launch(Dispatchers.Main) {
                val transformer: (Song) -> Song = {
                    if (it.id == songId) {
                        it.copy(
                            title = titre.trim().ifEmpty { it.title },
                            artist = artiste.trim().ifEmpty { it.artist },
                            album = album.trim().ifEmpty { it.album },
                            genre = genre.trim().ifEmpty { it.genre },
                            coverPath = cheminPochette,
                            albumArtUri = cheminPochette?.let { chemin -> Uri.fromFile(File(chemin)) } ?: it.albumArtUri
                        )
                    } else it
                }
                _songs.value = _songs.value.map(transformer)
                _queue.value = _queue.value.map(transformer)
                _songsPlaylistSelectionnee.value = _songsPlaylistSelectionnee.value.map(transformer)
                _currentSong.value = _currentSong.value?.let(transformer)
                val messageEcriture = when (resultatEcriture) {
                    AudioTagWriter.Result.SUCCESS -> "Métadonnées écrites dans KINTANA et dans le fichier audio."
                    AudioTagWriter.Result.PERMISSION_REQUIRED -> "Android refuse l'écriture sûre dans ce fichier. Les métadonnées restent dans KINTANA; autorisez l'accès au fichier avec Android ou utilisez un éditeur de tags. L'original n'a pas été remplacé."
                    AudioTagWriter.Result.UNSUPPORTED_FORMAT -> "Ce format audio n'est pas pris en charge par l'écriture de tags de KINTANA. Les changements restent dans l'application; l'original est intact."
                    AudioTagWriter.Result.SOURCE_UNAVAILABLE -> "Le fichier source n'est pas accessible en écriture depuis KINTANA. Les changements restent dans l'application; l'original est intact."
                    AudioTagWriter.Result.WRITE_FAILED -> "L'écriture ou sa validation a échoué. La copie temporaire a été abandonnée et l'original reste intact; les changements restent dans KINTANA."
                }
                val messagePochette = if (artworkUri != null && nouveauCheminPochette == null) {
                    " La nouvelle pochette n'a pas pu être copiée."
                } else ""
                _uiMessages.tryEmit(messageEcriture + messagePochette)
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

    fun reinitialiserMetadonnees(songId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            db.clearMetadataOverride(songId)
            val nouvelles = scanner.scanSongs()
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
            val contenuFichier = LyricsRepository.chargerContenuFichier(song)
            val contenuManuel = db.getLyrics(song.id)
            val contenu = contenuFichier ?: contenuManuel
            val source = if (contenuFichier != null) {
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

    fun chargerParolesBrutes(songId: Long, onCharge: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val contenu = db.getLyrics(songId) ?: ""
            launch(Dispatchers.Main) { onCharge(contenu) }
        }
    }

    /* =========================================================================
     * VIDÉOS
     * ========================================================================= */

    fun playVideo(video: Video) {
        annulerCrossfade()
        controller?.pause()
        _isPlaying.value = false
        _currentVideo.value = video
        _videoError.value = null
        _videoDurationMs.value = video.durationMs
        _videoPositionMs.value = 0L

        val item = MediaItem.Builder()
            .setMediaId("video-${video.id}")
            .setUri(video.contentUri)
            .apply { video.mimeType?.let { setMimeType(it) } }
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(video.title)
                    .build()
            )
            .build()

        exoVideoPlayer.setMediaItem(item)
        exoVideoPlayer.prepare()
        exoVideoPlayer.play()
        demarrerPollingVideo()
    }

    fun toggleVideoPlayPause() {
        val player = exoVideoPlayer
        if (player.isPlaying) player.pause() else player.play()
    }

    fun seekVideoTo(positionMs: Long) {
        exoVideoPlayer.seekTo(positionMs)
        _videoPositionMs.value = positionMs
    }

    fun jouerVideoSuivante() {
        val vidéos = _videos.value
        if (vidéos.isEmpty()) return
        val index = vidéos.indexOfFirst { it.id == _currentVideo.value?.id }
        val suivant = if (index < 0 || index + 1 >= vidéos.size) {
            if (_modeRepetition.value == ModeRepetition.REPETER_FILE) vidéos.first() else return
        } else vidéos[index + 1]
        playVideo(suivant)
    }

    fun jouerVideoPrecedente() {
        val vidéos = _videos.value
        if (vidéos.isEmpty()) return
        val index = vidéos.indexOfFirst { it.id == _currentVideo.value?.id }
        val precedent = if (index <= 0) {
            if (_modeRepetition.value == ModeRepetition.REPETER_FILE) vidéos.last() else return
        } else vidéos[index - 1]
        playVideo(precedent)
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
                val player = exoVideoPlayer
                _videoPositionMs.value = player.currentPosition.coerceAtLeast(0)
                if (player.duration > 0) _videoDurationMs.value = player.duration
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
        _currentTab.value = tab
    }

    fun ouvrirParametres() {
        if (_currentTab.value in 0..2) tabAvantParametres = _currentTab.value
        _currentTab.value = 3
    }

    fun fermerParametres() {
        _currentTab.value = tabAvantParametres.coerceIn(0, 2)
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

    fun setThemeMode(mode: ThemeMode) = preferences.setThemeMode(mode)

    fun setCrossfadeActif(actif: Boolean) {
        preferences.setCrossfadeActif(actif)
        if (!actif) {
            annulerCrossfade()
            crossfadeAttemptTrackId = null
        }
    }

    fun setCrossfadeDureeSec(secondes: Int) = preferences.setCrossfadeDureeSec(secondes)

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

    private fun verifierCrossfade(position: Long, duree: Long) {
        if (!crossfadeActif.value) {
            if (crossfadeTarget != null || crossfadePreparationJob?.isActive == true) {
                annulerCrossfade()
                crossfadeAttemptTrackId = null
            }
            return
        }
        if (duree <= 0L || crossfadeTarget != null || crossfadePreparationJob?.isActive == true) return

        val courante = _currentSong.value ?: return
        if (crossfadeAttemptTrackId == courante.id) return
        if (_modeRepetition.value == ModeRepetition.REPETER_MORCEAU) {
            if (duree - position <= crossfadeDureeSec.value * 1_000L) {
                crossfadeAttemptTrackId = courante.id
                _uiMessages.tryEmit("Crossfade ignoré : le mode « Répéter le morceau » relance explicitement le même titre.")
            }
            return
        }

        val dureeConfiguree = crossfadeDureeSec.value.coerceIn(1, 12) * 1_000L
        if (duree - position > dureeConfiguree) return
        crossfadeAttemptTrackId = courante.id
        crossfadePreparationJob = viewModelScope.launch(Dispatchers.Main) {
            try {
                val suivante = withContext(Dispatchers.IO) {
                    choisirSuivantePourCrossfade(courante)
                }
                if (_currentSong.value?.id != courante.id) return@launch
                if (suivante == null) {
                    _uiMessages.tryEmit("Crossfade non appliqué : aucune piste suivante n'est disponible dans cette file.")
                    return@launch
                }
                if (suivante.id == courante.id && _modeRepetition.value != ModeRepetition.REPETER_FILE) {
                    _uiMessages.tryEmit("Crossfade non appliqué : aucun autre morceau distinct n'est disponible.")
                    return@launch
                }
                val uri = suivante.contentUri
                if (uri == null) {
                    _uiMessages.tryEmit("Crossfade non appliqué : le fichier suivant ne fournit pas d'URI lisible.")
                    return@launch
                }
                if (controller?.isPlaying != true) return@launch

                crossfadeTarget = suivante
                val entrant = crossfadePlayer
                entrant.volume = 0f
                entrant.setMediaItem(
                    MediaItem.Builder()
                        .setMediaId(suivante.id.toString())
                        .setUri(uri)
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(suivante.title)
                                .setArtist(suivante.artist)
                                .setAlbumTitle(suivante.album)
                                .setArtworkUri(suivante.albumArtUri)
                                .build()
                        )
                        .build()
                )
                entrant.prepare()
                entrant.play()

                val pret = withTimeoutOrNull(8_000L) {
                    while (entrant.playbackState != Player.STATE_READY) delay(50)
                    true
                } ?: false
                if (!pret) {
                    _uiMessages.tryEmit("Crossfade non appliqué : le fichier suivant n'a pas pu être préchargé en 8 secondes.")
                    annulerCrossfade()
                    return@launch
                }
                if (controller?.isPlaying != true) {
                    annulerCrossfade()
                    return@launch
                }

                val restant = (controller?.duration ?: duree) - (controller?.currentPosition ?: position)
                val dureeEntrante = entrant.duration.takeIf { it > 0L } ?: dureeConfiguree
                val dureeFondu = minOf(dureeConfiguree, restant.coerceAtLeast(0L), dureeEntrante)
                if (dureeFondu < 250L) {
                    _uiMessages.tryEmit("Crossfade non appliqué : il restait trop peu de temps pour assurer un chevauchement audible.")
                    annulerCrossfade()
                    return@launch
                }

                crossfadeReadyToCommit = true
                val pas = (dureeFondu / 20L).coerceAtLeast(10L)
                crossfadeFadeJob = viewModelScope.launch(Dispatchers.Main) {
                    var etape = 0
                    while (etape <= 20 && crossfadeTarget?.id == suivante.id) {
                        if (controller?.isPlaying == true && entrant.isPlaying) {
                            val niveau = etape / 20f
                            controller?.volume = 1f - niveau
                            entrant.volume = niveau
                            etape++
                        }
                        delay(pas)
                    }
                    if (crossfadeTarget?.id == suivante.id) {
                        controller?.volume = 0f
                        entrant.volume = 1f
                    }
                }
            } catch (annulation: CancellationException) {
                throw annulation
            } catch (_: Exception) {
                _uiMessages.tryEmit("Crossfade non appliqué : le codec ou le stockage a refusé le second lecteur. La lecture normale continue.")
                annulerCrossfade()
            }
        }
    }

    private suspend fun choisirSuivantePourCrossfade(courante: Song): Song? {
        val file = _queue.value
        val index = _queueIndex.value
        if (_modeLecture.value == ModeLecture.DANS_LORDRE) {
            if (index >= 0 && index + 1 < file.size) return file[index + 1]
            if (_modeRepetition.value == ModeRepetition.REPETER_FILE && file.isNotEmpty()) return file.first()
            return null
        }

        val candidates = when {
            _modeRepetition.value == ModeRepetition.REPETER_FILE && file.isNotEmpty() -> file
            _modeLecture.value == ModeLecture.SELON_MES_NOTES && _songs.value.isNotEmpty() -> _songs.value
            file.size > 1 -> file
            _songs.value.isNotEmpty() -> _songs.value
            else -> listOf(courante)
        }
        return orchestrateur.choisirSuivante(
            mode = _modeLecture.value,
            bibliotheque = candidates,
            chansonCourante = courante,
            fileEnCours = file,
            k = 1.0,
            antiRepetition = true,
            decouvertePrioritaire = true
        )
    }

    private fun basculerVersMorceauFondu() {
        val suivante = crossfadeTarget ?: return
        val positionEntrante = crossfadePlayer.currentPosition.coerceAtLeast(0L)
        val indexFile = _queue.value.indexOfFirst { it.id == suivante.id }
        if (indexFile >= 0) {
            _queueIndex.value = indexFile
        } else {
            _queue.value = _queue.value + suivante
            _queueIndex.value = _queue.value.lastIndex
        }
        annulerCrossfade()
        lecteurMorceau(suivante, startPositionMs = positionEntrante)
    }

    private fun annulerCrossfade() {
        crossfadePreparationJob?.cancel()
        crossfadePreparationJob = null
        crossfadeFadeJob?.cancel()
        crossfadeFadeJob = null
        crossfadeTarget = null
        crossfadeReadyToCommit = false
        if (crossfadePlayerDelegate.isInitialized()) {
            crossfadePlayer.pause()
            crossfadePlayer.volume = 0f
            crossfadePlayer.stop()
            crossfadePlayer.clearMediaItems()
        }
        controller?.volume = 1f
    }

    override fun onCleared() {
        arreterPollingPosition()
        arreterPollingVideo()
        crossfadePreparationJob?.cancel()
        crossfadeFadeJob?.cancel()
        lyricsJob?.cancel()
        if (crossfadePlayerDelegate.isInitialized()) crossfadePlayer.release()
        controller?.release()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        exoVideoPlayer.release()
    }
}
