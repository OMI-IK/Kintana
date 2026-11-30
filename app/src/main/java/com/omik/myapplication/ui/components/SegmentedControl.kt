package com.omik.myapplication.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omik.myapplication.data.model.ModeLecture
import com.omik.myapplication.ui.theme.KintanaBlanc
import com.omik.myapplication.ui.theme.KintanaNoirBordure
import com.omik.myapplication.ui.theme.KintanaNoirFond
import com.omik.myapplication.ui.theme.KintanaNoirSurface
import com.omik.myapplication.ui.theme.KintanaOr

/**
 * Contrôle segmenté dont la pastille sélectionnée glisse d'un onglet à l'autre.
 * Les poids permettent de garder la largeur historique du sélecteur de mode.
 */
@Composable
fun KintanaSegmentedTabs(
    libelles: List<String>,
    selectionne: Int,
    surSelection: (Int) -> Unit,
    modifier: Modifier = Modifier,
    poids: List<Float> = List(libelles.size) { 1f },
    paddingVertical: androidx.compose.ui.unit.Dp = 9.dp
) {
    if (libelles.isEmpty()) return
    val index = selectionne.coerceIn(0, libelles.lastIndex)
    val poidsEffectifs = if (poids.size == libelles.size) poids else List(libelles.size) { 1f }
    val totalPoids = poidsEffectifs.sum()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(KintanaNoirSurface)
            .border(1.dp, KintanaNoirBordure, RoundedCornerShape(24.dp))
            .padding(4.dp)
    ) {
        var largeurAvant = 0.dp
        for (i in 0 until index) {
            largeurAvant += maxWidth * (poidsEffectifs[i] / totalPoids)
        }
        val largeurPastille = maxWidth * (poidsEffectifs[index] / totalPoids)
        val densite = LocalDensity.current
        // Une translation graphique évite une mesure et une mise en page à
        // chaque frame du glissement de la pastille.
        val decalagePx by animateFloatAsState(
            targetValue = with(densite) { largeurAvant.toPx() },
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 480f),
            label = "segment-pastille"
        )

        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .graphicsLayer { translationX = decalagePx }
                .width(largeurPastille)
                .height(paddingVertical * 2 + 18.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(KintanaOr)
        )

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            libelles.forEachIndexed { i, libelle ->
                val estSelectionne = i == index
                val teinte by animateColorAsState(
                    targetValue = if (estSelectionne) KintanaNoirFond else KintanaBlanc,
                    animationSpec = spring(stiffness = 420f),
                    label = "segment-teinte-$i"
                )
                Box(
                    modifier = Modifier
                        .weight(poidsEffectifs[i])
                        .clickable { surSelection(i) }
                        .padding(vertical = paddingVertical, horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = libelle,
                        fontSize = 12.sp,
                        fontWeight = if (estSelectionne) FontWeight.Bold else FontWeight.Medium,
                        color = teinte,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun SegmentedModeSelector(
    selectedMode: ModeLecture,
    onModeSelected: (ModeLecture) -> Unit,
    modifier: Modifier = Modifier
) {
    val modes = listOf(
        ModeLecture.DANS_LORDRE,
        ModeLecture.ALEATOIRE,
        ModeLecture.SELON_MES_NOTES
    )
    KintanaSegmentedTabs(
        libelles = modes.map { it.label },
        selectionne = modes.indexOf(selectedMode).coerceAtLeast(0),
        surSelection = { onModeSelected(modes[it]) },
        modifier = modifier,
        poids = listOf(1f, 1f, 1.25f)
    )
}
