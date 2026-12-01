package com.example.domonapperfect.data.repository

import com.example.domonapperfect.data.network.AreaCamerasRequest
import com.example.domonapperfect.data.network.CameraAreaDto
import com.example.domonapperfect.data.network.CameraDto
import com.example.domonapperfect.data.network.CreateFolderCamerasResponse
import com.example.domonapperfect.data.network.CreateVideoFolderRequest
import com.example.domonapperfect.data.network.FolderCamerasRequest
import com.example.domonapperfect.data.network.ManipulateCameraWithFolderRequest
import com.example.domonapperfect.data.network.RemoveVideoFolderRequest
import com.example.domonapperfect.data.network.RenameVideoFolderRequest
import com.example.domonapperfect.data.network.StubDomonapApi
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class CamerasRepositoryTest {

    @Test
    fun getAreasAndCameras_mapCategoriesAndPlaybackKey() = runBlocking {
        val api = object : StubDomonapApi() {
            override suspend fun getVideoAreas() = Response.success(
                listOf(
                    CameraAreaDto(category = "House", camerasCount = 2),
                    CameraAreaDto(category = "Folder", folderId = "f-1", folderName = "Двор", camerasCount = 1)
                )
            )

            override suspend fun getUserVideoCameras(request: AreaCamerasRequest) = Response.success(
                listOf(
                    CameraDto(
                        id = "cam-1",
                        name = "Детская площадка",
                        address = "ул. Мира, 5",
                        webrtcVideoUrl = "https://whep.example/cam1"
                    )
                )
            )

            override suspend fun getFolderVideoCameras(request: FolderCamerasRequest) = Response.success(
                listOf(CameraDto(id = "cam-2", name = "Шлагбаум"))
            )
        }
        val repo = CamerasRepository(api)

        val areas = repo.getVideoAreas().getOrThrow()
        assertEquals(listOf("Дом и двор", "Двор"), areas.map { it.displayTitle() })

        val areaCams = repo.getAreaCameras("House").getOrThrow()
        val key = areaCams.first().toKeyResponse()
        assertEquals("cam-1", key.id)
        assertEquals("https://whep.example/cam1", key.webrtcVideoUrl)

        val folderCams = repo.getFolderCameras("f-1").getOrThrow()
        assertEquals(listOf("cam-2"), folderCams.map { it.id })
    }

    @Test
    fun folderCrudOperations_invokeExpectedEndpoints() = runBlocking {
        var createdName: String? = null
        var renamed: RenameVideoFolderRequest? = null
        var added: ManipulateCameraWithFolderRequest? = null
        var removed: ManipulateCameraWithFolderRequest? = null
        var deletedId: String? = null

        val api = object : StubDomonapApi() {
            override suspend fun createVideoCameraFolder(request: CreateVideoFolderRequest) =
                Response.success(CreateFolderCamerasResponse("folder-99")).also { createdName = request.folderName }

            override suspend fun renameVideoCameraFolder(request: RenameVideoFolderRequest) =
                okJson().also { renamed = request }

            override suspend fun addVideoCameraToFolder(request: ManipulateCameraWithFolderRequest) =
                okJson().also { added = request }

            override suspend fun removeVideoCameraFromFolder(request: ManipulateCameraWithFolderRequest) =
                okJson().also { removed = request }

            override suspend fun deleteVideoCameraFolder(request: RemoveVideoFolderRequest) =
                okJson().also { deletedId = request.cameraFolderId }
        }
        val repo = CamerasRepository(api)

        assertEquals("folder-99", repo.createFolder("Парковка").getOrThrow())
        assertEquals("Парковка", createdName)

        assertTrue(repo.renameFolder("folder-99", "Въезд").isSuccess)
        assertEquals("Въезд", renamed?.folderName)

        assertTrue(repo.addCameraToFolder("folder-99", "cam-5").isSuccess)
        assertEquals("cam-5", added?.cameraId)

        assertTrue(repo.removeCameraFromFolder("folder-99", "cam-5").isSuccess)
        assertEquals("folder-99", removed?.cameraFolderId)

        assertTrue(repo.deleteFolder("folder-99").isSuccess)
        assertEquals("folder-99", deletedId)
    }
}
