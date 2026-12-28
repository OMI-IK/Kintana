package com.omik.myapplication.data.auth

import android.app.Activity
import kotlinx.coroutines.flow.StateFlow

/** Public identity only. Passwords and tokens must never enter UI state or local music data. */
data class KintanaAccount(
    val uid: String,
    val email: String?,
    val displayName: String?,
    val emailVerified: Boolean
)

sealed interface AuthOutcome {
    data class Success(val message: String? = null) : AuthOutcome
    data class Failure(val message: String) : AuthOutcome
    data object Cancelled : AuthOutcome
}

/** No dependency on playback, Room, notes/preferences backup, or acoustic identification. */
interface AccountAuthRepository {
    val configured: Boolean
    val googleConfigured: Boolean
    val session: StateFlow<KintanaAccount?>
    suspend fun signInEmail(email: String, password: String): AuthOutcome
    suspend fun registerEmail(email: String, password: String): AuthOutcome
    suspend fun signInGoogle(activity: Activity): AuthOutcome
    suspend fun resetPassword(email: String): AuthOutcome
    suspend fun sendVerification(): AuthOutcome
    suspend fun refreshAccount(): AuthOutcome
    suspend fun signOut(): AuthOutcome
    /** Returns a short-lived Firebase ID token for authorized KINTANA proxies, never logged or stored. */
    suspend fun getIdToken(forceRefresh: Boolean = false): String? = null
    fun close()
}
