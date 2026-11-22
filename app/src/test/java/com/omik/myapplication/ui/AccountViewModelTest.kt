package com.omik.myapplication.ui

import android.app.Activity
import androidx.lifecycle.ViewModelStore
import com.omik.myapplication.data.auth.AccountAuthRepository
import com.omik.myapplication.data.auth.AuthFormValidation
import com.omik.myapplication.data.auth.AuthOutcome
import com.omik.myapplication.data.auth.KintanaAccount
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountViewModelTest {
    private val store = ViewModelStore()

    @Before fun setUp() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun tearDown() { store.clear(); Dispatchers.resetMain() }
    private fun model(repo: FakeAuth) = AccountViewModel(repo).also { store.put("account", it) }

    @Test fun emailIsTrimmedButPasswordIsNeverTrimmed() = runTest {
        val repo = FakeAuth()
        val model = model(repo)
        model.signInEmail("  user@example.org  ", " pass word ")
        advanceUntilIdle()
        assertEquals("user@example.org", repo.lastEmail)
        assertEquals(" pass word ", repo.lastPassword)
        assertFalse(model.state.value.busy)
    }

    @Test fun invalidEmailNeverCallsFirebase() = runTest {
        val repo = FakeAuth()
        val model = model(repo)
        model.signInEmail("invalid", "password")
        advanceUntilIdle()
        assertEquals(0, repo.signInCalls)
        assertNotNull(model.state.value.message)
    }

    @Test fun registrationRequiresMatchingPasswordAndMinimumLength() = runTest {
        val repo = FakeAuth()
        val model = model(repo)
        model.registerEmail("user@example.org", "12345", "12345")
        model.registerEmail("user@example.org", "123456", "654321")
        advanceUntilIdle()
        assertEquals(0, repo.registrationCalls)
        model.registerEmail(" user@example.org ", "123456", "123456")
        advanceUntilIdle()
        assertEquals(1, repo.registrationCalls)
        assertEquals("user@example.org", repo.lastEmail)
    }

    @Test fun duplicateSubmissionIsIgnoredWhileRequestIsInFlight() = runTest {
        val repo = FakeAuth().apply { gate = CompletableDeferred() }
        val model = model(repo)
        model.signInEmail("user@example.org", "password")
        model.signInEmail("other@example.org", "another")
        advanceUntilIdle()
        assertEquals(1, repo.signInCalls)
        assertTrue(model.state.value.busy)
        repo.gate!!.complete(AuthOutcome.Success())
        advanceUntilIdle()
        assertFalse(model.state.value.busy)
    }

    @Test fun missingConfigurationIsNonBlockingAndMakesNoRequest() = runTest {
        val repo = FakeAuth(configured = false)
        val model = model(repo)
        model.signInEmail("user@example.org", "password")
        advanceUntilIdle()
        assertFalse(model.state.value.busy)
        assertNull(model.state.value.account)
        assertEquals(0, repo.signInCalls)
        assertTrue(model.state.value.message!!.contains("hors ligne"))
    }

    @Test fun cachedSessionAppearsWithoutAnAuthenticationRequest() = runTest {
        val account = KintanaAccount("uid", "user@example.org", "Local cache", false)
        val repo = FakeAuth().apply { session.value = account }
        val model = model(repo)
        advanceUntilIdle()
        assertEquals(account, model.state.value.account)
        assertEquals(0, repo.signInCalls)
    }

    @Test fun signOutClearsOnlyTheAuthSession() = runTest {
        val repo = FakeAuth().apply { session.value = KintanaAccount("uid", "user@example.org", null, true) }
        val model = model(repo)
        model.signOut()
        advanceUntilIdle()
        assertEquals(1, repo.signOutCalls)
        assertNull(model.state.value.account)
    }

    @Test fun failureAndCancellationReleaseBusyState() = runTest {
        val repo = FakeAuth().apply { outcome = AuthOutcome.Failure("Réseau indisponible") }
        val model = model(repo)
        model.signInEmail("user@example.org", "password")
        advanceUntilIdle()
        assertFalse(model.state.value.busy)
        assertEquals("Réseau indisponible", model.state.value.message)
        repo.outcome = AuthOutcome.Cancelled
        model.signInEmail("user@example.org", "password")
        advanceUntilIdle()
        assertFalse(model.state.value.busy)
        assertNull(model.state.value.message)
    }

    @Test fun resetPasswordValidatesAndNormalizesEmail() = runTest {
        val repo = FakeAuth()
        val model = model(repo)
        model.resetPassword("not-an-email")
        advanceUntilIdle()
        assertEquals(0, repo.resetCalls)
        model.resetPassword(" user@example.org ")
        advanceUntilIdle()
        assertEquals(1, repo.resetCalls)
        assertEquals("user@example.org", repo.lastEmail)
    }

    @Test fun clearingViewModelRemovesAuthListener() = runTest {
        val repo = FakeAuth()
        model(repo)
        store.clear()
        assertTrue(repo.closed)
    }

    @Test fun validationRejectsBlankAndWhitespaceInsideEmail() {
        assertNotNull(AuthFormValidation.emailError(" "))
        assertNotNull(AuthFormValidation.emailError("user @example.org"))
        assertNotNull(AuthFormValidation.credentialsError("user@example.org", ""))
        assertNull(AuthFormValidation.credentialsError("user@example.org", " pass ", " pass "))
    }
}

private class FakeAuth(override val configured: Boolean = true) : AccountAuthRepository {
    override val googleConfigured = configured
    override val session = MutableStateFlow<KintanaAccount?>(null)
    var signInCalls = 0
    var registrationCalls = 0
    var resetCalls = 0
    var signOutCalls = 0
    var lastEmail: String? = null
    var lastPassword: String? = null
    var gate: CompletableDeferred<AuthOutcome>? = null
    var outcome: AuthOutcome = AuthOutcome.Success()
    var closed = false
    override suspend fun signInEmail(email: String, password: String): AuthOutcome {
        signInCalls++; lastEmail = email; lastPassword = password
        return gate?.await() ?: outcome
    }
    override suspend fun registerEmail(email: String, password: String): AuthOutcome {
        registrationCalls++; lastEmail = email; lastPassword = password; return outcome
    }
    override suspend fun signInGoogle(activity: Activity) = outcome
    override suspend fun resetPassword(email: String): AuthOutcome { resetCalls++; lastEmail = email; return outcome }
    override suspend fun sendVerification() = outcome
    override suspend fun refreshAccount() = outcome
    override suspend fun signOut(): AuthOutcome { signOutCalls++; session.value = null; return outcome }
    override fun close() { closed = true }
}
