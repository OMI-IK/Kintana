package com.omik.myapplication.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.omik.myapplication.ui.theme.KintanaGrisTexte
import com.omik.myapplication.ui.theme.KintanaOr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** A LazyColumn with a temporary, draggable fast-scroll thumb on its right edge. */
@Composable
fun FastScrollLazyColumn(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: LazyListScope.() -> Unit
) {
    val scope = rememberCoroutineScope()
    var thumbVisible by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    val totalItems = state.layoutInfo.totalItemsCount
    val visibleItems = state.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1)
    val lastFirstVisibleIndex = (totalItems - visibleItems).coerceAtLeast(0)
    val canScrollQuickly = lastFirstVisibleIndex > 0

    LaunchedEffect(state.isScrollInProgress, dragging) {
        if (state.isScrollInProgress || dragging) {
            thumbVisible = true
        } else if (thumbVisible) {
            delay(900L)
            thumbVisible = false
        }
    }

    Box(modifier = modifier) {
        LazyColumn(
            state = state,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
            content = content
        )

        if (canScrollQuickly && thumbVisible) {
            val trackColor = KintanaGrisTexte.copy(alpha = 0.38f)
            val thumbColor = KintanaOr
            val topPadding = contentPadding.calculateTopPadding()
            // La piste descend jusqu'au bas réel de l'écran (derrière le mini-lecteur),
            // sans être raccourcie par la marge de dégagement du bouton aléatoire.
            val bottomInsetDp = 8.dp
            Canvas(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(26.dp)
                    .pointerInput(state, lastFirstVisibleIndex, topPadding) {
                        val topInset = topPadding.toPx() + 8.dp.toPx()
                        val bottomInset = bottomInsetDp.toPx()
                        fun itemAt(y: Float): Int {
                            val trackHeight = (size.height - topInset - bottomInset).coerceAtLeast(1f)
                            val ratio = ((y - topInset) / trackHeight).coerceIn(0f, 1f)
                            return (ratio * lastFirstVisibleIndex).roundToInt()
                        }
                        detectDragGestures(
                            onDragStart = { position ->
                                dragging = true
                                scope.launch { state.scrollToItem(itemAt(position.y)) }
                            },
                            onDragEnd = { dragging = false },
                            onDragCancel = { dragging = false },
                            onDrag = { change, _ ->
                                change.consume()
                                scope.launch { state.scrollToItem(itemAt(change.position.y)) }
                            }
                        )
                    }
            ) {
                val topInset = topPadding.toPx() + 8.dp.toPx()
                val bottomInset = bottomInsetDp.toPx()
                val trackHeight = (size.height - topInset - bottomInset).coerceAtLeast(1f)
                val thumbHeight = (trackHeight * visibleItems / totalItems.coerceAtLeast(1))
                    .coerceIn(32.dp.toPx().coerceAtMost(trackHeight), trackHeight)
                val progress = (state.firstVisibleItemIndex.toFloat() / lastFirstVisibleIndex)
                    .coerceIn(0f, 1f)
                val thumbTop = topInset + (trackHeight - thumbHeight) * progress
                drawRoundRect(
                    color = trackColor,
                    topLeft = androidx.compose.ui.geometry.Offset(size.width - 4.dp.toPx(), topInset),
                    size = androidx.compose.ui.geometry.Size(2.dp.toPx(), trackHeight),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())
                )
                drawRoundRect(
                    color = thumbColor,
                    topLeft = androidx.compose.ui.geometry.Offset(size.width - 9.dp.toPx(), thumbTop),
                    size = androidx.compose.ui.geometry.Size(7.dp.toPx(), thumbHeight),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())
                )
            }
        }
    }
}

/** A draggable side thumb for a regular verticalScroll container. */
@Composable
fun FastScrollVerticalIndicator(
    state: ScrollState,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var thumbVisible by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    val maxScroll = state.maxValue

    LaunchedEffect(state.isScrollInProgress, dragging) {
        if (state.isScrollInProgress || dragging) {
            thumbVisible = true
        } else if (thumbVisible) {
            delay(900L)
            thumbVisible = false
        }
    }

    if (maxScroll > 0 && thumbVisible) {
        val trackColor = KintanaGrisTexte.copy(alpha = 0.38f)
        val thumbColor = KintanaOr
        Canvas(
            modifier = modifier.pointerInput(state, maxScroll) {
                val inset = 8.dp.toPx()
                fun positionAt(y: Float): Int {
                    val trackHeight = (size.height - inset * 2f).coerceAtLeast(1f)
                    val ratio = ((y - inset) / trackHeight).coerceIn(0f, 1f)
                    return (ratio * maxScroll).roundToInt()
                }
                detectDragGestures(
                    onDragStart = { position ->
                        dragging = true
                        scope.launch { state.scrollTo(positionAt(position.y)) }
                    },
                    onDragEnd = { dragging = false },
                    onDragCancel = { dragging = false },
                    onDrag = { change, _ ->
                        change.consume()
                        scope.launch { state.scrollTo(positionAt(change.position.y)) }
                    }
                )
            }
        ) {
            val inset = 8.dp.toPx()
            val trackHeight = (size.height - inset * 2f).coerceAtLeast(1f)
            val thumbHeight = (trackHeight * size.height / (size.height + maxScroll))
                .coerceIn(32.dp.toPx().coerceAtMost(trackHeight), trackHeight)
            val progress = (state.value.toFloat() / maxScroll).coerceIn(0f, 1f)
            val thumbTop = inset + (trackHeight - thumbHeight) * progress
            drawRoundRect(
                color = trackColor,
                topLeft = androidx.compose.ui.geometry.Offset(size.width - 4.dp.toPx(), inset),
                size = androidx.compose.ui.geometry.Size(2.dp.toPx(), trackHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())
            )
            drawRoundRect(
                color = thumbColor,
                topLeft = androidx.compose.ui.geometry.Offset(size.width - 9.dp.toPx(), thumbTop),
                size = androidx.compose.ui.geometry.Size(7.dp.toPx(), thumbHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())
            )
        }
    }
}
