package com.omik.myapplication.ui.screens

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
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omik.myapplication.data.model.Song
import com.omik.myapplication.ui.components.FastScrollLazyColumn as LazyColumn
import com.omik.myapplication.ui.components.RatingBar
import com.omik.myapplication.ui.theme.KintanaBlanc
import com.omik.myapplication.ui.theme.KintanaGrisPiste
import com.omik.myapplication.ui.theme.KintanaGrisTexte
import com.omik.myapplication.ui.theme.KintanaNoirBordure
import com.omik.myapplication.ui.theme.KintanaNoirFond
import com.omik.myapplication.ui.theme.KintanaNoirSurface
import com.omik.myapplication.ui.theme.KintanaNoirSurfaceElevee
import com.omik.myapplication.ui.theme.KintanaOr
import com.omik.myapplication.ui.theme.KintanaRougeSuppression

@Composable
fun EcranNotes(
    songs: List<Song>,
    onSongClick: (Song) -> Unit,
    onRatingChange: (Long, Float) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val note05Songs = songs.filter { it.rating == 0.5f }
    var afficherDialogueExamen by remember { mutableStateOf(false) }

    val noteAller = songs.filter { it.isRated }.sortedByDescending { it.rating }
    val nonNotees = songs.filter { !it.isRated }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(KintanaNoirFond)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onOpenSettings) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = "Ouvrir le profil et le menu latéral",
                    tint = KintanaGrisTexte
                )
            }
            Text(
                text = "Mes notes",
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                color = KintanaBlanc,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Bannière d'examen mensuel si des chansons à 0,5★ existent
        if (note05Songs.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(KintanaNoirSurface)
                    .border(1.dp, KintanaOr, RoundedCornerShape(12.dp))
                    .clickable { afficherDialogueExamen = true }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = KintanaOr,
                    modifier = Modifier.size(28.dp)
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Examen mensuel (${note05Songs.size} titres à 0,5★)",
                        color = KintanaBlanc,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Valider ou refuser la suppression définitive",
                        color = KintanaGrisTexte,
                        fontSize = 12.sp
                    )
                }

                Button(
                    onClick = { afficherDialogueExamen = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KintanaOr,
                        contentColor = KintanaNoirFond
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(text = "Examiner", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }

        // Liste avec les catégories
        LazyColumn(
            modifier = Modifier.fillMaxSize()
        ) {
            if (noteAller.isNotEmpty()) {
                item {
                    Text(
                        text = "Titres notés (${noteAller.size})",
                        color = KintanaOr,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }

                items(noteAller, key = { it.id }) { song ->
                    ItemNoteInteractive(
                        song = song,
                        onSongClick = { onSongClick(song) },
                        onRatingChange = { newRating -> onRatingChange(song.id, newRating) }
                    )
                }
            }

            if (nonNotees.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Pas encore notées (${nonNotees.size})",
                        color = KintanaGrisTexte,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }

                items(nonNotees, key = { it.id }) { song ->
                    ItemNoteInteractive(
                        song = song,
                        onSongClick = { onSongClick(song) },
                        onRatingChange = { newRating -> onRatingChange(song.id, newRating) }
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(88.dp))
            }
        }
    }

    // Dialogue d'examen mensuel des 0,5★
    if (afficherDialogueExamen) {
        DialogueExamenMensuel(
            chansons = note05Songs,
            onDismiss = { afficherDialogueExamen = false },
            onReevaluer = { song, newRating -> onRatingChange(song.id, newRating) },
            onSupprimer = { song ->
                // Remet la note à 0 pour la retirer de l'examen et la supprimer de la base
                onRatingChange(song.id, 0.0f)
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
                text = song.title,
                color = KintanaBlanc,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = song.artist,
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
            ) {
                Text(
                    text = "Ces chansons sont notées à 0,5 étoile. Choisissez de les réévaluer, de les garder ou de les supprimer définitivement :",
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
                                text = song.title,
                                color = KintanaBlanc,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1
                            )
                            Text(
                                text = song.artist,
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
