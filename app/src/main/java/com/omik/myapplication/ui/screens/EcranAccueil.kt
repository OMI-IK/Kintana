package com.omik.myapplication.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import coil.compose.AsyncImage
import com.omik.myapplication.data.model.Song
import com.omik.myapplication.data.model.Video
import com.omik.myapplication.data.online.OnlineSuggestion
import com.omik.myapplication.data.video.VideoProgress
import com.omik.myapplication.data.video.videoProgressFraction
import com.omik.myapplication.engine.HomeFeed
import com.omik.myapplication.engine.HomeMix
import com.omik.myapplication.engine.HomeMixAccent
import com.omik.myapplication.engine.HomeQuickPick
import com.omik.myapplication.engine.HomeVideoRecommendationEngine
import com.omik.myapplication.engine.HomeVideoSuggestion
import com.omik.myapplication.engine.VideoSuggestionReason
import com.omik.myapplication.ui.components.AnimatedVideoPreviewThumbnail
import com.omik.myapplication.ui.components.FastScrollLazyColumn as LazyColumn
import com.omik.myapplication.ui.components.KintanaProfileAvatar
import com.omik.myapplication.ui.components.LocalKintanaBottomPadding
import com.omik.myapplication.ui.components.SongArtwork
import com.omik.myapplication.ui.components.computeListBottomPadding
import com.omik.myapplication.ui.components.refletVerre
import com.omik.myapplication.ui.displaySubtitle
import com.omik.myapplication.ui.displayTitle
import com.omik.myapplication.ui.i18n.KintanaStrings
import com.omik.myapplication.ui.i18n.LocalKintanaStrings
import com.omik.myapplication.ui.i18n.homeGreeting
import com.omik.myapplication.ui.theme.KintanaBlanc
import com.omik.myapplication.ui.theme.KintanaGrisTexte
import com.omik.myapplication.ui.theme.KintanaNoirBordure
import com.omik.myapplication.ui.theme.KintanaNoirFond
import com.omik.myapplication.ui.theme.KintanaNoirSurface
import com.omik.myapplication.ui.theme.KintanaNoirSurfaceElevee
import com.omik.myapplication.ui.theme.KintanaOr

private val KintanaTurquoise = Color(0xFF3A9FB6)

@Composable
fun EcranAccueil(
    feed: HomeFeed,
    profilePhotoUri: String?,
    displayName: String = "",
    onOpenSettings: () -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onOpenMusicLibrary: () -> Unit,
    modifier: Modifier = Modifier,
    onlineSuggestions: List<OnlineSuggestion> = emptyList(),
    extraitEnCoursKey: String? = null,
    extraitEnLecture: Boolean = false,
    onToggleExtrait: (OnlineSuggestion) -> Unit = {},
    onOpenSuggestion: (OnlineSuggestion) -> Unit = {},
    communityRecommendations: List<Song> = emptyList(),
    videos: List<Video> = emptyList(),
    videoResumes: List<VideoProgress> = emptyList(),
    recentVideoIds: List<Long> = emptyList(),
    favoriteVideoIds: List<Long> = emptyList(),
    videoModuleEnabled: Boolean = true,
    onVideoClick: (Video) -> Unit = {},
    onOpenVideosTab: () -> Unit = {},
) {
    val strings = LocalKintanaStrings.current
    val resolvedUserName = displayName.trim().ifBlank { strings.defaultProfileName }
    var filtre by remember { mutableIntStateOf(0) }
    val filtres = listOf(
        strings.homeFilterAll,
        strings.homeFilterFavorites,
        strings.homeFilterMixes,
        strings.homeFilterDiscover,
    )

    val bottomPadding = computeListBottomPadding(LocalKintanaBottomPadding.current)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 12.dp, bottom = bottomPadding),
    ) {
        item(key = "home-header") {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = strings.homeGreeting(feed.greeting),
                            color = KintanaBlanc,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = resolvedUserName,
                            color = KintanaTurquoise,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    KintanaProfileAvatar(
                        photoUri = profilePhotoUri,
                        sizeDp = 40.dp,
                        modifier = Modifier.clickable(onClick = onOpenSettings),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    filtres.forEachIndexed { index, label ->
                        val selectionne = filtre == index
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (selectionne) KintanaOr else KintanaNoirSurfaceElevee
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selectionne) KintanaOr else KintanaNoirBordure,
                                    shape = RoundedCornerShape(50),
                                )
                                .clickable { filtre = index }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = label,
                                color = if (selectionne) KintanaNoirFond else KintanaBlanc,
                                fontSize = 12.sp,
                                fontWeight = if (selectionne) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }

        if (feed.isEmpty) {
            item(key = "home-empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = KintanaOr,
                        modifier = Modifier.size(40.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = strings.homeEmptyTitle,
                        color = KintanaBlanc,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = strings.homeEmptyBody,
                        color = KintanaGrisTexte,
                        fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(16.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(KintanaOr)
                            .clickable(onClick = onOpenMusicLibrary)
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = strings.homeOpenMusic,
                            color = KintanaNoirFond,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            return@LazyColumn
        }

        if (filtre == 0 && feed.quickPicks.isNotEmpty()) {
            item(key = "home-quick-grid") {
                Spacer(Modifier.height(20.dp))
                val rows = feed.quickPicks.chunked(2)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rows.forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            pair.forEach { pick ->
                                val title = pick.displayTitle(feed.mixes, strings)
                                QuickPickCard(
                                    pick = pick,
                                    title = title,
                                    onClick = {
                                        if (pick.songs.isNotEmpty()) {
                                            onPlaySongs(pick.songs, 0, pick.displayQueueLabel(feed.mixes, strings))
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        if (filtre == 0 && feed.forYou.isNotEmpty()) {
            item(key = "home-for-you") {
                Spacer(Modifier.height(20.dp))
                SongCarouselSection(
                    title = strings.homeSectionForYou,
                    accent = KintanaOr,
                    songs = feed.forYou,
                    queueLabel = strings.homeSectionForYou,
                    onPlayAt = { index -> onPlaySongs(feed.forYou, index, strings.homeSectionForYou) },
                )
            }
        }

        if (filtre == 1 && feed.favorites.isNotEmpty()) {
            item(key = "home-favorites") {
                Spacer(Modifier.height(20.dp))
                SongCarouselSection(
                    title = strings.homeFilterFavorites,
                    accent = KintanaOr,
                    songs = feed.favorites,
                    queueLabel = strings.homeFilterFavorites,
                    onPlayAt = { index ->
                        onPlaySongs(feed.favorites, index, strings.homeFilterFavorites)
                    },
                )
            }
        }

        if ((filtre == 0 || filtre == 2) && feed.mixes.isNotEmpty()) {
            item(key = "home-mixes") {
                Spacer(Modifier.height(20.dp))
                MixCarouselSection(
                    title = strings.homeSectionMadeForYou,
                    mixes = feed.mixes,
                    strings = strings,
                    onPlayMix = { mix ->
                        onPlaySongs(mix.songs, 0, mix.displayTitle(strings))
                    },
                )
            }
        }

        if ((filtre == 0 || filtre == 3) && feed.discover.isNotEmpty()) {
            item(key = "home-discover") {
                Spacer(Modifier.height(20.dp))
                SongCarouselSection(
                    title = strings.homeSectionDiscover,
                    accent = KintanaTurquoise,
                    songs = feed.discover,
                    queueLabel = strings.homeSectionDiscover,
                    onPlayAt = { index -> onPlaySongs(feed.discover, index, strings.homeSectionDiscover) },
                )
            }
        }

        if ((filtre == 0 || filtre == 3) && (onlineSuggestions.isNotEmpty() || communityRecommendations.isNotEmpty())) {
            item(key = "home-online-discover") {
                Spacer(Modifier.height(20.dp))
                OnlineDiscoverSection(
                    suggestions = onlineSuggestions,
                    communityRecommendations = communityRecommendations,
                    extraitEnCoursKey = extraitEnCoursKey,
                    extraitEnLecture = extraitEnLecture,
                    onToggleExtrait = onToggleExtrait,
                    onOpenSuggestion = onOpenSuggestion,
                    onPlayCommunitySong = { index ->
                        onPlaySongs(communityRecommendations, index, "Découverte en ligne")
                    },
                )
            }
        }

        if (filtre == 0 && videoModuleEnabled && videos.isNotEmpty()) {
            item(key = "home-videos") {
                val (resumeList, suggestedList) = remember(videos, videoResumes, recentVideoIds, favoriteVideoIds) {
                    HomeVideoRecommendationEngine.build(
                        videos = videos,
                        resumePositions = videoResumes,
                        recentVideoIds = recentVideoIds,
                        favoriteVideoIds = favoriteVideoIds
                    )
                }
                if (resumeList.isNotEmpty() || suggestedList.isNotEmpty()) {
                    Spacer(Modifier.height(20.dp))
                    HomeVideosSection(
                        resumeVideos = resumeList,
                        suggestions = suggestedList,
                        onVideoClick = onVideoClick,
                        onSeeAll = onOpenVideosTab
                    )
                }
            }
        }

        if (filtre == 0 && feed.recentlyAdded.isNotEmpty()) {
            item(key = "home-recent-added") {
                Spacer(Modifier.height(20.dp))
                SongCarouselSection(
                    title = strings.homeSectionRecentlyAdded,
                    accent = KintanaOr,
                    songs = feed.recentlyAdded,
                    queueLabel = strings.homeSectionRecentlyAdded,
                    onPlayAt = { index ->
                        onPlaySongs(feed.recentlyAdded, index, strings.homeSectionRecentlyAdded)
                    },
                )
            }
        }

        val filtreVide = when (filtre) {
            1 -> feed.favorites.isEmpty()
            2 -> feed.mixes.isEmpty()
            3 -> feed.discover.isEmpty()
            else -> false
        }
        if (filtreVide) {
            item(key = "home-filter-empty") {
                Text(
                    text = strings.homeFilterEmpty,
                    color = KintanaGrisTexte,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 36.dp),
                )
            }
        }
    }
}

@Composable
private fun OnlineDiscoverSection(
    suggestions: List<OnlineSuggestion>,
    communityRecommendations: List<Song>,
    extraitEnCoursKey: String?,
    extraitEnLecture: Boolean,
    onToggleExtrait: (OnlineSuggestion) -> Unit,
    onOpenSuggestion: (OnlineSuggestion) -> Unit,
    onPlayCommunitySong: (Int) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.width(4.dp).height(18.dp).clip(RoundedCornerShape(2.dp)).background(KintanaTurquoise),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Découvrir en ligne",
                color = KintanaBlanc, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Extrait 30 s",
                color = KintanaTurquoise, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            )
        }
        Spacer(Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(
                items = communityRecommendations.withIndex().toList(),
                key = { "community-${it.value.id}" }
            ) { (index, song) ->
                Column(
                    modifier = Modifier
                        .width(132.dp)
                        .clickable { onPlayCommunitySong(index) },
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                            .background(KintanaNoirSurfaceElevee)
                            .border(1.dp, KintanaOr.copy(alpha = 0.6f), RoundedCornerShape(12.dp)),
                    ) {
                        SongArtwork(
                            uri = song.albumArtUri,
                            modifier = Modifier.fillMaxSize(),
                            showVinylFallback = true,
                        )
                        Box(
                            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).size(32.dp)
                                .clip(RoundedCornerShape(50))
                                .background(KintanaOr),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Lire ${song.displayTitle()}",
                                tint = KintanaNoirFond,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = song.displayTitle(), color = KintanaBlanc, fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = song.displaySubtitle(), color = KintanaGrisTexte, fontSize = 11.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Suggéré par la famille",
                        color = KintanaOr, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            items(suggestions, key = { it.dedupKey + it.sourceLabel }) { suggestion ->
                val isCurrent = extraitEnCoursKey == suggestion.dedupKey
                Column(modifier = Modifier.width(132.dp)) {
                    Box(
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                            .background(KintanaNoirSurfaceElevee)
                            .border(1.dp, KintanaNoirBordure, RoundedCornerShape(12.dp)),
                    ) {
                        if (suggestion.artworkUrl.isNullOrBlank()) {
                            SongArtwork(uri = null, modifier = Modifier.fillMaxSize(), showVinylFallback = true)
                        } else {
                            AsyncImage(
                                model = suggestion.artworkUrl,
                                contentDescription = suggestion.title,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Box(
                            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).size(32.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (isCurrent) KintanaTurquoise else KintanaOr)
                                .clickable { onToggleExtrait(suggestion) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isCurrent && extraitEnLecture) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (suggestion.previewUrl.isNullOrBlank()) "Aucun extrait disponible" else "Écouter l’extrait de ${suggestion.title}",
                                tint = KintanaNoirFond,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        if (suggestion.pageUrl.isNullOrBlank()) {
                            // Pas de lien externe : la carte reste informative.
                        } else {
                            Box(
                                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(28.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(KintanaNoirFond.copy(alpha = 0.55f))
                                    .clickable { onOpenSuggestion(suggestion) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Ouvrir la fiche ${suggestion.sourceLabel}",
                                    tint = KintanaBlanc,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = suggestion.title, color = KintanaBlanc, fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = suggestion.artist, color = KintanaGrisTexte, fontSize = 11.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = listOfNotNull(
                            suggestion.genre,
                            suggestion.reason,
                            suggestion.sourceLabel
                        ).joinToString(" · "),
                        color = KintanaTurquoise, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickPickCard(
    pick: HomeQuickPick,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(KintanaNoirSurface)
            .refletVerre(10.dp)
            .border(1.dp, KintanaNoirBordure, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .background(KintanaNoirSurfaceElevee),
            contentAlignment = Alignment.Center,
        ) {
            SongArtwork(
                uri = pick.coverSong?.albumArtUri,
                modifier = Modifier.fillMaxSize(),
                showVinylFallback = true,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            color = KintanaBlanc,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
        )
    }
}

@Composable
private fun SongCarouselSection(
    title: String,
    accent: Color,
    songs: List<Song>,
    queueLabel: String,
    onPlayAt: (Int) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accent),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                color = KintanaBlanc,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(
                items = songs.withIndex().toList(),
                key = { "$queueLabel-${it.value.id}" },
            ) { (index, song) ->
                Column(
                    modifier = Modifier
                        .width(132.dp)
                        .clickable { onPlayAt(index) },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(KintanaNoirSurfaceElevee)
                            .border(1.dp, KintanaNoirBordure, RoundedCornerShape(12.dp)),
                    ) {
                        SongArtwork(
                            uri = song.albumArtUri,
                            modifier = Modifier.fillMaxSize(),
                            showVinylFallback = true,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = song.displayTitle(),
                        color = KintanaBlanc,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = song.displaySubtitle(),
                        color = KintanaGrisTexte,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun MixCarouselSection(
    title: String,
    mixes: List<HomeMix>,
    strings: KintanaStrings,
    onPlayMix: (HomeMix) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(KintanaTurquoise),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                color = KintanaBlanc,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(mixes, key = { it.id }) { mix ->
                val mixTitle = mix.displayTitle(strings)
                val accent = if (mix.accentKind == HomeMixAccent.GOLD) KintanaOr else KintanaTurquoise
                Column(
                    modifier = Modifier
                        .width(146.dp)
                        .clickable { onPlayMix(mix) },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(KintanaNoirSurfaceElevee)
                            .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
                    ) {
                        SongArtwork(
                            uri = mix.songs.firstOrNull()?.albumArtUri,
                            modifier = Modifier.fillMaxSize(),
                            showVinylFallback = true,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))
                                    )
                                ),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .size(30.dp)
                                .clip(RoundedCornerShape(50))
                                .background(accent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = strings.homePlayMixFormat.format(Locale.ROOT, mixTitle),
                                tint = KintanaNoirFond,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Text(
                            text = "MIX",
                            color = accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = mixTitle,
                        color = KintanaBlanc,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = strings.homeTrackCountFormat.format(Locale.ROOT, mix.songs.size),
                        color = KintanaGrisTexte,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeVideosSection(
    resumeVideos: List<HomeVideoSuggestion>,
    suggestions: List<HomeVideoSuggestion>,
    onVideoClick: (Video) -> Unit,
    onSeeAll: () -> Unit,
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(KintanaOr),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (resumeVideos.isNotEmpty()) "Vidéos à reprendre" else "Vidéos",
                    color = KintanaBlanc,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "Tout voir",
                color = KintanaTurquoise,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onSeeAll)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        val itemsList = (resumeVideos + suggestions).distinctBy { it.video.id }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(itemsList, key = { "home-video-${it.video.id}" }) { item ->
                HomeVideoCard(item = item, onClick = { onVideoClick(item.video) })
            }
        }
    }
}

@Composable
private fun HomeVideoCard(
    item: HomeVideoSuggestion,
    onClick: () -> Unit,
) {
    val video = item.video
    val progressFraction = videoProgressFraction(item.positionMs, video.durationMs)
    val badgeColor = when (item.reason) {
        VideoSuggestionReason.RESUME -> KintanaOr
        VideoSuggestionReason.NEXT_EPISODE -> KintanaTurquoise
        else -> Color(0xCC1E2633)
    }
    val badgeTextColor = when (item.reason) {
        VideoSuggestionReason.RESUME, VideoSuggestionReason.NEXT_EPISODE -> KintanaNoirFond
        else -> Color.White
    }
    Column(
        modifier = Modifier
            .width(184.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(KintanaNoirSurface)
            .border(1.dp, KintanaNoirBordure, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp)),
        ) {
            AnimatedVideoPreviewThumbnail(
                video = video,
                modifier = Modifier.fillMaxSize(),
            )
            // Dégradé bas discret pour améliorer la lisibilité de la durée et de la barre
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(34.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.62f))
                        )
                    ),
            )
            Text(
                text = item.reason.label,
                color = badgeTextColor,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(badgeColor)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(30.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.52f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Lire ${video.title}",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (video.durationMs > 0L) {
                val seconds = (video.durationMs / 1000L).coerceAtLeast(0L)
                Text(
                    text = String.format(Locale.US, "%d:%02d", seconds / 60L, seconds % 60L),
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(horizontal = 6.dp, vertical = if (progressFraction > 0f) 7.dp else 5.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.68f))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
            if (progressFraction > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.25f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressFraction)
                            .height(3.dp)
                            .background(KintanaOr)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = video.title,
            color = KintanaBlanc,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 15.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }
}

internal fun HomeQuickPick.displayTitle(mixes: List<HomeMix>, strings: KintanaStrings): String = when (id) {
    "quick-favorites" -> strings.homeQuickFavorites
    "quick-recent" -> strings.homeQuickListenAgain
    "quick-discover" -> strings.homeSectionDiscover
    else -> mixes.firstOrNull { id == "quick-${it.id}" }?.displayTitle(strings) ?: title
}

internal fun HomeQuickPick.displayQueueLabel(
    mixes: List<HomeMix>,
    strings: KintanaStrings,
): String = when {
    id.startsWith("quick-song-") -> strings.homeSectionForYou
    else -> displayTitle(mixes, strings)
}

internal fun HomeMix.displayTitle(strings: KintanaStrings): String {
    val isArtistMix = id.startsWith("mix-artist-")
    val subject = displaySubject?.takeIf { it.isNotBlank() } ?: songs.firstOrNull()?.let { song ->
        if (isArtistMix) song.artist.trim() else song.genre.trim()
    }.orEmpty()
    val format = if (isArtistMix) {
        strings.homeMixArtistFormat
    } else {
        strings.homeMixGenreFormat
    }
    return format.format(Locale.ROOT, subject)
}
