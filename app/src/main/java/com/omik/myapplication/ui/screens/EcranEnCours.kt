package com.omik.myapplication.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omik.myapplication.data.model.LyricsUiState
import java.util.Locale
import com.omik.myapplication.data.model.ModeLecture
import com.omik.myapplication.data.model.ModeRepetition
import com.omik.myapplication.data.model.PlaybackCycleMode
import com.omik.myapplication.data.model.Song
import com.omik.myapplication.data.model.ContentClassification
import com.omik.myapplication.data.model.CustomCategory
import com.omik.myapplication.ui.displaySubtitle
import com.omik.myapplication.ui.displayTitle
import com.omik.myapplication.ui.components.KintanaPlayPauseButton
import com.omik.myapplication.ui.components.KintanaSegmentedTabs
import com.omik.myapplication.ui.components.RatingBar
import com.omik.myapplication.ui.components.SongArtwork
import com.omik.myapplication.ui.components.SongOptionsMenu
import com.omik.myapplication.ui.components.ContentClassificationDialog
import com.omik.myapplication.ui.components.FastScrollLazyColumn as LazyColumn
import com.omik.myapplication.ui.i18n.KintanaStrings
import com.omik.myapplication.ui.i18n.LocalKintanaStrings
import com.omik.myapplication.ui.theme.KintanaAtmosphere
import com.omik.myapplication.ui.theme.KintanaBlanc
import com.omik.myapplication.ui.theme.KintanaFondEcran
import com.omik.myapplication.ui.theme.KintanaGrisPiste
import com.omik.myapplication.ui.theme.KintanaGrisTexte
import com.omik.myapplication.ui.theme.KintanaNoirBordure
import com.omik.myapplication.ui.theme.KintanaNoirFond
import com.omik.myapplication.ui.theme.KintanaNoirSurface
import com.omik.myapplication.ui.theme.KintanaNoirSurfaceElevee
import com.omik.myapplication.ui.theme.KintanaOr
import com.omik.myapplication.ui.theme.KintanaOrSombre
import kotlinx.coroutines.launch

data class EcranEnCoursActions(
    val onCloseClick: () -> Unit,
    val onPlayPauseClick: () -> Unit,
    val onPreviousClick: () -> Unit,
    val onNextClick: () -> Unit,
    val onSeekTo: (Long) -> Unit,
    val onRatingChange: (Float) -> Unit,
    val onModeLectureChange: (ModeLecture) -> Unit,
    val onCycleRepetition: () -> Unit,
    val onPlaybackCycleModeChange: (PlaybackCycleMode) -> Unit = { mode ->
        onModeLectureChange(mode.lecture)
    },
    val onQueueClick: () -> Unit,
    val onLireEnsuite: (Song) -> Unit,
    val onAjouterFile: (Song) -> Unit,
    val onAjouterPlaylist: (Song) -> Unit,
    val onModifierMetadonnees: (Song) -> Unit,
    val onModifierParoles: (Song) -> Unit,
    val onDouter: (Song) -> Unit = {},
    val onChercherParolesEnLigne: (Song) -> Unit,
    val onEnregistrerParolesEnLigne: (Song) -> Unit,
    val onSetSleepTimer: (Int) -> Unit,
    val onCancelSleepTimer: () -> Unit,
    val onClassifySong: (Song, ContentClassification) -> Unit,
    val onEqualizerEnabledChange: (Boolean) -> Unit,
    val onEqualizerBandChange: (Int, Float) -> Unit
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun EcranEnCours(
    song: Song?,
    isPlaying: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    modeLecture: ModeLecture,
    modeRepetition: ModeRepetition,
    paroles: LyricsUiState,
    nombreFile: Int,
    tiragePondereActif: Boolean = false,
    sleepTimerRemainingSeconds: Int?,
    customCategories: List<CustomCategory>,
    equalizerEnabled: Boolean,
    equalizerBandsDb: List<Float>,
    actions: EcranEnCoursActions,
    modifier: Modifier = Modifier
) {
    if (song == null) return

    val onCloseClick = actions.onCloseClick
    val onPlayPauseClick = actions.onPlayPauseClick
    val onPreviousClick = actions.onPreviousClick
    val onNextClick = actions.onNextClick
    val onSeekTo = actions.onSeekTo
    val onRatingChange = actions.onRatingChange
    val onModeLectureChange = actions.onModeLectureChange
    val onCycleRepetition = actions.onCycleRepetition
    val onPlaybackCycleModeChange = actions.onPlaybackCycleModeChange
    val onQueueClick = actions.onQueueClick
    val onLireEnsuite = actions.onLireEnsuite
    val onAjouterFile = actions.onAjouterFile
    val onAjouterPlaylist = actions.onAjouterPlaylist
    val onModifierMetadonnees = actions.onModifierMetadonnees
    val onModifierParoles = actions.onModifierParoles
    val onDouter = actions.onDouter
    val onChercherParolesEnLigne = actions.onChercherParolesEnLigne
    val onEnregistrerParolesEnLigne = actions.onEnregistrerParolesEnLigne
    val onSetSleepTimer = actions.onSetSleepTimer
    val onCancelSleepTimer = actions.onCancelSleepTimer
    val onClassifySong = actions.onClassifySong
    val onEqualizerEnabledChange = actions.onEqualizerEnabledChange
    val onEqualizerBandChange = actions.onEqualizerBandChange

    BackHandler(enabled = true) { onCloseClick() }

    val scrollState = rememberScrollState()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var isDragging by remember { mutableStateOf(false) }
    var dragPositionRatio by remember { mutableFloatStateOf(0f) }
    var onglet by remember { mutableIntStateOf(0) } // 0 : Lecture, 1 : Paroles
    var messageMode by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(messageMode) {
        if (messageMode != null) {
            kotlinx.coroutines.delay(1_300L)
            messageMode = null
        }
    }
    var menuOuvert by remember(song.id) { mutableStateOf(false) }
    var sleepTimerDialogOpen by remember { mutableStateOf(false) }
    var customTimerMinutes by remember { mutableStateOf("20") }
    var classificationDialogOpen by remember { mutableStateOf(false) }
    var equalizerDialogOpen by remember(song.id) { mutableStateOf(false) }
    val customMinutesValue = customTimerMinutes.toIntOrNull()?.takeIf { it in 1..180 }

    val progressRatio = if (durationMs > 0) {
        if (isDragging) dragPositionRatio else (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Box(modifier = modifier.fillMaxSize().background(KintanaNoirFond)) {
        KintanaAtmosphere(Modifier.fillMaxSize())
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
        // Écrans compacts (ZTE Blade A35 : 320 dp de large) : marges réduites pour
        // que la rangée de commandes du bas garde des boutons lisibles. Le seuil
        // couvre aussi les écrans de 360 à 379 dp, où six commandes pleine taille
        // ne laisseraient presque aucun espace entre les icônes.
        val ecranCompact = maxWidth < 380.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(KintanaFondEcran)
                .padding(horizontal = if (ecranCompact) 16.dp else 24.dp)
                .verticalScroll(scrollState),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
        Spacer(modifier = Modifier.height(if (ecranCompact) 8.dp else 16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onCloseClick) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = "Réduire",
                    tint = KintanaBlanc,
                    modifier = Modifier.size(28.dp)
                )
            }

            Text(
                text = "EN COURS",
                color = KintanaOr,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )

            Box {
                IconButton(onClick = { menuOuvert = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Options du morceau",
                        tint = KintanaBlanc
                    )
                }
                SongOptionsMenu(
                    expanded = menuOuvert,
                    onDismiss = { menuOuvert = false },
                    onLireEnsuite = { onLireEnsuite(song) },
                    onAjouterFile = { onAjouterFile(song) },
                    onAjouterPlaylist = { onAjouterPlaylist(song) },
                    onModifierMetadonnees = { onModifierMetadonnees(song) },
                    onParoles = null,
                    onDouter = { onDouter(song) },
                    onEqualizer = { equalizerDialogOpen = true },
                    onClasser = { classificationDialogOpen = true },
                    onMinuteurSommeil = { sleepTimerDialogOpen = true },
                    minuteurLibelle = sleepTimerRemainingSeconds?.let { remaining ->
                        "Minuteur · %02d:%02d restant(s)".format(remaining / 60, remaining % 60)
                    } ?: "Minuteur de sommeil"
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        KintanaSegmentedTabs(
            libelles = listOf("Lecture", "Paroles"),
            selectionne = onglet,
            surSelection = { onglet = it }
        )

        Spacer(modifier = Modifier.height(if (ecranCompact) 10.dp else 18.dp))

        if (onglet == 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(if (ecranCompact) 0.66f else 0.82f)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(KintanaNoirSurfaceElevee),
                contentAlignment = Alignment.Center
            ) {
                SongArtwork(
                    uri = song.albumArtUri,
                    modifier = Modifier.fillMaxSize(),
                    showVinylFallback = true,
                    rotateVinyl = isPlaying
                )
            }
        }

        Spacer(modifier = Modifier.height(if (onglet == 0) if (ecranCompact) 10.dp else 22.dp else 0.dp))

        Text(
            text = song.displayTitle(),
            color = KintanaBlanc,
            fontSize = if (onglet == 0) (if (ecranCompact) 20.sp else 24.sp) else 20.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Clip,
            modifier = Modifier
                .fillMaxWidth()
                .basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2_000)
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = song.displaySubtitle(),
            color = KintanaGrisTexte,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )

        if (onglet == 0) {
            Spacer(modifier = Modifier.height(if (ecranCompact) 10.dp else 16.dp))

            RatingBar(
                rating = song.rating,
                onRatingChange = onRatingChange,
                starSize = if (ecranCompact) 28.dp else 34.dp,
                activeColor = KintanaOr,
                inactiveColor = KintanaOrSombre
            )

            Spacer(modifier = Modifier.height(5.dp))

            val noteAffichee = if (song.isRated) {
                val noteString = String.format(Locale.US, "%.1f", song.rating).replace('.', ',')
                "$noteString / 5"
            } else {
                "Non noté"
            }
            Text(
                text = noteAffichee,
                color = if (song.isRated) KintanaOr else KintanaGrisTexte,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )

            // Aperçu des paroles synchronisées uniquement : un appui ouvre l'onglet Paroles.
            val parolesDispo = paroles as? LyricsUiState.Disponible
            if (parolesDispo != null && parolesDispo.synchronisees && parolesDispo.lignes.isNotEmpty()) {
                val idxActif = parolesDispo.lignes.indexOfLast { it.timeMs >= 0 && it.timeMs <= currentPositionMs }
                    .takeIf { it >= 0 } ?: 0
                Spacer(modifier = Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(KintanaNoirSurface)
                        .border(1.dp, KintanaNoirBordure, RoundedCornerShape(14.dp))
                        .clickable { onglet = 1 }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (idxActif > 0) {
                        Text(
                            text = parolesDispo.lignes[idxActif - 1].text,
                            color = KintanaGrisTexte, fontSize = 12.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
                        )
                    }
                    Text(
                        text = parolesDispo.lignes[idxActif].text,
                        color = KintanaOr, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
                    )
                    if (idxActif < parolesDispo.lignes.lastIndex) {
                        Text(
                            text = parolesDispo.lignes[idxActif + 1].text,
                            color = KintanaGrisTexte, fontSize = 12.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            Spacer(modifier = Modifier.height(14.dp))
            PanneauParoles(
                song = song,
                paroles = paroles,
                positionMs = currentPositionMs,
                onModifier = { onModifierParoles(song) },
                onChercherEnLigne = { onChercherParolesEnLigne(song) },
                onEnregistrerEnLigne = { onEnregistrerParolesEnLigne(song) }
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Slider(
            value = progressRatio,
            onValueChange = {
                isDragging = true
                dragPositionRatio = it
            },
            onValueChangeFinished = {
                val newPos = (dragPositionRatio * durationMs).toLong()
                onSeekTo(newPos)
                isDragging = false
            },
            colors = SliderDefaults.colors(
                thumbColor = KintanaOr,
                activeTrackColor = KintanaOr,
                inactiveTrackColor = KintanaGrisPiste
            ),
            modifier = Modifier.fillMaxWidth()
        )

        val tempsEcoule = if (isDragging) {
            (dragPositionRatio * durationMs).toLong()
        } else currentPositionMs

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = formatDuree(tempsEcoule), color = KintanaGrisTexte, fontSize = 12.sp)
            Text(text = formatDuree(durationMs), color = KintanaGrisTexte, fontSize = 12.sp)
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Cinq commandes épurées sur une seule ligne : Boucle et Aléatoire sont
        // fusionnés en un seul bouton cyclique (clic = suivant, appui long = choix direct).
        val tailleControle = if (ecranCompact) 44.dp else 48.dp
        val tailleLecture = if (ecranCompact) 60.dp else 68.dp
        val iconeSecondaire = if (ecranCompact) 22.dp else 24.dp
        val iconeMode = if (ecranCompact) 24.dp else 26.dp
        val iconeNavigation = if (ecranCompact) 30.dp else 36.dp
        val iconeLecture = if (ecranCompact) 32.dp else 36.dp
        val modeCombine = PlaybackCycleMode.from(modeLecture, modeRepetition)
        var menuModeOuvert by remember { mutableStateOf(false) }

        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides tailleControle) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier.height(tailleLecture),
                    contentAlignment = Alignment.Center
                ) {
                    Box {
                        Box(
                            modifier = Modifier
                                .size(tailleControle)
                                .clip(CircleShape)
                                .combinedClickable(
                                    onClick = {
                                        val suivant = modeCombine.next()
                                        onPlaybackCycleModeChange(suivant)
                                        messageMode = suivant.label
                                    },
                                    onLongClick = { menuModeOuvert = true }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when (modeCombine) {
                                    PlaybackCycleMode.SMART_SHUFFLE,
                                    PlaybackCycleMode.SHUFFLE -> Icons.Default.Shuffle
                                    PlaybackCycleMode.IN_ORDER -> Icons.AutoMirrored.Filled.CompareArrows
                                    PlaybackCycleMode.REPEAT_QUEUE,
                                    PlaybackCycleMode.REPEAT_ONE -> Icons.Default.Repeat
                                },
                                contentDescription = "Mode : ${modeCombine.label} (appui long pour choisir)",
                                tint = if (modeCombine == PlaybackCycleMode.IN_ORDER) KintanaGrisTexte else KintanaOr,
                                modifier = Modifier.size(iconeMode)
                            )
                        }
                        if (modeCombine == PlaybackCycleMode.SMART_SHUFFLE) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = "Lecture intelligente selon les notes",
                                tint = KintanaOr,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(14.dp)
                                    .background(KintanaNoirFond, CircleShape)
                            )
                        } else if (modeCombine == PlaybackCycleMode.REPEAT_ONE) {
                            Text(
                                text = "1",
                                color = KintanaNoirFond,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 3.dp, end = 5.dp)
                                    .background(KintanaOr, CircleShape)
                                    .padding(horizontal = 3.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuModeOuvert,
                            onDismissRequest = { menuModeOuvert = false }
                        ) {
                            PlaybackCycleMode.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.label) },
                                    leadingIcon = {
                                        if (option == modeCombine) {
                                            Icon(Icons.Default.Check, contentDescription = null, tint = KintanaOr)
                                        }
                                    },
                                    onClick = {
                                        menuModeOuvert = false
                                        onPlaybackCycleModeChange(option)
                                        messageMode = option.label
                                    }
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier.height(tailleLecture),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(
                        onClick = onPreviousClick,
                        modifier = Modifier.size(tailleControle)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Précédent",
                            tint = KintanaBlanc,
                            modifier = Modifier.size(iconeNavigation)
                        )
                    }
                }

                KintanaPlayPauseButton(
                    isPlaying = isPlaying,
                    onClick = onPlayPauseClick,
                    modifier = Modifier.size(tailleLecture),
                    containerColor = KintanaNoirSurface,
                    contentColor = KintanaBlanc,
                    borderColor = KintanaOr,
                    bordure = 2.dp,
                    iconSize = iconeLecture
                )

                Box(
                    modifier = Modifier.height(tailleLecture),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(
                        onClick = onNextClick,
                        modifier = Modifier.size(tailleControle)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Suivant",
                            tint = KintanaBlanc,
                            modifier = Modifier.size(iconeNavigation)
                        )
                    }
                }

                Box(
                    modifier = Modifier.height(tailleLecture),
                    contentAlignment = Alignment.Center
                ) {
                    Box {
                        IconButton(
                            onClick = onQueueClick,
                            modifier = Modifier.size(tailleControle)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                contentDescription = if (tiragePondereActif) {
                                    "Ouvrir les candidats du tirage pondéré"
                                } else {
                                    "Ouvrir la file d'attente"
                                },
                                tint = if (nombreFile > 0) KintanaOr else KintanaGrisTexte,
                                modifier = Modifier.size(iconeSecondaire)
                            )
                        }
                        if (nombreFile > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(15.dp)
                                    .clip(CircleShape)
                                    .background(KintanaOr),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (nombreFile > 99) "99" else nombreFile.toString(),
                                    color = KintanaNoirFond,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    // Logo seul, sans le mot « Tirage »/« File » : le compteur suffit.
                }
            }
        }

        Spacer(modifier = Modifier.height(28.dp))
        }
        }

        messageMode?.let { message ->
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 96.dp)
                    .clip(RoundedCornerShape(50))
                    .background(KintanaNoirSurfaceElevee)
                    .border(1.dp, KintanaOr, RoundedCornerShape(50))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(text = message, color = KintanaBlanc, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 28.dp)
        )
        if (sleepTimerDialogOpen) {
            AlertDialog(
                onDismissRequest = { sleepTimerDialogOpen = false },
                containerColor = KintanaNoirSurface,
                title = { Text("Minuteur de sommeil", color = KintanaOr) },
                text = {
                    Column {
                        Text("Mettre la lecture en pause après :", color = KintanaBlanc)
                        listOf(15, 30, 45, 60, 90).forEach { minutes ->
                            TextButton(
                                onClick = {
                                    onSetSleepTimer(minutes)
                                    sleepTimerDialogOpen = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("$minutes minutes", color = KintanaBlanc) }
                        }
                        Text("Durée personnalisée (1 à 180 minutes)", color = KintanaGrisTexte)
                        OutlinedTextField(
                            value = customTimerMinutes,
                            onValueChange = { value ->
                                if (value.length <= 3 && value.all(Char::isDigit)) customTimerMinutes = value
                            },
                            label = { Text("Minutes") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                        TextButton(
                            enabled = customMinutesValue != null,
                            onClick = {
                                customMinutesValue?.let(onSetSleepTimer)
                                sleepTimerDialogOpen = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Démarrer le minuteur personnalisé", color = KintanaOr) }
                        if (sleepTimerRemainingSeconds != null) {
                            TextButton(
                                onClick = {
                                    onCancelSleepTimer()
                                    sleepTimerDialogOpen = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Annuler le minuteur", color = KintanaGrisTexte) }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { sleepTimerDialogOpen = false }) {
                        Text("Fermer", color = KintanaOr)
                    }
                }
            )
        }
        if (classificationDialogOpen) {
            ContentClassificationDialog(
                selectedCount = 1,
                categories = customCategories,
                initialClassification = song.contentClassification,
                onDismiss = { classificationDialogOpen = false },
                onSave = { classification ->
                    onClassifySong(song, classification)
                    classificationDialogOpen = false
                }
            )
        }
        if (equalizerDialogOpen) {
            AlertDialog(
                onDismissRequest = { equalizerDialogOpen = false },
                containerColor = KintanaNoirSurface,
                title = { Text("Égaliseur", color = KintanaOr) },
                text = {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Activer l’égaliseur", color = KintanaBlanc)
                                Text("Appliqué aux deux lecteurs, fondu compris.", color = KintanaGrisTexte, fontSize = 11.sp)
                            }
                            Switch(
                                checked = equalizerEnabled,
                                onCheckedChange = onEqualizerEnabledChange
                            )
                        }
                        if (equalizerEnabled) {
                            val bandLabels = listOf("60 Hz", "250 Hz", "1 kHz", "4 kHz", "16 kHz")
                            equalizerBandsDb.take(5).forEachIndexed { index, valueDb ->
                                Text(
                                    text = "${bandLabels[index]} · ${valueDb.toInt()} dB",
                                    color = KintanaBlanc,
                                    fontSize = 12.sp
                                )
                                Slider(
                                    value = valueDb,
                                    onValueChange = { onEqualizerBandChange(index, it) },
                                    valueRange = -12f..12f,
                                    steps = 23,
                                    colors = SliderDefaults.colors(
                                        thumbColor = KintanaOr,
                                        activeTrackColor = KintanaOr,
                                        inactiveTrackColor = KintanaNoirSurfaceElevee
                                    )
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { equalizerDialogOpen = false }) {
                        Text("Fermer", color = KintanaOr)
                    }
                }
            )
        }
    }
}

@Composable
private fun PanneauParoles(
    song: Song,
    paroles: LyricsUiState,
    positionMs: Long,
    onModifier: () -> Unit,
    onChercherEnLigne: () -> Unit,
    onEnregistrerEnLigne: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(360.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(KintanaNoirSurface)
            .border(1.dp, KintanaNoirBordure, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        when (paroles) {
            LyricsUiState.Chargement -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = KintanaOr, strokeWidth = 2.dp)
                }
            }

            LyricsUiState.Vide -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Description,
                        contentDescription = null,
                        tint = KintanaGrisTexte,
                        modifier = Modifier.size(42.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Paroles non disponibles",
                        color = KintanaBlanc,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Placez un fichier .lrc ou .txt à côté du morceau, ou ajoutez les paroles manuellement.",
                        color = KintanaGrisTexte,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.Center) {
                        TextButton(onClick = onChercherEnLigne) {
                            Text("Chercher en ligne", color = KintanaOr, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = onModifier) {
                            Text("Ajouter", color = KintanaOr, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            is LyricsUiState.Disponible -> {
                val lignes = paroles.lignes
                val indexCourant = if (paroles.synchronisees) {
                    lignes.indexOfLast { it.timeMs >= 0 && it.timeMs <= positionMs }
                } else -1
                val listState = rememberLazyListState()

                LaunchedEffect(indexCourant) {
                    // La ligne active se place au milieu de la hauteur du cadre :
                    // les paddings de contenu laissent la place aux lignes passées au-dessus.
                    listState.animateScrollToItem(indexCourant.coerceAtLeast(0))
                }

                val strings = LocalKintanaStrings.current
                val badge = lyricsBadgeInfo(paroles.synchronisees, paroles.source, strings)
                val badgeAccent = when {
                    paroles.synchronisees && paroles.source == LyricsUiState.Source.EN_LIGNE -> Color(0xFF3A9FB6)
                    paroles.synchronisees -> KintanaOr
                    else -> KintanaGrisTexte
                }
                val badgeFond = if (paroles.synchronisees) {
                    badgeAccent.copy(alpha = 0.16f)
                } else {
                    KintanaNoirSurfaceElevee
                }
                val badgeBordure = if (paroles.synchronisees) {
                    badgeAccent.copy(alpha = 0.7f)
                } else {
                    KintanaNoirBordure
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(badgeFond)
                            .border(1.dp, badgeBordure, RoundedCornerShape(50))
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = when {
                                paroles.synchronisees -> Icons.Default.Schedule
                                paroles.source == LyricsUiState.Source.EN_LIGNE -> Icons.Default.Cloud
                                else -> Icons.Default.Description
                            },
                            contentDescription = null,
                            tint = badgeAccent,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = badge.label,
                            color = if (paroles.synchronisees) badgeAccent else KintanaBlanc.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            fontWeight = if (paroles.synchronisees) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    if (paroles.source == LyricsUiState.Source.EN_LIGNE) {
                        TextButton(onClick = onEnregistrerEnLigne) {
                            Text("Enregistrer", color = KintanaOr, fontSize = 11.sp)
                        }
                    } else {
                        TextButton(onClick = onChercherEnLigne) {
                            Text("En ligne", color = KintanaGrisTexte, fontSize = 11.sp)
                        }
                        TextButton(onClick = onModifier) {
                            Text("Modifier", color = KintanaGrisTexte, fontSize = 11.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(top = 120.dp, bottom = 120.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    itemsIndexed(lignes) { index, ligne ->
                        val actif = index == indexCourant
                        Text(
                            text = ligne.text,
                            color = if (actif) KintanaOr else KintanaBlanc,
                            fontSize = if (actif) 16.sp else 14.sp,
                            fontWeight = if (actif) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp, horizontal = 4.dp)
                                .then(
                                    if (actif) {
                                        Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(KintanaOr.copy(alpha = 0.14f))
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

internal data class LyricsBadgeInfo(
    val label: String,
    val isSynced: Boolean
)

internal fun lyricsBadgeInfo(
    synchronisees: Boolean,
    source: LyricsUiState.Source,
    strings: KintanaStrings
): LyricsBadgeInfo = LyricsBadgeInfo(
    label = when {
        synchronisees && source == LyricsUiState.Source.FICHIER -> strings.lyricsSyncedLrcFile
        synchronisees && source == LyricsUiState.Source.EN_LIGNE -> strings.lyricsSyncedOnline
        synchronisees -> strings.lyricsSyncedManual
        source == LyricsUiState.Source.FICHIER -> strings.lyricsPlainTxtFile
        source == LyricsUiState.Source.EN_LIGNE -> strings.lyricsPlainOnline
        else -> strings.lyricsPlainManual
    },
    isSynced = synchronisees
)

private fun formatDuree(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}
