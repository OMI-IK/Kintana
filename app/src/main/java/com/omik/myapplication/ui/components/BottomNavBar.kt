package com.omik.myapplication.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omik.myapplication.ui.i18n.LocalKintanaStrings
import com.omik.myapplication.ui.theme.KintanaGrisTexte
import com.omik.myapplication.ui.theme.KintanaNoirBordure
import com.omik.myapplication.ui.theme.KintanaNoirSurface
import com.omik.myapplication.ui.theme.KintanaOr

data class NavItem(val tabIndex: Int, val label: String, val icon: ImageVector)

@Composable
fun KintanaBottomNavBar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    videoEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val strings = LocalKintanaStrings.current
    val items = buildList {
        add(NavItem(0, strings.navHome, Icons.Default.Home))
        add(NavItem(1, strings.navMusic, Icons.Default.MusicNote))
        if (videoEnabled) add(NavItem(2, strings.navVideos, Icons.Default.Movie))
        add(NavItem(3, strings.navRatings, Icons.Default.Star))
    }
    val visibleIndex = items.indexOfFirst { it.tabIndex == selectedTab }.takeIf { it >= 0 } ?: 0
    val nombreItems = items.size

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(KintanaNoirSurface.copy(alpha = 0.96f))
            .navigationBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(0.75.dp)
                .background(KintanaNoirBordure.copy(alpha = 0.65f))
        )
        val largeurItem = maxWidth / nombreItems.coerceAtLeast(1)
        val largeurIndicateur = largeurItem * 0.44f
        val cible = largeurItem * visibleIndex.toFloat() + (largeurItem - largeurIndicateur) / 2f
        val decalageIndicateur by animateDpAsState(
            targetValue = cible,
            animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
            label = "nav-indicateur"
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = decalageIndicateur)
                .width(largeurIndicateur)
                .height(3.dp)
                .clip(RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
                .background(KintanaOr)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { position, item ->
                val estSelectionne = item.tabIndex == selectedTab
                val teinte by animateColorAsState(
                    targetValue = if (estSelectionne) KintanaOr else KintanaGrisTexte,
                    animationSpec = spring(stiffness = 420f),
                    label = "nav-teinte-$position"
                )
                val echelle by animateFloatAsState(
                    targetValue = if (estSelectionne) 1.12f else 1f,
                    animationSpec = spring(dampingRatio = 0.55f, stiffness = 520f),
                    label = "nav-echelle-$position"
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onTabSelected(item.tabIndex) }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.label,
                        tint = teinte,
                        modifier = Modifier
                            .size(23.dp)
                            .graphicsLayer {
                                scaleX = echelle
                                scaleY = echelle
                            }
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = item.label,
                        color = teinte,
                        fontSize = 10.sp,
                        fontWeight = if (estSelectionne) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
