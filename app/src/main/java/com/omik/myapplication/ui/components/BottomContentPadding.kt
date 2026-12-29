package com.omik.myapplication.ui.components

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Hauteur dynamique occupée par la barre de navigation système, la barre de
 * navigation inférieure KINTANA et, lorsqu'il est visible, le mini-lecteur.
 *
 * Les listes défilables appliquent cette valeur dans leur `contentPadding` afin
 * que le dernier élément reste toujours accessible et visible au-dessus des
 * éléments superposés en bas d'écran.
 */
val LocalKintanaBottomPadding = compositionLocalOf { 0.dp }

/**
 * Calcule le `contentPadding` inférieur d'une liste à partir de l'inset
 * dynamique mesuré (`bottomChromePadding`) et de l'espace supplémentaire
 * souhaité (ex. dégagement pour un bouton flottant).
 */
fun computeListBottomPadding(
    bottomChromePadding: Dp,
    extraClearance: Dp = 16.dp
): Dp = (bottomChromePadding + extraClearance).coerceAtLeast(extraClearance)
