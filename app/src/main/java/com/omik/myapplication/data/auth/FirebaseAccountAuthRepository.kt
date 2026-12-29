package com.omik.myapplication.data.auth

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.omik.myapplication.R
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseOptions
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Firebase owns token persistence. No passwords, ID tokens or exceptions are logged/stored here. */
class FirebaseAccountAuthRepository(context: Context) : AccountAuthRepository {
    private val appContext = context.applicationContext
    private val auth: FirebaseAuth? = runCatching {
        val app = FirebaseApp.getApps(appContext).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
            ?: FirebaseOptions.fromResource(appContext)?.let { FirebaseApp.initializeApp(appContext, it) }
        app?.let(FirebaseAuth::getInstance)
    }.getOrNull()
    // Référence directe (pas getIdentifier) : sinon le resource shrinker de la
    // release supprime default_web_client_id, référencé uniquement par son nom.
    private val webClientId = runCatching { appContext.getString(R.string.default_web_client_id) }
        .getOrDefault(resourceString("default_web_client_id"))
    private val credentialManager by lazy { CredentialManager.create(appContext) }
    override val configured: Boolean = auth != null
    override val googleConfigured: Boolean = configured && webClientId.isNotBlank()
    private val mutableSession = MutableStateFlow(auth?.currentUser?.toAccount())
    override val session: StateFlow<KintanaAccount?> = mutableSession.asStateFlow()
    private val listener = FirebaseAuth.AuthStateListener { mutableSession.value = it.currentUser?.toAccount() }

    init {
        // currentUser is cached locally. Never reload or wait for network at app launch.
        auth?.addAuthStateListener(listener)
    }

    override suspend fun signInEmail(email: String, password: String): AuthOutcome = guarded {
        requireAuth().signInWithEmailAndPassword(email, password).awaitAuth()
        AuthOutcome.Success("Connexion réussie. La lecture locale reste indépendante du compte.")
    }

    override suspend fun registerEmail(email: String, password: String): AuthOutcome = guarded {
        val user = requireAuth().createUserWithEmailAndPassword(email, password).awaitAuth().user
            ?: return@guarded AuthOutcome.Failure("Compte créé mais utilisateur introuvable. Reconnectez-vous pour renvoyer l’e-mail de vérification.")
        // L'envoi est explicite et son erreur est remontée à l'utilisateur (jamais avalée).
        try {
            user.sendEmailVerification().awaitAuth()
            AuthOutcome.Success("Compte créé. Un e-mail de vérification vient d’être envoyé à $email : cliquez sur le lien, puis « Actualiser le compte » ici.")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: FirebaseAuthException) {
            AuthOutcome.Success(
                "Compte créé, mais l’e-mail de vérification n’a pas pu partir (${verificationErrorReason(error)}). " +
                    "Vérifiez l’adresse et les courriers indésirables, puis utilisez « Renvoyer l’e-mail de vérification »."
            )
        } catch (error: Exception) {
            AuthOutcome.Success(
                "Compte créé, mais l’envoi de vérification a échoué (${error.javaClass.simpleName}). " +
                    "Utilisez « Renvoyer l’e-mail de vérification » ci-dessous."
            )
        }
    }

    private fun verificationErrorReason(error: FirebaseAuthException): String = when (error.errorCode) {
        "ERROR_TOO_MANY_REQUESTS" -> "trop de tentatives récentes, patientez puis renvoyez"
        "ERROR_USER_DISABLED" -> "compte désactivé"
        "ERROR_OPERATION_NOT_ALLOWED" -> "envoi d’e-mails non autorisé côté Firebase"
        "ERROR_INVALID_EMAIL" -> "adresse e-mail invalide"
        else -> error.errorCode ?: "erreur Firebase"
    }

    override suspend fun signInGoogle(activity: Activity): AuthOutcome {
        if (!googleConfigured) return AuthOutcome.Failure("La connexion Google n’est pas configurée pour cette build.")
        return guarded {
            suspend fun credential(authorizedOnly: Boolean) = credentialManager.getCredential(
                context = activity,
                request = GetCredentialRequest.Builder().addCredentialOption(
                    GetGoogleIdOption.Builder()
                        .setServerClientId(webClientId)
                        .setFilterByAuthorizedAccounts(authorizedOnly)
                        .setAutoSelectEnabled(false)
                        .build()
                ).build()
            ).credential
            val result = try {
                credential(true)
            } catch (_: NoCredentialException) {
                credential(false)
            }
            if (result !is CustomCredential || result.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                return@guarded AuthOutcome.Failure("Le fournisseur Google n’a pas renvoyé un identifiant compatible.")
            }
            val idToken = GoogleIdTokenCredential.createFrom(result.data).idToken
            requireAuth().signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).awaitAuth()
            AuthOutcome.Success("Connexion Google réussie.")
        }
    }

    override suspend fun resetPassword(email: String): AuthOutcome = guarded {
        try {
            requireAuth().sendPasswordResetEmail(email).awaitAuth()
        } catch (error: FirebaseAuthException) {
            // Do not reveal whether an address has an account, even on older project settings.
            if (error.errorCode != "ERROR_USER_NOT_FOUND") throw error
        }
        AuthOutcome.Success("Si un compte éligible utilise cette adresse, un e-mail de réinitialisation sera envoyé.")
    }

    override suspend fun sendVerification(): AuthOutcome = guarded {
        val user = requireAuth().currentUser ?: return@guarded AuthOutcome.Failure("Connectez-vous d’abord.")
        // Recharge l'état avant l'envoi : si le lien a déjà été cliqué, on ne renvoie rien d'inutile.
        user.reload().awaitAuth()
        if (user.isEmailVerified) {
            mutableSession.value = user.toAccount()
            return@guarded AuthOutcome.Success("Adresse e-mail déjà vérifiée.")
        }
        user.sendEmailVerification().awaitAuth()
        AuthOutcome.Success("E-mail de vérification renvoyé. Après le clic sur le lien, utilisez « Actualiser le compte ».")
    }

    override suspend fun refreshAccount(): AuthOutcome = guarded {
        val user = requireAuth().currentUser
        // Après le clic sur le lien de vérification : recharge le profil ET force un jeton frais
        // (le claim email_verified est lu depuis ce jeton par le Worker Groq et les règles Firestore).
        user?.reload()?.awaitAuth()
        user?.getIdToken(true)?.awaitAuth()
        mutableSession.value = auth?.currentUser?.toAccount()
        AuthOutcome.Success(
            if (auth?.currentUser?.isEmailVerified == true) "État du compte actualisé : adresse e-mail vérifiée."
            else "État du compte actualisé : adresse e-mail pas encore vérifiée."
        )
    }

    override suspend fun signOut(): AuthOutcome = guarded {
        requireAuth().signOut() // Local and immediate, including offline; never touches music or Drive.
        mutableSession.value = null
        try {
            credentialManager.clearCredentialState(ClearCredentialStateRequest())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Provider cleanup cannot undo the completed Firebase logout.
        }
        AuthOutcome.Success("Compte KINTANA déconnecté. Musique, notes et préférences locales inchangées.")
    }

    override suspend fun getIdToken(forceRefresh: Boolean): String? {
        val user = auth?.currentUser ?: return null
        return try {
            user.getIdToken(forceRefresh).awaitAuth().token?.takeIf { it.isNotBlank() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    override fun close() {
        auth?.removeAuthStateListener(listener)
    }

    private fun requireAuth(): FirebaseAuth = checkNotNull(auth)

    private fun resourceString(name: String): String {
        val id = appContext.resources.getIdentifier(name, "string", appContext.packageName)
        return if (id == 0) "" else appContext.getString(id)
    }

    private suspend fun guarded(action: suspend () -> AuthOutcome): AuthOutcome {
        if (!configured) return AuthOutcome.Failure("Compte non configuré pour cette build. La lecture hors ligne reste disponible.")
        return try {
            action()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: GetCredentialCancellationException) {
            AuthOutcome.Cancelled
        } catch (_: NoCredentialException) {
            AuthOutcome.Failure("Aucun compte Google disponible. Ajoutez-en un sur cet appareil ou utilisez l’e-mail.")
        } catch (_: FirebaseNetworkException) {
            AuthOutcome.Failure("Connexion réseau indisponible. Réessayez plus tard; la lecture locale reste disponible.")
        } catch (_: FirebaseTooManyRequestsException) {
            AuthOutcome.Failure("Trop de tentatives. Patientez avant de réessayer.")
        } catch (error: FirebaseAuthException) {
            AuthOutcome.Failure(when (error.errorCode) {
                "ERROR_EMAIL_ALREADY_IN_USE", "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
                    "Opération non finalisée. Essayez de vous connecter avec une autre méthode ou de réinitialiser le mot de passe; aucun compte n’a été fusionné."
                "ERROR_WEAK_PASSWORD" -> "Mot de passe refusé. Choisissez un mot de passe plus robuste."
                "ERROR_OPERATION_NOT_ALLOWED" -> "Ce mode de connexion n’est pas activé dans le projet Firebase."
                "ERROR_USER_DISABLED" -> "Ce compte est désactivé."
                "ERROR_REQUIRES_RECENT_LOGIN" -> "Reconnectez-vous avant de recommencer cette opération."
                "ERROR_INVALID_CREDENTIAL", "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND", "ERROR_INVALID_EMAIL" ->
                    "Adresse ou mot de passe incorrect, ou méthode de connexion incompatible."
                else -> "Connexion impossible pour le moment. Réessayez ou utilisez une autre méthode."
            })
        } catch (_: Exception) {
            AuthOutcome.Failure("Opération impossible pour le moment. Réessayez; la lecture locale reste disponible.")
        }
    }
}

private fun FirebaseUser.toAccount() = KintanaAccount(uid, email, displayName, isEmailVerified)

private suspend fun <T> Task<T>.awaitAuth(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        if (!continuation.isActive) return@addOnCompleteListener
        if (task.isSuccessful) continuation.resume(task.result)
        else continuation.resumeWithException(task.exception ?: IllegalStateException("Authentication failed"))
    }
}
