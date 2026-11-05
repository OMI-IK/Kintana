package com.omik.myapplication.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omik.myapplication.data.model.ModeLecture
import com.omik.myapplication.ui.theme.KintanaBlanc
import com.omik.myapplication.ui.theme.KintanaNoirBordure
import com.omik.myapplication.ui.theme.KintanaNoirFond
import com.omik.myapplication.ui.theme.KintanaNoirSurface
import com.omik.myapplication.ui.theme.KintanaOr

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

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(KintanaNoirSurface)
            .border(1.dp, KintanaNoirBordure, RoundedCornerShape(24.dp))
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        modes.forEach { mode ->
            val isSelected = mode == selectedMode
            Box(
                modifier = Modifier
                    .weight(if (mode == ModeLecture.SELON_MES_NOTES) 1.25f else 1.0f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (isSelected) KintanaOr else Color.Transparent)
                    .clickable { onModeSelected(mode) }
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = mode.label,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) KintanaNoirFond else KintanaBlanc,
                    maxLines = 1
                )
            }
        }
    }
}
