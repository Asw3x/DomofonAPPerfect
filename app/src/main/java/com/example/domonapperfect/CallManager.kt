package com.example.domonapperfect

import com.example.domonapperfect.data.repository.IntercomRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SipCredentials(
    val account: String,
    val password: String,
    val domain: String,
    val port: String
)

data class CallData(
    val doorId: String,
    val callId: String?,
    val address: String? = null,
    val webrtcVideoUrl: String? = null,
    val videoPreview: String? = null,
    val sipCredentials: SipCredentials? = null
)

object CallManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _incomingCall = MutableStateFlow<CallData?>(null)
    val incomingCall = _incomingCall.asStateFlow()

    private val _closeCountdownSeconds = MutableStateFlow<Int?>(null)
    val closeCountdownSeconds = _closeCountdownSeconds.asStateFlow()

    private var timerJob: Job? = null
    private var countdownJob: Job? = null

    @Volatile
    private var lastOpenedDoorId: String? = null

    @Volatile
    private var lastOpenedTime: Long = 0L

    fun markDoorOpened(doorId: String) {
        lastOpenedDoorId = doorId
        lastOpenedTime = System.currentTimeMillis()
    }

    fun isRecentlyOpened(doorId: String): Boolean {
        return doorId == lastOpenedDoorId && System.currentTimeMillis() - lastOpenedTime < 15_000L
    }

    fun setIncomingCall(
        doorId: String,
        callId: String? = null,
        address: String? = null,
        webrtcVideoUrl: String? = null,
        videoPreview: String? = null,
        sipCredentials: SipCredentials? = null
    ) {
        if (isRecentlyOpened(doorId)) return

        timerJob?.cancel()
        countdownJob?.cancel()
        _closeCountdownSeconds.value = null

        val call = CallData(
            doorId = doorId,
            callId = callId,
            address = address,
            webrtcVideoUrl = webrtcVideoUrl,
            videoPreview = videoPreview,
            sipCredentials = sipCredentials
        )
        _incomingCall.value = call

        timerJob = scope.launch {
            delay(60_000L)
            if (_incomingCall.value == call) {
                _incomingCall.value = null
            }
        }
    }

    fun startPostOpenCountdown(delaySeconds: Int) {
        if (delaySeconds <= 0) {
            acceptCall()
            return
        }
        if (countdownJob?.isActive == true) return

        timerJob?.cancel()
        countdownJob = scope.launch {
            for (sec in delaySeconds downTo 1) {
                _closeCountdownSeconds.value = sec
                delay(1_000L)
            }
            acceptCall()
        }
    }

    fun notifyCallEndedAsync(intercomRepository: IntercomRepository, callId: String?) {
        if (callId.isNullOrBlank()) return
        scope.launch(Dispatchers.IO) {
            intercomRepository.notifyCallEnded(callId)
        }
    }

    fun acceptCall() {
        timerJob?.cancel()
        countdownJob?.cancel()
        _closeCountdownSeconds.value = null
        _incomingCall.value = null
    }

    fun rejectCall() {
        timerJob?.cancel()
        countdownJob?.cancel()
        _closeCountdownSeconds.value = null
        _incomingCall.value = null
    }
}
