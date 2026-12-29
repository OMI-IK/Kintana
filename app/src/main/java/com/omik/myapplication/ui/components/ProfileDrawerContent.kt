package com.omik.myapplication.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.omik.myapplication.ui.i18n.LocalKintanaStrings
import com.omik.myapplication.ui.theme.KintanaBlanc
import com.omik.myapplication.ui.theme.KintanaGrisTexte
import com.omik.myapplication.ui.theme.KintanaNoirBordure
import com.omik.myapplication.ui.theme.KintanaNoirSurface
import com.omik.myapplication.ui.theme.KintanaNoirSurfaceElevee
import com.omik.myapplication.ui.theme.KintanaOr

@Composable
fun KintanaProfileAvatar(
    photoUri: String?,
    modifier: Modifier = Modifier,
    sizeDp: androidx.compose.ui.unit.Dp = 48.dp
) {
    Box(
        modifier = modifier
            .size(sizeDp)
            .clip(CircleShape)
            .background(KintanaNoirSurfaceElevee)
            .border(1.5.dp, KintanaOr, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Default.Person, contentDescription = null, tint = KintanaOr, modifier = Modifier.size(sizeDp * 0.55f))
        if (!photoUri.isNullOrBlank()) {
            AsyncImage(
                model = photoUri,
                contentDescription = LocalKintanaStrings.current.profilePhoto,
                modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
        }
    }
}

@Composable
fun KintanaProfileDrawerContent(
    displayName: String,
    photoUri: String?,
    accountEmail: String?,
    appVersion: String,
    onEditProfile: () -> Unit,
    onAccount: () -> Unit,
    onSettings: () -> Unit,
    onNotifications: () -> Unit,
    onLanguage: () -> Unit,
    onHelp: () -> Unit,
    onPrivacy: () -> Unit,
    onAbout: () -> Unit,
    onOnboarding: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalKintanaStrings.current
    Column(
        modifier = modifier
            .fillMaxHeight()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // En-tête compact
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("KINTANA", color = KintanaOr, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                Text(strings.slogan, color = KintanaGrisTexte, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            KintanaProfileAvatar(photoUri = photoUri, sizeDp = 36.dp)
        }

        // Carte de profil local
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(KintanaNoirSurfaceElevee)
                .border(1.dp, KintanaNoirBordure, RoundedCornerShape(16.dp))
                .clickable(onClick = onEditProfile)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            KintanaProfileAvatar(photoUri = photoUri, sizeDp = 44.dp)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    displayName.ifBlank { strings.defaultProfileName },
                    color = KintanaBlanc,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    strings.localProfileSubtitle,
                    color = KintanaGrisTexte,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(Icons.Default.ChevronRight, contentDescription = strings.editProfile, tint = KintanaGrisTexte)
        }

        // Accès direct en haut du tiroir (pensé pour les petits écrans 480x854)
        DrawerSectionHeader(strings.drawerSectionQuickAccess)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DrawerQuickAction(
                icon = Icons.Default.Settings,
                label = strings.settingsTitle,
                onClick = onSettings,
                modifier = Modifier.weight(1f)
            )
            DrawerQuickAction(
                icon = Icons.Default.Language,
                label = strings.languageTitle,
                onClick = onLanguage,
                modifier = Modifier.weight(1f)
            )
            DrawerQuickAction(
                icon = Icons.Default.Notifications,
                label = strings.notificationsTitle,
                onClick = onNotifications,
                modifier = Modifier.weight(1f)
            )
        }

        // Thématique 1 : Compte & démarrage
        DrawerSectionHeader(strings.drawerSectionAccount)
        DrawerGroupCard {
            ProfileMenuRow(
                icon = Icons.Default.Cloud,
                title = strings.kintanaAccountTitle,
                subtitle = accountEmail ?: strings.cloudConfigureSubtitle,
                accentBadge = if (accountEmail != null) "●" else null,
                onClick = onAccount
            )
            ProfileMenuRow(
                icon = Icons.Default.AutoAwesome,
                title = strings.onboardingTitle,
                subtitle = strings.onboardingSubtitle,
                onClick = onOnboarding,
                showDivider = false
            )
        }

        // Thématique 2 : Préférences
        DrawerSectionHeader(strings.drawerSectionPreferences)
        DrawerGroupCard {
            ProfileMenuRow(
                icon = Icons.Default.Settings,
                title = strings.settingsTitle,
                subtitle = strings.settingsSubtitle,
                onClick = onSettings
            )
            ProfileMenuRow(
                icon = Icons.Default.Notifications,
                title = strings.notificationsTitle,
                subtitle = strings.notificationsSubtitle,
                onClick = onNotifications
            )
            ProfileMenuRow(
                icon = Icons.Default.Language,
                title = strings.languageTitle,
                subtitle = strings.languageSubtitle,
                onClick = onLanguage,
                showDivider = false
            )
        }

        // Thématique 3 : Aide & informations
        DrawerSectionHeader(strings.drawerSectionHelpInfo)
        DrawerGroupCard {
            ProfileMenuRow(
                icon = Icons.AutoMirrored.Filled.Help,
                title = strings.helpTitle,
                subtitle = strings.helpSubtitle,
                onClick = onHelp
            )
            ProfileMenuRow(
                icon = Icons.Default.Shield,
                title = strings.privacyTitle,
                subtitle = strings.privacySubtitle,
                onClick = onPrivacy
            )
            ProfileMenuRow(
                icon = Icons.Default.Info,
                title = strings.aboutTitle,
                subtitle = "${strings.versionPrefix} $appVersion",
                onClick = onAbout,
                showDivider = false
            )
        }

        // Pied de tiroir compact
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(KintanaNoirSurfaceElevee)
                .border(1.dp, KintanaNoirBordure, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Info, contentDescription = null, tint = KintanaOr, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("KINTANA", color = KintanaOr, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text(strings.libraryStaysLocal, color = KintanaGrisTexte, fontSize = 10.sp)
            }
            Text(appVersion, color = KintanaGrisTexte, fontSize = 10.sp)
        }
    }
}

@Composable
private fun DrawerSectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        color = KintanaOr,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(start = 4.dp, top = 2.dp)
    )
}

@Composable
private fun DrawerQuickAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(KintanaNoirSurfaceElevee)
            .border(1.dp, KintanaNoirBordure, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = KintanaOr, modifier = Modifier.size(20.dp))
        Text(
            text = label,
            color = KintanaBlanc,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun DrawerGroupCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(KintanaNoirSurface)
            .border(1.dp, KintanaNoirBordure, RoundedCornerShape(16.dp))
    ) {
        content()
    }
}

@Composable
private fun ProfileMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    accentBadge: String? = null,
    showDivider: Boolean = true
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = KintanaOr, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        color = KintanaBlanc,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (accentBadge != null) {
                        Spacer(Modifier.width(6.dp))
                        Text(accentBadge, color = KintanaOr, fontSize = 10.sp)
                    }
                }
                Text(subtitle, color = KintanaGrisTexte, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = KintanaGrisTexte, modifier = Modifier.size(20.dp))
        }
        if (showDivider) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .height(0.8.dp)
                    .background(KintanaNoirBordure)
            )
        }
    }
}
