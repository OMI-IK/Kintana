package com.omik.myapplication.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.nestedscroll.nestedScroll

/**
 * Places a natural-height header over a scrollable body and drives its offset
 * from the body's nested scroll. Enter-always expands it on the first upward
 * gesture, rather than waiting for the list to return to offset zero.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnterAlwaysHeaderLayout(
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
    content: @Composable (Modifier) -> Unit
) {
    val state = rememberTopAppBarState()
    val behavior = TopAppBarDefaults.enterAlwaysScrollBehavior(state = state)
    val density = LocalDensity.current
    var headerHeightPx by remember { mutableIntStateOf(0) }

    SideEffect {
        state.heightOffsetLimit = -headerHeightPx.toFloat()
        if (state.heightOffset < -headerHeightPx) {
            state.heightOffset = -headerHeightPx.toFloat()
        }
    }

    val visibleHeight = with(density) {
        (headerHeightPx.toFloat() + state.heightOffset)
            .coerceIn(0f, headerHeightPx.toFloat())
            .toDp()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(behavior.nestedScrollConnection)
            .clipToBounds()
    ) {
        content(Modifier.fillMaxSize().padding(top = visibleHeight))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .onSizeChanged { size ->
                    if (headerHeightPx != size.height) headerHeightPx = size.height
                }
                .graphicsLayer { translationY = state.heightOffset }
                .zIndex(1f)
        ) {
            header()
        }
    }
}
