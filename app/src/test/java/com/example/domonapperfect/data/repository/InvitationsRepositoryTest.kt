package com.example.domonapperfect.data.repository

import com.example.domonapperfect.data.network.ActivateSharedKeyLinkRequest
import com.example.domonapperfect.data.network.CreateKeyInvitationRequest
import com.example.domonapperfect.data.network.DeactivateKeyRequest
import com.example.domonapperfect.data.network.DoorIdRequest
import com.example.domonapperfect.data.network.GetKeyGenerationsRequest
import com.example.domonapperfect.data.network.KeyGenerationDto
import com.example.domonapperfect.data.network.KeyResponse
import com.example.domonapperfect.data.network.ShareInvitationRequest
import com.example.domonapperfect.data.network.StubDomonapApi
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.util.Calendar
import java.util.TimeZone

class InvitationsRepositoryTest {

    @Test
    fun buildInvitationSpan_formatsIsoDatesAndTimeCorrectly() {
        val tz = TimeZone.getTimeZone("GMT+03:00")
        val nowCal = Calendar.getInstance(tz).apply {
            set(2026, Calendar.MAY, 10, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val span = InvitationsRepository.buildInvitationSpan(
            durationHours = 24,
            isPermanent = false,
            startHour = 8,
            endHour = 21,
            days = setOf("Friday", "Monday"),
            nowMillis = nowCal.timeInMillis,
            timeZone = tz
        )
        assertEquals("2026-05-10T14:00:00+03:00", span.beginDate)
        assertEquals("2026-05-11T14:00:00+03:00", span.endDate)
        assertEquals("08:00:00", span.beginTime)
        assertEquals("21:00:00", span.endTime)
        assertEquals(listOf("Monday", "Friday"), span.days)
        assertFalse(span.isPermanent)
        assertEquals(180, span.offset)
    }

    @Test
    fun getKeyGenerationsAndCreatedKeys_returnServerLists() = runBlocking {
        val api = object : StubDomonapApi() {
            override suspend fun getKeyGenerations(request: GetKeyGenerationsRequest) =
                Response.success(listOf(KeyGenerationDto(id = "gen-1", name = "Подъезд 1", doorId = "door-1")))

            override suspend fun getCreatedInvitationKeys(request: DoorIdRequest) =
                Response.success(listOf(KeyResponse(id = "k-1", name = "Курьер", doorId = request.doorId)))
        }
        val repo = InvitationsRepository(api)

        val gens = repo.getKeyGenerations().getOrThrow()
        assertEquals(1, gens.size)
        assertEquals("gen-1", gens.first().id)

        val created = repo.getCreatedInvitationKeys("door-1").getOrThrow()
        assertEquals(listOf("k-1"), created.map { it.id })
    }

    @Test
    fun shareAndCreateByPhoneAndActivateLink_sendExpectedPayloads() = runBlocking {
        var lastShare: ShareInvitationRequest? = null
        var lastPhone: CreateKeyInvitationRequest? = null
        var lastActivatedToken: String? = null
        var lastDeactivatedId: String? = null

        val api = object : StubDomonapApi() {
            override suspend fun shareInvitationKey(request: ShareInvitationRequest) =
                okJson("\"https://domonap.ru/key/abc-123\"").also { lastShare = request }

            override suspend fun createInvitationKeyByPhone(request: CreateKeyInvitationRequest) =
                okJson().also { lastPhone = request }

            override suspend fun activateSharedKeyLink(request: ActivateSharedKeyLinkRequest) =
                okJson().also { lastActivatedToken = request.keyLink }

            override suspend fun deactivateKey(request: DeactivateKeyRequest) =
                okJson().also { lastDeactivatedId = request.keyId }
        }
        val repo = InvitationsRepository(api)
        val span = InvitationsRepository.buildInvitationSpan(2, isPermanent = false)

        val link = repo.shareInvitationKey("gen-1", span).getOrThrow()
        assertEquals("https://domonap.ru/key/abc-123", link)
        assertEquals("gen-1", lastShare?.keyId)

        assertTrue(repo.createInvitationByPhone("gen-1", 7, 9991112233L, span).isSuccess)
        assertEquals(9991112233L, lastPhone?.phoneNumber?.number)

        assertTrue(repo.activateSharedKeyLink("https://domonap.ru/key/abc-123").isSuccess)
        assertEquals("abc-123", lastActivatedToken)

        assertTrue(repo.deactivateKey("k-9").isSuccess)
        assertEquals("k-9", lastDeactivatedId)
    }
}
