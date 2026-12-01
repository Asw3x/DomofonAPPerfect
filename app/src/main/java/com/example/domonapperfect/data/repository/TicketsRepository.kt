package com.example.domonapperfect.data.repository

import com.example.domonapperfect.data.network.ApartmentDto
import com.example.domonapperfect.data.network.AppealDto
import com.example.domonapperfect.data.network.AppealThemeDto
import com.example.domonapperfect.data.network.AppealsDataRequest
import com.example.domonapperfect.data.network.AppealsListRequest
import com.example.domonapperfect.data.network.AppealsListResponse
import com.example.domonapperfect.data.network.DomonapApi
import com.example.domonapperfect.data.network.EvaluateAppealRequest
import com.example.domonapperfect.data.network.UserServiceRegionsRequest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

class TicketsRepository(
    private val api: DomonapApi
) {

    suspend fun getTickets(
        search: String = "",
        page: Int = 1,
        perPage: Int = 20
    ): Result<AppealsListResponse> {
        return try {
            val response = api.getPagedTickets(AppealsListRequest(search = search, currentPage = page, perPage = perPage))
            if (response.isSuccessful) {
                Result.success(response.body() ?: AppealsListResponse())
            } else {
                Result.failure(Exception("Ошибка загрузки заявок: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getTicketDetails(ticketId: String): Result<AppealDto> {
        return try {
            val response = api.getTicket(AppealsDataRequest(ticketId))
            val body = response.body()
            if (response.isSuccessful && body != null) {
                Result.success(body)
            } else {
                Result.failure(Exception("Ошибка загрузки заявки: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getTicketMessages(ticketId: String): Result<List<AppealDto>> {
        return try {
            val response = api.getTicketMessages(AppealsDataRequest(ticketId))
            if (response.isSuccessful) {
                Result.success(response.body() ?: emptyList())
            } else {
                Result.failure(Exception("Ошибка загрузки сообщений: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getThemes(): Result<List<AppealThemeDto>> {
        return try {
            val response = api.getSupportThemes()
            if (response.isSuccessful) {
                Result.success(response.body() ?: emptyList())
            } else {
                Result.failure(Exception("Ошибка загрузки тем: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getUserProperties(): Result<List<ApartmentDto>> {
        return try {
            val regionsResponse = api.getUserServiceRegions()
            if (!regionsResponse.isSuccessful) {
                return Result.failure(Exception("Ошибка загрузки ЖК: HTTP ${regionsResponse.code()}"))
            }
            val regions = regionsResponse.body() ?: emptyList()
            val allApartments = mutableListOf<ApartmentDto>()
            for (region in regions) {
                val propsResp = api.getUserProperties(UserServiceRegionsRequest(region.serviceRegionId))
                if (propsResp.isSuccessful) {
                    allApartments.addAll(propsResp.body().orEmpty())
                }
            }
            Result.success(allApartments.distinctBy { it.propertyId })
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createTicket(
        eventMessage: String,
        themeId: String,
        propertyId: String,
        body: String,
        deviceInfo: String,
        imageFiles: List<File> = emptyList()
    ): Result<Unit> {
        return try {
            val textMediaType = "text/plain".toMediaType()
            val response = api.createTicket(
                eventMessage = eventMessage.toRequestBody(textMediaType),
                supportHelpSuggestionId = themeId.toRequestBody(textMediaType),
                body = body.toRequestBody(textMediaType),
                propertyId = propertyId.toRequestBody(textMediaType),
                deviceInfo = deviceInfo.toRequestBody(textMediaType),
                images = toImageParts(imageFiles)
            )
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                val err = response.errorBody()?.string()
                Result.failure(Exception("Не удалось создать заявку: HTTP ${response.code()} ${err.orEmpty()}".trim()))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        ticketId: String,
        body: String,
        imageFiles: List<File> = emptyList()
    ): Result<Unit> {
        return try {
            val textMediaType = "text/plain".toMediaType()
            val response = api.sendTicketMessage(
                ticketId = ticketId.toRequestBody(textMediaType),
                body = body.toRequestBody(textMediaType),
                images = toImageParts(imageFiles)
            )
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception("Не удалось отправить сообщение: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun evaluateTicket(ticketId: String, rating: Int, comment: String): Result<Unit> {
        return try {
            val response = api.evaluateTicket(EvaluateAppealRequest(ticketId, rating.coerceIn(1, 5), comment))
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception("Не удалось отправить оценку: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun returnTicket(ticketId: String): Result<Unit> {
        return try {
            val response = api.returnTicket(AppealsDataRequest(ticketId))
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception("Не удалось вернуть заявку в работу: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun toImageParts(imageFiles: List<File>): List<MultipartBody.Part> {
        val imageMediaType = "image/jpeg".toMediaType()
        return imageFiles.filter { it.exists() }.map { file ->
            MultipartBody.Part.createFormData("images", file.name, file.asRequestBody(imageMediaType))
        }
    }
}
