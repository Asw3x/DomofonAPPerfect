package com.example.domonapperfect.ui.invitations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domonapperfect.data.network.KeyGenerationDto
import com.example.domonapperfect.data.network.KeyResponse
import com.example.domonapperfect.data.repository.InvitationsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class InvitationsUiState(
    val generations: List<KeyGenerationDto> = emptyList(),
    val createdKeys: List<KeyResponse> = emptyList(),
    val isLoading: Boolean = false,
    val isSubmitting: Boolean = false,
    val generatedLink: String? = null,
    val message: String? = null,
    val error: String? = null
)

class InvitationsViewModel(
    private val repository: InvitationsRepository,
    private val onKeysChanged: () -> Unit = {}
) : ViewModel() {

    private val _uiState = MutableStateFlow(InvitationsUiState())
    val uiState: StateFlow<InvitationsUiState> = _uiState.asStateFlow()

    fun loadForDoor(doorId: String?) {
        _uiState.value = _uiState.value.copy(isLoading = true, error = null, generatedLink = null)
        viewModelScope.launch {
            val gensResult = repository.getKeyGenerations()
            val createdResult = if (!doorId.isNullOrBlank()) {
                repository.getCreatedInvitationKeys(doorId)
            } else {
                Result.success(emptyList())
            }

            _uiState.value = _uiState.value.copy(
                generations = gensResult.getOrNull().orEmpty(),
                createdKeys = createdResult.getOrNull().orEmpty(),
                isLoading = false,
                error = gensResult.exceptionOrNull()?.message ?: createdResult.exceptionOrNull()?.message
            )
        }
    }

    fun createShareLink(
        generationKeyId: String,
        doorId: String?,
        durationHours: Int?,
        isPermanent: Boolean,
        startHour: Int,
        endHour: Int,
        days: Set<String>
    ) {
        if (_uiState.value.isSubmitting) return
        _uiState.value = _uiState.value.copy(isSubmitting = true, error = null, generatedLink = null)
        viewModelScope.launch {
            val span = InvitationsRepository.buildInvitationSpan(
                durationHours = durationHours,
                isPermanent = isPermanent,
                startHour = startHour,
                endHour = endHour,
                days = days
            )
            val result = repository.shareInvitationKey(generationKeyId, span)
            result.onSuccess { link ->
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    generatedLink = link,
                    message = "Гостевая ссылка создана"
                )
                if (!doorId.isNullOrBlank()) {
                    refreshCreatedKeys(doorId)
                }
                onKeysChanged()
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    error = e.message ?: "Не удалось создать ссылку"
                )
            }
        }
    }

    fun sendByPhone(
        generationKeyId: String,
        doorId: String?,
        phoneRaw: String,
        durationHours: Int?,
        isPermanent: Boolean,
        startHour: Int,
        endHour: Int,
        days: Set<String>
    ) {
        val digits = phoneRaw.filter { it.isDigit() }
        val normalizedNumber = when {
            digits.length == 11 && (digits.startsWith("7") || digits.startsWith("8")) ->
                digits.substring(1).toLongOrNull()
            digits.length == 10 -> digits.toLongOrNull()
            else -> null
        }
        if (normalizedNumber == null) {
            _uiState.value = _uiState.value.copy(error = "Введите корректный 10-значный номер РФ")
            return
        }
        if (_uiState.value.isSubmitting) return

        _uiState.value = _uiState.value.copy(isSubmitting = true, error = null)
        viewModelScope.launch {
            val span = InvitationsRepository.buildInvitationSpan(
                durationHours = durationHours,
                isPermanent = isPermanent,
                startHour = startHour,
                endHour = endHour,
                days = days
            )
            val result = repository.createInvitationByPhone(generationKeyId, 7, normalizedNumber, span)
            result.onSuccess {
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    message = "Приглашение отправлено на +7$normalizedNumber"
                )
                if (!doorId.isNullOrBlank()) {
                    refreshCreatedKeys(doorId)
                }
                onKeysChanged()
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    error = e.message ?: "Не удалось отправить приглашение"
                )
            }
        }
    }

    fun deactivateKey(keyId: String, doorId: String?) {
        viewModelScope.launch {
            val result = repository.deactivateKey(keyId)
            result.onSuccess {
                _uiState.value = _uiState.value.copy(message = "Гостевой ключ отозван")
                if (!doorId.isNullOrBlank()) {
                    refreshCreatedKeys(doorId)
                }
                onKeysChanged()
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(error = e.message ?: "Не удалось отозвать ключ")
            }
        }
    }

    fun activateLink(link: String) {
        if (_uiState.value.isSubmitting) return
        _uiState.value = _uiState.value.copy(isSubmitting = true, error = null)
        viewModelScope.launch {
            val result = repository.activateSharedKeyLink(link)
            result.onSuccess {
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    message = "Ключ по ссылке активирован!"
                )
                onKeysChanged()
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(
                    isSubmitting = false,
                    error = e.message ?: "Не удалось активировать ключ"
                )
            }
        }
    }

    private suspend fun refreshCreatedKeys(doorId: String) {
        repository.getCreatedInvitationKeys(doorId).onSuccess { list ->
            _uiState.value = _uiState.value.copy(createdKeys = list)
        }
    }

    fun clearMessage() {
        _uiState.value = _uiState.value.copy(message = null, error = null)
    }

    class Factory(
        private val repository: InvitationsRepository,
        private val onKeysChanged: () -> Unit = {}
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(InvitationsViewModel::class.java)) {
                @Suppress("UNCHECKED_CAST")
                return InvitationsViewModel(repository, onKeysChanged) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}
