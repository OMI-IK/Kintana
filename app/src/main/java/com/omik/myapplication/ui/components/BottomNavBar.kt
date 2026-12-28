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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omik.myapplication.ui.i18n.LocalKintanaStrings
import com.omik.myapplication.ui.theme.KintanaFondEcran
import com.omik.myapplication.ui.theme.KintanaGrisTexte
import com.omik.myapplication.ui.theme.KintanaOr

data class NavItem(val label: String, val icon: ImageVector)

@Composable
fun KintanaBottomNavBar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    videoEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val strings = LocalKintanaStrings.current
    val items = listOf(
        NavItem(strings.navMusic, Icons.Default.MusicNote),
        NavItem(strings.navVideos, Icons.Default.Movie),
        NavItem(strings.navRatings, Icons.Default.Star)
    )
    val nombreItems = if (videoEnabled) items.size else items.size - 1
    val indexSelectionne = selectedTab.coerceIn(0, nombreItems - 1)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(KintanaFondEcran)
    ) {
        val largeurItem = maxWidth / nombreItems.coerceAtLeast(1)
        val largeurIndicateur = largeurItem * 0.44f
        val cible = largeurItem * indexSelectionne.toFloat() + (largeurItem - largeurIndicateur) / 2f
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
            items.forEachIndexed { index, item ->
                if (index == 1 && !videoEnabled) return@forEachIndexed
                val estSelectionne = index == indexSelectionne
                val teinte by animateColorAsState(
                    targetValue = if (estSelectionne) KintanaOr else KintanaGrisTexte,
                    animationSpec = spring(stiffness = 420f),
                    label = "nav-teinte-$index"
                )
                val echelle by animateFloatAsState(
                    targetValue = if (estSelectionne) 1.12f else 1f,
                    animationSpec = spring(dampingRatio = 0.55f, stiffness = 520f),
                    label = "nav-echelle-$index"
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onTabSelected(index) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.label,
                        tint = teinte,
                        modifier = Modifier
                            .size(24.dp)
                            .graphicsLayer {
                                scaleX = echelle
                                scaleY = echelle
                            }
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = item.label,
                        color = teinte,
                        fontSize = 11.sp,
                        fontWeight = if (estSelectionne) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}
