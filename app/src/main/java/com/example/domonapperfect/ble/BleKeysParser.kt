package com.example.domonapperfect.ble

import com.example.domonapperfect.data.network.BleKeyInfo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

object BleKeysParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(rawJson: String): List<BleKeyInfo> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) return emptyList()

        val root = runCatching { json.parseToJsonElement(trimmed) }.getOrNull() ?: return emptyList()
        val arrayElement: JsonArray? = when (root) {
            is JsonArray -> root
            is JsonObject -> (root.findIgnoreCase("cryptoKeys") as? JsonArray)
            else -> null
        }

        if (arrayElement == null) return emptyList()

        return arrayElement.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val id = obj.stringIgnoreCase("id") ?: obj.stringIgnoreCase("compositeKeyId") ?: return@mapNotNull null
            val title = obj.stringIgnoreCase("title") ?: ""
            val lockObj = obj.findIgnoreCase("lock") as? JsonObject
            val lockId = obj.stringIgnoreCase("lockId")
                ?: lockObj?.stringIgnoreCase("id")
                ?: ""

            val bleObj = extractBleTransport(lockObj?.findIgnoreCase("transports"))

            val deviceName = bleObj?.stringIgnoreCase("deviceName") ?: obj.stringIgnoreCase("deviceName")
            val macAddress = bleObj?.stringIgnoreCase("macAddress") ?: obj.stringIgnoreCase("macAddress")
            val serviceUuid = bleObj?.stringIgnoreCase("serviceUuid") ?: obj.stringIgnoreCase("serviceUuid")
            val charDataUuid = bleObj?.stringIgnoreCase("charDataUuid") ?: obj.stringIgnoreCase("charDataUuid")

            BleKeyInfo(
                id = id,
                title = title,
                lockId = lockId,
                deviceName = deviceName,
                macAddress = macAddress,
                serviceUuid = serviceUuid,
                charDataUuid = charDataUuid
            )
        }
    }

    private fun extractBleTransport(transportsEl: JsonElement?): JsonObject? {
        return when (transportsEl) {
            is JsonArray -> {
                val objects = transportsEl.mapNotNull { it as? JsonObject }
                // Match official TransportDto.TransportsType:
                // 1 = blueToothLe, 7 = blueToothLeRayonicsCylinder, 2 = blueTooth
                val preferred = objects.firstOrNull { tr ->
                    val typeVal = tr.stringIgnoreCase("type")
                    typeVal.equals("blueToothLe", ignoreCase = true) ||
                        typeVal.equals("ble", ignoreCase = true) ||
                        typeVal.equals("blueToothLeRayonicsCylinder", ignoreCase = true) ||
                        typeVal.equals("blueTooth", ignoreCase = true) ||
                        typeVal == "1" ||
                        typeVal == "7" ||
                        typeVal == "2"
                }
                preferred ?: objects.firstOrNull { tr ->
                    tr.stringIgnoreCase("macAddress") != null ||
                        tr.stringIgnoreCase("deviceName") != null ||
                        tr.stringIgnoreCase("serviceUuid") != null
                }
            }

            is JsonObject -> {
                (transportsEl.findIgnoreCase("bluetoothLe") as? JsonObject)
                    ?: (transportsEl.findIgnoreCase("ble") as? JsonObject)
                    ?: (transportsEl.findIgnoreCase("bluetooth") as? JsonObject)
            }

            else -> null
        }
    }

    private fun JsonObject.findIgnoreCase(key: String): JsonElement? {
        return entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
    }

    private fun JsonObject.stringIgnoreCase(key: String): String? {
        val primitive = findIgnoreCase(key)?.jsonPrimitive ?: return null
        return primitive.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }
    }
}
