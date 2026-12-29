package com.omik.myapplication.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.omik.myapplication.data.model.ModeLecture
import com.omik.myapplication.data.model.ModeRepetition
import com.omik.myapplication.data.model.Song
import com.omik.myapplication.ui.QueuePresentation
import com.omik.myapplication.ui.displayArtist
import com.omik.myapplication.ui.displayTitle
import com.omik.myapplication.ui.theme.KintanaBlanc
import com.omik.myapplication.ui.theme.KintanaGrisTexte
import com.omik.myapplication.ui.theme.KintanaNoirSurface
import com.omik.myapplication.ui.theme.KintanaNoirSurfaceElevee
import com.omik.myapplication.ui.theme.KintanaOr
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** Feuille de lecture avec réorganisation, retrait par balayage et annulation. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueBottomSheet(
    file: List<Song>,
    indexCourant: Int,
    libelle: String,
    tiragePondereActif: Boolean = false,
    modeLecture: ModeLecture = ModeLecture.DANS_LORDRE,
    modeRepetition: ModeRepetition = ModeRepetition.DESACTIVEE,
    manualQueueActive: Boolean = false,
    remainingCount: Int? = null,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
    onVider: () -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (Song) -> Boolean,
    onRestore: (Song, Int) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val snackbarHostState = remember { SnackbarHostState() }
    val presentation = QueuePresentation.from(
        sourceLabel = libelle,
        songCount = file.size,
        currentIndex = indexCourant,
        weightedDraw = tiragePondereActif,
        modeLecture = modeLecture,
        modeRepetition = modeRepetition,
        manualQueue = manualQueueActive,
        remainingCount = remainingCount
    )
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val seuilBalayage = with(density) { 76.dp.toPx() }
    val pasDeDeplacement = with(density) { 56.dp.toPx() }
    val elevationReorganisation = with(density) { 14.dp.toPx() }
    val retourHaptique = LocalHapticFeedback.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = KintanaNoirSurface
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            // Feuille compacte (ZTE Blade A35 : 320 dp) : marges réduites pour
            // laisser plus de place aux titres et au libellé « Choisir ».
            val compact = maxWidth < 380.dp
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (compact) 12.dp else 16.dp)
                    .padding(bottom = 56.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                        contentDescription = null,
                        tint = KintanaOr,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = presentation.title,
                            color = KintanaBlanc,
                            fontSize = if (compact) 16.sp else 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (compact) {
                                // Coupure maîtrisée sur écran étroit : le libellé
                                // « Choisir » ne se retrouve pas séparé de ses guillemets.
                                presentation.detail.replace(" · ", "\n")
                            } else {
                                presentation.detail
                            },
                            color = KintanaGrisTexte,
                            fontSize = if (compact) 11.sp else 12.sp
                        )
                        presentation.source?.let { source ->
                            Text(text = source, color = KintanaGrisTexte, fontSize = 10.sp)
                        }
                    }
                    IconButton(onClick = onVider) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "Vider la file",
                            tint = KintanaGrisTexte
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (file.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = KintanaGrisTexte,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (tiragePondereActif) {
                                "Aucun candidat dans cette source de tirage."
                            } else {
                                "La file d'attente est vide.\nLancez un morceau depuis la bibliothèque."
                            },
                            color = KintanaGrisTexte,
                            fontSize = 13.sp
                        )
                    }
                } else {
                    FastScrollLazyColumn(modifier = Modifier.fillMaxWidth()) {
                        itemsIndexed(file, key = { _, song -> song.id }) { index, song ->
                            val courant = index == indexCourant
                            var decalageX by remember(song.id) { mutableFloatStateOf(0f) }
                            val onRemoveActuel by rememberUpdatedState(onRemove)
                            val onRestoreActuel by rememberUpdatedState(onRestore)
                            val onMoveActuel by rememberUpdatedState(onMove)
                            val onSelectActuel by rememberUpdatedState(onSelect)
                            val indexActuel by rememberUpdatedState(index)
                            val dernierIndexActuel by rememberUpdatedState(file.lastIndex)
                            var decalageVertical by remember(song.id) { mutableFloatStateOf(0f) }
                            var reorganisationEnCours by remember(song.id) { mutableStateOf(false) }
                            var indexPendantDrag = indexActuel

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(if (reorganisationEnCours) 1f else 0f)
                                    .background(KintanaNoirSurfaceElevee, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteSweep,
                                    contentDescription = null,
                                    tint = KintanaOr,
                                    modifier = Modifier
                                        .align(if (decalageX < 0) Alignment.CenterEnd else Alignment.CenterStart)
                                        .padding(horizontal = 18.dp)
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .offset { IntOffset(decalageX.roundToInt(), 0) }
                                        .graphicsLayer {
                                            translationY = decalageVertical
                                            val echelle = if (reorganisationEnCours) 1.035f else 1f
                                            scaleX = echelle
                                            scaleY = echelle
                                            shadowElevation = if (reorganisationEnCours) elevationReorganisation else 0f
                                            shape = RoundedCornerShape(10.dp)
                                        }
                                        .pointerInput(song.id) {
                                            detectHorizontalDragGestures(
                                                onHorizontalDrag = { change, dragAmount ->
                                                    change.consume()
                                                    decalageX = (decalageX + dragAmount)
                                                        .coerceIn(-size.width.toFloat(), size.width.toFloat())
                                                },
                                                onDragEnd = {
                                                    val wasSwiped = abs(decalageX) >= seuilBalayage
                                                    decalageX = 0f
                                                    if (wasSwiped) {
                                                        coroutineScope.launch {
                                                            if (onRemoveActuel(song)) {
                                                                val resultat = snackbarHostState.showSnackbar(
                                                                    message = "« ${song.displayTitle()} » retiré de la file",
                                                                    actionLabel = "Annuler",
                                                                    withDismissAction = true,
                                                                    duration = SnackbarDuration.Long
                                                                )
                                                                if (resultat == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                                                                    onRestoreActuel(song, index)
                                                                }
                                                            } else {
                                                                snackbarHostState.showSnackbar(
                                                                    message = "Le morceau en cours ne peut pas être retiré de la file.",
                                                                    duration = SnackbarDuration.Short
                                                                )
                                                            }
                                                        }
                                                    }
                                                },
                                                onDragCancel = { decalageX = 0f }
                                            )
                                        }
                                        .pointerInput(song.id, pasDeDeplacement) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = {
                                                    indexPendantDrag = indexActuel
                                                    decalageVertical = 0f
                                                    reorganisationEnCours = true
                                                    retourHaptique.performHapticFeedback(HapticFeedbackType.LongPress)
                                                },
                                                onDragEnd = {
                                                    decalageVertical = 0f
                                                    reorganisationEnCours = false
                                                },
                                                onDragCancel = {
                                                    decalageVertical = 0f
                                                    reorganisationEnCours = false
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    decalageVertical += dragAmount.y
                                                    while (kotlin.math.abs(decalageVertical) >= pasDeDeplacement) {
                                                        val direction = if (decalageVertical < 0f) -1 else 1
                                                        val cible = (indexPendantDrag + direction)
                                                            .coerceIn(0, dernierIndexActuel)
                                                        if (cible == indexPendantDrag) {
                                                            decalageVertical = 0f
                                                            break
                                                        }
                                                        onMoveActuel(indexPendantDrag, cible)
                                                        indexPendantDrag = cible
                                                        decalageVertical -= direction * pasDeDeplacement
                                                    }
                                                }
                                            )
                                        }
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (courant || reorganisationEnCours) KintanaNoirSurfaceElevee else KintanaNoirSurface)
                                        .clickable { onSelectActuel(index) }
                                        .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 9.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(KintanaNoirSurfaceElevee),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (courant) {
                                            Icon(
                                                imageVector = Icons.Default.PlayArrow,
                                                contentDescription = "En lecture",
                                                tint = KintanaOr,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        } else if (tiragePondereActif) {
                                            Icon(
                                                imageVector = Icons.Default.Shuffle,
                                                contentDescription = "Candidat du tirage",
                                                tint = KintanaGrisTexte,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        } else {
                                            Text(
                                                text = "${index + 1}",
                                                color = KintanaGrisTexte,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = song.displayTitle(),
                                                color = if (courant) KintanaOr else KintanaBlanc,
                                                fontSize = 14.sp,
                                                fontWeight = if (courant) FontWeight.Bold else FontWeight.Normal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (compact) {
                                                Text(
                                                    text = song.durationLabel,
                                                    color = KintanaGrisTexte,
                                                    fontSize = 10.sp,
                                                    modifier = Modifier.padding(start = 6.dp)
                                                )
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = song.displayArtist(),
                                                color = KintanaGrisTexte,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (compact && tiragePondereActif) {
                                                TextButton(
                                                    onClick = { onSelectActuel(index) },
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                                ) {
                                                    Text("Choisir", color = KintanaOr, fontSize = 11.sp)
                                                }
                                            }
                                        }
                                    }

                                    if (!compact) {
                                        Text(
                                            text = song.durationLabel,
                                            color = KintanaGrisTexte,
                                            fontSize = 11.sp
                                        )

                                        if (tiragePondereActif) {
                                            TextButton(onClick = { onSelectActuel(index) }) {
                                                Text("Choisir", color = KintanaOr, fontSize = 11.sp)
                                            }
                                        }
                                    }

                                    Box(
                                        modifier = Modifier.size(36.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DragHandle,
                                            contentDescription = "Maintenir pour déplacer ${song.displayTitle()}",
                                            tint = if (reorganisationEnCours) KintanaOr else KintanaGrisTexte,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }

                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 12.dp)
            )
        }
    }
}
