package com.example.domonapperfect.data.repository

import com.example.domonapperfect.data.network.AreaCamerasRequest
import com.example.domonapperfect.data.network.CameraAreaDto
import com.example.domonapperfect.data.network.CameraDto
import com.example.domonapperfect.data.network.CreateVideoFolderRequest
import com.example.domonapperfect.data.network.DomonapApi
import com.example.domonapperfect.data.network.FolderCamerasRequest
import com.example.domonapperfect.data.network.KeyResponse
import com.example.domonapperfect.data.network.ManipulateCameraWithFolderRequest
import com.example.domonapperfect.data.network.RemoveVideoFolderRequest
import com.example.domonapperfect.data.network.RenameVideoFolderRequest

class CamerasRepository(
    private val api: DomonapApi
) {

    suspend fun getVideoAreas(): Result<List<CameraAreaDto>> {
        return try {
            val response = api.getVideoAreas()
            if (response.isSuccessful) {
                Result.success(response.body() ?: emptyList())
            } else {
                Result.failure(Exception("Ошибка загрузки зон камер: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getAreaCameras(category: String): Result<List<CameraDto>> {
        return try {
            val response = api.getUserVideoCameras(AreaCamerasRequest(category = category))
            if (response.isSuccessful) {
                Result.success(response.body() ?: emptyList())
            } else {
                Result.failure(Exception("Ошибка загрузки камер: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getFolderCameras(folderId: String): Result<List<CameraDto>> {
        return try {
            val response = api.getFolderVideoCameras(FolderCamerasRequest(cameraFolderId = folderId))
            if (response.isSuccessful) {
                Result.success(response.body() ?: emptyList())
            } else {
                Result.failure(Exception("Ошибка загрузки папки камер: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createFolder(folderName: String): Result<String> {
        val trimmed = folderName.trim()
        if (trimmed.isEmpty()) return Result.failure(Exception("Введите название папки"))
        return try {
            val response = api.createVideoCameraFolder(CreateVideoFolderRequest(folderName = trimmed))
            val id = response.body()?.cameraFolderId
            if (response.isSuccessful && !id.isNullOrBlank()) {
                Result.success(id)
            } else {
                Result.failure(Exception("Не удалось создать папку: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun renameFolder(folderId: String, folderName: String): Result<Unit> {
        val trimmed = folderName.trim()
        if (trimmed.isEmpty()) return Result.failure(Exception("Введите название папки"))
        return try {
            val response = api.renameVideoCameraFolder(
                RenameVideoFolderRequest(cameraFolderId = folderId, folderName = trimmed)
            )
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception("Не удалось переименовать папку: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteFolder(folderId: String): Result<Unit> {
        return try {
            val response = api.deleteVideoCameraFolder(RemoveVideoFolderRequest(cameraFolderId = folderId))
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception("Не удалось удалить папку: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addCameraToFolder(folderId: String, cameraId: String): Result<Unit> {
        return try {
            val response = api.addVideoCameraToFolder(
                ManipulateCameraWithFolderRequest(cameraFolderId = folderId, cameraId = cameraId)
            )
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception("Не удалось добавить камеру в папку: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun removeCameraFromFolder(folderId: String, cameraId: String): Result<Unit> {
        return try {
            val response = api.removeVideoCameraFromFolder(
                ManipulateCameraWithFolderRequest(cameraFolderId = folderId, cameraId = cameraId)
            )
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception("Не удалось убрать камеру из папки: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

fun CameraDto.toKeyResponse(): KeyResponse = KeyResponse(
    id = id,
    name = name.ifBlank { address ?: "Камера" },
    httpVideoUrl = httpVideoUrl,
    webrtcVideoUrl = webrtcVideoUrl,
    videoPreview = videoPreviewUrl,
    doorId = id,
    addressString = address
)

fun CameraAreaDto.displayTitle(): String {
    if (category.equals("Folder", ignoreCase = true) && !folderName.isNullOrBlank()) {
        return folderName
    }
    return when (category) {
        "Entrance" -> "Подъезд"
        "House" -> "Дом и двор"
        "Parking" -> "Паркинг"
        "Folder" -> "Папка"
        else -> "Общие камеры"
    }
}
