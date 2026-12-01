package com.example.domonapperfect.ui.cameras

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domonapperfect.data.network.CameraAreaDto
import com.example.domonapperfect.data.network.CameraDto
import com.example.domonapperfect.data.repository.CamerasRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CamerasUiState(
    val areas: List<CameraAreaDto> = emptyList(),
    val selectedArea: CameraAreaDto? = null,
    val cameras: List<CameraDto> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val actionMessage: String? = null
)

class CamerasViewModel(
    private val repository: CamerasRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(CamerasUiState())
    val uiState: StateFlow<CamerasUiState> = _uiState.asStateFlow()

    fun loadAreas(refresh: Boolean = false) {
        val current = _uiState.value
        _uiState.value = current.copy(
            isLoading = !refresh && current.areas.isEmpty(),
            isRefreshing = refresh,
            error = null
        )
        viewModelScope.launch {
            val result = repository.getVideoAreas()
            result.onSuccess { list ->
                val prevSelected = _uiState.value.selectedArea
                val selected = list.firstOrNull {
                    if (prevSelected?.folderId != null) it.folderId == prevSelected.folderId
                    else it.category == prevSelected?.category
                } ?: list.firstOrNull()

                _uiState.value = _uiState.value.copy(
                    areas = list,
                    selectedArea = selected,
                    isLoading = false,
                    isRefreshing = false
                )
                if (selected != null) {
                    loadCamerasForArea(selected)
                } else {
                    _uiState.value = _uiState.value.copy(cameras = emptyList())
                }
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    error = e.message ?: "Не удалось загрузить камеры"
                )
            }
        }
    }

    fun selectArea(area: CameraAreaDto) {
        _uiState.value = _uiState.value.copy(selectedArea = area, isLoading = true, error = null)
        viewModelScope.launch {
            loadCamerasForArea(area)
        }
    }

    private suspend fun loadCamerasForArea(area: CameraAreaDto) {
        val result = if (area.category.equals("Folder", ignoreCase = true) && !area.folderId.isNullOrBlank()) {
            repository.getFolderCameras(area.folderId)
        } else {
            repository.getAreaCameras(area.category)
        }
        result.onSuccess { cams ->
            _uiState.value = _uiState.value.copy(cameras = cams, isLoading = false, error = null)
        }.onFailure { e ->
            _uiState.value = _uiState.value.copy(
                cameras = emptyList(),
                isLoading = false,
                error = e.message ?: "Не удалось загрузить камеры"
            )
        }
    }

    fun createFolder(name: String) {
        viewModelScope.launch {
            repository.createFolder(name)
                .onSuccess {
                    _uiState.value = _uiState.value.copy(actionMessage = "Папка камер создана")
                    loadAreas(refresh = true)
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(actionMessage = e.message)
                }
        }
    }

    fun renameFolder(folderId: String, name: String) {
        viewModelScope.launch {
            repository.renameFolder(folderId, name)
                .onSuccess {
                    _uiState.value = _uiState.value.copy(actionMessage = "Папка переименована")
                    loadAreas(refresh = true)
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(actionMessage = e.message)
                }
        }
    }

    fun deleteFolder(folderId: String) {
        viewModelScope.launch {
            repository.deleteFolder(folderId)
                .onSuccess {
                    _uiState.value = _uiState.value.copy(actionMessage = "Папка удалена")
                    loadAreas(refresh = true)
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(actionMessage = e.message)
                }
        }
    }

    fun addCameraToFolder(folderId: String, cameraId: String) {
        viewModelScope.launch {
            repository.addCameraToFolder(folderId, cameraId)
                .onSuccess {
                    _uiState.value = _uiState.value.copy(actionMessage = "Камера добавлена в папку")
                    loadAreas(refresh = true)
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(actionMessage = e.message)
                }
        }
    }

    fun removeCameraFromFolder(folderId: String, cameraId: String) {
        viewModelScope.launch {
            repository.removeCameraFromFolder(folderId, cameraId)
                .onSuccess {
                    _uiState.value = _uiState.value.copy(actionMessage = "Камера убрана из папки")
                    loadAreas(refresh = true)
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(actionMessage = e.message)
                }
        }
    }

    fun clearActionMessage() {
        _uiState.value = _uiState.value.copy(actionMessage = null)
    }

    class Factory(
        private val repository: CamerasRepository
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(CamerasViewModel::class.java)) {
                @Suppress("UNCHECKED_CAST")
                return CamerasViewModel(repository) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}
