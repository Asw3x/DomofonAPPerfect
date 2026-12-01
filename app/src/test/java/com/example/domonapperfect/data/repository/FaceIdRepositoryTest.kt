package com.example.domonapperfect.data.repository

import com.example.domonapperfect.data.network.DeleteFaceRequest
import com.example.domonapperfect.data.network.FaceIdItemDto
import com.example.domonapperfect.data.network.FaceIdItemsResponse
import com.example.domonapperfect.data.network.StubDomonapApi
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.io.File

class FaceIdRepositoryTest {

    @Test
    fun getFacesUploadFaceAndDeleteFace_useExactContract() = runBlocking {
        var capturedFaceName: String? = null
        var capturedNameMediaType: String? = null
        var capturedFileMediaType: String? = null
        var capturedPartHeader: String? = null
        var capturedDeleteId: String? = null

        val api = object : StubDomonapApi() {
            override suspend fun getFaces() = Response.success(
                FaceIdItemsResponse(
                    faceImages = listOf(FaceIdItemDto("img-1", "Я", "https://cdn.example/face.jpg"))
                )
            )

            override suspend fun createFace(
                parts: Map<String, RequestBody>,
                faceFile: MultipartBody.Part
            ) = okJson().also {
                val faceNameBody = parts["faceName"]
                capturedNameMediaType = faceNameBody?.contentType()?.let { "${it.type}/${it.subtype}" }
                capturedFileMediaType = faceFile.body.contentType()?.let { "${it.type}/${it.subtype}" }
                if (faceNameBody != null) {
                    val buf = Buffer()
                    faceNameBody.writeTo(buf)
                    capturedFaceName = buf.readUtf8()
                }
                capturedPartHeader = faceFile.headers?.get("Content-Disposition")
            }

            override suspend fun deleteFace(request: DeleteFaceRequest) =
                okJson().also { capturedDeleteId = request.imageId }
        }
        val repo = FaceIdRepository(api)

        val faces = repo.getFaces().getOrThrow()
        assertEquals(1, faces.size)
        assertEquals("img-1", faces.first().imageId)

        val tempFile = File.createTempFile("face_test", ".jpg")
        try {
            tempFile.writeBytes(byteArrayOf(1, 2, 3, 4))
            val uploadRes = repo.uploadFace("Антон", tempFile)
            assertTrue(uploadRes.isSuccess)
            assertEquals("Антон", capturedFaceName)
            assertEquals("multipart/form-data", capturedNameMediaType)
            assertEquals("multipart/form-data", capturedFileMediaType)
            assertTrue(capturedPartHeader?.contains("name=\"faceFile\"") == true)
        } finally {
            tempFile.delete()
        }

        assertTrue(repo.deleteFace("img-1").isSuccess)
        assertEquals("img-1", capturedDeleteId)
    }

    @Test
    fun uploadFace_parsesServerErrorTextOnHttp400() = runBlocking {
        val errorJson =
            """{"statusCode":400,"statusText":"FACE_IMAGE_FORMAT_INVALID","errorText":"Некорректный формат изображения лица."}"""
        val api = object : StubDomonapApi() {
            override suspend fun createFace(
                parts: Map<String, RequestBody>,
                faceFile: MultipartBody.Part
            ) = Response.error<okhttp3.ResponseBody>(
                400,
                errorJson.toResponseBody("application/json".toMediaType())
            )
        }
        val repo = FaceIdRepository(api)
        val tempFile = File.createTempFile("face_err_test", ".jpg")
        try {
            tempFile.writeBytes(byteArrayOf(1, 2, 3, 4))
            val res = repo.uploadFace("Антон", tempFile)
            assertTrue(res.isFailure)
            val msg = res.exceptionOrNull()?.message.orEmpty()
            assertTrue("Expected parsed errorText in: $msg", msg.contains("Некорректный формат изображения лица."))
        } finally {
            tempFile.delete()
        }
    }
}
