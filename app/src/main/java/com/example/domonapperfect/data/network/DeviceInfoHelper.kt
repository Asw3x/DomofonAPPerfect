package com.example.domonapperfect.data.network

import android.os.Build
import com.example.domonapperfect.BuildConfig
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class DeviceInfoPayload(
    @SerialName("OsVersion") val osVersion: String? = null,
    @SerialName("Release") val release: String? = null,
    @SerialName("Device") val device: String? = null,
    @SerialName("Model") val model: String? = null,
    @SerialName("Product") val product: String? = null,
    @SerialName("Brand") val brand: String? = null,
    @SerialName("ID") val id: String? = null,
    @SerialName("Manufacturer") val manufacturer: String? = null,
    @SerialName("InstanceId") val instanceId: String? = null,
    val versionCode: String = BuildConfig.VERSION_CODE.toString(),
    val versionName: String = BuildConfig.VERSION_NAME,
    val isGrapheneOs: Boolean = false
)

object DeviceInfoHelper {
    private val json = Json { encodeDefaults = true }

    @Volatile
    private var cachedInstanceId: String? = null

    @Volatile
    private var cachedJson: String = ""

    fun buildJson(instanceId: String): String {
        if (cachedInstanceId == instanceId && cachedJson.isNotEmpty()) {
            return cachedJson
        }
        val payload = DeviceInfoPayload(
            osVersion = System.getProperty("os.version"),
            release = Build.VERSION.RELEASE,
            device = Build.DEVICE,
            model = Build.MODEL,
            product = Build.PRODUCT,
            brand = Build.BRAND,
            id = Build.ID,
            manufacturer = Build.MANUFACTURER,
            instanceId = instanceId,
            versionCode = BuildConfig.VERSION_CODE.toString(),
            versionName = BuildConfig.VERSION_NAME,
            isGrapheneOs = isGrapheneOsDevice()
        )
        return json.encodeToString(payload).also {
            cachedInstanceId = instanceId
            cachedJson = it
        }
    }

    private fun isGrapheneOsDevice(): Boolean {
        val fields = listOfNotNull(Build.USER, Build.HOST, Build.FINGERPRINT, System.getProperty("os.version"))
        return fields.any { it.contains("grapheneos", ignoreCase = true) }
    }
}
