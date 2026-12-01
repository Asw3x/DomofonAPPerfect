package com.example.domonapperfect.ui.auth

import com.example.domonapperfect.data.repository.AuthRepository
import com.example.domonapperfect.data.repository.FakeDomonapApi
import com.example.domonapperfect.data.security.TokenStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun onPhoneChanged_enforcesPlus7PrefixAnd10Digits() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val viewModel = AuthViewModel(createAuthRepository())

        viewModel.onPhoneChanged("89991234567")
        assertEquals("+7", viewModel.uiState.value.phone)

        viewModel.onPhoneChanged("+79991234567890")
        assertEquals("+79991234567", viewModel.uiState.value.phone)
    }

    @Test
    fun requestCode_rejectsShortPhoneNumber() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = AuthViewModel(createAuthRepository())
        viewModel.onPhoneChanged("+7999")
        viewModel.requestCode()

        assertFalse(viewModel.uiState.value.codeSent)
        assertNotNull(viewModel.uiState.value.error)
    }

    @Test
    fun requestCode_andLogin_succeedAndStoreTokens() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val tokenStore = InMemoryTokenStore()
        val authRepo = createAuthRepository(tokenStore)
        val viewModel = AuthViewModel(authRepo)

        viewModel.onPhoneChanged("+79991234567")
        viewModel.requestCode()
        assertTrue(viewModel.uiState.value.codeSent)

        viewModel.onCodeChanged("1234")
        viewModel.login()
        assertTrue(viewModel.uiState.value.isLoggedIn)
        assertEquals("tok", authRepo.token)
        assertEquals("ref", authRepo.refreshToken)
    }

    @Test
    fun resetCodeSent_clearsCodeAndAllowsEditingPhone() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val viewModel = AuthViewModel(createAuthRepository())

        viewModel.onPhoneChanged("+79991234567")
        viewModel.requestCode()
        viewModel.onCodeChanged("1234")
        viewModel.resetCodeSent()

        assertFalse(viewModel.uiState.value.codeSent)
        assertEquals("", viewModel.uiState.value.code)
        assertEquals(0, viewModel.uiState.value.resendCooldownSeconds)
    }

    private fun createAuthRepository(tokenStore: TokenStore = InMemoryTokenStore()): AuthRepository {
        return AuthRepository(
            api = FakeDomonapApi(),
            tokenStore = tokenStore,
            fcmTokenProvider = { "fake-fcm-token" }
        )
    }
}

private class InMemoryTokenStore : TokenStore {
    private val map = mutableMapOf<String, String>()
    override fun get(key: String): String? = map[key]
    override fun put(key: String, value: String?) {
        if (value == null) map.remove(key) else map[key] = value
    }
    override fun remove(key: String) {
        map.remove(key)
    }
}
