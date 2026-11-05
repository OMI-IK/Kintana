package com.omik.myapplication.data.cloud

import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.gms.auth.api.identity.AuthorizationClient
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface DriveAuthorizationOutcome {
    /** The app now has a short-lived in-memory grant for this account. */
    data object Authorized : DriveAuthorizationOutcome

    /** Launch this request with the launcher returned by [DriveAuthorizationManager.registerResolutionLauncher]. */
    data class ResolutionRequired(val request: IntentSenderRequest) : DriveAuthorizationOutcome

    data object Cancelled : DriveAuthorizationOutcome
    data class Failed(val message: String) : DriveAuthorizationOutcome
}

/**
 * Requests the narrow Drive appData scope only when [requestDriveAccess] is called.
 * Access tokens remain private, in memory, and are supplied only to the REST repository.
 */
class DriveAuthorizationManager(context: Context) {
    private val authorizationClient: AuthorizationClient =
        Identity.getAuthorizationClient(context.applicationContext)
    private val stateLock = Any()

    @Volatile
    private var pendingAccount: GoogleUser? = null

    @Volatile
    private var activeGrant: AccessGrant? = null

    /**
     * Invoke only in response to the user's explicit Drive backup/restore action.
     * A [DriveAuthorizationOutcome.ResolutionRequired] must be launched by the UI.
     */
    suspend fun requestDriveAccess(user: GoogleUser): DriveAuthorizationOutcome {
        return try {
            val request = AuthorizationRequest.builder()
                .setAccount(user.asAndroidAccount())
                .setRequestedScopes(listOf(Scope(DRIVE_APPDATA_SCOPE)))
                .build()
            val result = authorizationClient.authorize(request).await()
            consumeAuthorizationResult(result, user)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            DriveAuthorizationOutcome.Failed(
                "Impossible de demander l’accès à Google Drive. Réessayez lorsque vous êtes connecté."
            )
        }
    }

    /**
     * Register during Activity initialization (before STARTED), then call
     * `launcher.launch(outcome.request)` when requestDriveAccess returns ResolutionRequired.
     */
    fun registerResolutionLauncher(
        activity: ComponentActivity,
        onResult: (DriveAuthorizationOutcome) -> Unit
    ): ActivityResultLauncher<IntentSenderRequest> =
        activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            onResult(completeResolution(result))
        }

    /** Processes the ActivityResult emitted by StartIntentSenderForResult. */
    fun completeResolution(result: ActivityResult): DriveAuthorizationOutcome {
        val account = synchronized(stateLock) {
            val previous = pendingAccount
            pendingAccount = null
            previous
        } ?: return DriveAuthorizationOutcome.Failed(
            "La demande d’autorisation a expiré. Relancez l’action Drive."
        )

        if (result.resultCode != android.app.Activity.RESULT_OK) {
            return DriveAuthorizationOutcome.Cancelled
        }
        val intent: Intent = result.data ?: return DriveAuthorizationOutcome.Failed(
            "Google n’a pas renvoyé le résultat d’autorisation. Réessayez."
        )

        return try {
            consumeAuthorizationResult(
                authorizationClient.getAuthorizationResultFromIntent(intent),
                account
            )
        } catch (_: Exception) {
            DriveAuthorizationOutcome.Failed(
                "L’autorisation Google Drive n’a pas abouti. Vous pouvez réessayer."
            )
        }
    }

    internal suspend fun <T> withAccessToken(
        user: GoogleUser,
        operation: suspend (String) -> T
    ): T {
        val grant = activeGrant?.takeIf { it.accountEmail == user.email }
            ?: throw DriveAuthorizationRequiredException()
        return operation(grant.token)
    }

    internal fun clearGrantAfterUnauthorizedResponse(user: GoogleUser) {
        synchronized(stateLock) {
            if (activeGrant?.accountEmail == user.email) activeGrant = null
        }
    }

    private fun consumeAuthorizationResult(
        result: AuthorizationResult,
        user: GoogleUser
    ): DriveAuthorizationOutcome {
        if (result.hasResolution()) {
            val pendingIntent = result.pendingIntent
                ?: return DriveAuthorizationOutcome.Failed(
                    "Google n’a pas fourni l’écran de consentement. Réessayez."
                )
            synchronized(stateLock) {
                pendingAccount = user
                activeGrant = null
            }
            return DriveAuthorizationOutcome.ResolutionRequired(
                IntentSenderRequest.Builder(pendingIntent).build()
            )
        }

        val token = result.accessToken
        if (token.isNullOrBlank() || DRIVE_APPDATA_SCOPE !in result.grantedScopes) {
            synchronized(stateLock) { activeGrant = null }
            return DriveAuthorizationOutcome.Failed(
                "L’accès limité aux sauvegardes Drive n’a pas été accordé."
            )
        }
        synchronized(stateLock) {
            pendingAccount = null
            activeGrant = AccessGrant(accountEmail = user.email, token = token)
        }
        return DriveAuthorizationOutcome.Authorized
    }

    private data class AccessGrant(val accountEmail: String, val token: String)

    private companion object {
        const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    }
}

class DriveAuthorizationRequiredException : Exception(
    "Connectez le compte Google et autorisez l’accès aux sauvegardes Drive avant de continuer."
)

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { value ->
        if (continuation.isActive) continuation.resume(value)
    }
    addOnFailureListener { error ->
        if (continuation.isActive) continuation.resumeWithException(error)
    }
    addOnCanceledListener {
        if (continuation.isActive) continuation.cancel()
    }
}
