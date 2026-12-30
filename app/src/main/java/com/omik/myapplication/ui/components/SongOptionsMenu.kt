package com.omik.myapplication.ui.components

import android.net.Uri
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import com.omik.myapplication.data.lyrics.LyricsRepository
import com.omik.myapplication.data.metadata.MetadataNormalization
import com.omik.myapplication.data.metadata.ReleaseType
import com.omik.myapplication.ui.i18n.LocalKintanaStrings
import com.omik.myapplication.ui.theme.KintanaBlanc
import com.omik.myapplication.ui.theme.KintanaGrisTexte
import com.omik.myapplication.ui.theme.KintanaNoirBordure
import com.omik.myapplication.ui.theme.KintanaNoirSurface
import com.omik.myapplication.ui.theme.KintanaNoirSurfaceElevee
import com.omik.myapplication.ui.theme.KintanaOr
import com.omik.myapplication.ui.theme.KintanaRougeSuppression
import coil.compose.AsyncImage

/**
 * Menu d'actions commun aux morceaux (bibliothèque, playlists, lecteur).
 */
@Composable
fun SongOptionsMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onLireEnsuite: () -> Unit,
    onAjouterFile: () -> Unit,
    onAjouterPlaylist: () -> Unit,
    onModifierMetadonnees: () -> Unit,
    onParoles: (() -> Unit)?,
    onDouter: (() -> Unit)? = null,
    onEqualizer: (() -> Unit)? = null,
    onClasser: (() -> Unit)? = null,
    onMinuteurSommeil: (() -> Unit)? = null,
    minuteurLibelle: String = "Minuteur de sommeil",
    onSetRingtone: (() -> Unit)? = null,
    onVoirAlbum: (() -> Unit)? = null,
    onVoirArtiste: (() -> Unit)? = null,
    onRetirerPlaylist: (() -> Unit)? = null,
    onDeleteSong: (() -> Unit)? = null
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.background(KintanaNoirSurface)
    ) {
        OptionMenu("Lire ensuite", Icons.AutoMirrored.Filled.PlaylistPlay, onLireEnsuite, onDismiss)
        OptionMenu("Ajouter à la file d'attente", Icons.AutoMirrored.Filled.QueueMusic, onAjouterFile, onDismiss)
        OptionMenu("Ajouter à une playlist", Icons.AutoMirrored.Filled.PlaylistAdd, onAjouterPlaylist, onDismiss)
        OptionMenu("Modifier les métadonnées", Icons.Default.Edit, onModifierMetadonnees, onDismiss)
        onParoles?.let { action ->
            OptionMenu("Paroles", Icons.Default.Description, action, onDismiss)
        }
        onDouter?.let { action ->
            OptionMenu("Permets-moi d’en douter", Icons.Default.Album, action, onDismiss)
        }
        onEqualizer?.let { action ->
            OptionMenu("Égaliseur", Icons.Default.Equalizer, action, onDismiss)
        }
        onClasser?.let { action ->
            OptionMenu("Classer le contenu", Icons.Default.LibraryMusic, action, onDismiss)
        }
        onMinuteurSommeil?.let { action ->
            OptionMenu(minuteurLibelle, Icons.Default.Timer, action, onDismiss)
        }
        onSetRingtone?.let { action ->
            OptionMenu("Définir comme sonnerie", Icons.Default.MusicNote, action, onDismiss)
        }
        onVoirAlbum?.let { action ->
            OptionMenu("Voir l'album", Icons.Default.Album, action, onDismiss)
        }
        onVoirArtiste?.let { action ->
            OptionMenu("Voir l'artiste", Icons.Default.Person, action, onDismiss)
        }
        onRetirerPlaylist?.let { action ->
            OptionMenu(
                "Retirer de la playlist",
                Icons.Default.RemoveCircleOutline,
                action,
                onDismiss,
                couleur = KintanaGrisTexte
            )
        }
        onDeleteSong?.let { action ->
            OptionMenu(
                "Supprimer la chanson",
                Icons.Default.DeleteForever,
                action,
                onDismiss,
                couleur = KintanaRougeSuppression
            )
        }
    }
}

@Composable
private fun OptionMenu(
    libelle: String,
    icone: ImageVector,
    action: () -> Unit,
    onDismiss: () -> Unit,
    couleur: androidx.compose.ui.graphics.Color = KintanaBlanc
) {
    DropdownMenuItem(
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icone,
                    contentDescription = null,
                    tint = if (couleur == KintanaBlanc) KintanaOr else couleur,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(text = libelle, color = couleur, fontSize = 14.sp)
            }
        },
        onClick = {
            onDismiss()
            action()
        }
    )
}

/* =========================================================================
 * DIALOGUES
 * ========================================================================= */

@Composable
fun MetadataEditDialog(
    titreInitial: String,
    artisteInitial: String,
    albumInitial: String,
    genreInitial: String,
    existingArtworkUri: Uri? = null,
    selectedArtworkUri: Uri? = null,
    onPickArtwork: () -> Unit = {},
    existingGenres: List<String> = emptyList(),
    existingArtists: List<String> = emptyList(),
    releaseTypeInitial: ReleaseType? = null,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Uri?, ReleaseType?) -> Unit,
    onReset: (() -> Unit)? = null
) {
    var titre by remember(titreInitial) { mutableStateOf(titreInitial) }
    var artiste by remember(artisteInitial) { mutableStateOf(artisteInitial) }
    var album by remember(albumInitial) { mutableStateOf(albumInitial) }
    var genre by remember(genreInitial) { mutableStateOf(genreInitial) }
    var typeSortie by remember(releaseTypeInitial) { mutableStateOf(releaseTypeInitial) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val dismissDialog: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        onDismiss()
    }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = dismissDialog,
        containerColor = KintanaNoirSurface,
        title = {
            Text(
                text = "Modifier les métadonnées",
                color = KintanaOr,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                StabilizeMetadataDialogIme()
                Text(
                    text = "Les métadonnées et la pochette sont conservées dans KINTANA. L'original n'est pas remplacé lorsque son emplacement ne permet pas une écriture sûre.",
                    color = KintanaGrisTexte,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.padding(top = 10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(
                        model = selectedArtworkUri ?: existingArtworkUri,
                        contentDescription = "Pochette du morceau",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(KintanaNoirSurface)
                    )
                    TextButton(onClick = onPickArtwork) {
                        Text(
                            text = if (selectedArtworkUri == null) "Choisir une pochette" else "Remplacer la pochette",
                            color = KintanaOr
                        )
                    }
                }
                if (selectedArtworkUri != null) {
                    Text(
                        text = "Nouvelle image sélectionnée; elle sera copiée dans le stockage privé de KINTANA.",
                        color = KintanaGrisTexte,
                        fontSize = 11.sp
                    )
                }
                ChampMetadonnee("Titre", titre) { titre = it }
                ChampMetadonnee("Artiste", artiste) { artiste = it }
                SuggestionsMetadonnees(
                    suggestions = MetadataNormalization.artistSuggestions(artiste, existingArtists)
                ) { artiste = it }
                ChampMetadonnee("Album", album) { album = it }
                ChampMetadonnee("Genre", genre) { genre = it }
                SuggestionsMetadonnees(
                    suggestions = MetadataNormalization.genreSuggestions(genre, existingGenres)
                ) { genre = it }
                Text(
                    text = "Type de sortie",
                    color = KintanaGrisTexte,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 10.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(null to "Non précisé", ReleaseType.SINGLE to "Single", ReleaseType.ALBUM to "Album").forEach { (value, label) ->
                        TextButton(onClick = { typeSortie = value }) {
                            Text(
                                text = label,
                                color = if (typeSortie == value) KintanaOr else KintanaGrisTexte,
                                fontWeight = if (typeSortie == value) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
                if (onReset != null) {
                    androidx.compose.material3.TextButton(
                        onClick = {
                            onReset()
                            onDismiss()
                        }
                    ) {
                        Text("Effacer les corrections locales KINTANA", color = KintanaGrisTexte, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(
                onClick = {
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                    onSave(titre, artiste, album, genre, selectedArtworkUri, typeSortie)
                    onDismiss()
                }
            ) {
                Text("Enregistrer", color = KintanaOr, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = dismissDialog) {
                Text("Annuler", color = KintanaGrisTexte)
            }
        }
    )
}

@Composable
private fun StabilizeMetadataDialogIme() {
    val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
    DisposableEffect(dialogWindow) {
        if (dialogWindow == null) {
            onDispose { }
        } else {
            val originalSoftInputMode = dialogWindow.attributes.softInputMode
            val adjustmentMask = WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST
            val stableSoftInputMode =
                (originalSoftInputMode and adjustmentMask.inv()) or
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING

            // Keep the centered dialog in place while the keyboard is appearing.
            dialogWindow.setSoftInputMode(stableSoftInputMode)
            onDispose { dialogWindow.setSoftInputMode(originalSoftInputMode) }
        }
    }
}

/** Suggestions cliquables sous un champ : une écriture déjà connue ne se ressaisit pas à la main. */
@Composable
private fun SuggestionsMetadonnees(suggestions: List<String>, onSelect: (String) -> Unit) {
    if (suggestions.isEmpty()) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        suggestions.forEach { suggestion ->
            Text(
                text = suggestion,
                color = KintanaOr,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(KintanaNoirSurfaceElevee)
                    .border(1.dp, KintanaNoirBordure, RoundedCornerShape(50))
                    .clickable { onSelect(suggestion) }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun ChampMetadonnee(
    libelle: String,
    valeur: String,
    onValueChange: (String) -> Unit
) {
    androidx.compose.material3.OutlinedTextField(
        value = valeur,
        onValueChange = onValueChange,
        label = { Text(libelle) },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
    )
}

@Composable
fun AddToPlaylistDialog(
    playlists: List<com.omik.myapplication.data.model.Playlist>,
    onDismiss: () -> Unit,
    onSelect: (com.omik.myapplication.data.model.Playlist) -> Unit,
    onCreer: (String) -> Unit
) {
    var nouveauNom by remember { mutableStateOf("") }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KintanaNoirSurface,
        title = {
            Text(
                text = "Ajouter à une playlist",
                color = KintanaOr,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (playlists.isEmpty()) {
                    Text(
                        text = "Aucune playlist pour le moment. Créez-en une ci-dessous.",
                        color = KintanaGrisTexte,
                        fontSize = 13.sp
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .size(width = 320.dp, height = 220.dp)
                    ) {
                        items(playlists, key = { it.id }) { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .background(KintanaNoirSurface)
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                                    contentDescription = null,
                                    tint = KintanaOr,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(playlist.name, color = KintanaBlanc, fontSize = 14.sp)
                                    Text(
                                        "${playlist.songCount} titre(s)",
                                        color = KintanaGrisTexte,
                                        fontSize = 11.sp
                                    )
                                }
                                androidx.compose.material3.TextButton(onClick = { onSelect(playlist) }) {
                                    Text("Ajouter", color = KintanaOr, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.padding(top = 8.dp))
                androidx.compose.material3.OutlinedTextField(
                    value = nouveauNom,
                    onValueChange = { nouveauNom = it },
                    label = { Text("Nouvelle playlist") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                )
                androidx.compose.material3.TextButton(
                    onClick = {
                        if (nouveauNom.isNotBlank()) {
                            onCreer(nouveauNom)
                            nouveauNom = ""
                        }
                    },
                    enabled = nouveauNom.isNotBlank()
                ) {
                    Text("Créer et ajouter", color = if (nouveauNom.isNotBlank()) KintanaOr else KintanaGrisTexte)
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text("Fermer", color = KintanaOr, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun LyricsEditDialog(
    titreMorceau: String,
    contenuInitial: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var contenu by remember(contenuInitial) { mutableStateOf(contenuInitial) }
    val strings = LocalKintanaStrings.current
    val estLrc = remember(contenu) { LyricsRepository.contientHorodatagesLrc(contenu) }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KintanaNoirSurface,
        title = {
            Text(
                text = "Paroles — $titreMorceau",
                color = KintanaOr,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Collez les paroles. Le format LRC ([mm:ss.xx] ligne) est reconnu et synchronisé automatiquement.",
                    color = KintanaGrisTexte,
                    fontSize = 12.sp
                )
                if (contenu.isNotBlank()) {
                    Spacer(modifier = Modifier.padding(top = 8.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (estLrc) KintanaOr.copy(alpha = 0.16f) else KintanaNoirSurfaceElevee)
                            .border(
                                width = 1.dp,
                                color = if (estLrc) KintanaOr.copy(alpha = 0.7f) else KintanaNoirBordure,
                                shape = RoundedCornerShape(50)
                            )
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (estLrc) Icons.Default.Schedule else Icons.Default.Description,
                            contentDescription = null,
                            tint = if (estLrc) KintanaOr else KintanaGrisTexte,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (estLrc) strings.lyricsEditSyncedDetected else strings.lyricsEditPlainDetected,
                            color = if (estLrc) KintanaOr else KintanaBlanc.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            fontWeight = if (estLrc) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
                androidx.compose.material3.OutlinedTextField(
                    value = contenu,
                    onValueChange = { contenu = it },
                    minLines = 8,
                    maxLines = 12,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                )
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(
                onClick = {
                    onSave(contenu)
                    onDismiss()
                }
            ) {
                Text("Enregistrer", color = KintanaOr, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text("Annuler", color = KintanaGrisTexte)
            }
        }
    )
}
