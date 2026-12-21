package com.omik.myapplication.ui.update

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.omik.myapplication.BuildConfig
import com.omik.myapplication.data.update.UpdateCheckOutcome
import com.omik.myapplication.data.update.UpdateChecker
import com.omik.myapplication.data.update.UpdateInfo
import kotlinx.coroutines.launch
import java.io.File

/**
 * Boîte « Mise à jour disponible » : vérifie au lancement, télécharge l'APK
 * depuis GitHub Releases et ouvre l'installeur Android.
 *
 * @param updateRequest incrémenté pour forcer une vérification (notification, Réglages).
 * @param onResult reçoit le résultat explicite de la vérification (disponible, à jour, échec, ignorée).
 */
@Composable
fun UpdatePrompt(
    updateRequest: Int = 0,
    onResult: ((UpdateCheckOutcome) -> Unit)? = null,
) {
    val context = LocalContext.current
    val checker = remember { UpdateChecker(context) }
    val scope = rememberCoroutineScope()

    var info by remember { mutableStateOf<UpdateInfo?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(0) }
    var apk by remember { mutableStateOf<File?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(updateRequest) {
        // updateRequest > 0 : demande explicite (notification ou Réglages),
        // on force la vérification malgré la limite de 12 h.
        val outcome = checker.check(force = updateRequest > 0)
        onResult?.invoke(outcome)
        val latest = (outcome as? UpdateCheckOutcome.Available)?.info ?: return@LaunchedEffect
        if (updateRequest > 0 || checker.shouldPrompt(latest)) info = latest
    }

    val current = info ?: return

    /** @return vrai si l'installeur Android a réellement été ouvert. */
    fun install(): Boolean {
        val file = apk ?: return false
        if (checker.canInstall()) {
            context.startActivity(checker.installIntent(file))
            return true
        }
        checker.openInstallSettings()
        return false
    }

    AlertDialog(
        onDismissRequest = {
            if (!downloading) {
                checker.markPrompted(current)
                info = null
            }
        },
        title = { Text("Mise à jour disponible") },
        text = {
            Column {
                Text(
                    "KINTANA ${current.versionName} est disponible " +
                        "(version installée : ${BuildConfig.VERSION_NAME}).",
                )
                Spacer(Modifier.height(10.dp))
                when {
                    downloading -> {
                        LinearProgressIndicator(
                            progress = { progress / 100f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("Téléchargement… $progress %")
                    }
                    apk != null && !checker.canInstall() -> Text(
                        "Autorise KINTANA à installer des applications dans l'écran " +
                            "qui vient de s'ouvrir, puis reviens ici et appuie sur « Installer ».",
                    )
                    error != null -> Text(
                        error.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                    )
                    else -> Text(
                        "La nouvelle version sera téléchargée, puis l'installeur " +
                            "Android s'ouvrira.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            val label = when {
                downloading -> "Patienter"
                apk != null -> "Installer"
                else -> "Mettre à jour"
            }
            TextButton(
                enabled = !downloading,
                onClick = {
                    if (apk != null) {
                        if (install()) checker.markPrompted(current)
                        return@TextButton
                    }
                    downloading = true
                    error = null
                    scope.launch {
                        try {
                            apk = checker.download(current) { progress = it }
                            // Marqué comme vu seulement si l'installeur a pu s'ouvrir.
                            if (install()) checker.markPrompted(current)
                        } catch (e: Exception) {
                            error = "Échec du téléchargement : ${e.message ?: "réseau"}"
                        } finally {
                            downloading = false
                        }
                    }
                },
            ) { Text(label) }
        },
        dismissButton = {
            TextButton(
                enabled = !downloading,
                onClick = {
                    checker.markPrompted(current)
                    info = null
                },
            ) { Text("Plus tard") }
        },
    )
}
