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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omik.myapplication.ui.theme.KintanaBlanc
import com.omik.myapplication.ui.theme.KintanaGrisTexte
import com.omik.myapplication.ui.theme.KintanaNoirBordure
import com.omik.myapplication.ui.theme.KintanaNoirFond
import com.omik.myapplication.ui.theme.KintanaNoirSurface
import com.omik.myapplication.ui.theme.KintanaNoirSurfaceElevee
import com.omik.myapplication.ui.theme.KintanaOr
import com.omik.myapplication.ui.theme.ThemeMode

@Composable
fun EcranParametres(
    themeMode: ThemeMode,
    crossfadeActif: Boolean,
    crossfadeDureeSec: Int,
    totalSongs: Int,
    totalAlbums: Int,
    totalArtistes: Int,
    totalGenres: Int,
    totalVideos: Int,
    totalPlaylists: Int,
    totalNotes: Int,
    totalNonNotes: Int,
    onThemeChange: (ThemeMode) -> Unit,
    onCrossfadeToggle: (Boolean) -> Unit,
    onCrossfadeDureeChange: (Int) -> Unit,
    onRefresh: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(KintanaNoirFond)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(14.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Retour",
                    tint = KintanaBlanc
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Réglages",
                    color = KintanaBlanc,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Personnalisez KINTANA selon votre façon d'écouter.",
                    color = KintanaGrisTexte,
                    fontSize = 12.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Section("Apparence") {
            Text(
                text = "Thème de l'application",
                color = KintanaBlanc,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(KintanaNoirSurface)
                    .border(1.dp, KintanaNoirBordure, RoundedCornerShape(22.dp))
                    .padding(4.dp)
            ) {
                ThemeMode.entries.forEach { mode ->
                    val selectionne = mode == themeMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (selectionne) KintanaOr else Color.Transparent)
                            .clickable { onThemeChange(mode) }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label,
                            color = if (selectionne) KintanaNoirFond else KintanaBlanc,
                            fontSize = 12.sp,
                            fontWeight = if (selectionne) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "« Système » suit le réglage clair/sombre d'Android.",
                color = KintanaGrisTexte,
                fontSize = 11.sp
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Section("Lecture") {
            LigneReglageAvecSwitch(
                titre = "Fondu enchaîné",
                sousTitre = "Superpose le morceau suivant pendant la durée choisie.",
                actif = crossfadeActif,
                onChange = onCrossfadeToggle
            )
            if (crossfadeActif) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Durée du fondu : $crossfadeDureeSec s",
                    color = KintanaBlanc,
                    fontSize = 13.sp
                )
                Slider(
                    value = crossfadeDureeSec.toFloat(),
                    onValueChange = { onCrossfadeDureeChange(it.toInt()) },
                    valueRange = 2f..12f,
                    steps = 9,
                    colors = SliderDefaults.colors(
                        thumbColor = KintanaOr,
                        activeTrackColor = KintanaOr,
                        inactiveTrackColor = KintanaNoirSurfaceElevee
                    )
                )
                Text(
                    text = "Deux pistes sont réellement lues en même temps. KINTANA affiche la raison si le titre suivant est absent, ne peut pas être préchargé ou si « Répéter le morceau » est actif. Le chevauchement en arrière-plan dépend du maintien du processus de lecture.",
                    color = KintanaGrisTexte,
                    fontSize = 11.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Section("Lecture intelligente") {
            Text(
                text = "Les notes guident automatiquement la sélection. Les morceaux non notés restent inclus, et KINTANA évite les retours rapprochés en tenant compte de l'historique d'écoute. La règle est fixe et ne nécessite aucun réglage manuel.",
                color = KintanaGrisTexte,
                fontSize = 12.sp
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Section("Bibliothèque") {
            LigneStatistique("Morceaux", totalSongs)
            LigneStatistique("Albums", totalAlbums)
            LigneStatistique("Artistes", totalArtistes)
            LigneStatistique("Genres", totalGenres)
            LigneStatistique("Vidéos", totalVideos)
            LigneStatistique("Playlists", totalPlaylists)
            LigneStatistique("Morceaux notés", totalNotes)
            LigneStatistique("Pas encore notés", totalNonNotes)

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = onRefresh,
                colors = ButtonDefaults.buttonColors(
                    containerColor = KintanaOr,
                    contentColor = KintanaNoirFond
                ),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Actualiser la bibliothèque", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Section("À propos") {
            Text(
                text = "KINTANA — lecteur musical local",
                color = KintanaBlanc,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Version 1.0 · Interface Compose · Lecture Media3",
                color = KintanaGrisTexte,
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Les notes, playlists, métadonnées modifiées et paroles sont conservées uniquement sur cet appareil.",
                color = KintanaGrisTexte,
                fontSize = 11.sp
            )
        }

        Spacer(modifier = Modifier.height(96.dp))
    }
}

@Composable
private fun Section(
    titre: String,
    contenu: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(KintanaNoirSurface)
            .border(1.dp, KintanaNoirBordure, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Text(
            text = titre,
            color = KintanaOr,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        contenu()
    }
}

@Composable
private fun LigneReglageAvecSwitch(
    titre: String,
    sousTitre: String,
    actif: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(titre, color = KintanaBlanc, fontSize = 14.sp)
            Text(sousTitre, color = KintanaGrisTexte, fontSize = 11.sp)
        }
        Switch(
            checked = actif,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = KintanaNoirFond,
                checkedTrackColor = KintanaOr,
                uncheckedThumbColor = KintanaGrisTexte,
                uncheckedTrackColor = KintanaNoirSurfaceElevee
            )
        )
    }
}

@Composable
private fun LigneStatistique(libelle: String, valeur: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(libelle, color = KintanaGrisTexte, fontSize = 13.sp)
        Text(
            text = valeur.toString(),
            color = KintanaBlanc,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.End
        )
    }
}
