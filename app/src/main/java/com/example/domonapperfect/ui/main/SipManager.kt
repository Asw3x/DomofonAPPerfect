package com.example.domonapperfect.ui.main

import android.content.Context
import android.telecom.CallAudioState
import android.util.Log
import com.example.domonapperfect.BuildConfig
import com.example.domonapperfect.SipCredentials
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.linphone.core.AudioDevice
import org.linphone.core.Call
import org.linphone.core.Core
import org.linphone.core.CoreListenerStub
import org.linphone.core.Factory
import org.linphone.core.RegistrationState
import org.linphone.core.TransportType
import java.util.concurrent.Executors

enum class SipCallUiState {
    IDLE,
    REGISTERING,
    RINGING,
    CONNECTING,
    CONNECTED,
    ERROR
}

class SipManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val coreDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val coreScope = CoroutineScope(SupervisorJob() + coreDispatcher)

    private var core: Core? = null
    private var currentCall: Call? = null
    private var iterateJob: Job? = null

    @Volatile
    private var isCoreStarted = false

    @Volatile
    private var pendingAutoAccept = false

    private val _callState = MutableStateFlow(SipCallUiState.IDLE)
    val callState: StateFlow<SipCallUiState> = _callState.asStateFlow()

    private val _isMicMuted = MutableStateFlow(false)
    val isMicMuted: StateFlow<Boolean> = _isMicMuted.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(true)
    val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val coreListener = object : CoreListenerStub() {
        override fun onAccountRegistrationStateChanged(
            c: Core,
            account: org.linphone.core.Account,
            state: RegistrationState,
            message: String
        ) {
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "SIP Reg state: $state ($message)")
            }
            if (state == RegistrationState.Failed) {
                _lastError.value = "Ошибка регистрации SIP: $message"
                if (_callState.value == SipCallUiState.REGISTERING) {
                    _callState.value = SipCallUiState.ERROR
                }
            }
        }

        override fun onAudioDevicesListUpdated(c: Core) {
            applyPreferredAudioRoute(c, c.currentCall ?: c.calls.firstOrNull())
        }

        override fun onCallStateChanged(
            c: Core,
            call: Call,
            state: Call.State,
            message: String
        ) {
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Call state: $state ($message)")
            }

            when (state) {
                Call.State.IncomingReceived -> {
                    currentCall = call
                    _lastError.value = null
                    _callState.value = SipCallUiState.RINGING
                    if (pendingAutoAccept) {
                        pendingAutoAccept = false
                        acceptCurrentCall(c, call)
                    }
                }

                Call.State.Connected, Call.State.StreamsRunning -> {
                    currentCall = call
                    _callState.value = SipCallUiState.CONNECTED
                    applyPreferredAudioRoute(c, call)
                }

                Call.State.Error -> {
                    if (currentCall == null || currentCall == call) {
                        currentCall = null
                        pendingAutoAccept = false
                        _lastError.value = message.ifBlank { "Ошибка SIP-вызова" }
                        _callState.value = SipCallUiState.ERROR
                    }
                }

                Call.State.End, Call.State.Released -> {
                    if (currentCall == null || currentCall == call) {
                        currentCall = null
                        pendingAutoAccept = false
                        _isMicMuted.value = false
                        _callState.value = SipCallUiState.IDLE
                    }
                }

                else -> {}
            }
        }
    }

    fun startCore(sip: SipCredentials) {
        coreScope.launch {
            try {
                val activeState = currentCall?.state
                if (isCoreStarted && (activeState == Call.State.IncomingReceived ||
                        activeState == Call.State.Connected ||
                        activeState == Call.State.StreamsRunning)
                ) {
                    return@launch
                }

                _lastError.value = null
                _callState.value = SipCallUiState.REGISTERING
                _isMicMuted.value = false

                val factory = Factory.instance()
                if (BuildConfig.DEBUG) {
                    @Suppress("DEPRECATION")
                    factory.setDebugMode(true, "LinphoneSip")
                }

                val coreInstance = core ?: factory.createCore("", "", appContext).also { core = it }
                coreInstance.removeListener(coreListener)
                if (!isCoreStarted) {
                    coreInstance.start()
                    isCoreStarted = true
                }

                configureCore(coreInstance, sip)
                coreInstance.addListener(coreListener)
                startIterateLoop()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start Linphone Core", e)
                _lastError.value = e.message ?: "Не удалось запустить SIP"
                _callState.value = SipCallUiState.ERROR
            }
        }
    }

    private fun configureCore(coreInstance: Core, sip: SipCredentials) {
        // Audio configuration matching official Domonap SipCallProvider
        coreInstance.ringback = null
        coreInstance.ring = null
        coreInstance.isNativeRingingEnabled = false
        coreInstance.setRingDuringIncomingEarlyMedia(false)
        coreInstance.audioPort = -1
        coreInstance.isEchoLimiterEnabled = true
        coreInstance.isEchoCancellationEnabled = false

        // Video configuration
        coreInstance.videoPort = -1
        coreInstance.isVideoDisplayEnabled = true
        coreInstance.isVideoCaptureEnabled = true
        coreInstance.videoDevicesList.firstOrNull { it == "StaticImage: Static picture" }?.let {
            coreInstance.setVideoDevice(it)
        }
        coreInstance.videoPayloadTypes.forEach { payload ->
            payload.enable(payload.mimeType == "H264")
        }

        // Other
        coreInstance.useInfoForDtmf = false
        coreInstance.useRfc2833ForDtmf = false
        coreInstance.isPushNotificationEnabled = false

        // Account setup
        try {
            coreInstance.clearAllAuthInfo()
            coreInstance.clearAccounts()
        } catch (_: Exception) {
        }

        val factory = Factory.instance()
        val authInfo = factory.createAuthInfo(
            sip.account,
            null,
            sip.password,
            null,
            null,
            "${sip.domain}:${sip.port}",
            null
        )
        coreInstance.addAuthInfo(authInfo)

        val accountParams = coreInstance.createAccountParams()
        val identity = factory.createAddress("sip:${sip.account}@${sip.domain}")
        val server = factory.createAddress("sip:${sip.domain}:${sip.port};transport=tcp")?.apply {
            transport = TransportType.Tcp
        }
        accountParams.identityAddress = identity
        accountParams.serverAddress = server
        accountParams.isRegisterEnabled = true

        val account = coreInstance.createAccount(accountParams)
        coreInstance.addAccount(account)
        coreInstance.defaultAccount = account
    }

    private fun startIterateLoop() {
        iterateJob?.cancel()
        iterateJob = coreScope.launch {
            while (isActive && isCoreStarted) {
                try {
                    core?.iterate()
                } catch (_: Exception) {
                }
                delay(20L)
            }
        }
    }

    fun acceptCall() {
        coreScope.launch {
            val coreInstance = core
            val call = currentCall ?: coreInstance?.currentCall ?: coreInstance?.calls?.firstOrNull()
            if (coreInstance != null && isCoreStarted && call != null) {
                pendingAutoAccept = false
                acceptCurrentCall(coreInstance, call)
            } else {
                pendingAutoAccept = true
                _callState.value = SipCallUiState.CONNECTING
            }
        }
    }

    private fun acceptCurrentCall(coreInstance: Core, call: Call) {
        try {
            coreInstance.audioPayloadTypes.forEach { it.enable(true) }
            coreInstance.isMicEnabled = true

            val params = coreInstance.createCallParams(call)?.apply {
                isVideoEnabled = true
                isAudioEnabled = true
                isEarlyMediaSendingEnabled = false
                isAudioMulticastEnabled = true
            }
            if (params != null) {
                call.acceptWithParams(params)
            } else {
                call.accept()
            }
            call.microphoneMuted = false
            _isMicMuted.value = false
            _callState.value = SipCallUiState.CONNECTING
            applyPreferredAudioRoute(coreInstance, call)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to accept SIP call", e)
            _lastError.value = e.message ?: "Не удалось принять вызов"
            _callState.value = SipCallUiState.ERROR
        }
    }

    fun toggleMicrophone() {
        setMicrophoneMuted(!_isMicMuted.value)
    }

    fun setMicrophoneMuted(muted: Boolean) {
        coreScope.launch {
            try {
                val coreInstance = core ?: return@launch
                val call = currentCall ?: coreInstance.currentCall ?: coreInstance.calls.firstOrNull()
                call?.microphoneMuted = muted
                coreInstance.isMicEnabled = !muted
                _isMicMuted.value = muted
            } catch (e: Exception) {
                Log.e(TAG, "Failed to toggle microphone", e)
            }
        }
    }

    fun toggleSpeaker() {
        setSpeakerEnabled(!_isSpeakerOn.value)
    }

    fun setSpeakerEnabled(enabled: Boolean) {
        coreScope.launch {
            val coreInstance = core ?: return@launch
            val call = currentCall ?: coreInstance.currentCall ?: coreInstance.calls.firstOrNull()
            _isSpeakerOn.value = enabled
            if (enabled) {
                routeAudioTo(coreInstance, call, listOf(AudioDevice.Type.Speaker), isOutput = true)
            } else {
                routeAudioTo(coreInstance, call, listOf(AudioDevice.Type.Earpiece), isOutput = true)
            }
            routeAudioTo(coreInstance, call, listOf(AudioDevice.Type.Microphone), isOutput = false)
        }
    }

    @Suppress("DEPRECATION")
    fun syncAudioRouteFromTelecom(route: Int, isMuted: Boolean) {
        coreScope.launch {
            val coreInstance = core ?: return@launch
            val call = currentCall ?: coreInstance.currentCall ?: coreInstance.calls.firstOrNull()
            try {
                call?.microphoneMuted = isMuted
                coreInstance.isMicEnabled = !isMuted
                _isMicMuted.value = isMuted
            } catch (_: Exception) {
            }

            when (route) {
                CallAudioState.ROUTE_BLUETOOTH -> {
                    _isSpeakerOn.value = false
                    routeAudioTo(coreInstance, call, listOf(AudioDevice.Type.Bluetooth), isOutput = true)
                    routeAudioTo(coreInstance, call, listOf(AudioDevice.Type.Bluetooth, AudioDevice.Type.Microphone), isOutput = false)
                }

                CallAudioState.ROUTE_WIRED_HEADSET -> {
                    _isSpeakerOn.value = false
                    routeAudioTo(coreInstance, call, listOf(AudioDevice.Type.Headset, AudioDevice.Type.Headphones), isOutput = true)
                    routeAudioTo(coreInstance, call, listOf(AudioDevice.Type.Headset, AudioDevice.Type.Headphones, AudioDevice.Type.Microphone), isOutput = false)
                }

                CallAudioState.ROUTE_SPEAKER -> {
                    _isSpeakerOn.value = true
                    routeAudioTo(coreInstance, call, listOf(AudioDevice.Type.Speaker), isOutput = true)
                    routeAudioTo(coreInstance, call, listOf(AudioDevice.Type.Microphone), isOutput = false)
                }

                else -> {
                    _isSpeakerOn.value = false
                    routeAudioTo(coreInstance, call, listOf(AudioDevice.Type.Earpiece), isOutput = true)
                    routeAudioTo(coreInstance, call, listOf(AudioDevice.Type.Microphone), isOutput = false)
                }
            }
        }
    }

    private fun applyPreferredAudioRoute(coreInstance: Core, call: Call?) {
        val devices = coreInstance.extendedAudioDevices
        val hasBluetooth = devices.any {
            it.type == AudioDevice.Type.Bluetooth && it.hasCapability(AudioDevice.Capabilities.CapabilityPlay)
        }
        val hasHeadset = devices.any {
            (it.type == AudioDevice.Type.Headset || it.type == AudioDevice.Type.Headphones) &&
                it.hasCapability(AudioDevice.Capabilities.CapabilityPlay)
        }

        when {
            hasBluetooth -> {
                routeAudioTo(coreInstance, call, listOf(AudioDevice.Type.Bluetooth), isOutput = true)
                routeAudioTo(coreInstance, call, listOf(AudioDevice.Type.Bluetooth, AudioDevice.Type.Microphone), isOutput = false)
                _isSpeakerOn.value = false
            }

            hasHeadset -> {
                routeAudioTo(coreInstance, call, listOf(AudioDevice.Type.Headset, AudioDevice.Type.Headphones), isOutput = true)
                routeAudioTo(coreInstance, call, listOf(AudioDevice.Type.Headset, AudioDevice.Type.Headphones, AudioDevice.Type.Microphone), isOutput = false)
                _isSpeakerOn.value = false
            }

            _isSpeakerOn.value -> {
                routeAudioTo(coreInstance, call, listOf(AudioDevice.Type.Speaker), isOutput = true)
                routeAudioTo(coreInstance, call, listOf(AudioDevice.Type.Microphone), isOutput = false)
            }

            else -> {
                routeAudioTo(coreInstance, call, listOf(AudioDevice.Type.Earpiece), isOutput = true)
                routeAudioTo(coreInstance, call, listOf(AudioDevice.Type.Microphone), isOutput = false)
            }
        }
    }

    private fun routeAudioTo(
        coreInstance: Core,
        call: Call?,
        types: List<AudioDevice.Type>,
        isOutput: Boolean
    ) {
        try {
            val capability = if (isOutput) {
                AudioDevice.Capabilities.CapabilityPlay
            } else {
                AudioDevice.Capabilities.CapabilityRecord
            }
            val device = coreInstance.extendedAudioDevices.firstOrNull {
                it.type in types && it.hasCapability(capability)
            } ?: return

            if (call != null) {
                if (isOutput) {
                    call.outputAudioDevice = null
                    call.outputAudioDevice = device
                } else {
                    call.inputAudioDevice = null
                    call.inputAudioDevice = device
                }
            } else {
                if (isOutput) {
                    coreInstance.outputAudioDevice = null
                    coreInstance.outputAudioDevice = device
                } else {
                    coreInstance.inputAudioDevice = null
                    coreInstance.inputAudioDevice = device
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Audio routing failed: ${e.message}")
        }
    }

    fun endCall() {
        destroyCall()
    }

    fun destroyCall() {
        coreScope.launch {
            pendingAutoAccept = false
            currentCall = null
            _isMicMuted.value = false
            _callState.value = SipCallUiState.IDLE
            _lastError.value = null
            isCoreStarted = false
            iterateJob?.cancel()
            iterateJob = null

            val coreInstance = core ?: return@launch
            try {
                coreInstance.terminateAllCalls()
            } catch (_: Exception) {
            }
            try {
                coreInstance.removeListener(coreListener)
                coreInstance.defaultAccount?.let { account ->
                    val cloned = account.params.clone()
                    cloned.isRegisterEnabled = false
                    account.params = cloned
                    coreInstance.removeAccount(account)
                }
                coreInstance.clearAccounts()
                coreInstance.clearAllAuthInfo()
            } catch (_: Exception) {
            }
            try {
                coreInstance.stop()
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        private const val TAG = "SipManager"

        @Volatile
        private var INSTANCE: SipManager? = null

        fun getInstance(context: Context): SipManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SipManager(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
