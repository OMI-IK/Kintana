package com.omik.myapplication.ui.components

import android.app.Activity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.omik.myapplication.ui.AccountUiState
import com.omik.myapplication.ui.AccountViewModel

@Composable
fun KintanaAccountDialog(
    state: AccountUiState,
    viewModel: AccountViewModel,
    activity: Activity?,
    onDismiss: () -> Unit
) {
    var registering by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    // Deliberately not rememberSaveable: passwords never enter a saved instance bundle.
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    LaunchedEffect(state.account?.uid) {
        password = ""
        confirmation = ""
    }
    val enabled = state.configured && !state.busy
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Compte KINTANA") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Facultatif : votre musique reste lisible sans compte et sans réseau.")
                if (state.busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                if (!state.configured) {
                    Text("Firebase n’est pas configuré pour cette build. La lecture locale n’est pas affectée.")
                }
                val account = state.account
                if (account != null) {
                    account.displayName?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
                    Text(account.email ?: "Compte connecté")
                    Text(if (account.emailVerified) "Adresse e-mail vérifiée" else "Adresse e-mail non vérifiée")
                    if (!account.emailVerified) {
                        OutlinedButton(onClick = viewModel::sendVerification, enabled = enabled) {
                            Text("Renvoyer l’e-mail de vérification")
                        }
                    }
                    TextButton(onClick = viewModel::refreshAccount, enabled = enabled) { Text("Actualiser le compte") }
                    OutlinedButton(onClick = viewModel::signOut, enabled = enabled) { Text("Déconnecter le compte KINTANA") }
                } else {
                    OutlinedButton(
                        onClick = { activity?.let(viewModel::signInGoogle) },
                        enabled = enabled && state.googleConfigured && activity != null,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Continuer avec Google") }
                    if (state.configured && !state.googleConfigured) Text("Google n’est pas configuré pour cette build.")
                    Text(if (registering) "Créer un compte par e-mail" else "Se connecter par e-mail", style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = email, onValueChange = { email = it },
                        label = { Text("Adresse e-mail") }, singleLine = true,
                        enabled = enabled, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password, onValueChange = { password = it },
                        label = { Text("Mot de passe") }, singleLine = true,
                        enabled = enabled, visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (registering) {
                        OutlinedTextField(
                            value = confirmation, onValueChange = { confirmation = it },
                            label = { Text("Confirmer le mot de passe") }, singleLine = true,
                            enabled = enabled, visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Button(
                        onClick = {
                            if (registering) viewModel.registerEmail(email, password, confirmation)
                            else viewModel.signInEmail(email, password)
                        },
                        enabled = enabled, modifier = Modifier.fillMaxWidth()
                    ) { Text(if (registering) "Créer le compte" else "Se connecter") }
                    TextButton(onClick = {
                        registering = !registering
                        password = ""
                        confirmation = ""
                        viewModel.clearMessage()
                    }, enabled = !state.busy) {
                        Text(if (registering) "J’ai déjà un compte" else "Créer un compte par e-mail")
                    }
                    if (!registering) TextButton(onClick = { viewModel.resetPassword(email) }, enabled = enabled) {
                        Text("Mot de passe oublié")
                    }
                }
                state.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                Text(
                    "Le compte KINTANA sert à la connexion (e-mail ou Google) et, si vous activez la synchronisation dans Réglages, à sauvegarder vos notes, écoutes, playlists, paroles, métadonnées corrigées et préférences dans Firestore. Les fichiers audio, chemins et clés API ne sont jamais envoyés.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(if (state.account == null) "Continuer sans compte" else "Fermer") } }
    )
}
