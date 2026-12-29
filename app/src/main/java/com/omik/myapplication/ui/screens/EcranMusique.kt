package com.omik.myapplication.ui.screens

import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.foundation.layout.heightIn
import com.omik.myapplication.ui.components.EnterAlwaysHeaderLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import com.omik.myapplication.R
import com.omik.myapplication.data.model.Playlist
import com.omik.myapplication.data.model.MediaSortOrder
import com.omik.myapplication.data.model.MediaViewMode
import com.omik.myapplication.data.model.ContentClassification
import com.omik.myapplication.data.model.ContentType
import com.omik.myapplication.data.model.CustomCategory
import com.omik.myapplication.data.model.Song
import com.omik.myapplication.ui.displayAlbum
import com.omik.myapplication.ui.displayArtist
import com.omik.myapplication.ui.displaySubtitle
import com.omik.myapplication.ui.displayTitle
import com.omik.myapplication.ui.components.ContentClassificationDialog
import com.omik.myapplication.ui.components.FastScrollLazyColumn as LazyColumn
import com.omik.myapplication.ui.components.KintanaProfileAvatar
import com.omik.myapplication.ui.components.LocalKintanaBottomPadding
import com.omik.myapplication.ui.components.RatingBar
import com.omik.myapplication.ui.components.SongArtwork
import com.omik.myapplication.ui.components.computeListBottomPadding
import com.omik.myapplication.ui.components.refletVerre
import com.omik.myapplication.ui.components.SongOptionsMenu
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
import kotlin.random.Random

private val SOUS_ONGLETS = listOf(
    "Titres", "Albums", "Artistes", "Genres", "Playlists",
    "Classique", "Instrumental", "Podcasts"
)

/** Libellé français du filtre par note : singulier sous 2 étoiles, pluriel à partir de 2. */
internal fun libelleFiltreEtoiles(note: Float): String {
    val valeur = if (note % 1f == 0f) note.toInt().toString() else note.toString().replace('.', ',')
    val pluriel = if (note < 2f) "étoile" else "étoiles"
    return "$valeur $pluriel"
}

@Composable
fun EcranMusique(
    songs: List<Song>,
    selectedSubTab: Int,
    searchQuery: String,
    playlists: List<Playlist>,
    customCategories: List<CustomCategory>,
    playlistSelectionnee: Playlist?,
    songsPlaylistSelectionnee: List<Song>,
    onSubTabSelected: (Int) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onPlayRandomPlaylist: (Playlist) -> Unit,
    onLireEnsuite: (Song) -> Unit,
    onAjouterFile: (Song) -> Unit,
    onAjouterPlaylist: (Song) -> Unit,
    onModifierMetadonnees: (Song) -> Unit,
    onParoles: (Song) -> Unit,
    onOuvrirPlaylist: (Playlist) -> Unit,
    onFermerPlaylist: () -> Unit,
    onCreerPlaylist: (String) -> Unit,
    onCreerCategorie: (String) -> Unit,
    onRenommerPlaylist: (Long, String) -> Unit,
    onSupprimerPlaylist: (Long) -> Unit,
    onRetirerDePlaylist: (Long, Long) -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onClassifyManually: (Set<Long>, ContentClassification) -> Unit,
    sortOrder: MediaSortOrder,
    viewMode: MediaViewMode,
    onSortOrderChange: (MediaSortOrder) -> Unit,
    onViewModeChange: (MediaViewMode) -> Unit,
    onSetRingtone: (Song) -> Unit,
    onDeleteSong: (Song) -> Unit = {},
    profilePhotoUri: String? = null,
    nouveauxIds: Set<Long> = emptySet(),
    modifier: Modifier = Modifier
) {
    var groupe by remember { mutableStateOf<GroupeVue?>(null) }
    var dialogueCreation by remember { mutableStateOf(false) }
    var dialogueCreationCategorie by remember { mutableStateOf(false) }
    var categorieAjouteeEnAttente by remember { mutableStateOf<String?>(null) }
    var playlistARenommer by remember { mutableStateOf<Playlist?>(null) }
    var playlistASupprimer by remember { mutableStateOf<Playlist?>(null) }
    var modeSelection by remember { mutableStateOf(false) }
    var selectedSongIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var montrerDialogueClassement by remember { mutableStateOf(false) }
    var menuTriOuvert by remember { mutableStateOf(false) }
    var dialogueFiltreEtoiles by remember { mutableStateOf(false) }
    var filtreEtoiles by remember { mutableStateOf<Float?>(null) }
    var searchOpen by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(searchOpen) {
        if (searchOpen) {
            searchFocusRequester.requestFocus()
            keyboardController?.show()
        }
    }
    BackHandler(enabled = searchOpen) {
        searchOpen = false
        onSearchQueryChange("")
        keyboardController?.hide()
    }

    // Garde le détail ouvert synchronisé après une édition de métadonnées,
    // une note ou un nouveau scan de la bibliothèque.
    LaunchedEffect(songs) {
        groupe = groupe?.let { vue ->
            val liste = when (vue.type) {
                TypeGroupe.ALBUM -> songs.filter { it.album == vue.nom }
                TypeGroupe.ARTISTE -> songs.filter { it.artist == vue.nom }
                TypeGroupe.GENRE -> songs.filter { it.genre == vue.nom }
            }
            vue.copy(chansons = liste)
        }
    }

    val actions = ActionsMorceau(
        lireEnsuite = onLireEnsuite,
        ajouterFile = onAjouterFile,
        ajouterPlaylist = onAjouterPlaylist,
        modifierMetadonnees = onModifierMetadonnees,
        paroles = onParoles,
        definirSonnerie = onSetRingtone,
        supprimerChanson = onDeleteSong
    )

    val toggleSelectionTitre: (Long) -> Unit = { id ->
        selectedSongIds = if (id in selectedSongIds) selectedSongIds - id else selectedSongIds + id
    }
    val selectionnerParAppuiLong: (Long) -> Unit = { id ->
        if (!modeSelection) {
            modeSelection = true
            selectedSongIds = setOf(id)
        } else {
            toggleSelectionTitre(id)
        }
    }

    val filtre = searchQuery.trim()
    // Ces dérivations parcourent toute la bibliothèque : elles ne doivent pas
    // être refaites à chaque recomposition (fondu de thème, navigation, etc.).
    val chansonsCorrespondantes = remember(songs, filtre) {
        if (filtre.isBlank()) {
            songs
        } else {
            songs.filter {
                it.title.contains(filtre, ignoreCase = true) ||
                    it.artist.contains(filtre, ignoreCase = true) ||
                    it.album.contains(filtre, ignoreCase = true) ||
                    it.genre.contains(filtre, ignoreCase = true)
            }
        }
    }
    val chansonsFiltrees = remember(chansonsCorrespondantes, filtreEtoiles) {
        chansonsCorrespondantes.filter { chanson ->
            when (val valeur = filtreEtoiles) {
                null -> true
                0f -> !chanson.isRated
                else -> chanson.rating == valeur
            }
        }
    }

    val (nbAlbums, nbArtistes, nbGenres) = remember(songs) {
        Triple(
            songs.map { it.album }.distinct().size,
            songs.map { it.artist }.distinct().size,
            songs.map { it.genre }.distinct().size
        )
    }
    val titresClassiques = remember(chansonsFiltrees) {
        chansonsFiltrees.filter { it.contentClassification?.isClassical == true }
    }
    val titresInstrumentaux = remember(chansonsFiltrees) {
        chansonsFiltrees.filter { it.contentClassification?.isInstrumental == true }
    }
    val podcasts = remember(chansonsFiltrees) {
        chansonsFiltrees.filter { it.contentClassification?.type == ContentType.PODCAST }
    }
    val categorieSelectionnee = customCategories.getOrNull(selectedSubTab - 8)
    val titresPersonnalises = remember(chansonsFiltrees, categorieSelectionnee) {
        categorieSelectionnee?.let { categorie ->
            chansonsFiltrees.filter { categorie.id in it.contentClassification?.customCategoryIds.orEmpty() }
        }.orEmpty()
    }
    val chansonsGenerales = remember(chansonsFiltrees) {
        chansonsFiltrees.filter {
            val classification = it.contentClassification
            classification == null || (
                classification.type != ContentType.PODCAST &&
                    !classification.isClassical && !classification.isInstrumental &&
                    classification.customCategoryIds.isEmpty()
                )
        }
    }
    val chansonsSection = when (selectedSubTab) {
        0 -> chansonsGenerales
        5 -> titresClassiques
        6 -> titresInstrumentaux
        7 -> podcasts
        else -> titresPersonnalises
    }
    val sectionSelectionnable = selectedSubTab == 0 || selectedSubTab in 5..7 || selectedSubTab >= 8
    val groupeAffiche = groupe
    val groupesLectureAleatoire: List<Pair<String, List<Song>>> = remember(
        playlistSelectionnee,
        songsPlaylistSelectionnee,
        groupeAffiche,
        selectedSubTab,
        chansonsFiltrees,
        chansonsSection,
        categorieSelectionnee
    ) {
        when {
            playlistSelectionnee != null -> listOf(playlistSelectionnee.name to songsPlaylistSelectionnee)
            groupeAffiche != null -> listOf(groupeAffiche.nom to groupeAffiche.chansons)
            selectedSubTab == 1 -> chansonsFiltrees
                .filter { it.displayAlbum() != null }
                .groupBy { it.album }.toList()
            selectedSubTab == 2 -> chansonsFiltrees.groupBy { it.artist }.toList()
            selectedSubTab == 3 -> chansonsFiltrees.groupBy { it.genre }.toList()
            selectedSubTab == 4 -> emptyList()
            else -> listOf(
                when (selectedSubTab) {
                    0 -> "Titres aléatoires"
                    5 -> "Classique"
                    6 -> "Instrumental"
                    7 -> "Podcasts"
                    else -> categorieSelectionnee?.name ?: "Catégorie"
                } to chansonsSection
            )
        }.filter { it.second.isNotEmpty() }
    }
    val afficherLectureAleatoire = !modeSelection && remember(
        groupesLectureAleatoire,
        selectedSubTab,
        playlistSelectionnee,
        playlists,
        groupeAffiche
    ) {
        when {
            selectedSubTab == 4 && playlistSelectionnee == null -> playlists.count { it.songCount > 0 } >= 2
            selectedSubTab in 1..3 && groupeAffiche == null -> groupesLectureAleatoire.size >= 2
            else -> groupesLectureAleatoire.any { it.second.size >= 2 }
        }
    }

    LaunchedEffect(customCategories, categorieAjouteeEnAttente) {
        val nomEnAttente = categorieAjouteeEnAttente ?: return@LaunchedEffect
        val index = customCategories.indexOfFirst { it.name.equals(nomEnAttente, ignoreCase = true) }
        if (index >= 0) {
            onSubTabSelected(8 + index)
            categorieAjouteeEnAttente = null
        }
    }

    LaunchedEffect(selectedSubTab) {
        modeSelection = false
        selectedSongIds = emptySet()
    }

    BackHandler(enabled = groupe != null || playlistSelectionnee != null) {
        if (groupe != null) groupe = null else onFermerPlaylist()
    }

    if (dialogueFiltreEtoiles) {
        val choixFiltres = buildList<Pair<String, Float?>> {
            add("Toutes les pistes" to null)
            add("Non notées" to 0f)
            for (demiEtoile in 1..10) {
                val note = demiEtoile / 2f
                val etiquette = libelleFiltreEtoiles(note)
                add(etiquette to note)
            }
        }
        AlertDialog(
            onDismissRequest = { dialogueFiltreEtoiles = false },
            title = { Text("Filtrer par étoiles", color = KintanaOr, fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
                    choixFiltres.forEach { (etiquette, valeur) ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable {
                                filtreEtoiles = valeur
                                dialogueFiltreEtoiles = false
                            }.padding(vertical = 9.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(etiquette, color = KintanaBlanc, modifier = Modifier.weight(1f))
                            if (filtreEtoiles == valeur) Icon(Icons.Default.Check, contentDescription = "Sélectionné", tint = KintanaOr)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { filtreEtoiles = null; dialogueFiltreEtoiles = false }) { Text("Effacer le filtre", color = KintanaOr) }
            },
            dismissButton = { TextButton(onClick = { dialogueFiltreEtoiles = false }) { Text("Fermer") } }
        )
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
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Musique",
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = KintanaBlanc,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    KintanaProfileAvatar(
                        photoUri = profilePhotoUri,
                        modifier = Modifier.clickable(onClick = onOpenSettings),
                        sizeDp = 44.dp
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(KintanaNoirSurface)
                        .border(1.dp, KintanaNoirBordure, RoundedCornerShape(24.dp))
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, tint = KintanaGrisTexte, modifier = Modifier.size(21.dp))
                    Spacer(Modifier.width(10.dp))
                    if (searchOpen) {
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(color = KintanaBlanc, fontSize = 15.sp),
                            modifier = Modifier.weight(1f).focusRequester(searchFocusRequester),
                            decorationBox = { innerTextField ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (searchQuery.isBlank()) Text("Rechercher un titre, un album…", color = KintanaGrisTexte, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    innerTextField()
                                }
                            }
                        )
                        IconButton(
                            onClick = {
                                searchOpen = false
                                onSearchQueryChange("")
                                keyboardController?.hide()
                            },
                            modifier = Modifier.size(36.dp)
                        ) { Icon(Icons.Default.Close, contentDescription = "Fermer la recherche", tint = KintanaGrisTexte) }
                    } else {
                        Text(
                            text = searchQuery.ifBlank { "Rechercher…" },
                            color = KintanaGrisTexte,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).clickable { searchOpen = true }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                if (sectionSelectionnable && groupe == null && playlistSelectionnee == null && modeSelection) {
            Spacer(modifier = Modifier.height(8.dp))
            val toutEstSelectionne = chansonsSection.isNotEmpty() &&
                selectedSongIds.containsAll(chansonsSection.map { it.id })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${selectedSongIds.size} sélectionné(s)",
                    color = KintanaGrisTexte,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    enabled = chansonsSection.isNotEmpty(),
                    onClick = {
                        selectedSongIds = if (toutEstSelectionne) emptySet()
                        else chansonsSection.map { it.id }.toSet()
                    }
                ) { Text(if (toutEstSelectionne) "Tout désélectionner" else "Tout sélectionner", color = KintanaOr) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { montrerDialogueClassement = true },
                    enabled = selectedSongIds.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = KintanaOr)
                ) { Text("Classer", fontSize = 12.sp) }
                TextButton(
                    onClick = {
                        modeSelection = false
                        selectedSongIds = emptySet()
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Terminé", color = KintanaGrisTexte) }
            }
        }
                Spacer(modifier = Modifier.height(4.dp))
                BoxWithConstraints {
                    // Sur écran compact (≤ 360 dp), réduire les onglets pour que « Genres »
                    // reste visible sans devoir faire défiler la rangée.
                    val ongletsCompact = maxWidth < 380.dp
                    val margeOnglet = if (ongletsCompact) 6.dp else 12.dp
                    val tailleOnglet = if (ongletsCompact) 12.sp else 14.sp
                    val tailleAction = if (ongletsCompact) 36.dp else 40.dp
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()).heightIn(min = 44.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
            SOUS_ONGLETS.forEachIndexed { index, titre ->
                val selectionne = index == selectedSubTab
                Column(
                    modifier = Modifier
                        .clickable {
                            groupe = null
                            if (index != 4 && playlistSelectionnee != null) {
                                onFermerPlaylist()
                            }
                            onSubTabSelected(index)
                        }
                        .heightIn(min = 44.dp).padding(horizontal = margeOnglet, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val nombre = when (index) {
                        5 -> songs.count { it.contentClassification?.isClassical == true }
                        6 -> songs.count { it.contentClassification?.isInstrumental == true }
                        7 -> songs.count { it.contentClassification?.type == com.omik.myapplication.data.model.ContentType.PODCAST }
                        else -> null
                    }
                    Text(
                        text = if (nombre != null) "$titre $nombre" else titre,
                        fontSize = tailleOnglet,
                        fontWeight = if (selectionne) FontWeight.Bold else FontWeight.Normal,
                        color = if (selectionne) KintanaOr else KintanaGrisTexte
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Box(
                        modifier = Modifier
                            .width(28.dp)
                            .height(2.dp)
                            .background(if (selectionne) KintanaOr else Color.Transparent)
                    )
                }
            }
            customCategories.forEachIndexed { index, category ->
                val selected = selectedSubTab == 8 + index
                val count = songs.count { category.id in it.contentClassification?.customCategoryIds.orEmpty() }
                Column(
                    modifier = Modifier
                        .clickable {
                            groupe = null
                            if (playlistSelectionnee != null) onFermerPlaylist()
                            onSubTabSelected(8 + index)
                        }
                        .heightIn(min = 44.dp).padding(horizontal = margeOnglet, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "${category.name} $count",
                        fontSize = tailleOnglet,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) KintanaOr else KintanaGrisTexte
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Box(
                        modifier = Modifier
                            .width(28.dp)
                            .height(2.dp)
                            .background(if (selected) KintanaOr else Color.Transparent)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .clickable { dialogueCreationCategorie = true }
                    .heightIn(min = 44.dp).padding(horizontal = margeOnglet, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("+ Catégorie", fontSize = tailleOnglet, color = KintanaOr)
                Spacer(modifier = Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .width(28.dp)
                        .height(2.dp)
                        .background(Color.Transparent)
                )
            }
                    }
                    if (sectionSelectionnable && groupe == null && playlistSelectionnee == null) {
                        IconButton(
                            onClick = { onViewModeChange(if (viewMode == MediaViewMode.LISTE) MediaViewMode.GRILLE else MediaViewMode.LISTE) },
                            modifier = Modifier.size(tailleAction)
                        ) {
                            Icon(
                                imageVector = if (viewMode == MediaViewMode.LISTE) Icons.Default.GridView else Icons.Default.ViewList,
                                contentDescription = if (viewMode == MediaViewMode.LISTE) "Afficher en grille" else "Afficher en liste",
                                tint = KintanaGrisTexte
                            )
                        }
                    }
                    if (selectedSubTab != 4 && groupe == null && playlistSelectionnee == null) {
                        Box {
                            IconButton(onClick = { menuTriOuvert = true }, modifier = Modifier.size(tailleAction)) {
                                Icon(
                                    imageVector = Icons.Default.FilterAlt,
                                    contentDescription = "Tri et filtres",
                                    tint = if (filtreEtoiles != null) KintanaOr else KintanaGrisTexte
                                )
                            }
                            DropdownMenu(expanded = menuTriOuvert, onDismissRequest = { menuTriOuvert = false }) {
                                Text("Trier par :", color = KintanaGrisTexte, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                                DropdownMenuItem(
                                    text = { Text("Récent") },
                                    trailingIcon = { if (sortOrder == MediaSortOrder.DATE_RECENTE) Icon(Icons.Default.Check, null, tint = KintanaOr) },
                                    onClick = { onSortOrderChange(MediaSortOrder.DATE_RECENTE); menuTriOuvert = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("Titre (A-Z)") },
                                    trailingIcon = { if (sortOrder == MediaSortOrder.NOM_A_Z) Icon(Icons.Default.Check, null, tint = KintanaOr) },
                                    onClick = { onSortOrderChange(MediaSortOrder.NOM_A_Z); menuTriOuvert = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("Artiste (A-Z)") },
                                    trailingIcon = { if (sortOrder == MediaSortOrder.ARTISTE_A_Z) Icon(Icons.Default.Check, null, tint = KintanaOr) },
                                    onClick = { onSortOrderChange(MediaSortOrder.ARTISTE_A_Z); menuTriOuvert = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("Durée") },
                                    trailingIcon = { if (sortOrder == MediaSortOrder.DUREE) Icon(Icons.Default.Check, null, tint = KintanaOr) },
                                    onClick = { onSortOrderChange(MediaSortOrder.DUREE); menuTriOuvert = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("Album") },
                                    trailingIcon = { if (sortOrder == MediaSortOrder.ALBUM) Icon(Icons.Default.Check, null, tint = KintanaOr) },
                                    onClick = { onSortOrderChange(MediaSortOrder.ALBUM); menuTriOuvert = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("Titre (Z-A)") },
                                    trailingIcon = { if (sortOrder == MediaSortOrder.NOM_Z_A) Icon(Icons.Default.Check, null, tint = KintanaOr) },
                                    onClick = { onSortOrderChange(MediaSortOrder.NOM_Z_A); menuTriOuvert = false }
                                )
                                Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(1.dp).background(KintanaNoirBordure))
                                DropdownMenuItem(
                                    text = { Text("Filtrer par étoiles…") },
                                    trailingIcon = { if (filtreEtoiles != null) Icon(Icons.Default.Check, null, tint = KintanaOr) },
                                    onClick = { menuTriOuvert = false; dialogueFiltreEtoiles = true }
                                )
                                if (filtreEtoiles != null) {
                                    DropdownMenuItem(
                                        text = { Text("Effacer le filtre d’étoiles") },
                                        onClick = { filtreEtoiles = null; menuTriOuvert = false }
                                    )
                                }
                                Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(1.dp).background(KintanaNoirBordure))
                                DropdownMenuItem(
                                    text = { Text("Actualiser la bibliothèque") },
                                    trailingIcon = { Icon(Icons.Default.Refresh, null) },
                                    onClick = { menuTriOuvert = false; onRefresh() }
                                )
                            }
                        }
                    }
                }
                }
            }
        },
        content = { bodyModifier ->
            Box(modifier = bodyModifier.background(KintanaFondEcran)) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp)
                ) {
                    Spacer(modifier = Modifier.height(6.dp))
                            val bottomChromePadding = LocalKintanaBottomPadding.current
                            val musicListBottomPadding = computeListBottomPadding(
                                bottomChromePadding = bottomChromePadding,
                                extraClearance = if (afficherLectureAleatoire) 84.dp else 16.dp
                            )
                            Box(modifier = Modifier.weight(1f)) {
            CompositionLocalProvider(LocalKintanaBottomPadding provides musicListBottomPadding) {
            when {
                playlistSelectionnee != null && selectedSubTab == 4 -> {
                    DetailPlaylist(
                        playlist = playlistSelectionnee,
                        chansons = songsPlaylistSelectionnee,
                        actions = actions,
                        onBack = onFermerPlaylist,
                        onPlayAll = {
                            if (songsPlaylistSelectionnee.isNotEmpty()) {
                                onPlaySongs(songsPlaylistSelectionnee, 0, playlistSelectionnee.name)
                            }
                        },
                        onLireChanson = { index ->
                            onPlaySongs(songsPlaylistSelectionnee, index, playlistSelectionnee.name)
                        },
                        onRetirer = { song ->
                            onRetirerDePlaylist(playlistSelectionnee.id, song.id)
                        },
                        onRenommer = { playlistARenommer = playlistSelectionnee },
                        onSupprimer = { playlistASupprimer = playlistSelectionnee }
                    )
                }

                groupe != null -> {
                    val vue = groupe!!
                    DetailGroupe(
                        groupe = vue,
                        actions = actions,
                        onBack = { groupe = null },
                        onPlayAll = {
                            if (vue.chansons.isNotEmpty()) {
                                onPlaySongs(vue.chansons, 0, vue.nom)
                            }
                        },
                        onAléatoire = {
                            if (vue.chansons.isNotEmpty()) {
                                onPlaySongs(vue.chansons.shuffled(), 0, vue.nom)
                            }
                        },
                        onLireChanson = { index ->
                            onPlaySongs(vue.chansons, index, vue.nom)
                        },
                        onVoirAlbum = { album ->
                            val chansonsAlbum = songs.filter { it.album == album }
                            groupe = GroupeVue(TypeGroupe.ALBUM, album, "Album", chansonsAlbum)
                        },
                        onVoirArtiste = { artiste ->
                            val chansonsArtiste = songs.filter { it.artist == artiste }
                            groupe = GroupeVue(TypeGroupe.ARTISTE, artiste, "Artiste", chansonsArtiste)
                        }
                    )
                }

                selectedSubTab == 0 -> {
                    ListeTitres(
                        chansons = chansonsSection,
                        nouveauxIds = nouveauxIds,
                        viewMode = viewMode,
                        actions = actions,
                        selectionActive = modeSelection,
                        selectedIds = selectedSongIds,
                        onSelectionToggle = toggleSelectionTitre,
                        onLongPress = selectionnerParAppuiLong,
                        onLire = { index -> onPlaySongs(chansonsSection, index, "Titres") },
                        onVoirAlbum = { album ->
                            groupe = GroupeVue(
                                TypeGroupe.ALBUM,
                                album,
                                "Album",
                                songs.filter { it.album == album }
                            )
                        },
                        onVoirArtiste = { artiste ->
                            groupe = GroupeVue(
                                TypeGroupe.ARTISTE,
                                artiste,
                                "Artiste",
                                songs.filter { it.artist == artiste }
                            )
                        }
                    )
                }

                selectedSubTab == 1 -> {
                    ListeAlbums(
                        chansons = chansonsFiltrees,
                        onOuvrir = { album, artiste ->
                            groupe = GroupeVue(
                                TypeGroupe.ALBUM,
                                album,
                                artiste,
                                songs.filter { it.album == album }
                            )
                        },
                        onPlayAll = { album ->
                            val liste = songs.filter { it.album == album }
                            if (liste.isNotEmpty()) onPlaySongs(liste, 0, album)
                        }
                    )
                }

                selectedSubTab == 2 -> {
                    ListeArtistes(
                        chansons = chansonsFiltrees,
                        onOuvrir = { artiste ->
                            groupe = GroupeVue(
                                TypeGroupe.ARTISTE,
                                artiste,
                                "Artiste",
                                songs.filter { it.artist == artiste }
                            )
                        },
                        onPlayAll = { artiste ->
                            val liste = songs.filter { it.artist == artiste }
                            if (liste.isNotEmpty()) onPlaySongs(liste, 0, artiste)
                        }
                    )
                }

                selectedSubTab == 3 -> {
                    ListeGenres(
                        chansons = chansonsFiltrees,
                        onOuvrir = { genre ->
                            groupe = GroupeVue(
                                TypeGroupe.GENRE,
                                genre,
                                "Genre",
                                songs.filter { it.genre == genre }
                            )
                        },
                        onPlayAll = { genre ->
                            val liste = songs.filter { it.genre == genre }
                            if (liste.isNotEmpty()) onPlaySongs(liste, 0, genre)
                        }
                    )
                }

                selectedSubTab == 5 -> {
                    ListeTitres(
                        chansons = chansonsSection,
                        nouveauxIds = nouveauxIds,
                        viewMode = viewMode,
                        actions = actions,
                        selectionActive = modeSelection,
                        selectedIds = selectedSongIds,
                        onSelectionToggle = toggleSelectionTitre,
                        onLongPress = selectionnerParAppuiLong,
                        onLire = { index -> onPlaySongs(chansonsSection, index, "Classique") },
                        onVoirAlbum = { album ->
                            groupe = GroupeVue(TypeGroupe.ALBUM, album, "Album", songs.filter { it.album == album })
                        },
                        onVoirArtiste = { artiste ->
                            groupe = GroupeVue(TypeGroupe.ARTISTE, artiste, "Artiste", songs.filter { it.artist == artiste })
                        }
                    )
                }

                selectedSubTab == 6 -> {
                    ListeTitres(
                        chansons = chansonsSection,
                        nouveauxIds = nouveauxIds,
                        viewMode = viewMode,
                        actions = actions,
                        selectionActive = modeSelection,
                        selectedIds = selectedSongIds,
                        onSelectionToggle = toggleSelectionTitre,
                        onLongPress = selectionnerParAppuiLong,
                        onLire = { index -> onPlaySongs(chansonsSection, index, "Instrumental") },
                        onVoirAlbum = { album ->
                            groupe = GroupeVue(TypeGroupe.ALBUM, album, "Album", songs.filter { it.album == album })
                        },
                        onVoirArtiste = { artiste ->
                            groupe = GroupeVue(TypeGroupe.ARTISTE, artiste, "Artiste", songs.filter { it.artist == artiste })
                        }
                    )
                }

                selectedSubTab == 7 -> {
                    ListeTitres(
                        chansons = chansonsSection,
                        nouveauxIds = nouveauxIds,
                        viewMode = viewMode,
                        actions = actions,
                        selectionActive = modeSelection,
                        selectedIds = selectedSongIds,
                        onSelectionToggle = toggleSelectionTitre,
                        onLongPress = selectionnerParAppuiLong,
                        onLire = { index -> onPlaySongs(chansonsSection, index, "Podcasts") },
                        onVoirAlbum = { album ->
                            groupe = GroupeVue(TypeGroupe.ALBUM, album, "Album", songs.filter { it.album == album })
                        },
                        onVoirArtiste = { artiste ->
                            groupe = GroupeVue(TypeGroupe.ARTISTE, artiste, "Artiste", songs.filter { it.artist == artiste })
                        }
                    )
                }

                selectedSubTab >= 8 -> {
                    ListeTitres(
                        chansons = chansonsSection,
                        nouveauxIds = nouveauxIds,
                        viewMode = viewMode,
                        actions = actions,
                        selectionActive = modeSelection,
                        selectedIds = selectedSongIds,
                        onSelectionToggle = toggleSelectionTitre,
                        onLongPress = selectionnerParAppuiLong,
                        titreVide = "Catégorie vide",
                        messageVide = "Dans Titres, appuie longuement sur un morceau puis classe-le dans « ${categorieSelectionnee?.name ?: "cette catégorie"} ».",
                        onLire = { index ->
                            onPlaySongs(chansonsSection, index, categorieSelectionnee?.name ?: "Catégorie")
                        },
                        onVoirAlbum = { album ->
                            groupe = GroupeVue(TypeGroupe.ALBUM, album, "Album", songs.filter { it.album == album })
                        },
                        onVoirArtiste = { artiste ->
                            groupe = GroupeVue(TypeGroupe.ARTISTE, artiste, "Artiste", songs.filter { it.artist == artiste })
                        }
                    )
                }

                selectedSubTab == 4 -> {
                    ListePlaylists(
                        playlists = playlists,
                        onOuvrir = onOuvrirPlaylist,
                        onPlayAll = { playlist ->
                            onOuvrirPlaylist(playlist)
                        },
                        onCreer = { dialogueCreation = true },
                        onRenommer = { playlistARenommer = it },
                        onSupprimer = { playlistASupprimer = it }
                    )
                }
            }
            }
        }
                }
                    if (afficherLectureAleatoire) {
        FloatingActionButton(
            onClick = {
                if (selectedSubTab == 4 && playlistSelectionnee == null) {
                    playlists.filter { it.songCount > 0 }.randomOrNull()?.let(onPlayRandomPlaylist)
                } else {
                    groupesLectureAleatoire.randomOrNull()?.let { (libelle, chansons) ->
                        onPlaySongs(chansons, Random.nextInt(chansons.size), libelle)
                    }
                }
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = LocalKintanaBottomPadding.current + 12.dp),
            containerColor = KintanaOr,
            contentColor = KintanaNoirFond,
            shape = CircleShape
        ) {
            Image(
                painter = painterResource(R.drawable.kintana_play_logo),
                contentDescription = "Lecture aléatoire",
                modifier = Modifier.size(36.dp)
            )
        }
    }
            }
        }
    )
    if (montrerDialogueClassement) {
        ContentClassificationDialog(
            selectedCount = selectedSongIds.size,
            categories = customCategories,
            onDismiss = { montrerDialogueClassement = false },
            onSave = { classification ->
                onClassifyManually(selectedSongIds, classification)
                montrerDialogueClassement = false
                modeSelection = false
                selectedSongIds = emptySet()
            }
        )
    }

    if (dialogueCreation) {
        DialogueNomPlaylist(
            titre = "Nouvelle playlist",
            valeurInitiale = "",
            onDismiss = { dialogueCreation = false },
            onConfirm = {
                onCreerPlaylist(it)
                dialogueCreation = false
            }
        )
    }

    if (dialogueCreationCategorie) {
        DialogueNomPlaylist(
            titre = "Nouvelle catégorie",
            valeurInitiale = "",
            libelleChamp = "Nom de la catégorie",
            onDismiss = { dialogueCreationCategorie = false },
            onConfirm = {
                onCreerCategorie(it)
                categorieAjouteeEnAttente = it.trim()
                dialogueCreationCategorie = false
            }
        )
    }

    playlistARenommer?.let { playlist ->
        DialogueNomPlaylist(
            titre = "Renommer la playlist",
            valeurInitiale = playlist.name,
            onDismiss = { playlistARenommer = null },
            onConfirm = {
                onRenommerPlaylist(playlist.id, it)
                playlistARenommer = null
            }
        )
    }

    playlistASupprimer?.let { playlist ->
        AlertDialog(
            onDismissRequest = { playlistASupprimer = null },
            containerColor = KintanaNoirSurface,
            title = {
                Text("Supprimer la playlist ?", color = KintanaBlanc, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "« ${playlist.name} » sera supprimée. Les fichiers audio ne seront pas effacés.",
                    color = KintanaGrisTexte,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onSupprimerPlaylist(playlist.id)
                    playlistASupprimer = null
                }) {
                    Text("Supprimer", color = KintanaRougeSuppression, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { playlistASupprimer = null }) {
                    Text("Annuler", color = KintanaGrisTexte)
                }
            }
        )
    }
}

/* =========================================================================
 * LISTES
 * ========================================================================= */

@Composable
private fun ListeTitres(
    chansons: List<Song>,
    nouveauxIds: Set<Long> = emptySet(),
    viewMode: MediaViewMode,
    actions: ActionsMorceau,
    selectionActive: Boolean,
    selectedIds: Set<Long>,
    onSelectionToggle: (Long) -> Unit,
    onLongPress: (Long) -> Unit,
    titreVide: String = "Aucun morceau",
    messageVide: String = "Ajoutez de la musique sur l'appareil puis actualisez la bibliothèque.",
    onLire: (Int) -> Unit,
    onVoirAlbum: (String) -> Unit,
    onVoirArtiste: (String) -> Unit
) {
    if (chansons.isEmpty()) {
        EtatVide(
            icone = Icons.Default.MusicNote,
            titre = titreVide,
            sousTitre = messageVide
        )
        return
    }
    if (viewMode == MediaViewMode.GRILLE) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = LocalKintanaBottomPadding.current),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            gridItemsIndexed(chansons, key = { _, song -> song.id }) { index, song ->
                CarteMorceau(
                    song = song,
                    estNouveau = song.id in nouveauxIds,
                    actions = actions,
                    selectionActive = selectionActive,
                    selected = song.id in selectedIds,
                    onSelectionToggle = { onSelectionToggle(song.id) },
                    onLongPress = { onLongPress(song.id) },
                    onClick = { if (selectionActive) onSelectionToggle(song.id) else onLire(index) }
                )
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = LocalKintanaBottomPadding.current)
        ) {
            itemsIndexed(chansons, key = { _, song -> song.id }) { index, song ->
                LigneMorceau(
                    song = song,
                    estNouveau = song.id in nouveauxIds,
                    actions = actions,
                    selectionActive = selectionActive,
                    selected = song.id in selectedIds,
                    onSelectionToggle = { onSelectionToggle(song.id) },
                    onLongPress = { onLongPress(song.id) },
                    onClick = { if (selectionActive) onSelectionToggle(song.id) else onLire(index) },
                    onVoirAlbum = if (song.displayAlbum() != null) ({ onVoirAlbum(song.album) }) else null,
                    onVoirArtiste = { onVoirArtiste(song.artist) }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CarteMorceau(
    song: Song,
    estNouveau: Boolean = false,
    actions: ActionsMorceau,
    selectionActive: Boolean,
    selected: Boolean,
    onSelectionToggle: () -> Unit,
    onLongPress: () -> Unit,
    onClick: () -> Unit
) {
    var menuOuvert by remember(song.id) { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(KintanaNoirSurface)
            .combinedClickable(onClick = onClick, onLongClick = onLongPress)
            .padding(10.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(9.dp)).background(KintanaNoirSurfaceElevee),
            contentAlignment = Alignment.Center
        ) {
            SongArtwork(uri = song.albumArtUri, modifier = Modifier.fillMaxSize())
            if (estNouveau) {
                Box(
                    modifier = Modifier.align(Alignment.TopStart).clip(RoundedCornerShape(6.dp)).background(KintanaOr).padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text("NOUVEAU", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = KintanaNoirFond)
                }
            }
            if (selectionActive) Checkbox(checked = selected, onCheckedChange = { onSelectionToggle() }, modifier = Modifier.align(Alignment.TopEnd))
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(song.displayTitle(), color = KintanaBlanc, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(song.displayArtist(), color = KintanaGrisTexte, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically) {
            RatingBar(rating = song.rating, starSize = 11.dp, activeColor = KintanaOr, inactiveColor = KintanaGrisPiste)
            Spacer(modifier = Modifier.width(5.dp))
            Text(song.durationLabel, color = KintanaGrisTexte, fontSize = 10.sp)
            Spacer(modifier = Modifier.weight(1f))
            if (!selectionActive) Box {
                IconButton(onClick = { menuOuvert = true }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Options du morceau", tint = KintanaGrisTexte)
                }
                SongOptionsMenu(
                    expanded = menuOuvert,
                    onDismiss = { menuOuvert = false },
                    onLireEnsuite = { actions.lireEnsuite(song) },
                    onAjouterFile = { actions.ajouterFile(song) },
                    onAjouterPlaylist = { actions.ajouterPlaylist(song) },
                    onModifierMetadonnees = { actions.modifierMetadonnees(song) },
                    onParoles = { actions.paroles(song) },
                    onSetRingtone = { actions.definirSonnerie(song) },
                    onDeleteSong = { actions.supprimerChanson(song) }
                )
            }
        }
    }
}

@Composable
private fun ListeAlbums(
    chansons: List<Song>,
    onOuvrir: (String, String) -> Unit,
    onPlayAll: (String) -> Unit
) {
    val albums = remember(chansons) {
        chansons.filter { it.displayAlbum() != null }
            .groupBy { it.album }.toList().sortedBy { it.first.lowercase() }
    }
    if (albums.isEmpty()) {
        EtatVide(Icons.Default.Album, "Aucun album", "Les albums apparaîtront après le scan de votre musique.")
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = LocalKintanaBottomPadding.current)
    ) {
        items(albums, key = { it.first }) { (album, liste) ->
            val artiste = liste.firstOrNull()?.artist ?: "Artiste inconnu"
            LigneAlbum(
                album = album,
                artiste = artiste,
                nombre = liste.size,
                pochette = liste.firstOrNull()?.albumArtUri,
                onClick = { onOuvrir(album, artiste) },
                onPlay = { onPlayAll(album) }
            )
        }
    }
}

@Composable
private fun ListeArtistes(
    chansons: List<Song>,
    onOuvrir: (String) -> Unit,
    onPlayAll: (String) -> Unit
) {
    val artistes = remember(chansons) {
        chansons.groupBy { it.artist }.toList().sortedBy { it.first.lowercase() }
    }
    if (artistes.isEmpty()) {
        EtatVide(Icons.Default.Person, "Aucun artiste", "Les artistes apparaîtront après le scan de votre musique.")
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = LocalKintanaBottomPadding.current)
    ) {
        items(artistes, key = { it.first }) { (artiste, liste) ->
            val albums = remember(liste) { liste.map { it.album }.distinct().size }
            LigneArtiste(
                artiste = artiste,
                nombreTitres = liste.size,
                nombreAlbums = albums,
                onClick = { onOuvrir(artiste) },
                onPlay = { onPlayAll(artiste) }
            )
        }
    }
}

@Composable
private fun ListeGenres(
    chansons: List<Song>,
    onOuvrir: (String) -> Unit,
    onPlayAll: (String) -> Unit
) {
    val genres = remember(chansons) {
        chansons.groupBy { it.genre }.toList().sortedBy { it.first.lowercase() }
    }
    if (genres.isEmpty()) {
        EtatVide(Icons.Default.LibraryMusic, "Aucun genre", "Les genres seront renseignés à partir des métadonnées des fichiers.")
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = LocalKintanaBottomPadding.current)
    ) {
        items(genres, key = { it.first }) { (genre, liste) ->
            LigneGenre(
                genre = genre,
                nombre = liste.size,
                onClick = { onOuvrir(genre) },
                onPlay = { onPlayAll(genre) }
            )
        }
    }
}

@Composable
private fun ListePlaylists(
    playlists: List<Playlist>,
    onOuvrir: (Playlist) -> Unit,
    onPlayAll: (Playlist) -> Unit,
    onCreer: () -> Unit,
    onRenommer: (Playlist) -> Unit,
    onSupprimer: (Playlist) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = LocalKintanaBottomPadding.current)
    ) {
        item {
            OutlinedButton(
                onClick = onCreer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, tint = KintanaOr, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Créer une playlist", color = KintanaOr, fontSize = 13.sp)
            }
        }
        if (playlists.isEmpty()) {
            item {
                EtatVide(
                    Icons.AutoMirrored.Filled.QueueMusic,
                    "Aucune playlist",
                    "Créez une playlist, puis ajoutez-y des morceaux depuis le menu ⋮ de chaque titre."
                )
            }
        } else {
            items(playlists, key = { it.id }) { playlist ->
                LignePlaylist(
                    playlist = playlist,
                    onClick = { onOuvrir(playlist) },
                    onPlay = { onPlayAll(playlist) },
                    onRenommer = { onRenommer(playlist) },
                    onSupprimer = { onSupprimer(playlist) }
                )
            }
        }
    }
}

/* =========================================================================
 * DÉTAILS
 * ========================================================================= */

@Composable
private fun DetailGroupe(
    groupe: GroupeVue,
    actions: ActionsMorceau,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onAléatoire: () -> Unit,
    onLireChanson: (Int) -> Unit,
    onVoirAlbum: (String) -> Unit,
    onVoirArtiste: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = LocalKintanaBottomPadding.current)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Retour",
                        tint = KintanaBlanc
                    )
                }
                Text(
                    text = when (groupe.type) {
                        TypeGroupe.ALBUM -> "Album"
                        TypeGroupe.ARTISTE -> "Artiste"
                        TypeGroupe.GENRE -> "Genre"
                    },
                    color = KintanaGrisTexte,
                    fontSize = 13.sp
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp),
                contentAlignment = Alignment.Center
            ) {
                if (groupe.type == TypeGroupe.ALBUM) {
                    SongArtwork(
                        uri = groupe.chansons.firstOrNull()?.albumArtUri,
                        modifier = Modifier.size(140.dp).clip(RoundedCornerShape(16.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(120.dp)
                            .clip(if (groupe.type == TypeGroupe.ARTISTE) CircleShape else RoundedCornerShape(18.dp))
                            .background(KintanaNoirSurfaceElevee)
                            .border(1.dp, KintanaNoirBordure, if (groupe.type == TypeGroupe.ARTISTE) CircleShape else RoundedCornerShape(18.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (groupe.type == TypeGroupe.ARTISTE) {
                            Text(
                                text = groupe.nom.firstOrNull()?.uppercase() ?: "?",
                                color = KintanaOr,
                                fontSize = 42.sp,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.LibraryMusic,
                                contentDescription = null,
                                tint = KintanaOr,
                                modifier = Modifier.size(56.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = groupe.nom,
                color = KintanaBlanc,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = if (groupe.type == TypeGroupe.ALBUM) {
                    "${groupe.sousTitre} · ${groupe.chansons.size} titre(s)"
                } else {
                    "${groupe.chansons.size} titre(s)"
                },
                color = KintanaGrisTexte,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onPlayAll,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KintanaOr,
                        contentColor = KintanaNoirFond
                    ),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tout lire", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onAléatoire,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Aléatoire", color = KintanaOr, fontSize = 13.sp)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }

        if (groupe.chansons.isEmpty()) {
            item {
                EtatVide(Icons.Default.MusicNote, "Aucun morceau", "Cette sélection ne contient aucun titre.")
            }
        } else {
            itemsIndexed(groupe.chansons, key = { _, song -> song.id }) { index, song ->
                LigneMorceau(
                    song = song,
                    actions = actions,
                    onClick = { onLireChanson(index) },
                    onVoirAlbum = if (song.displayAlbum() != null) ({ onVoirAlbum(song.album) }) else null,
                    onVoirArtiste = { onVoirArtiste(song.artist) }
                )
            }
        }
    }
}

@Composable
private fun DetailPlaylist(
    playlist: Playlist,
    chansons: List<Song>,
    actions: ActionsMorceau,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onLireChanson: (Int) -> Unit,
    onRetirer: (Song) -> Unit,
    onRenommer: () -> Unit,
    onSupprimer: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = LocalKintanaBottomPadding.current)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Retour",
                        tint = KintanaBlanc
                    )
                }
                Text("Playlist", color = KintanaGrisTexte, fontSize = 13.sp)
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onRenommer) {
                    Icon(Icons.Default.Edit, contentDescription = "Renommer", tint = KintanaGrisTexte)
                }
                IconButton(onClick = onSupprimer) {
                    Icon(Icons.Default.Delete, contentDescription = "Supprimer", tint = KintanaRougeSuppression)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(110.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(KintanaNoirSurfaceElevee)
                        .border(1.dp, KintanaNoirBordure, RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = null,
                        tint = KintanaOr,
                        modifier = Modifier.size(52.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = playlist.name,
                color = KintanaBlanc,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "${chansons.size} titre(s)",
                color = KintanaGrisTexte,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = onPlayAll,
                enabled = chansons.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = KintanaOr,
                    contentColor = KintanaNoirFond
                ),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Lire la playlist", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(12.dp))
        }

        if (chansons.isEmpty()) {
            item {
                EtatVide(
                    Icons.AutoMirrored.Filled.QueueMusic,
                    "Playlist vide",
                    "Ajoutez des titres via le menu ⋮ d'un morceau, puis « Ajouter à une playlist »."
                )
            }
        } else {
            itemsIndexed(chansons, key = { _, song -> song.id }) { index, song ->
                LigneMorceau(
                    song = song,
                    actions = actions,
                    onClick = { onLireChanson(index) },
                    onRetirerPlaylist = { onRetirer(song) }
                )
            }
        }
    }
}

/* =========================================================================
 * LIGNES RÉUTILISABLES
 * ========================================================================= */

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LigneMorceau(
    song: Song,
    estNouveau: Boolean = false,
    actions: ActionsMorceau,
    onClick: () -> Unit,
    selectionActive: Boolean = false,
    selected: Boolean = false,
    onSelectionToggle: () -> Unit = {},
    onLongPress: (() -> Unit)? = null,
    onVoirAlbum: (() -> Unit)? = null,
    onVoirArtiste: (() -> Unit)? = null,
    onRetirerPlaylist: (() -> Unit)? = null
) {
    var menuOuvert by remember(song.id) { mutableStateOf(false) }
    val sousTitre = listOfNotNull(
        song.displayArtist().takeIf { it.isNotBlank() },
        song.displayAlbum(),
        song.durationLabel
    ).joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = { onLongPress?.invoke() }
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selectionActive) {
            Checkbox(checked = selected, onCheckedChange = { onSelectionToggle() })
        }
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(KintanaNoirSurfaceElevee),
            contentAlignment = Alignment.Center
        ) {
            SongArtwork(uri = song.albumArtUri, modifier = Modifier.fillMaxSize())
        }

        Spacer(modifier = Modifier.width(8.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.displayTitle(),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = KintanaBlanc,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (estNouveau) {
                Text("NOUVEAU", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = KintanaOr)
            }
            Text(
                text = sousTitre,
                fontSize = 11.sp,
                color = KintanaGrisTexte,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                RatingBar(
                    rating = song.rating,
                    starSize = 12.dp,
                    activeColor = KintanaOr,
                    inactiveColor = KintanaGrisPiste
                )
                if (!song.isRated) {
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Non noté", fontSize = 10.sp, color = KintanaGrisTexte)
                }
            }
        }

        if (!selectionActive) Box {
            IconButton(onClick = { menuOuvert = true }) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "Options du morceau",
                    tint = KintanaGrisTexte
                )
            }
            SongOptionsMenu(
                expanded = menuOuvert,
                onDismiss = { menuOuvert = false },
                onLireEnsuite = { actions.lireEnsuite(song) },
                onAjouterFile = { actions.ajouterFile(song) },
                onAjouterPlaylist = { actions.ajouterPlaylist(song) },
                onModifierMetadonnees = { actions.modifierMetadonnees(song) },
                onParoles = { actions.paroles(song) },
                onSetRingtone = { actions.definirSonnerie(song) },
                onVoirAlbum = onVoirAlbum,
                onVoirArtiste = onVoirArtiste,
                onRetirerPlaylist = onRetirerPlaylist,
                onDeleteSong = { actions.supprimerChanson(song) }
            )
        }
    }
}

@Composable
private fun LigneAlbum(
    album: String,
    artiste: String,
    nombre: Int,
    pochette: android.net.Uri?,
    onClick: () -> Unit,
    onPlay: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(KintanaNoirSurfaceElevee),
            contentAlignment = Alignment.Center
        ) {
            SongArtwork(uri = pochette, modifier = Modifier.fillMaxSize())
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(album, color = KintanaBlanc, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$artiste · $nombre titre(s)", color = KintanaGrisTexte, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onPlay) {
            Icon(Icons.Default.PlayArrow, contentDescription = "Lire l'album", tint = KintanaOr)
        }
    }
}

@Composable
private fun LigneArtiste(
    artiste: String,
    nombreTitres: Int,
    nombreAlbums: Int,
    onClick: () -> Unit,
    onPlay: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(KintanaNoirSurfaceElevee)
                .border(1.dp, KintanaNoirBordure, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = artiste.firstOrNull()?.uppercase() ?: "?",
                color = KintanaOr,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(artiste, color = KintanaBlanc, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$nombreTitres titre(s) · $nombreAlbums album(s)", color = KintanaGrisTexte, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onPlay) {
            Icon(Icons.Default.PlayArrow, contentDescription = "Lire l'artiste", tint = KintanaOr)
        }
    }
}

@Composable
private fun LigneGenre(
    genre: String,
    nombre: Int,
    onClick: () -> Unit,
    onPlay: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(KintanaNoirSurfaceElevee),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.LibraryMusic, contentDescription = null, tint = KintanaOr, modifier = Modifier.size(26.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(genre, color = KintanaBlanc, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$nombre titre(s)", color = KintanaGrisTexte, fontSize = 12.sp)
        }
        IconButton(onClick = onPlay) {
            Icon(Icons.Default.PlayArrow, contentDescription = "Lire le genre", tint = KintanaOr)
        }
    }
}

@Composable
private fun LignePlaylist(
    playlist: Playlist,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onRenommer: () -> Unit,
    onSupprimer: () -> Unit
) {
    var menuOuvert by remember(playlist.id) { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(KintanaNoirSurfaceElevee),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, tint = KintanaOr, modifier = Modifier.size(26.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(playlist.name, color = KintanaBlanc, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${playlist.songCount} titre(s)", color = KintanaGrisTexte, fontSize = 12.sp)
        }
        IconButton(onClick = onPlay) {
            Icon(Icons.Default.PlayArrow, contentDescription = "Ouvrir la playlist", tint = KintanaOr)
        }
        Box {
            IconButton(onClick = { menuOuvert = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = "Options de la playlist", tint = KintanaGrisTexte)
            }
            androidx.compose.material3.DropdownMenu(
                expanded = menuOuvert,
                onDismissRequest = { menuOuvert = false },
                modifier = Modifier.background(KintanaNoirSurface)
            ) {
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("Renommer", color = KintanaBlanc) },
                    onClick = {
                        menuOuvert = false
                        onRenommer()
                    }
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("Supprimer", color = KintanaRougeSuppression) },
                    onClick = {
                        menuOuvert = false
                        onSupprimer()
                    }
                )
            }
        }
    }
}

@Composable
private fun EtatVide(
    icone: androidx.compose.ui.graphics.vector.ImageVector,
    titre: String,
    sousTitre: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icone, contentDescription = null, tint = KintanaGrisTexte, modifier = Modifier.size(46.dp))
        Spacer(modifier = Modifier.height(10.dp))
        Text(titre, color = KintanaBlanc, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = sousTitre,
            color = KintanaGrisTexte,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
    }
}

@Composable
private fun DialogueNomPlaylist(
    titre: String,
    valeurInitiale: String,
    libelleChamp: String = "Nom de la playlist",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var nom by remember(valeurInitiale) { mutableStateOf(valeurInitiale) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KintanaNoirSurface,
        title = {
            Text(titre, color = KintanaOr, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        },
        text = {
            OutlinedTextField(
                value = nom,
                onValueChange = { nom = it },
                label = { Text(libelleChamp) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (nom.isNotBlank()) onConfirm(nom.trim()) },
                enabled = nom.isNotBlank()
            ) {
                Text("Valider", color = KintanaOr, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler", color = KintanaGrisTexte)
            }
        }
    )
}

/* =========================================================================
 * MODÈLES LOCAUX
 * ========================================================================= */

private data class ActionsMorceau(
    val lireEnsuite: (Song) -> Unit,
    val ajouterFile: (Song) -> Unit,
    val ajouterPlaylist: (Song) -> Unit,
    val modifierMetadonnees: (Song) -> Unit,
    val paroles: (Song) -> Unit,
    val definirSonnerie: (Song) -> Unit,
    val supprimerChanson: (Song) -> Unit
)

private enum class TypeGroupe { ALBUM, ARTISTE, GENRE }

private data class GroupeVue(
    val type: TypeGroupe,
    val nom: String,
    val sousTitre: String,
    val chansons: List<Song>
)
