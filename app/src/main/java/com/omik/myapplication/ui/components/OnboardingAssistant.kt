package com.omik.myapplication.ui.components

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.omik.myapplication.data.settings.PreferencesKintana
import com.omik.myapplication.ui.AccountUiState
import com.omik.myapplication.ui.AccountViewModel
import com.omik.myapplication.ui.MainViewModel

/**
 * Assistant affiché une seule fois après la mise à jour 1.4.20 (à tous les utilisateurs,
 * nouvelles installations comme existantes) : compte KINTANA, données envoyées à Firestore,
 * accords explicites. Accessible ensuite via Réglages ou le tiroir Profil.
 * Terminer/Passer marque la version vue — il ne réapparaîtra plus tout seul.
 */
@Composable
fun OnboardingAutoAssistant(
    viewModel: MainViewModel,
    accountState: AccountUiState,
    accountViewModel: AccountViewModel,
    activity: Activity?,
) {
    val seen by viewModel.onboardingSeenVersion.collectAsState()
    var affiche by remember { mutableStateOf(true) }
    if (affiche && seen < PreferencesKintana.ONBOARDING_VERSION) {
        OnboardingAssistantDialog(
            viewModel = viewModel,
            accountState = accountState,
            accountViewModel = accountViewModel,
            activity = activity,
            onDismiss = {
                affiche = false
                viewModel.setOnboardingSeenVersion(PreferencesKintana.ONBOARDING_VERSION)
            },
        )
    }
}

@Composable
fun OnboardingAssistantDialog(
    viewModel: MainViewModel,
    accountState: AccountUiState,
    accountViewModel: AccountViewModel,
    activity: Activity?,
    onDismiss: () -> Unit,
) {
    val cloudSync by viewModel.cloudSyncActif.collectAsState()
    val partage by viewModel.partageCommunauteActif.collectAsState()
    var afficherCompte by remember { mutableStateOf(false) }
    val compteConnecte = accountState.account != null

    if (afficherCompte) {
        KintanaAccountDialog(
            state = accountState,
            viewModel = accountViewModel,
            activity = activity,
            onDismiss = { afficherCompte = false },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bienvenue dans KINTANA") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "KINTANA fonctionne hors ligne, sans compte. Cette mise à jour ajoute un compte KINTANA (e-mail ou Google) et une sauvegarde facultative vers Firestore pour retrouver vos données sur vos autres appareils.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text("1. Compte KINTANA (facultatif)", style = MaterialTheme.typography.titleSmall)
                Text(
                    if (compteConnecte) "Connecté : ${accountState.account?.email ?: "compte Google"}"
                    else "Sans compte, tout reste uniquement sur cet appareil (mode local).",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(onClick = { afficherCompte = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (compteConnecte) "Gérer le compte KINTANA" else "Se connecter ou créer un compte")
                }
                Text("2. Données envoyées si vous activez la synchronisation", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Notes, écoutes, playlists, paroles, corrections de métadonnées, catégories et préférences. " +
                        "Jamais envoyés : fichiers audio/vidéo, chemins, clés API. SQLite reste le cache hors ligne de l’appareil.",
                    style = MaterialTheme.typography.bodySmall,
                )
                ConsentRow(
                    titre = "Synchroniser vers Firestore",
                    soustitre = if (compteConnecte) "Sauvegarde privée de vos données (compte famille)." else "Connectez d’abord le compte KINTANA.",
                    actif = cloudSync,
                    enabled = compteConnecte,
                    onChange = viewModel::setCloudSyncActif,
                )
                Text("3. Recommandations entre utilisateurs", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Si vous acceptez, seules vos notes et les titres/artistes sont visibles par les autres comptes famille, " +
                        "pour calculer sur l’appareil des morceaux aimés par des proches. Ni votre e-mail, ni vos paroles ne sont partagés.",
                    style = MaterialTheme.typography.bodySmall,
                )
                ConsentRow(
                    titre = "Partager notes et titres",
                    soustitre = "Recommandations « Aimé par la famille » sur la page d’accueil.",
                    actif = partage,
                    enabled = compteConnecte && cloudSync,
                    onChange = viewModel::setPartageCommunauteActif,
                )
                accountState.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Terminer") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Passer — continuer en local") }
        },
    )
}

@Composable
private fun ConsentRow(
    titre: String,
    soustitre: String,
    actif: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(titre, style = MaterialTheme.typography.bodyMedium)
            Text(soustitre, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(4.dp))
        Switch(checked = actif, onCheckedChange = onChange, enabled = enabled)
    }
}
