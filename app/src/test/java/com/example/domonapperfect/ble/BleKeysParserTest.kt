package com.example.domonapperfect.ble

import com.example.domonapperfect.data.network.BleDoorBinding
import com.example.domonapperfect.data.network.KeyResponse
import com.example.domonapperfect.data.network.StubDomonapApi
import com.example.domonapperfect.data.repository.BleProximityEvaluator
import com.example.domonapperfect.data.repository.BleRepository
import com.example.domonapperfect.data.repository.InMemorySharedPreferences
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BleKeysParserTest {

    @Test
    fun parse_handlesCryptoKeysWrapperAndRootArray() {
        val wrapped = """
            {
              "CryptoKeys": [
                {
                  "id": "ble-1",
                  "title": "Подъезд 2",
                  "lockId": "lock-2",
                  "lock": {
                    "id": "lock-2",
                    "transports": {
                      "bluetoothLe": {
                        "deviceName": "PIK_DOOR_2",
                        "macAddress": "AA:BB:CC:DD:EE:02",
                        "serviceUuid": "0bd51666-e7cb-469b-8e4d-2742f1ba77cc",
                        "charDataUuid": "1111"
                      }
                    }
                  }
                }
              ]
            }
        """.trimIndent()

        val parsedWrapped = BleKeysParser.parse(wrapped)
        assertEquals(1, parsedWrapped.size)
        assertEquals("ble-1", parsedWrapped.first().id)
        assertEquals("AA:BB:CC:DD:EE:02", parsedWrapped.first().macAddress)
        assertEquals("PIK_DOOR_2", parsedWrapped.first().deviceName)

        val rootArray = """[{"id":"ble-2","title":"Калитка","lockId":"lock-9"}]"""
        val parsedArray = BleKeysParser.parse(rootArray)
        assertEquals(1, parsedArray.size)
        assertEquals("lock-9", parsedArray.first().lockId)
    }

    @Test
    fun parse_handlesTransportsArrayFormatFromPikServer() {
        val serverPayload = """
            [
              {
                "id": "ble-arr-1",
                "title": "Подъезд 1",
                "lockId": "lock-a",
                "lock": {
                  "id": "lock-a",
                  "transports": [
                    { "type": 4, "url": "https://api.domonap.ru" },
                    { "type": 1, "macAddress": "DE:AD:BE:EF:00:01", "deviceName": "SAK_001", "serviceUuid": "0bd51666-e7cb-469b-8e4d-2742f1ba77cc" }
                  ]
                }
              },
              {
                "id": "ble-arr-2",
                "title": "Калитка",
                "lockId": "lock-b",
                "lock": {
                  "transports": [
                    { "type": "blueToothLeRayonicsCylinder", "macAddress": "DE:AD:BE:EF:00:02", "deviceName": "RAY_002" }
                  ]
                }
              }
            ]
        """.trimIndent()

        val parsed = BleKeysParser.parse(serverPayload)
        assertEquals(2, parsed.size)
        assertEquals("DE:AD:BE:EF:00:01", parsed[0].macAddress)
        assertEquals("SAK_001", parsed[0].deviceName)
        assertEquals("0bd51666-e7cb-469b-8e4d-2742f1ba77cc", parsed[0].serviceUuid)
        assertEquals("DE:AD:BE:EF:00:02", parsed[1].macAddress)
        assertEquals("RAY_002", parsed[1].deviceName)
    }

    @Test
    fun resolveKeyForDevice_andCooldownEvaluator_workCorrectly() = runBlocking {
        val prefs = InMemorySharedPreferences()
        val api = object : StubDomonapApi() {
            override suspend fun issueAllBleKeys() = okJson(
                """{"cryptoKeys":[{"id":"key-1","title":"Калитка","lockId":"door-1","lock":{"transports":{"bluetoothLe":{"macAddress":"11:22:33:44:55:66"}}}}]}"""
            )
        }
        val repo = BleRepository(api, prefs)
        val synced = repo.syncBleKeysFromServer().getOrThrow()
        assertEquals(1, synced.size)

        val doors = listOf(KeyResponse(id = "key-1", name = "Калитка", doorId = "door-1"))
        val resolvedFromServer = repo.resolveKeyForDevice("11:22:33:44:55:66", null, emptyList(), doors)
        assertEquals("key-1", resolvedFromServer?.id)

        repo.bindDeviceToDoor(
            BleDoorBinding(keyId = "manual-key", doorName = "Подъезд", macAddress = "99:88:77:66:55:44")
        )
        val resolvedManual = repo.resolveKeyForDevice("99:88:77:66:55:44", null, emptyList(), doors)
        assertEquals("manual-key", resolvedManual?.id)

        assertNull(repo.resolveKeyForDevice("00:00:00:00:00:00", "Other", emptyList(), doors))

        val evaluator = BleProximityEvaluator()
        assertFalse(evaluator.shouldTrigger("k1", rssi = -85, rssiThreshold = -70, cooldownSeconds = 20, nowMs = 1000L))
        assertTrue(evaluator.shouldTrigger("k1", rssi = -65, rssiThreshold = -70, cooldownSeconds = 20, nowMs = 2000L))
        assertFalse(evaluator.shouldTrigger("k1", rssi = -60, rssiThreshold = -70, cooldownSeconds = 20, nowMs = 15_000L))
        assertTrue(evaluator.shouldTrigger("k1", rssi = -60, rssiThreshold = -70, cooldownSeconds = 20, nowMs = 23_000L))
    }
}
