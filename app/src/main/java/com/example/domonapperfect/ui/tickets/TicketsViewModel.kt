package com.example.domonapperfect.ui.tickets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.domonapperfect.data.network.ApartmentDto
import com.example.domonapperfect.data.network.AppealDto
import com.example.domonapperfect.data.network.AppealThemeDto
import com.example.domonapperfect.data.repository.TicketsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class TicketsUiState(
    val tickets: List<AppealDto>? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val searchQuery: String = "",
    val currentPage: Int = 1,
    val hasMore: Boolean = false,
    val error: String? = null,
    val selectedTicket: AppealDto? = null,
    val messages: List<AppealDto> = emptyList(),
    val isLoadingDetails: Boolean = false,
    val isSendingMessage: Boolean = false,
    val themes: List<AppealThemeDto> = emptyList(),
    val apartments: List<ApartmentDto> = emptyList(),
    val isLoadingCreateMeta: Boolean = false,
    val isCreatingTicket: Boolean = false,
    val ticketCreated: Boolean = false,
    val actionMessage: String? = null
)

class TicketsViewModel(
    private val repository: TicketsRepository,
    private val deviceInfoProvider: () -> String
) : ViewModel() {

    private val _uiState = MutableStateFlow(TicketsUiState())
    val uiState: StateFlow<TicketsUiState> = _uiState.asStateFlow()

    fun loadTickets(refresh: Boolean = false) {
        val current = _uiState.value
        if (current.isLoading) return
        _uiState.value = current.copy(
            isLoading = !refresh || current.tickets == null,
            isRefreshing = refresh,
            error = null
        )
        viewModelScope.launch {
            val result = repository.getTickets(search = _uiState.value.searchQuery, page = 1, perPage = PAGE_SIZE)
            result.onSuccess { paged ->
                _uiState.value = _uiState.value.copy(
                    tickets = paged.results,
                    isLoading = false,
                    isRefreshing = false,
                    currentPage = paged.currentPage,
                    hasMore = paged.currentPage < paged.pageCount && paged.results.isNotEmpty(),
                    error = null
                )
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    error = e.message ?: "Не удалось загрузить заявки"
                )
            }
        }
    }

    fun loadMoreTickets() {
        val current = _uiState.value
        if (current.isLoading || current.isLoadingMore || !current.hasMore) return

        val nextPage = current.currentPage + 1
        _uiState.value = current.copy(isLoadingMore = true, error = null)
        viewModelScope.launch {
            val result = repository.getTickets(search = current.searchQuery, page = nextPage, perPage = PAGE_SIZE)
            result.onSuccess { paged ->
                val merged = (_uiState.value.tickets.orEmpty() + paged.results)
                    .distinctBy { it.effectiveTicketId ?: "${it.createdOn}_${it.title}" }
                _uiState.value = _uiState.value.copy(
                    tickets = merged,
                    isLoadingMore = false,
                    currentPage = paged.currentPage,
                    hasMore = paged.currentPage < paged.pageCount && paged.results.isNotEmpty()
                )
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(
                    isLoadingMore = false,
                    actionMessage = e.message ?: "Не удалось загрузить страницу"
                )
            }
        }
    }

    fun onSearchChanged(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
    }

    fun openTicket(ticket: AppealDto) {
        val ticketId = ticket.effectiveTicketId ?: return
        _uiState.value = _uiState.value.copy(
            selectedTicket = ticket,
            messages = emptyList(),
            isLoadingDetails = true
        )
        refreshTicketDetails(ticketId)
    }

    private fun refreshTicketDetails(ticketId: String) {
        viewModelScope.launch {
            val detailsResult = repository.getTicketDetails(ticketId)
            val messagesResult = repository.getTicketMessages(ticketId)

            val updatedDetails = detailsResult.getOrNull() ?: _uiState.value.selectedTicket
            val updatedMessages = messagesResult.getOrNull() ?: _uiState.value.messages
            val err = detailsResult.exceptionOrNull()?.message ?: messagesResult.exceptionOrNull()?.message

            _uiState.value = _uiState.value.copy(
                selectedTicket = updatedDetails,
                messages = updatedMessages,
                isLoadingDetails = false,
                actionMessage = if (detailsResult.isFailure && messagesResult.isFailure) err else _uiState.value.actionMessage
            )
        }
    }

    fun closeTicket() {
        _uiState.value = _uiState.value.copy(selectedTicket = null, messages = emptyList(), isLoadingDetails = false)
    }

    fun sendReply(ticketId: String, text: String, imageFiles: List<File>) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() && imageFiles.isEmpty()) return
        if (_uiState.value.isSendingMessage) return

        _uiState.value = _uiState.value.copy(isSendingMessage = true)
        viewModelScope.launch {
            val result = repository.sendMessage(ticketId, trimmed, imageFiles)
            result.onSuccess {
                _uiState.value = _uiState.value.copy(isSendingMessage = false)
                refreshTicketDetails(ticketId)
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(
                    isSendingMessage = false,
                    actionMessage = e.message ?: "Ошибка отправки сообщения"
                )
            }
        }
    }

    fun evaluateTicket(ticketId: String, rating: Int, comment: String) {
        viewModelScope.launch {
            val result = repository.evaluateTicket(ticketId, rating, comment.trim())
            result.onSuccess {
                _uiState.value = _uiState.value.copy(actionMessage = "Спасибо за оценку!")
                refreshTicketDetails(ticketId)
                loadTickets(refresh = true)
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(actionMessage = e.message ?: "Не удалось оценить заявку")
            }
        }
    }

    fun returnTicket(ticketId: String) {
        viewModelScope.launch {
            val result = repository.returnTicket(ticketId)
            result.onSuccess {
                _uiState.value = _uiState.value.copy(actionMessage = "Заявка возвращена в работу")
                refreshTicketDetails(ticketId)
                loadTickets(refresh = true)
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(actionMessage = e.message ?: "Не удалось вернуть заявку")
            }
        }
    }

    fun loadCreateFormData() {
        if (_uiState.value.isLoadingCreateMeta) return
        _uiState.value = _uiState.value.copy(isLoadingCreateMeta = true, ticketCreated = false)
        viewModelScope.launch {
            val themes = repository.getThemes().getOrNull().orEmpty()
            val apartments = repository.getUserProperties().getOrNull().orEmpty()
            _uiState.value = _uiState.value.copy(
                themes = themes,
                apartments = apartments,
                isLoadingCreateMeta = false
            )
        }
    }

    fun createTicket(
        eventMessage: String,
        themeId: String,
        propertyId: String,
        description: String,
        imageFiles: List<File>
    ) {
        val trimmed = description.trim()
        if (trimmed.isEmpty() || _uiState.value.isCreatingTicket) return

        _uiState.value = _uiState.value.copy(isCreatingTicket = true, ticketCreated = false)
        viewModelScope.launch {
            val result = repository.createTicket(
                eventMessage = eventMessage,
                themeId = themeId,
                propertyId = propertyId,
                body = trimmed,
                deviceInfo = deviceInfoProvider(),
                imageFiles = imageFiles
            )
            result.onSuccess {
                _uiState.value = _uiState.value.copy(
                    isCreatingTicket = false,
                    ticketCreated = true,
                    actionMessage = "Заявка успешно отправлена"
                )
                loadTickets(refresh = true)
            }.onFailure { e ->
                _uiState.value = _uiState.value.copy(
                    isCreatingTicket = false,
                    actionMessage = e.message ?: "Ошибка создания заявки"
                )
            }
        }
    }

    fun resetTicketCreated() {
        _uiState.value = _uiState.value.copy(ticketCreated = false)
    }

    fun clearActionMessage() {
        _uiState.value = _uiState.value.copy(actionMessage = null)
    }

    class Factory(
        private val repository: TicketsRepository,
        private val deviceInfoProvider: () -> String
    ) : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(TicketsViewModel::class.java)) {
                @Suppress("UNCHECKED_CAST")
                return TicketsViewModel(repository, deviceInfoProvider) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }

    companion object {
        private const val PAGE_SIZE = 20
    }
}
