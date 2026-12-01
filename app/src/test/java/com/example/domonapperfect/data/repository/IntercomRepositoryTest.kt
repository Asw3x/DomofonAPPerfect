package com.example.domonapperfect.data.repository

import android.content.SharedPreferences
import com.example.domonapperfect.data.network.AuthorizeBody
import com.example.domonapperfect.data.network.ConfirmAuthorizationBody
import com.example.domonapperfect.data.network.DoorKeysRequest
import com.example.domonapperfect.data.network.KeyResponse
import com.example.domonapperfect.data.network.KeyResponseList
import com.example.domonapperfect.data.network.KeyWeightRequest
import com.example.domonapperfect.data.network.OpenRelayDoorRequest
import com.example.domonapperfect.data.network.OpenRelayRequest
import com.example.domonapperfect.data.network.RenameKeyRequest
import com.example.domonapperfect.data.network.StubDomonapApi
import com.example.domonapperfect.data.network.ToggleKeyFavoriteRequest
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class IntercomRepositoryTest {

    @Test
    fun openRelay_succeedsDirectlyByKeyId() = runTest {
        val api = FakeDomonapApi(openByKeyResult = { true }, openByDoorResult = { false })
        val repo = IntercomRepository(api, InMemorySharedPreferences())

        val result = repo.openRelay("key-1")
        assertTrue(result.isSuccess)
        assertEquals(listOf("key-1"), api.keyCalls)
        assertTrue(api.doorCalls.isEmpty())
    }

    @Test
    fun openRelay_fallsBackToCachedDoorIdWhenKeyIdThrows() = runTest {
        val api = FakeDomonapApi(
            keysResult = listOf(KeyResponse(id = "key-1", name = "Подъезд", doorId = "door-99")),
            openByKeyResult = { throw RuntimeException("Not supported") },
            openByDoorResult = { it == "door-99" }
        )
        val repo = IntercomRepository(api, InMemorySharedPreferences())
        repo.getKeys()

        val result = repo.openRelay("key-1")
        assertTrue(result.isSuccess)
        assertEquals(listOf("door-99"), api.doorCalls)
    }

    @Test
    fun openRelay_returnsFailureWhenBothEndpointsReturnFalse() = runTest {
        val api = FakeDomonapApi(openByKeyResult = { false }, openByDoorResult = { false })
        val repo = IntercomRepository(api, InMemorySharedPreferences())

        val result = repo.openRelay("key-1")
        assertTrue(result.isFailure)
    }

    @Test
    fun serverSync_renameWeightAndFavorite_callExpectedEndpoints() = runTest {
        val api = FakeDomonapApi()
        val repo = IntercomRepository(api, InMemorySharedPreferences())

        assertTrue(repo.renameKeyOnServer("k-1", "Парадная").isSuccess)
        assertEquals("k-1" to "Парадная", api.lastRename)

        assertTrue(repo.setKeyWeightOnServer("k-1", 3).isSuccess)
        assertEquals("k-1" to 3, api.lastWeight)

        assertTrue(repo.toggleKeyFavoriteOnServer("k-1").isSuccess)
        assertEquals("k-1", api.lastFavoriteId)
    }
}

internal class FakeDomonapApi(
    private val keysResult: List<KeyResponse> = emptyList(),
    private val openByKeyResult: (String) -> Boolean = { true },
    private val openByDoorResult: (String) -> Boolean = { true },
    private val authorizeResponse: () -> Response<ResponseBody> = {
        Response.success("{}".toResponseBody("application/json".toMediaType()))
    },
    private val confirmResponse: () -> Response<ResponseBody> = {
        Response.success("""{"completeToken":{"accessToken":"tok","refreshToken":"ref"}}""".toResponseBody("application/json".toMediaType()))
    }
) : StubDomonapApi() {
    val keyCalls = mutableListOf<String>()
    val doorCalls = mutableListOf<String>()
    var lastRename: Pair<String, String>? = null
    var lastWeight: Pair<String, Int>? = null
    var lastFavoriteId: String? = null

    override suspend fun authorize(request: AuthorizeBody): Response<ResponseBody> = authorizeResponse()

    override suspend fun confirmAuthorization(body: ConfirmAuthorizationBody): Response<ResponseBody> = confirmResponse()

    override suspend fun openRelayByKeyId(request: OpenRelayRequest): Boolean {
        keyCalls.add(request.keyId)
        return openByKeyResult(request.keyId)
    }

    override suspend fun openRelayByDoorId(request: OpenRelayDoorRequest): Boolean {
        doorCalls.add(request.doorId)
        return openByDoorResult(request.doorId)
    }

    override suspend fun getKeys(request: DoorKeysRequest): Response<KeyResponseList> =
        Response.success(KeyResponseList(keysResult))

    override suspend fun renameKey(request: RenameKeyRequest): Response<ResponseBody> {
        lastRename = request.keyId to request.name
        return okJson()
    }

    override suspend fun setKeyWeight(request: KeyWeightRequest): Response<ResponseBody> {
        lastWeight = request.keyId to request.weight
        return okJson()
    }

    override suspend fun toggleKeyFavorite(request: ToggleKeyFavoriteRequest): Response<ResponseBody> {
        lastFavoriteId = request.keyId
        return okJson()
    }
}

internal class InMemorySharedPreferences : SharedPreferences {
    private val map = mutableMapOf<String, Any?>()

    override fun getAll(): MutableMap<String, *> = map.toMutableMap()
    override fun getString(key: String?, defValue: String?): String? = (map[key] as? String) ?: defValue
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? {
        @Suppress("UNCHECKED_CAST")
        return (map[key] as? MutableSet<String>) ?: defValues
    }
    override fun getInt(key: String?, defValue: Int): Int = (map[key] as? Int) ?: defValue
    override fun getLong(key: String?, defValue: Long): Long = (map[key] as? Long) ?: defValue
    override fun getFloat(key: String?, defValue: Float): Float = (map[key] as? Float) ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean): Boolean = (map[key] as? Boolean) ?: defValue
    override fun contains(key: String?): Boolean = map.containsKey(key)
    override fun edit(): SharedPreferences.Editor = EditorImpl(map)
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

    private class EditorImpl(private val target: MutableMap<String, Any?>) : SharedPreferences.Editor {
        private val pending = mutableMapOf<String, Any?>()
        private var clearAll = false

        override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
            if (key != null) pending[key] = value
        }
        override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = apply {
            if (key != null) pending[key] = values
        }
        override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
            if (key != null) pending[key] = value
        }
        override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
            if (key != null) pending[key] = value
        }
        override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
            if (key != null) pending[key] = value
        }
        override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
            if (key != null) pending[key] = value
        }
        override fun remove(key: String?): SharedPreferences.Editor = apply {
            if (key != null) pending[key] = null
        }
        override fun clear(): SharedPreferences.Editor = apply { clearAll = true }
        override fun commit(): Boolean {
            apply()
            return true
        }
        override fun apply() {
            if (clearAll) target.clear()
            pending.forEach { (k, v) ->
                if (v == null) target.remove(k) else target[k] = v
            }
        }
    }
}
