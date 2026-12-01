package com.example.domonapperfect

import android.app.Application
import android.content.Context
import com.example.domonapperfect.ble.BleProximityManager
import com.example.domonapperfect.data.network.DeviceInfoHelper
import com.example.domonapperfect.data.network.NetworkModule
import com.example.domonapperfect.data.repository.AuthRepository
import com.example.domonapperfect.data.repository.BleRepository
import com.example.domonapperfect.data.repository.CamerasRepository
import com.example.domonapperfect.data.repository.FaceIdRepository
import com.example.domonapperfect.data.repository.IntercomRepository
import com.example.domonapperfect.data.repository.InvitationsRepository
import com.example.domonapperfect.data.repository.SettingsRepository
import com.example.domonapperfect.data.repository.TicketsRepository
import com.example.domonapperfect.data.security.KeystoreTokenStore
import kotlinx.coroutines.runBlocking

class DomonapApplication : Application() {

    lateinit var settingsRepository: SettingsRepository
    lateinit var authRepository: AuthRepository
    lateinit var intercomRepository: IntercomRepository
    lateinit var ticketsRepository: TicketsRepository
    lateinit var invitationsRepository: InvitationsRepository
    lateinit var camerasRepository: CamerasRepository
    lateinit var faceIdRepository: FaceIdRepository
    lateinit var bleRepository: BleRepository
    lateinit var bleProximityManager: BleProximityManager

    override fun onCreate() {
        super.onCreate()

        settingsRepository = SettingsRepository(this)
        val tokenStore = KeystoreTokenStore(this)

        authRepository = AuthRepository(
            api = NetworkModule.domonapApi,
            tokenStore = tokenStore
        )

        NetworkModule.init(
            instanceIdProvider = { settingsRepository.getInstanceId() },
            deviceInfoProvider = { DeviceInfoHelper.buildJson(settingsRepository.getInstanceId()) },
            tokenProvider = { authRepository.token },
            onRefreshToken = { runBlocking { authRepository.tryRefreshToken() } },
            onUnauthorized = { authRepository.logout() }
        )

        val customPrefs = getSharedPreferences("domonap_custom", Context.MODE_PRIVATE)
        intercomRepository = IntercomRepository(api = NetworkModule.domonapApi, prefs = customPrefs)
        ticketsRepository = TicketsRepository(api = NetworkModule.domonapApi)
        invitationsRepository = InvitationsRepository(api = NetworkModule.domonapApi)
        camerasRepository = CamerasRepository(api = NetworkModule.domonapApi)
        faceIdRepository = FaceIdRepository(api = NetworkModule.domonapApi)
        bleRepository = BleRepository(api = NetworkModule.domonapApi, prefs = customPrefs)
        bleProximityManager = BleProximityManager(
            context = this,
            bleRepository = bleRepository,
            intercomRepository = intercomRepository,
            settingsRepository = settingsRepository
        )
    }
}
