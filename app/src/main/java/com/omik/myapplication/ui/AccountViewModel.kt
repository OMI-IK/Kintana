package com.omik.myapplication.ui

import android.app.Activity
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.omik.myapplication.data.auth.AccountAuthRepository
import com.omik.myapplication.data.auth.AuthFormValidation
import com.omik.myapplication.data.auth.AuthOutcome
import com.omik.myapplication.data.auth.FirebaseAccountAuthRepository
import com.omik.myapplication.data.auth.KintanaAccount
import com.omik.myapplication.data.recognition.GroqAuthBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AccountUiState(
    val configured: Boolean,
    val googleConfigured: Boolean,
    val account: KintanaAccount? = null,
    val busy: Boolean = false,
    val message: String? = null
)

class AccountViewModel(private val repository: AccountAuthRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(AccountUiState(
        configured = repository.configured,
        googleConfigured = repository.googleConfigured,
        account = repository.session.value
    ))
    val state = mutableState.asStateFlow()

    init {
        GroqAuthBridge.idTokenProvider = { repository.getIdToken(false) }
        viewModelScope.launch {
            repository.session.collect { account -> mutableState.update { it.copy(account = account) } }
        }
    }

    fun signInEmail(email: String, password: String) {
        if (reject(AuthFormValidation.credentialsError(email, password))) return
        perform { repository.signInEmail(AuthFormValidation.normalizedEmail(email), password) }
    }

    fun registerEmail(email: String, password: String, confirmation: String) {
        if (reject(AuthFormValidation.credentialsError(email, password, confirmation))) return
        perform { repository.registerEmail(AuthFormValidation.normalizedEmail(email), password) }
    }

    fun signInGoogle(activity: Activity) = perform { repository.signInGoogle(activity) }

    fun resetPassword(email: String) {
        if (reject(AuthFormValidation.emailError(email))) return
        perform { repository.resetPassword(AuthFormValidation.normalizedEmail(email)) }
    }

    fun sendVerification() = perform { repository.sendVerification() }
    fun refreshAccount() = perform { repository.refreshAccount() }
    fun signOut() = perform { repository.signOut() }
    fun clearMessage() { mutableState.update { it.copy(message = null) } }

    private fun reject(error: String?): Boolean {
        if (error == null) return false
        if (!mutableState.value.busy) mutableState.update { it.copy(message = error) }
        return true
    }

    private fun perform(action: suspend () -> AuthOutcome) {
        if (mutableState.value.busy) return
        if (!repository.configured) {
            mutableState.update { it.copy(message = "Compte non configuré. Vous pouvez continuer la lecture hors ligne.") }
            return
        }
        mutableState.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            try {
                val message = when (val result = action()) {
                    is AuthOutcome.Success -> result.message
                    is AuthOutcome.Failure -> result.message
                    AuthOutcome.Cancelled -> null
                }
                mutableState.update { it.copy(message = message) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.update { it.copy(message = "Opération impossible. La lecture locale reste disponible.") }
            } finally {
                mutableState.update { it.copy(busy = false) }
            }
        }
    }

    override fun onCleared() {
        GroqAuthBridge.idTokenProvider = null
        repository.close()
        super.onCleared()
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(AccountViewModel::class.java))
                return AccountViewModel(FirebaseAccountAuthRepository(context.applicationContext)) as T
            }
        }
    }
}
