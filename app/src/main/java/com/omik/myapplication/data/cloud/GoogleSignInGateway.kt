package com.omik.myapplication.data.cloud

import android.accounts.Account
import android.app.Activity
import android.content.MutableContextWrapper
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import kotlinx.coroutines.CancellationException

/** Authentication identity only. OAuth tokens are deliberately not part of this model. */
data class GoogleUser(
    val email: String,
    val displayName: String?
) {
    internal fun asAndroidAccount(): Account = Account(email, GOOGLE_ACCOUNT_TYPE)

    private companion object {
        const val GOOGLE_ACCOUNT_TYPE = "com.google"
    }
}

sealed interface GoogleSignInOutcome {
    data class SignedIn(val user: GoogleUser) : GoogleSignInOutcome
    data object Cancelled : GoogleSignInOutcome
    data class Failed(val message: String) : GoogleSignInOutcome
}

/**
 * Starts Google authentication through Android Credential Manager.
 * Call [signIn] from a user action; this class does not request Drive access.
 */
class GoogleSignInGateway(context: android.content.Context) {
    private val credentialManager = CredentialManager.create(context.applicationContext)

    suspend fun signIn(activity: Activity): GoogleSignInOutcome {
        // Credential Manager recommends an activity-based mutable wrapper for the system UI.
        val activityContext = MutableContextWrapper(activity)
        return try {
            val response = try {
                credentialManager.getCredential(
                    context = activityContext,
                    request = buildRequest(filterAuthorizedAccounts = true)
                )
            } catch (_: NoCredentialException) {
                credentialManager.getCredential(
                    context = activityContext,
                    request = buildRequest(filterAuthorizedAccounts = false)
                )
            }

            val credential = response.credential as? CustomCredential
                ?: return GoogleSignInOutcome.Failed("Google n’a pas renvoyé un compte compatible.")
            if (credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                return GoogleSignInOutcome.Failed("Google n’a pas renvoyé un compte compatible.")
            }

            val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val email = googleCredential.email?.trim().orEmpty()
            if (email.isEmpty()) {
                GoogleSignInOutcome.Failed("L’adresse du compte Google est indisponible.")
            } else {
                // The ID token is intentionally neither returned nor stored or logged.
                GoogleSignInOutcome.SignedIn(
                    GoogleUser(email = email, displayName = googleCredential.displayName)
                )
            }
        } catch (_: GetCredentialCancellationException) {
            GoogleSignInOutcome.Cancelled
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: GoogleIdTokenParsingException) {
            GoogleSignInOutcome.Failed("La réponse de Google est illisible. Réessayez la connexion.")
        } catch (_: GetCredentialException) {
            GoogleSignInOutcome.Failed("Connexion Google impossible. Vérifiez votre compte et réessayez.")
        } catch (_: Exception) {
            GoogleSignInOutcome.Failed("Connexion Google impossible pour le moment.")
        }
    }

    private fun buildRequest(filterAuthorizedAccounts: Boolean): GetCredentialRequest {
        val option = GetGoogleIdOption.Builder()
            .setServerClientId(GOOGLE_WEB_CLIENT_ID)
            .setFilterByAuthorizedAccounts(filterAuthorizedAccounts)
            .setAutoSelectEnabled(false)
            .build()
        return GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()
    }

    private companion object {
        // OAuth client IDs are public identifiers, not client secrets.
        const val GOOGLE_WEB_CLIENT_ID =
            "378254663730-sri9al6vgviitlr35k7fn32cco5u3rv3.apps.googleusercontent.com"
    }
}
