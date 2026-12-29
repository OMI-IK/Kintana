package com.omik.myapplication.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.omik.myapplication.ui.components.EnterAlwaysHeaderLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omik.myapplication.data.model.MediaSortOrder
import com.omik.myapplication.data.model.MediaViewMode
import com.omik.myapplication.data.model.Video
import com.omik.myapplication.data.video.VideoProgress
import com.omik.myapplication.data.video.videoProgressFraction
import com.omik.myapplication.ui.components.FastScrollLazyColumn as LazyColumn
import com.omik.myapplication.ui.components.LocalKintanaBottomPadding
import com.omik.myapplication.ui.components.computeListBottomPadding
import com.omik.myapplication.ui.theme.KintanaBlanc
import com.omik.myapplication.ui.theme.KintanaFondEcran
import com.omik.myapplication.ui.theme.KintanaGrisTexte
import com.omik.myapplication.ui.theme.KintanaNoirBordure
import com.omik.myapplication.ui.theme.KintanaNoirFond
import com.omik.myapplication.ui.theme.KintanaNoirSurface
import com.omik.myapplication.ui.theme.KintanaNoirSurfaceElevee
import com.omik.myapplication.ui.theme.KintanaOr
import com.omik.myapplication.ui.theme.KintanaRougeSuppression
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun EcranVideo(
    videos: List<Video>,
    resumePositions: List<VideoProgress>,
    onVideoClick: (Video, Boolean) -> Unit,
    onPlayAsAudio: (Video, Boolean) -> Unit,
    onPlayAllFrom: (Video, Boolean) -> Unit,
    onQueueVideo: (Video) -> Unit,
    onToggleFavorite: (Video) -> Unit,
    onChooseSubtitles: (Video) -> Unit,
    onDeleteVideo: (Video) -> Unit,
    onOpenSettings: () -> Unit,
    sortOrder: MediaSortOrder,
    viewMode: MediaViewMode,
    recentVideoIds: List<Long>,
    favoriteVideoIds: List<Long>,
    videoQueueSize: Int,
    onSortOrderChange: (MediaSortOrder) -> Unit,
    onViewModeChange: (MediaViewMode) -> Unit,
    onRefresh: () -> Unit,
    onPlayFromStart: (Video, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(showSearch) {
        if (showSearch) {
            searchFocusRequester.requestFocus()
            keyboardController?.show()
        }
    }
    BackHandler(enabled = showSearch) {
        showSearch = false
        query = ""
        keyboardController?.hide()
    }
    var sortMenu by remember { mutableStateOf(false) }
    var libraryMenu by remember { mutableStateOf(false) }
    var selectedMenuVideo by remember { mutableStateOf<Video?>(null) }
    var informationVideo by remember { mutableStateOf<Video?>(null) }
    var showHistory by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var incognito by rememberSaveable { mutableStateOf(false) }
    var groupByFolder by rememberSaveable { mutableStateOf(false) }

    val filteredVideos = remember(videos, query) {
        if (query.isBlank()) videos else videos.filter {
            it.title.contains(query.trim(), true) || it.path.contains(query.trim(), true) || (it.mimeType?.contains(query.trim(), true) == true)
        }
    }
    val historyVideos = remember(videos, recentVideoIds) { recentVideoIds.mapNotNull { id -> videos.firstOrNull { it.id == id } } }
    val videoGroups = remember(filteredVideos, groupByFolder) {
        if (!groupByFolder) listOf("" to filteredVideos)
        else filteredVideos.groupBy { it.path.substringBeforeLast('/', "Autres") }.toList().sortedBy { it.first.lowercase(Locale.ROOT) }
    }
    val progressById = remember(resumePositions) { resumePositions.associateBy { it.videoId } }
    val resumeVideos = remember(filteredVideos, resumePositions) {
        val available = filteredVideos.associateBy { it.id }
        resumePositions.mapNotNull { progress ->
            available[progress.videoId]?.takeIf {
                progress.positionMs > 0L && (it.durationMs <= 0L || progress.positionMs < it.durationMs)
            }
        }
    }

    EnterAlwaysHeaderLayout(
        modifier = modifier.fillMaxSize(),
        header = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(KintanaFondEcran)
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(Modifier.height(8.dp))
                BoxWithConstraints {
                    // Sur écran compact, cinq boutons de 48 dp ne laisseraient que « Vid »
                    // au titre : réduire les cibles et la taille du titre pour qu'il reste lisible.
                    val compact = maxWidth < 380.dp
                    val tailleBouton = if (compact) 40.dp else 48.dp
                    Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (showSearch) {
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(color = KintanaBlanc, fontSize = 15.sp),
                            modifier = Modifier.weight(1f).focusRequester(searchFocusRequester),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (query.isBlank()) Text("Rechercher une vidéo…", color = KintanaGrisTexte, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    inner()
                                }
                            }
                        )
                    } else {
                        Text(
                            text = "Vidéos",
                            color = KintanaBlanc,
                            fontSize = if (compact) 22.sp else 28.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    IconButton(
                        onClick = {
                            if (showSearch) {
                                showSearch = false
                                query = ""
                                keyboardController?.hide()
                            } else showSearch = true
                        },
                        modifier = Modifier.size(tailleBouton)
                    ) {
                        Icon(
                            imageVector = if (showSearch) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = if (showSearch) "Fermer la recherche" else "Rechercher une vidéo",
                            tint = KintanaGrisTexte
                        )
                    }
                    Box {
                        IconButton(onClick = { sortMenu = true }, modifier = Modifier.size(tailleBouton)) {
                            Icon(Icons.Default.Sort, "Trier les vidéos", tint = KintanaGrisTexte)
                        }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Date : récente d’abord") },
                                trailingIcon = { if (sortOrder == MediaSortOrder.DATE_RECENTE) Icon(Icons.Default.Check, null) },
                                onClick = { onSortOrderChange(MediaSortOrder.DATE_RECENTE); sortMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Nom : A à Z") },
                                trailingIcon = { if (sortOrder == MediaSortOrder.NOM_A_Z) Icon(Icons.Default.Check, null) },
                                onClick = { onSortOrderChange(MediaSortOrder.NOM_A_Z); sortMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Nom : Z à A") },
                                trailingIcon = { if (sortOrder == MediaSortOrder.NOM_Z_A) Icon(Icons.Default.Check, null) },
                                onClick = { onSortOrderChange(MediaSortOrder.NOM_Z_A); sortMenu = false }
                            )
                        }
                    }
                    IconButton(
                        onClick = { onViewModeChange(if (viewMode == MediaViewMode.LISTE) MediaViewMode.GRILLE else MediaViewMode.LISTE) },
                        modifier = Modifier.size(tailleBouton)
                    ) {
                        Icon(
                            imageVector = if (viewMode == MediaViewMode.LISTE) Icons.Default.GridView else Icons.Default.ViewList,
                            contentDescription = if (viewMode == MediaViewMode.LISTE) "Afficher en grille" else "Afficher en liste",
                            tint = KintanaGrisTexte
                        )
                    }
                    IconButton(onClick = { showHistory = true }, enabled = historyVideos.isNotEmpty(), modifier = Modifier.size(tailleBouton)) {
                        Icon(Icons.Default.History, "Historique vidéo", tint = if (historyVideos.isEmpty()) KintanaGrisTexte else KintanaOr)
                    }
                    Box {
                        IconButton(onClick = { libraryMenu = true }, modifier = Modifier.size(tailleBouton)) {
                            Icon(Icons.Default.MoreVert, "Options de la bibliothèque", tint = KintanaGrisTexte)
                        }
                        DropdownMenu(expanded = libraryMenu, onDismissRequest = { libraryMenu = false }) {
                            DropdownMenuItem(text = { Text("Réglages généraux") }, onClick = { libraryMenu = false; onOpenSettings() })
                            DropdownMenuItem(text = { Text("Paramètres d’affichage") }, onClick = { libraryMenu = false; showSettings = true })
                            DropdownMenuItem(text = { Text(if (incognito) "Quitter le mode incognito" else "Mode incognito") }, onClick = { incognito = !incognito; libraryMenu = false })
                            DropdownMenuItem(text = { Text(if (groupByFolder) "Dégrouper les vidéos" else "Regrouper par dossier") }, onClick = { groupByFolder = !groupByFolder; libraryMenu = false })
                            DropdownMenuItem(text = { Text("Actualiser la bibliothèque") }, onClick = { libraryMenu = false; onRefresh() })
                        }
                    }
                    }
                }
                if (showSearch && query.isNotBlank()) {
                    Text(
                        text = "${filteredVideos.size} résultat(s)",
                        color = KintanaGrisTexte,
                        fontSize = 11.sp,
                        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 2.dp, bottom = 2.dp)
                    )
                }
            }
        },
        content = { bodyModifier ->
            Column(modifier = bodyModifier.background(KintanaFondEcran).padding(horizontal = 16.dp)) {
                        if (resumeVideos.isNotEmpty()) {
            Text("Reprendre", color = KintanaBlanc, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.padding(top = 6.dp, bottom = 8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                items(resumeVideos, key = { it.id }) { video ->
                    VideoCard(video, progressById[video.id]?.positionMs ?: 0L,
                        { onVideoClick(video, !incognito) }, { selectedMenuVideo = video }, Modifier.width(155.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        val bottomListPadding = computeListBottomPadding(LocalKintanaBottomPadding.current)
        if (viewMode == MediaViewMode.GRILLE) {
            LazyVerticalGrid(columns = GridCells.Fixed(2), modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = bottomListPadding), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                if (filteredVideos.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { EmptyVideos(videos.isEmpty()) }
                videoGroups.forEach { (folder, groupVideos) ->
                    if (groupByFolder) item(span = { GridItemSpan(maxLineSpan) }, key = "folder:$folder") {
                        Text("${folder.substringAfterLast('/')} · ${groupVideos.size}", color = KintanaOr, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                    }
                    gridItems(groupVideos, key = { it.id }) { video -> VideoCard(video, progressById[video.id]?.positionMs ?: 0L, { onVideoClick(video, !incognito) }, { selectedMenuVideo = video }) }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = bottomListPadding)
            ) {
                if (filteredVideos.isEmpty()) item { EmptyVideos(videos.isEmpty()) }
                videoGroups.forEach { (folder, groupVideos) ->
                    if (groupByFolder) item(key = "folder:$folder") { Text("${folder.substringAfterLast('/')} · ${groupVideos.size}", color = KintanaOr, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 3.dp)) }
                    items(groupVideos, key = { it.id }) { video -> VideoRow(video, progressById[video.id]?.positionMs ?: 0L, { onVideoClick(video, !incognito) }, { selectedMenuVideo = video }) }
                }
            }
        }

            }
        }
    )


    if (showSettings) AlertDialog(
        onDismissRequest = { showSettings = false }, containerColor = KintanaNoirSurface,
        title = { Text("Affichage des vidéos", color = KintanaOr, fontWeight = FontWeight.Bold) },
        text = { Column {
            TextButton(onClick = { onViewModeChange(MediaViewMode.LISTE); showSettings = false }) { Text("Vue liste", color = KintanaBlanc) }
            TextButton(onClick = { onViewModeChange(MediaViewMode.GRILLE); showSettings = false }) { Text("Vue grille", color = KintanaBlanc) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = groupByFolder, onCheckedChange = { groupByFolder = it })
                Text("Regrouper par dossier", color = KintanaBlanc)
            }
        } }, confirmButton = { TextButton(onClick = { showSettings = false }) { Text("Fermer", color = KintanaOr) } }
    )

    if (showHistory) AlertDialog(onDismissRequest = { showHistory = false }, containerColor = KintanaNoirSurface,
        title = { Text("Historique vidéo", color = KintanaOr, fontWeight = FontWeight.Bold) },
        text = { Column { if (historyVideos.isEmpty()) Text("Aucune vidéo récemment lue.", color = KintanaGrisTexte)
            historyVideos.take(12).forEach { video -> TextButton(onClick = { showHistory = false; onVideoClick(video, false) }, Modifier.fillMaxWidth()) { Text(video.title, color = KintanaBlanc, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
        } }, confirmButton = { TextButton(onClick = { showHistory = false }) { Text("Fermer", color = KintanaOr) } })

    selectedMenuVideo?.let { video -> AlertDialog(onDismissRequest = { selectedMenuVideo = null }, containerColor = KintanaNoirSurface,
        title = { Text(video.title, color = KintanaOr, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = { Column {
            TextButton(onClick = { selectedMenuVideo = null; onVideoClick(video, !incognito) }, Modifier.fillMaxWidth()) { Text("Lire / reprendre", color = KintanaBlanc) }
            TextButton(onClick = { selectedMenuVideo = null; onPlayFromStart(video, !incognito) }, Modifier.fillMaxWidth()) { Text("Lire depuis le début", color = KintanaBlanc) }
            TextButton(onClick = { selectedMenuVideo = null; onPlayAllFrom(video, !incognito) }, Modifier.fillMaxWidth()) { Text("Lire tout depuis ici", color = KintanaBlanc) }
            TextButton(onClick = { selectedMenuVideo = null; onPlayAsAudio(video, !incognito) }, Modifier.fillMaxWidth()) { Text("Lire comme audio", color = KintanaBlanc) }
            TextButton(onClick = { selectedMenuVideo = null; onQueueVideo(video) }, Modifier.fillMaxWidth()) { Text("Ajouter à la file vidéo ($videoQueueSize)", color = KintanaBlanc) }
            TextButton(onClick = { selectedMenuVideo = null; onChooseSubtitles(video) }, Modifier.fillMaxWidth()) { Text("Choisir des sous-titres…", color = KintanaBlanc) }
            TextButton(onClick = { selectedMenuVideo = null; informationVideo = video }, Modifier.fillMaxWidth()) { Text("Informations", color = KintanaBlanc) }
            TextButton(onClick = { selectedMenuVideo = null; onToggleFavorite(video) }, Modifier.fillMaxWidth()) { Text(if (video.id in favoriteVideoIds) "Retirer des favoris" else "Ajouter aux favoris", color = KintanaBlanc) }
            TextButton(onClick = { selectedMenuVideo = null; partagerVideo(context, video) }, Modifier.fillMaxWidth()) { Text("Partager…", color = KintanaBlanc) }
            TextButton(onClick = { selectedMenuVideo = null; onDeleteVideo(video) }, Modifier.fillMaxWidth()) { Text("Supprimer…", color = KintanaRougeSuppression) }
        } }, confirmButton = { TextButton(onClick = { selectedMenuVideo = null }) { Text("Fermer", color = KintanaOr) } }) }

    informationVideo?.let { video -> AlertDialog(onDismissRequest = { informationVideo = null }, containerColor = KintanaNoirSurface,
        title = { Text("Informations vidéo", color = KintanaOr, fontWeight = FontWeight.Bold) },
        text = { Column { Text(video.title, color = KintanaBlanc, fontWeight = FontWeight.Bold); Spacer(Modifier.height(6.dp)); Text("Durée : ${formatDuree(video.durationMs)}", color = KintanaGrisTexte, fontSize = 12.sp); Text("Format : ${formaterFormat(video)}", color = KintanaGrisTexte, fontSize = 12.sp); Text("Fichier : ${video.path.substringAfterLast('/')}", color = KintanaGrisTexte, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) } },
        confirmButton = { TextButton(onClick = { informationVideo = null }) { Text("Fermer", color = KintanaOr) } }) }
}

@Composable
private fun EmptyVideos(noVideos: Boolean) {
    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.Videocam, null, tint = KintanaGrisTexte, modifier = Modifier.size(42.dp)); Spacer(Modifier.height(8.dp))
        Text(if (noVideos) "Aucune vidéo trouvée" else "Aucun résultat", color = KintanaBlanc, fontWeight = FontWeight.Bold)
        Text("Ajoutez des vidéos sur l’appareil puis actualisez la bibliothèque.", color = KintanaGrisTexte, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun VideoRow(video: Video, positionMs: Long, onClick: () -> Unit, onOptions: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).clickable(onClick = onClick).padding(vertical = 7.dp, horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(72.dp)) {
            VideoThumbnail(video, Modifier.size(width = 72.dp, height = 45.dp))
            VideoProgressLine(positionMs, video.durationMs)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(video.title, color = KintanaBlanc, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${formatDuree(video.durationMs)} · ${formaterFormat(video)}${videoQuality(video)?.let { " · $it" } ?: ""}", color = KintanaGrisTexte, fontSize = 11.sp)
        }
        IconButton(onClick = onOptions) { Icon(Icons.Default.MoreVert, "Options vidéo", tint = KintanaGrisTexte) }
    }
}

@Composable
private fun VideoCard(video: Video, positionMs: Long, onClick: () -> Unit, onOptions: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(KintanaNoirSurface).clickable(onClick = onClick).padding(8.dp)) {
        Box {
            VideoThumbnail(video, Modifier.fillMaxWidth().aspectRatio(16f / 10f))
            Text(formatDuree(video.durationMs), color = Color.White, fontSize = 10.sp, modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp).background(Color.Black.copy(alpha = .75f), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 2.dp))
            videoQuality(video)?.let { quality -> Text(quality, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).background(Color.Black.copy(alpha = .75f), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 2.dp)) }
        }
        VideoProgressLine(positionMs, video.durationMs)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(video.title, color = KintanaBlanc, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(formaterFormat(video), color = KintanaGrisTexte, fontSize = 10.sp)
            }
            IconButton(onClick = onOptions, Modifier.size(32.dp)) { Icon(Icons.Default.MoreVert, "Options vidéo", tint = KintanaGrisTexte) }
        }
    }
}

@Composable
private fun VideoProgressLine(positionMs: Long, durationMs: Long) {
    val fraction = videoProgressFraction(positionMs, durationMs)
    if (fraction > 0f) {
        Box(Modifier.fillMaxWidth().height(3.dp).background(KintanaNoirBordure)) {
            Box(Modifier.fillMaxWidth(fraction).height(3.dp).background(KintanaOr))
        }
    }
}

@Composable
private fun VideoThumbnail(video: Video, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var bitmap by remember(video.id) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(video.id) { bitmap = withContext(Dispatchers.IO) { runCatching { MediaMetadataRetriever().let { retriever -> try { retriever.setDataSource(context, video.contentUri); retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) } finally { retriever.release() } } }.getOrNull() } }
    Box(modifier.clip(RoundedCornerShape(7.dp)).background(KintanaNoirSurfaceElevee), contentAlignment = Alignment.Center) {
        if (bitmap != null) androidx.compose.foundation.Image(bitmap!!.asImageBitmap(), null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize()) else Icon(Icons.Default.Videocam, null, tint = KintanaOr, modifier = Modifier.size(25.dp))
    }
}

private fun partagerVideo(context: Context, video: Video) {
    val intent = Intent(Intent.ACTION_SEND).apply { type = video.mimeType ?: "video/*"; putExtra(Intent.EXTRA_STREAM, video.contentUri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    runCatching { context.startActivity(Intent.createChooser(intent, "Partager la vidéo")) }
}

private fun videoQuality(video: Video): String? {
    val height = video.resolution?.substringAfter('x', "")?.toIntOrNull() ?: return null
    return when {
        height >= 2_160 -> "4K"
        height >= 1_080 -> "1080p"
        height >= 720 -> "720p"
        height > 0 -> "SD"
        else -> null
    }
}

private fun formaterFormat(video: Video): String = video.mimeType?.takeIf { it.isNotBlank() }?.substringAfter('/')?.uppercase() ?: video.path.substringAfterLast('.', "").uppercase().ifBlank { "Format inconnu" }
private fun formatDuree(ms: Long): String { val seconds = (ms / 1000L).coerceAtLeast(0L); return String.format(Locale.US, "%d:%02d", seconds / 60L, seconds % 60L) }
