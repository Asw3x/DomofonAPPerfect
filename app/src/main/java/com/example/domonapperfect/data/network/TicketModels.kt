package com.example.domonapperfect.data.network

import kotlinx.serialization.Serializable

@Serializable
data class AppealsListRequest(
    val search: String = "",
    val currentPage: Int = 1,
    val perPage: Int = 20
)

@Serializable
data class AppealsDataRequest(
    val ticketId: String
)

@Serializable
data class EvaluateAppealRequest(
    val ticketId: String,
    val rating: Int,
    val ratingComment: String
)

@Serializable
data class UserServiceRegionsRequest(
    val serviceRegionId: String
)

@Serializable
data class AppealDto(
    val id: String? = null,
    val ticketId: String? = null,
    val createdBy: String? = null,
    val nameCreatedBy: String? = null,
    val title: String? = null,
    val body: String? = null,
    val eventMessage: String? = null,
    val notificationStatus: String? = null,
    val ticketMessageStatus: String? = null,
    val ticketStatus: String? = null,
    val deliveryStatus: String? = null,
    val createdOn: String? = null,
    val rating: Int? = null,
    val images: List<String>? = null
) {
    val effectiveTicketId: String?
        get() = ticketId?.takeIf { it.isNotBlank() } ?: id

    val statusLabel: String
        get() = when (ticketStatus) {
            "Unprocessed" -> "Новая"
            "InProgress" -> "В работе"
            "Processed" -> "Выполнена"
            else -> "На рассмотрении"
        }
}

@Serializable
data class AppealsListResponse(
    val results: List<AppealDto> = emptyList(),
    val currentPage: Int = 1,
    val pageCount: Int = 1,
    val pageSize: Int = 20,
    val rowCount: Int = 0
)

@Serializable
data class AppealThemeDto(
    val id: String? = null,
    val supportSubject: String? = null,
    val image: String? = null,
    val isAddressRequired: Boolean = false,
    val suggestion: String? = null,
    val supportHelpType: String? = null,
    val createdOn: String? = null
)

@Serializable
data class ResidentialComplexDto(
    val serviceRegionId: String,
    val name: String
)

@Serializable
data class ApartmentDto(
    val propertyId: String,
    val serviceRegionId: String = "",
    val propertyType: String = "",
    val number: Int = 0,
    val addressString: String = ""
)
