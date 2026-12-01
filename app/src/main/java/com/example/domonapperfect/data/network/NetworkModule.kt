package com.example.domonapperfect.data.network

import com.example.domonapperfect.BuildConfig
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

object NetworkModule {
    private const val BASE_URL = "https://api.domonap.ru/"

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    @Volatile
    private var instanceIdProvider: (() -> String)? = null

    @Volatile
    private var deviceInfoProvider: (() -> String)? = null

    @Volatile
    private var tokenProvider: (() -> String?)? = null

    @Volatile
    private var onRefreshToken: (() -> Boolean)? = null

    @Volatile
    private var onUnauthorized: (() -> Unit)? = null

    private val refreshLock = Any()

    fun init(
        instanceIdProvider: () -> String,
        deviceInfoProvider: (() -> String)? = null,
        tokenProvider: () -> String?,
        onRefreshToken: (() -> Boolean)? = null,
        onUnauthorized: () -> Unit
    ) {
        this.instanceIdProvider = instanceIdProvider
        this.deviceInfoProvider = deviceInfoProvider
        this.tokenProvider = tokenProvider
        this.onRefreshToken = onRefreshToken
        this.onUnauthorized = onUnauthorized
    }

    val sharedOkHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private val okHttpClient: OkHttpClient by lazy {
        sharedOkHttpClient.newBuilder()
            .addInterceptor { chain ->
                val originalRequest = chain.request()
                val instanceId = instanceIdProvider?.invoke() ?: "default"
                val deviceInfo = deviceInfoProvider?.invoke()
                val requestToken = tokenProvider?.invoke()

                val requestBuilder = originalRequest.newBuilder()
                    .addHeader("dom-app", "mobile;")
                    .addHeader("dom-platform", "Android;")
                    .addHeader("instanceId", instanceId)

                if (!deviceInfo.isNullOrBlank()) {
                    requestBuilder.addHeader("device-info", deviceInfo)
                }

                if (!requestToken.isNullOrBlank()) {
                    requestBuilder.addHeader("Authorization", "Bearer $requestToken")
                }

                val response = chain.proceed(requestBuilder.build())
                val path = originalRequest.url.encodedPath
                val isAuthEndpoint = path.contains("sso-api/Authorization/", ignoreCase = true)

                if (response.code == 401 && !isAuthEndpoint) {
                    val refreshedToken = synchronized(refreshLock) {
                        val latestToken = tokenProvider?.invoke()
                        if (!latestToken.isNullOrBlank() && latestToken != requestToken) {
                            latestToken
                        } else if (onRefreshToken?.invoke() == true) {
                            tokenProvider?.invoke()
                        } else {
                            null
                        }
                    }

                    if (!refreshedToken.isNullOrBlank()) {
                        response.close()
                        val retryBuilder = originalRequest.newBuilder()
                            .header("dom-app", "mobile;")
                            .header("dom-platform", "Android;")
                            .header("instanceId", instanceId)
                            .header("Authorization", "Bearer $refreshedToken")
                        if (!deviceInfo.isNullOrBlank()) {
                            retryBuilder.header("device-info", deviceInfo)
                        }
                        val retryResponse = chain.proceed(retryBuilder.build())
                        if (retryResponse.code == 401) {
                            onUnauthorized?.invoke()
                        }
                        return@addInterceptor retryResponse
                    } else {
                        onUnauthorized?.invoke()
                    }
                }

                response
            }
            .apply {
                if (BuildConfig.DEBUG) {
                    addInterceptor(HttpLoggingInterceptor().apply {
                        redactHeader("Authorization")
                        level = HttpLoggingInterceptor.Level.BODY
                    })
                }
            }
            .build()
    }

    private val retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
    }

    val domonapApi: DomonapApi by lazy { retrofit.create(DomonapApi::class.java) }
}
