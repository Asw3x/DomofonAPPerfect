package com.example.domonapperfect.data.repository

import android.content.SharedPreferences
import com.example.domonapperfect.ble.BleKeysParser
import com.example.domonapperfect.data.network.BleDoorBinding
import com.example.domonapperfect.data.network.BleKeyInfo
import com.example.domonapperfect.data.network.DomonapApi
import com.example.domonapperfect.data.network.KeyResponse
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap

class BleProximityEvaluator {
    private val lastTriggeredMs = ConcurrentHashMap<String, Long>()

    fun shouldTrigger(
        keyId: String,
        rssi: Int,
        rssiThreshold: Int,
        cooldownSeconds: Int,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (rssi < rssiThreshold) return false
        val cooldownMs = cooldownSeconds.coerceAtLeast(1) * 1000L
        val last = lastTriggeredMs[keyId]
        if (last != null && nowMs - last < cooldownMs) {
            return false
        }
        lastTriggeredMs[keyId] = nowMs
        return true
    }

    fun clear() {
        lastTriggeredMs.clear()
    }
}

class BleRepository(
    private val api: DomonapApi,
    private val prefs: SharedPreferences
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun getSyncedBleKeys(): List<BleKeyInfo> {
        val raw = prefs.getString(KEY_SYNCED_BLE_KEYS, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(BleKeyInfo.serializer()), raw)
        }.getOrDefault(emptyList())
    }

    private fun saveSyncedBleKeys(keys: List<BleKeyInfo>) {
        val encoded = json.encodeToString(ListSerializer(BleKeyInfo.serializer()), keys)
        prefs.edit().putString(KEY_SYNCED_BLE_KEYS, encoded).apply()
    }

    fun getBindings(): List<BleDoorBinding> {
        val raw = prefs.getString(KEY_BLE_DOOR_BINDINGS, null) ?: return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(BleDoorBinding.serializer()), raw)
        }.getOrDefault(emptyList())
    }

    fun bindDeviceToDoor(binding: BleDoorBinding) {
        val current = getBindings().filterNot {
            it.keyId == binding.keyId ||
                (!binding.macAddress.isNullOrBlank() && it.macAddress.equals(binding.macAddress, ignoreCase = true))
        }
        val updated = current + binding
        val encoded = json.encodeToString(ListSerializer(BleDoorBinding.serializer()), updated)
        prefs.edit().putString(KEY_BLE_DOOR_BINDINGS, encoded).apply()
    }

    fun removeBinding(keyId: String) {
        val updated = getBindings().filterNot { it.keyId == keyId }
        val encoded = json.encodeToString(ListSerializer(BleDoorBinding.serializer()), updated)
        prefs.edit().putString(KEY_BLE_DOOR_BINDINGS, encoded).apply()
    }

    suspend fun syncBleKeysFromServer(): Result<List<BleKeyInfo>> {
        return try {
            val response = api.issueAllBleKeys()
            if (response.isSuccessful) {
                val raw = response.body()?.string().orEmpty()
                val parsed = BleKeysParser.parse(raw)
                saveSyncedBleKeys(parsed)
                Result.success(parsed)
            } else {
                Result.failure(Exception("Ошибка загрузки BLE-ключей: HTTP ${response.code()}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun findSyncedKeyForDevice(
        macAddress: String?,
        deviceName: String?,
        serviceUuids: List<String>
    ): BleKeyInfo? {
        return getSyncedBleKeys().firstOrNull { ble ->
            val macMatches = !ble.macAddress.isNullOrBlank() &&
                ble.macAddress.equals(macAddress, ignoreCase = true)
            val nameMatches = !ble.deviceName.isNullOrBlank() &&
                ble.deviceName.equals(deviceName, ignoreCase = true)
            val serviceMatches = !ble.serviceUuid.isNullOrBlank() &&
                serviceUuids.any { it.equals(ble.serviceUuid, ignoreCase = true) }
            macMatches || nameMatches || serviceMatches
        }
    }

    fun resolveKeyForDevice(
        macAddress: String?,
        deviceName: String?,
        serviceUuids: List<String>,
        availableKeys: List<KeyResponse>
    ): KeyResponse? {
        // 1. Check user-created manual BLE bindings first
        val matchedBinding = getBindings().firstOrNull { binding ->
            val macMatches = !binding.macAddress.isNullOrBlank() &&
                binding.macAddress.equals(macAddress, ignoreCase = true)
            val nameMatches = !binding.deviceName.isNullOrBlank() &&
                binding.deviceName.equals(deviceName, ignoreCase = true)
            macMatches || nameMatches
        }
        if (matchedBinding != null) {
            return availableKeys.firstOrNull {
                it.id == matchedBinding.keyId || it.doorId == matchedBinding.keyId
            } ?: KeyResponse(
                id = matchedBinding.keyId,
                name = matchedBinding.doorName,
                doorId = matchedBinding.keyId
            )
        }

        // 2. Match against server-issued BLE keys
        val matchedBle = findSyncedKeyForDevice(macAddress, deviceName, serviceUuids) ?: return null

        return availableKeys.firstOrNull { key ->
            key.id == matchedBle.id ||
                key.doorId == matchedBle.lockId ||
                (matchedBle.title.isNotBlank() && key.name.contains(matchedBle.title, ignoreCase = true))
        }
    }

    companion object {
        private const val KEY_SYNCED_BLE_KEYS = "synced_ble_keys"
        private const val KEY_BLE_DOOR_BINDINGS = "ble_door_bindings"
    }
}
