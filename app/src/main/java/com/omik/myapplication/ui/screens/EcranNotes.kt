package com.omik.myapplication.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.saveable.rememberSaveable
import com.omik.myapplication.ui.components.EnterAlwaysHeaderLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omik.myapplication.data.model.HALF_STAR_REVIEW_DELAY_MS
import com.omik.myapplication.data.model.Song
import com.omik.myapplication.data.model.Video
import com.omik.myapplication.data.video.VideoProgress
import com.omik.myapplication.data.video.videoProgressFraction
import com.omik.myapplication.ui.components.SongArtwork
import com.omik.myapplication.data.model.isHalfStarReviewDue
import com.omik.myapplication.ui.displayArtist
import com.omik.myapplication.ui.displayTitle
import com.omik.myapplication.ui.components.FastScrollLazyColumn as LazyColumn
import com.omik.myapplication.ui.components.LocalKintanaBottomPadding
import com.omik.myapplication.ui.components.RatingBar
import com.omik.myapplication.ui.components.KintanaProfileAvatar
import com.omik.myapplication.ui.components.computeListBottomPadding
import com.omik.myapplication.ui.theme.KintanaBlanc
import com.omik.myapplication.ui.theme.KintanaFondEcran
import com.omik.myapplication.ui.theme.KintanaGrisPiste
import com.omik.myapplication.ui.theme.KintanaGrisTexte
import com.omik.myapplication.ui.theme.KintanaNoirBordure
import com.omik.myapplication.ui.theme.KintanaNoirFond
import com.omik.myapplication.ui.theme.KintanaNoirSurface
import com.omik.myapplication.ui.theme.KintanaNoirSurfaceElevee
import com.omik.myapplication.ui.theme.KintanaOr
import com.omik.myapplication.ui.theme.KintanaRougeSuppression
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private sealed interface EntreeHistorique {
    val horodatage: Long
    val titre: String
    data class Audio(val song: Song, override val horodatage: Long) : EntreeHistorique {
        override val titre: String get() = song.displayTitle()
    }
    data class VideoEntree(
        val video: Video,
        override val horodatage: Long,
        val progression: VideoProgress?
    ) : EntreeHistorique {
        override val titre: String get() = video.title
    }
}

private fun formatHistoriqueDate(horodatage: Long): String {
    if (horodatage <= 0L) return "date inconnue"
    val maintenant = Calendar.getInstance()
    val moment = Calendar.getInstance().apply { timeInMillis = horodatage }
    val memeJour = maintenant.get(Calendar.YEAR) == moment.get(Calendar.YEAR) &&
        maintenant.get(Calendar.DAY_OF_YEAR) == moment.get(Calendar.DAY_OF_YEAR)
    val memeAnnee = maintenant.get(Calendar.YEAR) == moment.get(Calendar.YEAR)
    return when {
        memeJour -> "aujourd'hui " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(horodatage))
        memeAnnee -> SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(horodatage))
        else -> SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(horodatage))
    }
}

private fun formatHistoriqueDuree(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%d:%02d", total / 60L, total % 60L)
}

@Composable
fun EcranNotes(
    songs: List<Song>,
    onSongClick: (Song) -> Unit,
    /** Le troisième paramètre est l'horodatage explicite à restaurer, ou null pour dater la modification à maintenant. */
    onRatingChange: (Long, Float, Long?) -> Unit,
    onDeleteSong: (Song) -> Unit,
    onOpenSettings: () -> Unit,
    profilePhotoUri: String? = null,
    videos: List<Video> = emptyList(),
    recentVideoIds: List<Long> = emptyList(),
    videoOpenedAt: Map<Long, Long> = emptyMap(),
    videoResumes: List<VideoProgress> = emptyList(),
    onVideoClick: (Video) -> Unit = {},
    onEditLyrics: (Song) -> Unit = {},
    onConvertVideo: (Video) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(songs) {
        while (true) {
            val now = System.currentTimeMillis()
            val nextReviewAt = songs.asSequence()
                .filter { it.rating == 0.5f && it.ratingUpdatedAtMs > 0L }
                .map { it.ratingUpdatedAtMs + HALF_STAR_REVIEW_DELAY_MS }
                .filter { it > now }
                .minOrNull() ?: return@LaunchedEffect
            delay(nextReviewAt - now)
            nowMs = System.currentTimeMillis()
        }
    }
    val note05Songs = remember(songs, nowMs) {
        songs.filter { it.isHalfStarReviewDue(nowMs) }
    }
    var afficherDialogueExamen by remember { mutableStateOf(false) }
    var afficherNonNotees by rememberSaveable { mutableStateOf(false) }
    var sousOngletStudio by rememberSaveable { mutableIntStateOf(0) }
    var filtreDemiEtoiles by rememberSaveable { mutableStateOf<Int?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val undoTracker = remember { RatingUndoTracker() }
    var undoSnackbarJob by remember { mutableStateOf<Job?>(null) }
    val ratingChangeCallback by rememberUpdatedState(onRatingChange)

    fun changerNoteAvecAnnulation(song: Song, newRating: Float) {
        if (song.rating == newRating) return
        val ticket = undoTracker.record(song.id, song.rating, newRating, song.ratingUpdatedAtMs)
        undoSnackbarJob?.cancel()
        ratingChangeCallback(song.id, newRating, null)
        undoSnackbarJob = coroutineScope.launch {
            val result = snackbarHostState.showSnackbar(
                message = "Note mise à jour",
                actionLabel = "Annuler",
                withDismissAction = true,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                undoTracker.consume(ticket)?.let { previous ->
                    ratingChangeCallback(
                        previous.songId,
                        previous.previousRating,
                        previous.previousRatingUpdatedAtMs
                    )
                }
            } else {
                undoTracker.discard(ticket)
            }
        }
    }

    val noteAller = remember(songs, filtreDemiEtoiles) {
        songs.filter {
            it.isRated && (filtreDemiEtoiles == null || it.demiEtoiles == filtreDemiEtoiles)
        }.sortedByDescending { it.rating }
    }
    val nonNotees = remember(songs) { songs.filter { !it.isRated } }
    val historiqueAudio = remember(songs) {
        songs.filter { it.lastPlayed > 0L }.sortedByDescending { it.lastPlayed }
    }
    val entreesHistorique = remember(songs, videos, recentVideoIds, videoOpenedAt, videoResumes) {
        val progressionParVideo = videoResumes.associateBy { it.videoId }
        val videosParId = videos.associateBy { it.id }
        val videosLues = recentVideoIds.mapNotNull { id ->
            val video = videosParId[id] ?: return@mapNotNull null
            val progression = progressionParVideo[id]
            val date = videoOpenedAt[id]?.takeIf { it > 0L }
                ?: progression?.updatedAt?.takeIf { it > 0L }
                ?: 0L
            EntreeHistorique.VideoEntree(video, date, progression)
        }
        val audio = songs.filter { it.lastPlayed > 0L }
            .map { EntreeHistorique.Audio(it, it.lastPlayed) }
        (audio + videosLues).sortedWith(
            compareByDescending<EntreeHistorique> { it.horodatage }.thenBy { it.titre.lowercase(Locale.ROOT) }
        )
    }
    val repartitionNotes = remember(songs) {
        (10 downTo 1).map { demiEtoiles ->
            demiEtoiles to songs.count { it.demiEtoiles == demiEtoiles }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        EnterAlwaysHeaderLayout(
            modifier = Modifier.fillMaxSize(),
            header = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(KintanaFondEcran)
                        .padding(horizontal = 16.dp)
                ) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Studio",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            color = KintanaBlanc,
                            modifier = Modifier.weight(1f)
                        )
                        KintanaProfileAvatar(
                            photoUri = profilePhotoUri,
                            modifier = Modifier.clickable(onClick = onOpenSettings),
                            sizeDp = 44.dp
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 2.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Notes", "Étoiles", "Paroles", "Historique", "Outils").forEachIndexed { index, label ->
                            val selected = sousOngletStudio == index
                            Text(
                                text = label,
                                color = if (selected) KintanaNoirFond else KintanaGrisTexte,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) KintanaOr else KintanaNoirSurface)
                                    .border(1.dp, if (selected) KintanaOr else KintanaNoirBordure, RoundedCornerShape(50))
                                    .clickable { sousOngletStudio = index }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }

                    if (sousOngletStudio == 0) {
                    if (note05Songs.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(KintanaNoirSurface)
                                .border(1.dp, KintanaOr, RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = KintanaOr,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Examen mensuel : ${note05Songs.size} titres à 0,5★",
                                color = KintanaBlanc,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Button(
                                onClick = { afficherDialogueExamen = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = KintanaOr,
                                    contentColor = KintanaNoirFond
                                ),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(40.dp)
                            ) {
                                Text("Examiner", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                afficherNonNotees = false
                                filtreDemiEtoiles = null
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (!afficherNonNotees && filtreDemiEtoiles == null) KintanaOr else KintanaNoirSurface,
                                contentColor = if (!afficherNonNotees && filtreDemiEtoiles == null) KintanaNoirFond else KintanaBlanc
                            ),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(40.dp)
                        ) {
                            Text("Toutes (${songs.size})", fontSize = 12.sp, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                afficherNonNotees = true
                                filtreDemiEtoiles = null
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (afficherNonNotees) KintanaOr else KintanaNoirSurface,
                                contentColor = if (afficherNonNotees) KintanaNoirFond else KintanaBlanc
                            ),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.weight(1f).height(40.dp)
                        ) {
                            Text("Non notés (${nonNotees.size})", fontSize = 12.sp, maxLines = 1)
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 4.dp)
                    ) {
                        Text(
                            text = "Répartition des notes",
                            color = KintanaGrisTexte,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(top = 3.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            repartitionNotes.forEach { (demiEtoiles, nombre) ->
                                val note = if (demiEtoiles % 2 == 0) {
                                    "${demiEtoiles / 2}★"
                                } else {
                                    "${demiEtoiles / 2},5★"
                                }
                                val selected = filtreDemiEtoiles == demiEtoiles && !afficherNonNotees
                                Text(
                                    text = "$note $nombre",
                                    color = if (selected) KintanaNoirFond else KintanaGrisTexte,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .heightIn(min = 40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) KintanaOr else KintanaNoirSurface)
                                        .border(1.dp, if (selected) KintanaOr else KintanaNoirBordure, RoundedCornerShape(10.dp))
                                        .clickable {
                                            afficherNonNotees = false
                                            filtreDemiEtoiles = if (selected) null else demiEtoiles
                                        }
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                    }
                }
            },
            content = { bodyModifier ->
                val bottomListPadding = computeListBottomPadding(LocalKintanaBottomPadding.current)
                when (sousOngletStudio) {
                    1 -> {
                        LazyColumn(
                            modifier = bodyModifier.background(KintanaFondEcran),
                            contentPadding = PaddingValues(bottom = bottomListPadding)
                        ) {
                            item {
                                Text(
                                    text = "Chaque chanson avec son étoile",
                                    color = KintanaOr, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                            items(songs.sortedByDescending { it.rating }, key = { it.id }) { song ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SongArtwork(uri = song.albumArtUri, modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)))
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(song.displayTitle(), color = KintanaBlanc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            listOfNotNull(song.displayArtist(), song.releaseType?.label).joinToString(" · "),
                                            color = KintanaGrisTexte, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    RatingBar(
                                        rating = song.rating,
                                        onRatingChange = { newRating -> changerNoteAvecAnnulation(song, newRating) },
                                        starSize = 20.dp, activeColor = KintanaOr, inactiveColor = KintanaGrisPiste
                                    )
                                }
                            }
                        }
                    }
                    2 -> {
                        LazyColumn(
                            modifier = bodyModifier.background(KintanaFondEcran),
                            contentPadding = PaddingValues(bottom = bottomListPadding)
                        ) {
                            item {
                                Text(
                                    text = "Synchronisez ou corrigez les paroles : touchez « Paroles » pour coller le texte/LRC ou caler chaque ligne en écoutant le morceau (synchro pas à pas).",
                                    color = KintanaGrisTexte, fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                            items(songs.sortedBy { it.displayTitle().lowercase() }, key = { it.id }) { song ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SongArtwork(uri = song.albumArtUri, modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)))
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(song.displayTitle(), color = KintanaBlanc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(song.displayArtist(), color = KintanaGrisTexte, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    TextButton(onClick = { onEditLyrics(song) }) {
                                        Text("Paroles", color = KintanaOr, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                    3 -> {
                        LazyColumn(
                            modifier = bodyModifier.background(KintanaFondEcran),
                            contentPadding = PaddingValues(bottom = bottomListPadding)
                        ) {
                            item {
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                                    Text(
                                        text = "Historique de lecture",
                                        color = KintanaOr, fontSize = 15.sp, fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Audio et vidéos récents, du plus récent au plus ancien ; touchez un élément pour le relire.",
                                        color = KintanaGrisTexte, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                            }
                            if (entreesHistorique.isEmpty()) {
                                item {
                                    Text(
                                        "Aucune lecture récente audio ou vidéo.",
                                        color = KintanaGrisTexte, fontSize = 13.sp,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                    )
                                }
                            }
                            items(
                                entreesHistorique,
                                key = { entree ->
                                    when (entree) {
                                        is EntreeHistorique.Audio -> "audio-${entree.song.id}"
                                        is EntreeHistorique.VideoEntree -> "video-${entree.video.id}"
                                    }
                                }
                            ) { entree ->
                                when (entree) {
                                    is EntreeHistorique.Audio -> {
                                        val song = entree.song
                                        Row(
                                            modifier = Modifier.fillMaxWidth().clickable { onSongClick(song) }
                                                .padding(horizontal = 16.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            SongArtwork(uri = song.albumArtUri, modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)))
                                            Spacer(Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(song.displayTitle(), color = KintanaBlanc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    "Audio · ${song.displayArtist()} · ${formatHistoriqueDate(entree.horodatage)}",
                                                    color = KintanaGrisTexte, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Icon(Icons.Default.PlayArrow, contentDescription = "Relire", tint = KintanaOr, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                    is EntreeHistorique.VideoEntree -> {
                                        val video = entree.video
                                        val progression = entree.progression
                                        val fraction = progression?.let { videoProgressFraction(it.positionMs, video.durationMs) } ?: 0f
                                        Column(
                                            modifier = Modifier.fillMaxWidth().clickable { onVideoClick(video) }
                                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(KintanaNoirSurfaceElevee),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(Icons.Default.Videocam, contentDescription = null, tint = KintanaOr, modifier = Modifier.size(22.dp))
                                                }
                                                Spacer(Modifier.width(10.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(video.title, color = KintanaBlanc, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    val reprise = if (progression != null && progression.positionMs > 0L) {
                                                        " · reprise à ${formatHistoriqueDuree(progression.positionMs)}"
                                                    } else ""
                                                    Text(
                                                        "Vidéo$reprise · ${formatHistoriqueDate(entree.horodatage)}",
                                                        color = KintanaGrisTexte, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Icon(Icons.Default.PlayArrow, contentDescription = "Relire", tint = KintanaOr, modifier = Modifier.size(20.dp))
                                            }
                                            if (fraction > 0f) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(top = 6.dp)
                                                        .height(3.dp)
                                                        .clip(RoundedCornerShape(50))
                                                        .background(KintanaNoirBordure)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth(fraction)
                                                            .height(3.dp)
                                                            .clip(RoundedCornerShape(50))
                                                            .background(KintanaOr)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    4 -> {
                        LazyColumn(
                            modifier = bodyModifier.background(KintanaFondEcran),
                            contentPadding = PaddingValues(bottom = bottomListPadding)
                        ) {
                            item {
                                Text(
                                    text = "Convertisseur MP3 : décode la piste sonore d’une vidéo et l’encode en vrai MP3 (encodeur LAME embarqué, 192 kbit/s) vers Musique/KINTANA.",
                                    color = KintanaGrisTexte, fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                            if (videos.isEmpty()) {
                                item { Text("Aucune vidéo à convertir.", color = KintanaGrisTexte, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp)) }
                            }
                            items(videos, key = { it.id }) { video ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(video.title, color = KintanaBlanc, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { onConvertVideo(video) }) {
                                        Text("Convertir", color = KintanaOr, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                LazyColumn(
                    modifier = bodyModifier.background(KintanaFondEcran),
                    contentPadding = PaddingValues(bottom = bottomListPadding)
                ) {
                    if (afficherNonNotees) {
                        if (nonNotees.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Pas encore notées (${nonNotees.size})",
                                    color = KintanaGrisTexte,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                            items(nonNotees, key = { it.id }) { song ->
                                ItemNoteInteractive(
                                    song = song,
                                    onSongClick = { onSongClick(song) },
                                    onRatingChange = { newRating -> changerNoteAvecAnnulation(song, newRating) },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    } else {
                        if (noteAller.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Titres notés (${noteAller.size})",
                                    color = KintanaOr,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                            items(noteAller, key = { it.id }) { song ->
                                ItemNoteInteractive(
                                    song = song,
                                    onSongClick = { onSongClick(song) },
                                    onRatingChange = { newRating -> changerNoteAvecAnnulation(song, newRating) },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                        if (filtreDemiEtoiles == null && nonNotees.isNotEmpty()) {
                            item {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Pas encore notées (${nonNotees.size})",
                                    color = KintanaGrisTexte,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                            items(nonNotees, key = { it.id }) { song ->
                                ItemNoteInteractive(
                                    song = song,
                                    onSongClick = { onSongClick(song) },
                                    onRatingChange = { newRating -> changerNoteAvecAnnulation(song, newRating) },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }
                }
                    }
                }
            }
        )
        if (!afficherDialogueExamen) {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        bottom = LocalKintanaBottomPadding.current + 12.dp
                    )
            )
        }
    }

    if (afficherDialogueExamen) {
        DialogueExamenMensuel(
            chansons = note05Songs,
            onDismiss = { afficherDialogueExamen = false },
            snackbarHostState = snackbarHostState,
            onReevaluer = { song, newRating -> changerNoteAvecAnnulation(song, newRating) },
            onSupprimer = { song ->
                afficherDialogueExamen = false
                onDeleteSong(song)
            }
        )
    }
}

@Composable
fun ItemNoteInteractive(
    song: Song,
    onSongClick: () -> Unit,
    onRatingChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onSongClick() }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.displayTitle(),
                color = KintanaBlanc,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = song.displayArtist(),
                color = KintanaGrisTexte,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // RatingBar interactive
        RatingBar(
            rating = song.rating,
            onRatingChange = onRatingChange,
            starSize = 22.dp,
            activeColor = KintanaOr,
            inactiveColor = KintanaGrisPiste
        )
    }
}

@Composable
fun DialogueExamenMensuel(
    chansons: List<Song>,
    onDismiss: () -> Unit,
    snackbarHostState: SnackbarHostState,
    onReevaluer: (Song, Float) -> Unit,
    onSupprimer: (Song) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Examen mensuel des 0,5★",
                color = KintanaOr,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Box(modifier = Modifier.fillMaxWidth().height(340.dp)) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = "Ces chansons sont notées à 0,5 étoile depuis au moins 31 jours. « Supprimer » demandera à Android de supprimer le fichier audio ; il ne sera effacé qu’après confirmation.",
                        color = KintanaBlanc,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(chansons, key = { it.id }) { song ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(KintanaNoirSurfaceElevee)
                                    .border(1.dp, KintanaNoirBordure, RoundedCornerShape(8.dp))
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = song.displayTitle(),
                                    color = KintanaBlanc,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    maxLines = 1
                                )
                                Text(
                                    text = song.displayArtist(),
                                    color = KintanaGrisTexte,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Réévaluer (1★)
                                    OutlinedButton(
                                        onClick = { onReevaluer(song, 1.0f) },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(text = "Passer à 1★", fontSize = 11.sp, color = KintanaOr)
                                    }

                                    // Supprimer définitivement
                                    Button(
                                        onClick = { onSupprimer(song) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = KintanaRougeSuppression,
                                            contentColor = KintanaBlanc
                                        ),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteForever,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(text = "Supprimer", fontSize = 11.sp)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 8.dp)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Fermer", color = KintanaOr, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = KintanaNoirSurface,
        shape = RoundedCornerShape(16.dp)
    )
}
