package com.example.domonapperfect.data.repository

import com.example.domonapperfect.data.network.ActivateSharedKeyLinkRequest
import com.example.domonapperfect.data.network.CreateKeyInvitationRequest
import com.example.domonapperfect.data.network.DeactivateKeyRequest
import com.example.domonapperfect.data.network.DomonapApi
import com.example.domonapperfect.data.network.DoorIdRequest
import com.example.domonapperfect.data.network.EditInvitationSpanRequest
import com.example.domonapperfect.data.network.GetKeyGenerationsRequest
import com.example.domonapperfect.data.network.KeyGenerationDto
import com.example.domonapperfect.data.network.KeyResponse
import com.example.domonapperfect.data.network.PhoneNumberDto
import com.example.domonapperfect.data.network.ShareInvitationRequest
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

data class BuiltInvitationSpan(
    val beginDate: String,
    val endDate: String,
    val beginTime: String,
    val endTime: String,
    val days: List<String>,
    val isPermanent: Boolean,
    val offset: Int
)

class InvitationsRepository(
    private val api: DomonapApi
) {

    suspend fun getKeyGenerations(): Result<List<KeyGenerationDto>> {
        return try {
            val response = api.getKeyGenerations(GetKeyGenerationsRequest(keyType = "Invitation"))
            if (response.isSuccessful) {
                Result.success(response.body() ?: emptyList())
            } else {
                Result.failure(Exception("Не удалось загрузить шаблоны ключей: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getCreatedInvitationKeys(doorId: String): Result<List<KeyResponse>> {
        return try {
            val response = api.getCreatedInvitationKeys(DoorIdRequest(doorId = doorId))
            if (response.isSuccessful) {
                Result.success(response.body() ?: emptyList())
            } else {
                Result.failure(Exception("Не удалось загрузить гостевые ключи: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun shareInvitationKey(
        keyId: String,
        span: BuiltInvitationSpan
    ): Result<String> {
        return try {
            val response = api.shareInvitationKey(
                ShareInvitationRequest(
                    keyId = keyId,
                    beginDate = span.beginDate,
                    endDate = span.endDate,
                    beginTime = span.beginTime,
                    endTime = span.endTime,
                    days = span.days,
                    isPermanent = span.isPermanent,
                    offset = span.offset
                )
            )
            if (response.isSuccessful) {
                val raw = response.body()?.string()?.trim().orEmpty().trim('"')
                if (raw.isNotEmpty()) {
                    Result.success(raw)
                } else {
                    Result.failure(Exception("Сервер вернул пустую ссылку"))
                }
            } else {
                val err = response.errorBody()?.string()
                Result.failure(Exception("Не удалось создать ссылку: HTTP ${response.code()} ${err.orEmpty()}".trim()))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createInvitationByPhone(
        keyId: String,
        countryCode: Int,
        number: Long,
        span: BuiltInvitationSpan
    ): Result<Unit> {
        return try {
            val response = api.createInvitationKeyByPhone(
                CreateKeyInvitationRequest(
                    keyId = keyId,
                    phoneNumber = PhoneNumberDto(countryCode = countryCode, number = number),
                    beginDate = span.beginDate,
                    endDate = span.endDate,
                    beginTime = span.beginTime,
                    endTime = span.endTime,
                    days = span.days,
                    isPermanent = span.isPermanent,
                    offset = span.offset
                )
            )
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                val err = response.errorBody()?.string()
                Result.failure(Exception("Не удалось отправить приглашение: HTTP ${response.code()} ${err.orEmpty()}".trim()))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun editInvitationSpan(
        keyId: String,
        span: BuiltInvitationSpan
    ): Result<Unit> {
        return try {
            val response = api.editInvitationSpan(
                EditInvitationSpanRequest(
                    keyId = keyId,
                    beginDate = span.beginDate,
                    endDate = span.endDate,
                    beginTime = span.beginTime,
                    endTime = span.endTime,
                    days = span.days,
                    isPermanent = span.isPermanent,
                    offset = span.offset
                )
            )
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception("Не удалось изменить расписание: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deactivateKey(keyId: String): Result<Unit> {
        return try {
            val response = api.deactivateKey(DeactivateKeyRequest(keyId = keyId))
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                Result.failure(Exception("Не удалось отозвать ключ: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun activateSharedKeyLink(keyLink: String): Result<Unit> {
        val cleaned = extractKeyLinkToken(keyLink)
        if (cleaned.isEmpty()) {
            return Result.failure(Exception("Введите корректную ссылку или код приглашения"))
        }
        return try {
            val response = api.activateSharedKeyLink(ActivateSharedKeyLinkRequest(keyLink = cleaned))
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                val err = response.errorBody()?.string()
                Result.failure(Exception("Не удалось активировать ключ: HTTP ${response.code()} ${err.orEmpty()}".trim()))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        val ALL_DAYS: List<String> = listOf(
            "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
        )

        fun extractKeyLinkToken(input: String): String {
            val trimmed = input.trim()
            if (trimmed.isEmpty()) return ""
            val idx = trimmed.lastIndexOf('/')
            return if (idx in 0 until trimmed.length - 1 && trimmed.startsWith("http", ignoreCase = true)) {
                trimmed.substring(idx + 1).trim()
            } else {
                trimmed
            }
        }

        fun buildInvitationSpan(
            durationHours: Int?,
            isPermanent: Boolean,
            startHour: Int = 0,
            endHour: Int = 23,
            days: Set<String> = ALL_DAYS.toSet(),
            nowMillis: Long = System.currentTimeMillis(),
            timeZone: TimeZone = TimeZone.getDefault()
        ): BuiltInvitationSpan {
            val effectiveHours = (durationHours ?: 24).coerceAtLeast(1)
            val startCal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
            val endCal = (startCal.clone() as Calendar).apply {
                if (isPermanent) {
                    add(Calendar.YEAR, 10)
                } else {
                    add(Calendar.HOUR_OF_DAY, effectiveHours)
                }
            }
            val safeStartHour = startHour.coerceIn(0, 23)
            val safeEndHour = endHour.coerceIn(0, 23)
            val endMinute = if (safeEndHour == 23 && safeStartHour == 0) "59:59" else "00:00"
            val orderedDays = ALL_DAYS.filter { day -> days.any { it.equals(day, ignoreCase = true) } }
                .ifEmpty { ALL_DAYS }
            val offsetMinutes = timeZone.getOffset(nowMillis) / 60_000

            return BuiltInvitationSpan(
                beginDate = formatIsoOffsetDateTime(startCal),
                endDate = formatIsoOffsetDateTime(endCal),
                beginTime = String.format(Locale.US, "%02d:00:00", safeStartHour),
                endTime = String.format(Locale.US, "%02d:%s", safeEndHour, endMinute),
                days = orderedDays,
                isPermanent = isPermanent,
                offset = offsetMinutes
            )
        }

        private fun formatIsoOffsetDateTime(cal: Calendar): String {
            val offsetMinutes = cal.timeZone.getOffset(cal.timeInMillis) / 60_000
            val sign = if (offsetMinutes >= 0) "+" else "-"
            val absMinutes = abs(offsetMinutes)
            return String.format(
                Locale.US,
                "%04d-%02d-%02dT%02d:%02d:%02d%s%02d:%02d",
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH),
                cal.get(Calendar.HOUR_OF_DAY),
                cal.get(Calendar.MINUTE),
                cal.get(Calendar.SECOND),
                sign,
                absMinutes / 60,
                absMinutes % 60
            )
        }
    }
}
