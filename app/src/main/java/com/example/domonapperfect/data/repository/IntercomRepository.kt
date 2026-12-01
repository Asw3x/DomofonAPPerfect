package com.example.domonapperfect.data.repository

import android.content.SharedPreferences
import android.util.Log
import com.example.domonapperfect.data.model.CustomFolder
import com.example.domonapperfect.data.model.DoorCustomization
import com.example.domonapperfect.data.network.CallLogDto
import com.example.domonapperfect.data.network.CallLogRequest
import com.example.domonapperfect.data.network.DomonapApi
import com.example.domonapperfect.data.network.DoorKeysRequest
import com.example.domonapperfect.data.network.KeyResponse
import com.example.domonapperfect.data.network.KeyWeightRequest
import com.example.domonapperfect.data.network.NotifyCallEndedRequest
import com.example.domonapperfect.data.network.OpenRelayDoorRequest
import com.example.domonapperfect.data.network.OpenRelayRequest
import com.example.domonapperfect.data.network.PagedResult
import com.example.domonapperfect.data.network.RenameKeyRequest
import com.example.domonapperfect.data.network.ToggleKeyFavoriteRequest
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

class IntercomRepository(
    private val api: DomonapApi,
    private val prefs: SharedPreferences
) {
    private val foldersKey = "custom_folders"
    private val customizationsKey = "door_customizations"
    private val cachedKeysKey = "cached_keys"

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    fun getCachedKeys(): List<KeyResponse> {
        val raw = prefs.getString(cachedKeysKey, null) ?: return emptyList()
        return try {
            json.decodeFromString(ListSerializer(KeyResponse.serializer()), raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun getKeys(): Result<List<KeyResponse>> {
        return try {
            val response = api.getKeys(DoorKeysRequest())
            if (response.isSuccessful) {
                val keys = response.body()?.results ?: emptyList()
                val encoded = json.encodeToString(ListSerializer(KeyResponse.serializer()), keys)
                prefs.edit().putString(cachedKeysKey, encoded).apply()
                Result.success(keys)
            } else {
                val err = response.errorBody()?.string()
                Result.failure(Exception("HTTP ${response.code()}: $err"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun openRelay(keyId: String): Result<Boolean> {
        return try {
            try {
                val success = api.openRelayByKeyId(OpenRelayRequest(keyId = keyId))
                if (success) {
                    return Result.success(true)
                }
            } catch (e: Exception) {
                Log.w("Intercom", "Failed to open by keyId, falling back to doorId", e)
            }

            // Fallback to Door ID
            val keys = getCachedKeys()
            val targetKey = keys.find { it.id == keyId || it.doorId == keyId }
            val doorIdToUse = targetKey?.doorId ?: keyId

            val success = api.openRelayByDoorId(OpenRelayDoorRequest(doorId = doorIdToUse))
            if (success) {
                Result.success(true)
            } else {
                Result.failure(Exception("Сервер отклонил открытие двери"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun notifyCallEnded(callId: String): Result<Boolean> {
        return try {
            val response = api.notifyCallEnded(NotifyCallEndedRequest(callId = callId))
            if (response.isSuccessful) {
                Result.success(true)
            } else {
                Result.failure(Exception("HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getCallHistory(page: Int = 1, perPage: Int = 30): Result<PagedResult<CallLogDto>> {
        return try {
            val request = CallLogRequest(currentPage = page, perPage = perPage)
            val response = api.getCallLogs(request)
            if (response.isSuccessful) {
                val body = response.body() ?: PagedResult(results = emptyList(), currentPage = page, pageCount = page)
                Result.success(body)
            } else {
                Result.failure(Exception("Ошибка загрузки истории: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getCustomFolders(): List<CustomFolder> {
        val raw = prefs.getString(foldersKey, null) ?: return emptyList()
        return try {
            json.decodeFromString(ListSerializer(CustomFolder.serializer()), raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCustomFolders(folders: List<CustomFolder>) {
        val encoded = json.encodeToString(ListSerializer(CustomFolder.serializer()), folders)
        prefs.edit().putString(foldersKey, encoded).apply()
    }

    fun getDoorCustomizations(): Map<String, DoorCustomization> {
        val raw = prefs.getString(customizationsKey, null) ?: return emptyMap()
        return try {
            json.decodeFromString(MapSerializer(String.serializer(), DoorCustomization.serializer()), raw)
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveDoorCustomizations(customizations: Map<String, DoorCustomization>) {
        val encoded = json.encodeToString(MapSerializer(String.serializer(), DoorCustomization.serializer()), customizations)
        prefs.edit().putString(customizationsKey, encoded).apply()
    }

    suspend fun renameKeyOnServer(keyId: String, newName: String): Result<Unit> {
        return try {
            val response = api.renameKey(RenameKeyRequest(keyId = keyId, name = newName))
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception("Не удалось переименовать на сервере: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setKeyWeightOnServer(keyId: String, weight: Int): Result<Unit> {
        return try {
            val response = api.setKeyWeight(KeyWeightRequest(keyId = keyId, weight = weight))
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception("Не удалось сохранить порядок на сервере: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggleKeyFavoriteOnServer(keyId: String): Result<Unit> {
        return try {
            val response = api.toggleKeyFavorite(ToggleKeyFavoriteRequest(keyId = keyId))
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception("Не удалось изменить избранное: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
