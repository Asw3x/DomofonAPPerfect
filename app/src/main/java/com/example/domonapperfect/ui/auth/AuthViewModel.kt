package com.example.domonapperfect.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domonapperfect.data.repository.AuthRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AuthViewModel(private val authRepository: AuthRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthState())
    val uiState: StateFlow<AuthState> = _uiState.asStateFlow()

    private var cooldownJob: Job? = null

    init {
        if (authRepository.isAuthorized()) {
            _uiState.value = _uiState.value.copy(isLoggedIn = true)
        }
    }

    fun onPhoneChanged(phone: String) {
        val prefix = "+7"
        if (!phone.startsWith(prefix)) {
            _uiState.value = _uiState.value.copy(phone = prefix, error = null)
        } else {
            val digits = phone.substring(2).filter { it.isDigit() }
            _uiState.value = _uiState.value.copy(phone = prefix + digits.take(10), error = null)
        }
    }

    private fun parsePhone(phone: String): Pair<Int, Long>? {
        val digits = phone.filter { it.isDigit() }
        if (digits.length == 11 && (digits.startsWith("7") || digits.startsWith("8"))) {
            return Pair(7, digits.substring(1).toLong())
        }
        if (digits.length == 10) {
            return Pair(7, digits.toLong())
        }
        return null
    }

    fun onCodeChanged(code: String) {
        val filtered = code.filter { it.isDigit() }.take(8)
        _uiState.value = _uiState.value.copy(code = filtered, error = null)
    }

    fun resetCodeSent() {
        cooldownJob?.cancel()
        _uiState.value = _uiState.value.copy(
            code = "",
            codeSent = false,
            resendCooldownSeconds = 0,
            error = null
        )
    }

    fun requestCode() {
        val phone = _uiState.value.phone
        val parsed = parsePhone(phone)
        if (parsed == null) {
            _uiState.value = _uiState.value.copy(error = "Неверный формат номера. Введите 10 цифр после +7.")
            return
        }
        val (countryCode, number) = parsed

        _uiState.value = _uiState.value.copy(isLoading = true, error = null)

        viewModelScope.launch {
            val result = authRepository.requestCode(countryCode, number)
            result.onSuccess {
                _uiState.value = _uiState.value.copy(isLoading = false, codeSent = true)
                startResendCooldown()
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = e.message ?: "Не удалось отправить код"
                )
            }
        }
    }

    private fun startResendCooldown() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            for (sec in 60 downTo 1) {
                _uiState.value = _uiState.value.copy(resendCooldownSeconds = sec)
                delay(1_000L)
            }
            _uiState.value = _uiState.value.copy(resendCooldownSeconds = 0)
        }
    }

    fun login() {
        val phone = _uiState.value.phone
        val code = _uiState.value.code

        val parsed = parsePhone(phone)
        if (parsed == null || code.isBlank()) {
            _uiState.value = _uiState.value.copy(error = "Введите корректный номер телефона и код из SMS.")
            return
        }
        val (countryCode, number) = parsed

        _uiState.value = _uiState.value.copy(isLoading = true, error = null)

        viewModelScope.launch {
            val result = authRepository.confirmAuthorization(countryCode, number, code)
            result.onSuccess {
                cooldownJob?.cancel()
                _uiState.value = _uiState.value.copy(isLoading = false, isLoggedIn = true)
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = e.message ?: "Ошибка входа"
                )
            }
        }
    }

    fun logout() {
        cooldownJob?.cancel()
        authRepository.logout()
        _uiState.value = AuthState()
    }

    class Factory(private val authRepository: AuthRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AuthViewModel(authRepository) as T
        }
    }
}

data class AuthState(
    val phone: String = "+7",
    val code: String = "",
    val isLoading: Boolean = false,
    val codeSent: Boolean = false,
    val isLoggedIn: Boolean = false,
    val resendCooldownSeconds: Int = 0,
    val error: String? = null
)
