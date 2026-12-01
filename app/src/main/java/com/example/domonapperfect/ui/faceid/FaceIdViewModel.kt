package com.example.domonapperfect.ui.faceid

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domonapperfect.data.network.FaceIdItemDto
import com.example.domonapperfect.data.repository.FaceIdRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class FaceIdUiState(
    val faces: List<FaceIdItemDto> = emptyList(),
    val isLoading: Boolean = false,
    val isUploading: Boolean = false,
    val error: String? = null,
    val message: String? = null
)

class FaceIdViewModel(
    private val repository: FaceIdRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(FaceIdUiState())
    val uiState: StateFlow<FaceIdUiState> = _uiState.asStateFlow()

    fun loadFaces() {
        _uiState.value = _uiState.value.copy(isLoading = true, error = null)
        viewModelScope.launch {
            repository.getFaces()
                .onSuccess { list ->
                    _uiState.value = _uiState.value.copy(faces = list, isLoading = false)
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = e.message ?: "Не удалось загрузить список Face ID"
                    )
                }
        }
    }

    fun uploadFace(name: String, file: File) {
        if (_uiState.value.isUploading) return
        _uiState.value = _uiState.value.copy(isUploading = true, error = null)
        viewModelScope.launch {
            repository.uploadFace(name, file)
                .onSuccess {
                    _uiState.value = _uiState.value.copy(
                        isUploading = false,
                        message = "Фото для прохода по лицу добавлено"
                    )
                    loadFaces()
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(
                        isUploading = false,
                        error = e.message ?: "Не удалось добавить фото"
                    )
                }
        }
    }

    fun deleteFace(imageId: String) {
        viewModelScope.launch {
            repository.deleteFace(imageId)
                .onSuccess {
                    _uiState.value = _uiState.value.copy(message = "Профиль лица удалён")
                    loadFaces()
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(error = e.message ?: "Не удалось удалить фото")
                }
        }
    }

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(message = null, error = null)
    }

    class Factory(
        private val repository: FaceIdRepository
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(FaceIdViewModel::class.java)) {
                @Suppress("UNCHECKED_CAST")
                return FaceIdViewModel(repository) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}
