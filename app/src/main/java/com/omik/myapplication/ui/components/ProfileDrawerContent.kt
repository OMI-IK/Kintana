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
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Help
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Logout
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.omik.myapplication.ui.i18n.LocalKintanaStrings
import com.omik.myapplication.ui.theme.KintanaBlanc
import com.omik.myapplication.ui.theme.KintanaGrisTexte
import com.omik.myapplication.ui.theme.KintanaNoirBordure
import com.omik.myapplication.ui.theme.KintanaNoirFond
import com.omik.myapplication.ui.theme.KintanaNoirSurface
import com.omik.myapplication.ui.theme.KintanaNoirSurfaceElevee
import com.omik.myapplication.ui.theme.KintanaOr
import com.omik.myapplication.ui.theme.KintanaRougeSuppression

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
    driveEmail: String?,
    accountEmail: String?,
    backupInProgress: Boolean,
    appVersion: String,
    onEditProfile: () -> Unit,
    onAccount: () -> Unit,
    onDriveBackup: () -> Unit,
    onSettings: () -> Unit,
    onNotifications: () -> Unit,
    onLanguage: () -> Unit,
    onHelp: () -> Unit,
    onPrivacy: () -> Unit,
    onAbout: () -> Unit,
    onDisconnectDrive: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalKintanaStrings.current
    Column(
        modifier = modifier
            .fillMaxHeight()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("KINTANA", color = KintanaOr, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Spacer(Modifier.height(3.dp))
                Text(strings.slogan, color = KintanaGrisTexte, fontSize = 12.sp)
            }
            KintanaProfileAvatar(photoUri = photoUri, sizeDp = 42.dp)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(KintanaNoirSurfaceElevee)
                .border(1.dp, KintanaNoirBordure, RoundedCornerShape(20.dp))
                .clickable(onClick = onEditProfile)
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            KintanaProfileAvatar(photoUri = photoUri, sizeDp = 56.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(displayName.ifBlank { strings.defaultProfileName }, color = KintanaBlanc, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(strings.localProfileSubtitle, color = KintanaGrisTexte, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = strings.editProfile, tint = KintanaGrisTexte)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(KintanaNoirSurface)
                .border(1.dp, KintanaNoirBordure, RoundedCornerShape(20.dp))
        ) {
            ProfileMenuRow(
                icon = Icons.Default.Cloud,
                title = strings.driveAccountTitle,
                subtitle = when {
                    backupInProgress -> strings.driveBackupInProgress
                    driveEmail != null -> strings.driveConnectedSubtitle
                    else -> strings.driveConfigureSubtitle
                },
                onClick = onDriveBackup
            )
            ProfileMenuRow(Icons.Default.Person, strings.kintanaAccountTitle, accountEmail ?: strings.kintanaAccountSubtitle, onAccount)
            ProfileMenuRow(Icons.Default.Settings, strings.settingsTitle, strings.settingsSubtitle, onSettings)
            ProfileMenuRow(Icons.Default.Notifications, strings.notificationsTitle, strings.notificationsSubtitle, onNotifications)
            ProfileMenuRow(Icons.Default.Language, strings.languageTitle, strings.languageSubtitle, onLanguage)
            ProfileMenuRow(Icons.Default.Help, strings.helpTitle, strings.helpSubtitle, onHelp)
            ProfileMenuRow(Icons.Default.Shield, strings.privacyTitle, strings.privacySubtitle, onPrivacy)
            ProfileMenuRow(Icons.Default.Info, strings.aboutTitle, "${strings.versionPrefix} $appVersion", onAbout, showDivider = false)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, KintanaRougeSuppression.copy(alpha = 0.75f), RoundedCornerShape(16.dp))
                .clickable(onClick = onDisconnectDrive)
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Logout, contentDescription = null, tint = KintanaRougeSuppression)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(strings.disconnectDriveTitle, color = KintanaRougeSuppression, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(if (driveEmail == null) strings.disconnectDriveNone else strings.disconnectDriveAction, color = KintanaGrisTexte, fontSize = 11.sp)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = KintanaGrisTexte)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(KintanaNoirSurfaceElevee)
                .border(1.dp, KintanaNoirBordure, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Info, contentDescription = null, tint = KintanaOr, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("KINTANA", color = KintanaOr, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(strings.libraryStaysLocal, color = KintanaGrisTexte, fontSize = 11.sp)
            }
            Text(appVersion, color = KintanaGrisTexte, fontSize = 11.sp)
        }
    }
}

@Composable
private fun ProfileMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    showDivider: Boolean = true
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 13.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = KintanaOr, modifier = Modifier.size(25.dp))
            Spacer(Modifier.width(13.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = KintanaBlanc, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                Spacer(Modifier.height(2.dp))
                Text(subtitle, color = KintanaGrisTexte, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = KintanaGrisTexte)
        }
        if (showDivider) Box(Modifier.fillMaxWidth().padding(start = 50.dp).height(0.5.dp).background(KintanaNoirBordure.copy(alpha = 0.7f)))
    }
}
