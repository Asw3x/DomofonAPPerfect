package com.example.domonapperfect.data.repository

import com.example.domonapperfect.data.network.DeleteFaceRequest
import com.example.domonapperfect.data.network.DomonapApi
import com.example.domonapperfect.data.network.FaceIdItemDto
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

class FaceIdRepository(
    private val api: DomonapApi
) {
    private val errorJson = Json { ignoreUnknownKeys = true }

    suspend fun getFaces(): Result<List<FaceIdItemDto>> {
        return try {
            val response = api.getFaces()
            if (response.isSuccessful) {
                Result.success(response.body()?.faceImages ?: emptyList())
            } else {
                val detail = extractServerError(response.errorBody()?.string())
                val msg = if (detail != null) {
                    "Не удалось загрузить лица: $detail"
                } else {
                    "Не удалось загрузить лица: HTTP ${response.code()}"
                }
                Result.failure(Exception(msg))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadFace(name: String, imageFile: File): Result<Unit> {
        val trimmed = name.trim().ifEmpty { "Моё лицо" }
        if (!imageFile.exists()) {
            return Result.failure(Exception("Файл фото не найден"))
        }
        return try {
            val formType = "multipart/form-data".toMediaType()
            val parts = mapOf("faceName" to trimmed.toRequestBody(formType))
            val part = MultipartBody.Part.createFormData(
                "faceFile",
                imageFile.name,
                imageFile.asRequestBody(formType)
            )
            val response = api.createFace(
                parts = parts,
                faceFile = part
            )
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                val detail = extractServerError(response.errorBody()?.string())
                val msg = if (detail != null) {
                    "Ошибка Face ID (HTTP ${response.code()}): $detail"
                } else {
                    "Не удалось загрузить фото: HTTP ${response.code()}"
                }
                Result.failure(Exception(msg))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteFace(imageId: String): Result<Unit> {
        return try {
            val response = api.deleteFace(DeleteFaceRequest(imageId = imageId))
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                val detail = extractServerError(response.errorBody()?.string())
                val msg = if (detail != null) {
                    "Не удалось удалить профиль лица: $detail"
                } else {
                    "Не удалось удалить профиль лица: HTTP ${response.code()}"
                }
                Result.failure(Exception(msg))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun extractServerError(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val obj = runCatching { errorJson.parseToJsonElement(trimmed) as? JsonObject }.getOrNull()
            ?: return trimmed.take(200)
        val errorText = obj.stringIgnoreCase("errorText")
        val statusText = obj.stringIgnoreCase("statusText")
        return when {
            errorText != null && statusText != null -> "$errorText ($statusText)"
            errorText != null -> errorText
            statusText != null -> statusText
            else -> trimmed.take(200)
        }
    }

    private fun JsonObject.stringIgnoreCase(key: String): String? {
        val value = entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value ?: return null
        return runCatching { value.jsonPrimitive.contentOrNull }.getOrNull()
            ?.takeIf { it.isNotBlank() && it != "null" }
    }
}
