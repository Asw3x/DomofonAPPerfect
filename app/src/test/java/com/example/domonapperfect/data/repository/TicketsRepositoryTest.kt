package com.example.domonapperfect.data.repository

import com.example.domonapperfect.data.network.ApartmentDto
import com.example.domonapperfect.data.network.AppealDto
import com.example.domonapperfect.data.network.AppealsDataRequest
import com.example.domonapperfect.data.network.AppealsListRequest
import com.example.domonapperfect.data.network.AppealsListResponse
import com.example.domonapperfect.data.network.EvaluateAppealRequest
import com.example.domonapperfect.data.network.ResidentialComplexDto
import com.example.domonapperfect.data.network.StubDomonapApi
import com.example.domonapperfect.data.network.UserServiceRegionsRequest
import kotlinx.coroutines.runBlocking
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class TicketsRepositoryTest {

    @Test
    fun getTickets_returnsPagedListFromApi() = runBlocking {
        val fake = FakeTicketsApi(
            pagedTickets = AppealsListResponse(
                results = listOf(
                    AppealDto(id = "t-1", title = "Не работает домофон", ticketStatus = "InProgress")
                ),
                currentPage = 1,
                pageCount = 2,
                rowCount = 25
            )
        )
        val repo = TicketsRepository(fake)

        val result = repo.getTickets(search = "домофон", page = 1, perPage = 20)
        assertTrue(result.isSuccess)
        val body = result.getOrThrow()
        assertEquals(1, body.results.size)
        assertEquals("Не работает домофон", body.results.first().title)
        assertEquals("В работе", body.results.first().statusLabel)
        assertEquals("домофон", fake.lastListRequest?.search)
    }

    @Test
    fun getUserProperties_flattensAndDeduplicatesAcrossRegions() = runBlocking {
        val fake = FakeTicketsApi(
            regions = listOf(
                ResidentialComplexDto("reg-1", "ЖК Первый"),
                ResidentialComplexDto("reg-2", "ЖК Второй")
            ),
            apartmentsByRegion = mapOf(
                "reg-1" to listOf(
                    ApartmentDto("prop-1", "reg-1", "Apartment", 10, "ул. Первая, 1"),
                    ApartmentDto("prop-2", "reg-1", "Apartment", 12, "ул. Первая, 2")
                ),
                "reg-2" to listOf(
                    ApartmentDto("prop-2", "reg-2", "Apartment", 12, "ул. Первая, 2"),
                    ApartmentDto("prop-3", "reg-2", "Apartment", 5, "ул. Вторая, 5")
                )
            )
        )
        val repo = TicketsRepository(fake)

        val result = repo.getUserProperties()
        assertTrue(result.isSuccess)
        val list = result.getOrThrow()
        assertEquals(listOf("prop-1", "prop-2", "prop-3"), list.map { it.propertyId })
    }

    @Test
    fun createTicket_sendsExpectedMultipartFields() = runBlocking {
        val fake = FakeTicketsApi()
        val repo = TicketsRepository(fake)

        val result = repo.createTicket(
            eventMessage = "Intercom",
            themeId = "theme-42",
            propertyId = "prop-9",
            body = "Сломался доводчик",
            deviceInfo = """{"AppVersion":"1.0"}""",
            imageFiles = emptyList()
        )
        assertTrue(result.isSuccess)
        assertEquals("Intercom", fake.capturedCreate["eventMessage"])
        assertEquals("theme-42", fake.capturedCreate["supportHelpSuggestionId"])
        assertEquals("prop-9", fake.capturedCreate["propertyId"])
        assertEquals("Сломался доводчик", fake.capturedCreate["body"])
        assertEquals("""{"AppVersion":"1.0"}""", fake.capturedCreate["deviceInfo"])
    }

    @Test
    fun evaluateAndReturnTicket_clampRatingAndPassTicketId() = runBlocking {
        val fake = FakeTicketsApi()
        val repo = TicketsRepository(fake)

        val evalRes = repo.evaluateTicket("t-77", rating = 10, comment = "Быстро")
        assertTrue(evalRes.isSuccess)
        assertEquals(5, fake.lastEvaluate?.rating)
        assertEquals("t-77", fake.lastEvaluate?.ticketId)

        val returnRes = repo.returnTicket("t-77")
        assertTrue(returnRes.isSuccess)
        assertEquals("t-77", fake.lastReturnedId)
    }

    private class FakeTicketsApi(
        private val pagedTickets: AppealsListResponse = AppealsListResponse(),
        private val regions: List<ResidentialComplexDto> = emptyList(),
        private val apartmentsByRegion: Map<String, List<ApartmentDto>> = emptyMap()
    ) : StubDomonapApi() {
        var lastListRequest: AppealsListRequest? = null
        val capturedCreate = mutableMapOf<String, String>()
        var lastEvaluate: EvaluateAppealRequest? = null
        var lastReturnedId: String? = null

        private fun RequestBody.readText(): String {
            val buffer = Buffer()
            writeTo(buffer)
            return buffer.readUtf8()
        }

        override suspend fun getPagedTickets(request: AppealsListRequest): Response<AppealsListResponse> {
            lastListRequest = request
            return Response.success(pagedTickets)
        }

        override suspend fun createTicket(
            eventMessage: RequestBody,
            supportHelpSuggestionId: RequestBody,
            body: RequestBody,
            propertyId: RequestBody,
            deviceInfo: RequestBody,
            images: List<MultipartBody.Part>
        ): Response<ResponseBody> {
            capturedCreate["eventMessage"] = eventMessage.readText()
            capturedCreate["supportHelpSuggestionId"] = supportHelpSuggestionId.readText()
            capturedCreate["body"] = body.readText()
            capturedCreate["propertyId"] = propertyId.readText()
            capturedCreate["deviceInfo"] = deviceInfo.readText()
            return okJson()
        }

        override suspend fun evaluateTicket(request: EvaluateAppealRequest): Response<ResponseBody> {
            lastEvaluate = request
            return okJson()
        }

        override suspend fun returnTicket(request: AppealsDataRequest): Response<ResponseBody> {
            lastReturnedId = request.ticketId
            return okJson()
        }

        override suspend fun getUserServiceRegions(): Response<List<ResidentialComplexDto>> =
            Response.success(regions)

        override suspend fun getUserProperties(request: UserServiceRegionsRequest): Response<List<ApartmentDto>> =
            Response.success(apartmentsByRegion[request.serviceRegionId].orEmpty())
    }
}
