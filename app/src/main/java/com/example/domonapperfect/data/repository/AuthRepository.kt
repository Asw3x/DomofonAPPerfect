package com.example.domonapperfect.data.repository

import android.util.Log
import com.example.domonapperfect.data.network.AuthorizeBody
import com.example.domonapperfect.data.network.ConfirmAuthorizationBody
import com.example.domonapperfect.data.network.DomonapApi
import com.example.domonapperfect.data.network.PhoneNumberDto
import com.example.domonapperfect.data.network.RefreshTokenRequest
import com.example.domonapperfect.data.network.UpdateDeviceTokenRequest
import com.example.domonapperfect.data.security.TokenStore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.coroutines.suspendCoroutine

class AuthRepository(
    private val api: DomonapApi,
    private val tokenStore: TokenStore,
    private val fcmTokenProvider: suspend () -> String? = { fetchFirebaseTokenFromSdk() }
) {
    private val _authStateFlow = MutableSharedFlow<Boolean>(extraBufferCapacity = 1)
    val authStateFlow = _authStateFlow.asSharedFlow()

    var token: String?
        get() = tokenStore.get(KEY_AUTH_TOKEN)
        set(value) {
            tokenStore.put(KEY_AUTH_TOKEN, value)
        }

    var refreshToken: String?
        get() = tokenStore.get(KEY_REFRESH_TOKEN)
        set(value) {
            tokenStore.put(KEY_REFRESH_TOKEN, value)
        }

    var fcmToken: String?
        get() = tokenStore.get(KEY_FCM_TOKEN)
        private set(value) {
            tokenStore.put(KEY_FCM_TOKEN, value)
        }

    fun saveFcmToken(newToken: String) {
        fcmToken = newToken
    }

    suspend fun updateDeviceToken(deviceToken: String): Boolean {
        return try {
            api.updateDeviceToken(UpdateDeviceTokenRequest(deviceToken = deviceToken)).isSuccessful
        } catch (_: Exception) {
            false
        }
    }

    suspend fun requestCode(countryCode: Int, number: Long): Result<Unit> {
        return try {
            val response = api.authorize(AuthorizeBody(PhoneNumberDto(countryCode, number)))
            if (response.isSuccessful) {
                Result.success(Unit)
            } else {
                val errBody = response.errorBody()?.string()
                Log.e("Auth", "Authorize Error ${response.code()}")
                Result.failure(Exception("HTTP ${response.code()}: $errBody"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun confirmAuthorization(countryCode: Int, number: Long, code: String): Result<Unit> {
        return try {
            val deviceToken = fcmTokenProvider() ?: fcmToken
            if (!deviceToken.isNullOrBlank()) {
                fcmToken = deviceToken
            }
            val response = api.confirmAuthorization(
                ConfirmAuthorizationBody(
                    phoneNumber = PhoneNumberDto(countryCode, number),
                    confirmCode = code,
                    deviceToken = deviceToken
                )
            )
            if (response.isSuccessful) {
                val rawBody = response.body()?.string() ?: ""
                if (parseAndStoreTokens(rawBody)) {
                    _authStateFlow.tryEmit(true)
                    Result.success(Unit)
                } else {
                    Result.failure(Exception("Токен не найден в ответе сервера"))
                }
            } else {
                val errBody = response.errorBody()?.string()
                Log.e("Auth", "Confirm Error ${response.code()}")
                Result.failure(Exception("HTTP ${response.code()}: $errBody"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun tryRefreshToken(): Boolean {
        val currentRefreshToken = refreshToken
        if (currentRefreshToken.isNullOrBlank()) return false
        return try {
            val response = api.refreshToken(RefreshTokenRequest(currentRefreshToken))
            if (response.isSuccessful) {
                val rawBody = response.body()?.string() ?: ""
                parseAndStoreTokens(rawBody)
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun parseAndStoreTokens(rawBody: String): Boolean {
        if (rawBody.isBlank()) return false
        return try {
            val jsonObject = Json.parseToJsonElement(rawBody).jsonObject
            val completeToken = jsonObject["completeToken"] as? JsonObject

            val accessToken = completeToken?.get("accessToken")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: jsonObject["accessToken"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: jsonObject["token"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }

            val newRefreshToken = completeToken?.get("refreshToken")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: jsonObject["refreshToken"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }

            if (!accessToken.isNullOrBlank()) {
                token = accessToken
                if (!newRefreshToken.isNullOrBlank()) {
                    refreshToken = newRefreshToken
                }
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun isAuthorized(): Boolean = !token.isNullOrBlank()

    fun logout() {
        token = null
        refreshToken = null
        _authStateFlow.tryEmit(false)
    }

    companion object {
        private const val KEY_AUTH_TOKEN = "auth_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_FCM_TOKEN = "fcm_token"

        private suspend fun fetchFirebaseTokenFromSdk(): String? = suspendCoroutine { cont ->
            try {
                FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                    if (!task.isSuccessful) {
                        Log.w("Auth", "Fetching FCM registration token failed", task.exception)
                        cont.resumeWith(Result.success(null))
                        return@addOnCompleteListener
                    }
                    cont.resumeWith(Result.success(task.result))
                }
            } catch (_: Exception) {
                cont.resumeWith(Result.success(null))
            }
        }
    }
}
