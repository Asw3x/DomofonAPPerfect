package com.example.domonapperfect.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domonapperfect.CallManager
import com.example.domonapperfect.data.model.CustomFolder
import com.example.domonapperfect.data.model.DoorCustomization
import com.example.domonapperfect.data.network.CallLogDto
import com.example.domonapperfect.data.network.KeyResponse
import com.example.domonapperfect.data.repository.AuthRepository
import com.example.domonapperfect.data.repository.IntercomRepository
import com.example.domonapperfect.data.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

class IntercomViewModel(
    private val repository: IntercomRepository,
    private val authRepository: AuthRepository,
    private val settingsRepository: SettingsRepository,
    private val onShortcutsChanged: () -> Unit = {}
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        IntercomState(
            keys = repository.getCachedKeys(),
            folders = repository.getCustomFolders(),
            customizations = repository.getDoorCustomizations()
        )
    )
    val uiState: StateFlow<IntercomState> = _uiState.asStateFlow()

    private val _historyState = MutableStateFlow(CallHistoryState())
    val historyState: StateFlow<CallHistoryState> = _historyState.asStateFlow()

    val token: String?
        get() = authRepository.token

    private val _autoOpenEnabled = MutableStateFlow(settingsRepository.isAutoOpenEnabled())
    val autoOpenEnabled: StateFlow<Boolean> = _autoOpenEnabled.asStateFlow()

    fun setAutoOpen(enabled: Boolean) {
        settingsRepository.setAutoOpenEnabled(enabled)
        _autoOpenEnabled.value = enabled
    }

    private val _isCallNotificationOnly = MutableStateFlow(settingsRepository.isCallNotificationOnly())
    val isCallNotificationOnly: StateFlow<Boolean> = _isCallNotificationOnly.asStateFlow()

    fun setCallNotificationOnly(enabled: Boolean) {
        settingsRepository.setCallNotificationOnly(enabled)
        _isCallNotificationOnly.value = enabled
    }

    private val _isOpenButtonOnLeft = MutableStateFlow(settingsRepository.isOpenButtonOnLeft())
    val isOpenButtonOnLeft: StateFlow<Boolean> = _isOpenButtonOnLeft.asStateFlow()

    fun setOpenButtonOnLeft(enabled: Boolean) {
        settingsRepository.setOpenButtonOnLeft(enabled)
        _isOpenButtonOnLeft.value = enabled
    }

    private val _isRingtoneEnabled = MutableStateFlow(settingsRepository.isRingtoneEnabled())
    val isRingtoneEnabled: StateFlow<Boolean> = _isRingtoneEnabled.asStateFlow()

    fun setRingtoneEnabled(enabled: Boolean) {
        settingsRepository.setRingtoneEnabled(enabled)
        _isRingtoneEnabled.value = enabled
    }

    private val _isDoNotDisturbEnabled = MutableStateFlow(settingsRepository.isDoNotDisturbEnabled())
    val isDoNotDisturbEnabled: StateFlow<Boolean> = _isDoNotDisturbEnabled.asStateFlow()

    fun setDoNotDisturbEnabled(enabled: Boolean) {
        settingsRepository.setDoNotDisturbEnabled(enabled)
        _isDoNotDisturbEnabled.value = enabled
    }

    private val _callWindowDelaySeconds = MutableStateFlow(settingsRepository.getCallWindowDelaySeconds())
    val callWindowDelaySeconds: StateFlow<Int> = _callWindowDelaySeconds.asStateFlow()

    fun setCallWindowDelaySeconds(seconds: Int) {
        settingsRepository.setCallWindowDelaySeconds(seconds)
        _callWindowDelaySeconds.value = seconds.coerceIn(0, 15)
    }

    fun loadKeys(isRefresh: Boolean = false) {
        _uiState.value = _uiState.value.copy(
            isLoading = !isRefresh && _uiState.value.keys.isEmpty(),
            isRefreshing = isRefresh,
            error = null
        )
        viewModelScope.launch {
            val result = repository.getKeys()
            result.onSuccess { keys ->
                val folders = repository.getCustomFolders()
                val customizations = repository.getDoorCustomizations()
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    keys = keys,
                    folders = folders,
                    customizations = customizations
                )
                onShortcutsChanged()
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    error = e.message ?: "Не удалось загрузить список дверей"
                )
            }
        }
    }

    fun loadCallHistory(refresh: Boolean = false) {
        val current = _historyState.value
        if (current.isLoading) return
        _historyState.value = current.copy(
            isLoading = !refresh || current.items == null,
            isRefreshing = refresh,
            error = null
        )
        viewModelScope.launch {
            val result = repository.getCallHistory(page = 1, perPage = PAGE_SIZE)
            result.onSuccess { paged ->
                val totalPages = paged.pageCount ?: 1
                val curPage = paged.currentPage ?: 1
                _historyState.value = CallHistoryState(
                    items = paged.results,
                    isLoading = false,
                    isRefreshing = false,
                    currentPage = curPage,
                    hasMore = curPage < totalPages && paged.results.isNotEmpty()
                )
            }.onFailure { e ->
                _historyState.value = _historyState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    error = e.message ?: "Не удалось загрузить историю вызовов"
                )
            }
        }
    }

    fun loadMoreCallHistory() {
        val current = _historyState.value
        if (current.isLoading || current.isLoadingMore || !current.hasMore) return

        val nextPage = current.currentPage + 1
        _historyState.value = current.copy(isLoadingMore = true, error = null)
        viewModelScope.launch {
            val result = repository.getCallHistory(page = nextPage, perPage = PAGE_SIZE)
            result.onSuccess { paged ->
                val existing = _historyState.value.items.orEmpty()
                val merged = (existing + paged.results).distinctBy {
                    it.callId ?: "${it.startTime}_${it.doorId}_${it.address}"
                }
                val totalPages = paged.pageCount ?: nextPage
                val curPage = paged.currentPage ?: nextPage
                _historyState.value = _historyState.value.copy(
                    items = merged,
                    isLoadingMore = false,
                    currentPage = curPage,
                    hasMore = curPage < totalPages && paged.results.isNotEmpty()
                )
            }.onFailure { e ->
                _historyState.value = _historyState.value.copy(
                    isLoadingMore = false,
                    error = e.message ?: "Не удалось загрузить следующую страницу"
                )
            }
        }
    }

    fun createFolder(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val maxOrder = (_uiState.value.folders.maxOfOrNull { it.orderIndex } ?: -1) + 1
        val newFolder = CustomFolder(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            orderIndex = maxOrder
        )
        val updatedFolders = _uiState.value.folders + newFolder
        repository.saveCustomFolders(updatedFolders)
        _uiState.value = _uiState.value.copy(folders = updatedFolders)
    }

    fun renameFolder(folderId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        val updatedFolders = _uiState.value.folders.map {
            if (it.id == folderId) it.copy(name = trimmed) else it
        }
        repository.saveCustomFolders(updatedFolders)
        _uiState.value = _uiState.value.copy(folders = updatedFolders)
    }

    fun deleteFolder(folderId: String) {
        val updatedFolders = _uiState.value.folders.filter { it.id != folderId }
        repository.saveCustomFolders(updatedFolders)

        val updatedCustomizations = _uiState.value.customizations.mapValues { entry ->
            if (entry.value.folderId == folderId) entry.value.copy(folderId = null) else entry.value
        }
        repository.saveDoorCustomizations(updatedCustomizations)

        _uiState.value = _uiState.value.copy(
            folders = updatedFolders,
            customizations = updatedCustomizations
        )
        onShortcutsChanged()
    }

    fun updateDoorCustomization(doorId: String, customName: String?, folderId: String?) {
        val trimmedName = customName?.trim()?.takeIf { it.isNotEmpty() }
        val current = _uiState.value.customizations[doorId] ?: DoorCustomization(doorId = doorId)
        val updated = current.copy(customName = trimmedName, folderId = folderId)
        val newMap = _uiState.value.customizations + (doorId to updated)
        repository.saveDoorCustomizations(newMap)

        val updatedKeys = if (trimmedName != null) {
            _uiState.value.keys.map { if (it.id == doorId) it.copy(name = trimmedName) else it }
        } else {
            _uiState.value.keys
        }
        _uiState.value = _uiState.value.copy(customizations = newMap, keys = updatedKeys)
        onShortcutsChanged()

        if (trimmedName != null) {
            viewModelScope.launch {
                repository.renameKeyOnServer(doorId, trimmedName).onFailure {
                    _uiState.value = _uiState.value.copy(
                        actionMessage = "Сохранено локально (сервер: ${it.message ?: "ошибка"})"
                    )
                }
            }
        }
    }

    fun toggleFavorite(keyId: String) {
        val before = _uiState.value.keys
        val target = before.firstOrNull { it.id == keyId } ?: return
        val toggled = before.map {
            if (it.id == keyId) it.copy(isFavorite = !target.isFavorite) else it
        }
        _uiState.value = _uiState.value.copy(keys = toggled)

        viewModelScope.launch {
            repository.toggleKeyFavoriteOnServer(keyId)
                .onSuccess {
                    _uiState.value = _uiState.value.copy(
                        actionMessage = if (!target.isFavorite) "Добавлено в избранное" else "Убрано из избранного"
                    )
                }
                .onFailure { e ->
                    _uiState.value = _uiState.value.copy(
                        keys = before,
                        actionMessage = e.message ?: "Не удалось обновить избранное"
                    )
                }
        }
    }

    private fun swapOrder(doorId: String, isUp: Boolean) {
        val currentFolderId = _uiState.value.customizations[doorId]?.folderId

        val folderKeys = _uiState.value.keys.filter {
            _uiState.value.customizations[it.id]?.folderId == currentFolderId
        }.sortedBy { _uiState.value.customizations[it.id]?.orderIndex ?: it.weight }

        val currentIndex = folderKeys.indexOfFirst { it.id == doorId }
        if (currentIndex == -1) return

        val targetIndex = if (isUp) currentIndex - 1 else currentIndex + 1
        if (targetIndex < 0 || targetIndex >= folderKeys.size) return

        val targetDoorId = folderKeys[targetIndex].id

        val newCustomizations = _uiState.value.customizations.toMutableMap()
        folderKeys.forEachIndexed { index, keyResponse ->
            val cust = newCustomizations[keyResponse.id] ?: DoorCustomization(doorId = keyResponse.id)
            newCustomizations[keyResponse.id] = cust.copy(orderIndex = index)
        }

        val currentCust = newCustomizations[doorId]!!
        val targetCust = newCustomizations[targetDoorId]!!

        newCustomizations[doorId] = currentCust.copy(orderIndex = targetIndex)
        newCustomizations[targetDoorId] = targetCust.copy(orderIndex = currentIndex)

        repository.saveDoorCustomizations(newCustomizations)
        _uiState.value = _uiState.value.copy(customizations = newCustomizations)
        onShortcutsChanged()

        viewModelScope.launch {
            repository.setKeyWeightOnServer(doorId, targetIndex)
            repository.setKeyWeightOnServer(targetDoorId, currentIndex)
        }
    }

    fun moveDoorUp(doorId: String) {
        swapOrder(doorId, true)
    }

    fun moveDoorDown(doorId: String) {
        swapOrder(doorId, false)
    }

    fun openDoor(keyId: String) {
        if (_uiState.value.openingKeys.contains(keyId)) return
        _uiState.value = _uiState.value.copy(openingKeys = _uiState.value.openingKeys + keyId)

        CallManager.markDoorOpened(keyId)

        viewModelScope.launch {
            val result = repository.openRelay(keyId)
            val errorMsg = result.exceptionOrNull()?.message
            val actionMessage = when {
                result.isSuccess -> "Дверь успешно открыта!"
                errorMsg?.contains("429") == true -> "Слишком частые запросы. Подождите пару секунд."
                else -> "Ошибка открытия двери: ${errorMsg ?: "неизвестная ошибка"}"
            }
            _uiState.value = _uiState.value.copy(
                actionMessage = actionMessage,
                openingKeys = _uiState.value.openingKeys - keyId
            )
        }
    }

    fun clearActionMessage() {
        _uiState.value = _uiState.value.copy(actionMessage = null)
    }

    class Factory(
        private val repository: IntercomRepository,
        private val authRepository: AuthRepository,
        private val settingsRepository: SettingsRepository,
        private val onShortcutsChanged: () -> Unit = {}
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(IntercomViewModel::class.java)) {
                @Suppress("UNCHECKED_CAST")
                return IntercomViewModel(repository, authRepository, settingsRepository, onShortcutsChanged) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }

    companion object {
        private const val PAGE_SIZE = 30
    }
}

data class IntercomState(
    val keys: List<KeyResponse> = emptyList(),
    val folders: List<CustomFolder> = emptyList(),
    val customizations: Map<String, DoorCustomization> = emptyMap(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val actionMessage: String? = null,
    val openingKeys: Set<String> = emptySet()
)

data class CallHistoryState(
    val items: List<CallLogDto>? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val currentPage: Int = 1,
    val hasMore: Boolean = false
)
