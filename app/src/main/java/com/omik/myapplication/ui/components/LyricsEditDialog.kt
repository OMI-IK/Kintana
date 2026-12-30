package com.omik.myapplication.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omik.myapplication.data.lyrics.LyricsRepository
import com.omik.myapplication.data.model.LyricsLine
import com.omik.myapplication.ui.i18n.LocalKintanaStrings
import com.omik.myapplication.ui.theme.KintanaBlanc
import com.omik.myapplication.ui.theme.KintanaGrisTexte
import com.omik.myapplication.ui.theme.KintanaNoirBordure
import com.omik.myapplication.ui.theme.KintanaNoirFond
import com.omik.myapplication.ui.theme.KintanaNoirSurface
import com.omik.myapplication.ui.theme.KintanaNoirSurfaceElevee
import com.omik.myapplication.ui.theme.KintanaOr
import java.util.Locale

/**
 * Éditeur de paroles LRC avec deux modes :
 *  - « Texte / LRC » : colle ou corrige le texte brut / LRC (éditeur existant) ;
 *  - « Synchro pas à pas » : écoute le morceau et horodate chaque ligne au fil
 *    de la lecture (style Musixmatch), avec lecture/pause, recul et sélection
 *    de ligne. La sauvegarde produit un contenu LRC standard.
 */
@Composable
fun LyricsEditDialog(
    titreMorceau: String,
    contenuInitial: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    estChansonCourante: Boolean = false,
    positionMs: Long = 0L,
    dureeMs: Long = 0L,
    enLecture: Boolean = false,
    onBasculerLecture: () -> Unit = {},
    onSeek: (Long) -> Unit = {}
) {
    var contenu by remember(contenuInitial) { mutableStateOf(contenuInitial) }
    var modeSynchro by rememberSaveable { mutableStateOf(false) }
    var lignes by remember(contenuInitial) { mutableStateOf(listOf<LyricsLine>()) }
    var indexSelectionne by remember { mutableIntStateOf(0) }
    var avanceAuto by rememberSaveable { mutableStateOf(true) }
    val strings = LocalKintanaStrings.current
    val estLrc = remember(contenu) { LyricsRepository.contientHorodatagesLrc(contenu) }

    fun entrerEnSynchro() {
        val parsees = LyricsRepository.lignesEdition(contenu)
        lignes = parsees
        indexSelectionne = parsees.indexOfFirst { it.timeMs < 0L }.takeIf { it >= 0 } ?: 0
        indexSelectionne = indexSelectionne.coerceIn(0, (parsees.lastIndex).coerceAtLeast(0))
        modeSynchro = true
    }

    fun sortirDeSynchro() {
        if (lignes.isNotEmpty()) contenu = LyricsRepository.formaterLrc(lignes)
        modeSynchro = false
    }

    fun horodater(index: Int, avancer: Boolean) {
        if (index !in lignes.indices) return
        val misesAJour = lignes.toMutableList()
        misesAJour[index] = misesAJour[index].copy(timeMs = positionMs.coerceAtLeast(0L))
        lignes = misesAJour
        if (avancer) {
            indexSelectionne = (index + 1).coerceAtMost(lignes.lastIndex)
        }
    }

    fun effacerTemps(index: Int) {
        if (index !in lignes.indices) return
        val misesAJour = lignes.toMutableList()
        misesAJour[index] = misesAJour[index].copy(timeMs = -1L)
        lignes = misesAJour
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KintanaNoirSurface,
        title = {
            Text(
                text = "Paroles – $titreMorceau",
                color = KintanaOr,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ModeParolesChip(
                        label = "Texte / LRC",
                        selected = !modeSynchro,
                        onClick = { if (modeSynchro) sortirDeSynchro() },
                        modifier = Modifier.weight(1f)
                    )
                    ModeParolesChip(
                        label = "Synchro pas à pas",
                        selected = modeSynchro,
                        onClick = { if (!modeSynchro) entrerEnSynchro() },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (!modeSynchro) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Collez les paroles. Le format LRC ([mm:ss.xx] ligne) est reconnu et synchronisé automatiquement. Pour caler les lignes en écoutant le morceau, ouvrez « Synchro pas à pas ».",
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
                    OutlinedTextField(
                        value = contenu,
                        onValueChange = { contenu = it },
                        minLines = 8,
                        maxLines = 12,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Spacer(modifier = Modifier.height(10.dp))
                    if (lignes.isEmpty()) {
                        Text(
                            text = "Ajoutez d'abord le texte des paroles dans « Texte / LRC », puis revenez ici pour horodater chaque ligne pendant l'écoute.",
                            color = KintanaGrisTexte,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = { modeSynchro = false },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = KintanaOr,
                                contentColor = KintanaNoirFond
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Retour à l'éditeur", fontWeight = FontWeight.Bold) }
                    } else {
                        val ligneCourante = lignes.getOrNull(indexSelectionne.coerceIn(0, lignes.lastIndex))
                        val selectedIndex = indexSelectionne.coerceIn(0, lignes.lastIndex)
                        val listState = rememberLazyListState()
                        LaunchedEffect(selectedIndex) {
                            listState.animateScrollToItem(selectedIndex)
                        }

                        Text(
                            text = if (estChansonCourante) {
                                if (enLecture) "Lecture en cours : touchez « Horodater » au début de la ligne chantée."
                                else "En pause : relancez la lecture pour caler la ligne sélectionnée."
                            } else {
                                "Ce morceau n'est pas en cours de lecture. Touchez « Lecture » pour l'écouter."
                            },
                            color = if (estChansonCourante) KintanaGrisTexte else KintanaOr,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onBasculerLecture,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    imageVector = if (enLecture) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (enLecture) "Pause" else "Lecture",
                                    tint = KintanaOr
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (estChansonCourante) {
                                        "${formatTempsParoles(positionMs)} / ${formatTempsParoles(dureeMs)}"
                                    } else {
                                        "Morceau à écouter"
                                    },
                                    color = KintanaBlanc,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (estChansonCourante && enLecture) "Lecture" else "Pause",
                                    color = KintanaGrisTexte,
                                    fontSize = 11.sp
                                )
                            }
                            TextButton(
                                onClick = { onSeek((positionMs - 3_000L).coerceAtLeast(0L)) },
                                enabled = estChansonCourante
                            ) { Text("-3 s", color = if (estChansonCourante) KintanaOr else KintanaGrisTexte, fontSize = 12.sp) }
                            TextButton(
                                onClick = {
                                    val max = dureeMs.coerceAtLeast(positionMs).coerceAtLeast(0L)
                                    onSeek((positionMs + 3_000L).coerceAtMost(max))
                                },
                                enabled = estChansonCourante
                            ) { Text("+3 s", color = if (estChansonCourante) KintanaOr else KintanaGrisTexte, fontSize = 12.sp) }
                        }

                        if (estChansonCourante && dureeMs > 0L) {
                            Slider(
                                value = positionMs.coerceIn(0L, dureeMs).toFloat(),
                                onValueChange = { onSeek(it.toLong()) },
                                valueRange = 0f..dureeMs.toFloat(),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Button(
                            onClick = { horodater(selectedIndex, avanceAuto) },
                            enabled = estChansonCourante && ligneCourante != null,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = KintanaOr,
                                contentColor = KintanaNoirFond
                            ),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Horodater à ${formatTempsParoles(positionMs)}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))

                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(KintanaNoirFond)
                                .border(1.dp, KintanaNoirBordure, RoundedCornerShape(12.dp)),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            itemsIndexed(lignes) { index, ligne ->
                                val actif = index == selectedIndex
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (actif) KintanaOr.copy(alpha = 0.16f) else KintanaNoirSurface)
                                        .clickable { indexSelectionne = index }
                                        .padding(horizontal = 8.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (ligne.timeMs >= 0L) KintanaOr.copy(alpha = 0.2f) else KintanaNoirSurfaceElevee)
                                            .padding(horizontal = 5.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (ligne.timeMs >= 0L) formatTempsParoles(ligne.timeMs) else "--:--",
                                            color = if (ligne.timeMs >= 0L) KintanaOr else KintanaGrisTexte,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = ligne.text,
                                        color = if (actif) KintanaOr else KintanaBlanc,
                                        fontSize = if (actif) 14.sp else 13.sp,
                                        fontWeight = if (actif) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (ligne.timeMs >= 0L) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = KintanaOr,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        if (ligneCourante != null) {
                            Text(
                                text = "Ligne ${selectedIndex + 1}/${lignes.size} : ${ligneCourante.text}",
                                color = KintanaBlanc.copy(alpha = 0.85f),
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Ligne suivante automatique",
                                color = KintanaGrisTexte,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = avanceAuto,
                                onCheckedChange = { avanceAuto = it }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = { indexSelectionne = (selectedIndex - 1).coerceAtLeast(0) },
                                enabled = selectedIndex > 0
                            ) { Text("Précédente", color = if (selectedIndex > 0) KintanaOr else KintanaGrisTexte, fontSize = 11.sp) }
                            TextButton(
                                onClick = { effacerTemps(selectedIndex) },
                                enabled = ligneCourante?.timeMs?.let { it >= 0L } == true
                            ) { Text("Effacer le temps", color = if (ligneCourante?.timeMs?.let { it >= 0L } == true) KintanaOr else KintanaGrisTexte, fontSize = 11.sp) }
                            TextButton(
                                onClick = { indexSelectionne = (selectedIndex + 1).coerceAtMost(lignes.lastIndex) },
                                enabled = selectedIndex < lignes.lastIndex
                            ) { Text("Suivante", color = if (selectedIndex < lignes.lastIndex) KintanaOr else KintanaGrisTexte, fontSize = 11.sp) }
                        }
                        Text(
                            text = "À l'enregistrement, les lignes horodatées sont écrites au format LRC ([mm:ss.xx]) dans KINTANA.",
                            color = KintanaGrisTexte,
                            fontSize = 10.sp,
                            textAlign = TextAlign.Start,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(if (modeSynchro) LyricsRepository.formaterLrc(lignes) else contenu)
                    onDismiss()
                }
            ) {
                Text("Enregistrer", color = KintanaOr, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler", color = KintanaGrisTexte)
            }
        }
    )
}

@Composable
private fun ModeParolesChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Text(
        text = label,
        color = if (selected) KintanaNoirFond else KintanaGrisTexte,
        fontSize = 12.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        textAlign = TextAlign.Center,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) KintanaOr else KintanaNoirSurfaceElevee)
            .border(1.dp, if (selected) KintanaOr else KintanaNoirBordure, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp)
    )
}

internal fun formatTempsParoles(ms: Long): String {
    val totalCentis = ms.coerceAtLeast(0L) / 10L
    val minutes = totalCentis / 6000L
    val secondes = (totalCentis % 6000L) / 100L
    val centis = totalCentis % 100L
    return String.format(Locale.US, "%d:%02d.%02d", minutes, secondes, centis)
}
