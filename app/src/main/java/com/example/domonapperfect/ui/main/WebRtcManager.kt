package com.example.domonapperfect.ui.main

import android.content.Context
import android.media.AudioAttributes
import android.util.Log
import com.example.domonapperfect.data.network.NetworkModule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.TimeUnit

class WebRtcManager(
    context: Context,
    private val token: String,
    private val videoUrl: String,
    initialAudioEnabled: Boolean = true
) {
    private val appContext = context.applicationContext
    val eglBase: EglBase = EglBase.create()
    private val peerConnectionFactory: PeerConnectionFactory
    private var peerConnection: PeerConnection? = null

    private val _videoTrack = MutableStateFlow<VideoTrack?>(null)
    val videoTrack: StateFlow<VideoTrack?> = _videoTrack.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = NetworkModule.sharedOkHttpClient.newBuilder()
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var isReleased = false

    @Volatile
    private var isRemoteAudioEnabled = initialAudioEnabled

    @Volatile
    private var remoteAudioTrack: AudioTrack? = null

    init {
        ensureInitialized(appContext)

        val defaultVideoDecoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)
        val audioDeviceModule = JavaAudioDeviceModule.builder(appContext)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setLegacyStreamType(android.media.AudioManager.STREAM_MUSIC)
                    .build()
            )
            .createAudioDeviceModule()

        peerConnectionFactory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioDeviceModule)
            .setVideoDecoderFactory(defaultVideoDecoderFactory)
            .createPeerConnectionFactory()

        audioDeviceModule.release()

        startConnection()
    }

    fun setRemoteAudioEnabled(enabled: Boolean) {
        isRemoteAudioEnabled = enabled
        if (!isReleased) {
            try {
                remoteAudioTrack?.setEnabled(enabled)
            } catch (_: Exception) {
            }
        }
    }

    private fun startConnection() {
        val rtcConfig = PeerConnection.RTCConfiguration(
            listOf(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer())
        ).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }

        peerConnection = peerConnectionFactory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(p0: PeerConnection.IceConnectionState?) {
                Log.d("WebRtcManager", "ICE State: $p0")
            }

            override fun onIceConnectionReceivingChange(p0: Boolean) {}
            override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidate(p0: IceCandidate?) {}
            override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {
                if (isReleased || stream == null) return
                stream.videoTracks?.firstOrNull()?.let { track ->
                    if (_videoTrack.value == null) _videoTrack.value = track
                }
                stream.audioTracks?.firstOrNull()?.let { track ->
                    remoteAudioTrack = track
                    track.setEnabled(isRemoteAudioEnabled)
                }
            }

            override fun onRemoveStream(p0: MediaStream?) {}
            override fun onDataChannel(p0: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                if (isReleased) return
                when (val track = receiver?.track()) {
                    is VideoTrack -> _videoTrack.value = track
                    is AudioTrack -> {
                        remoteAudioTrack = track
                        track.setEnabled(isRemoteAudioEnabled)
                    }
                }
            }
        })

        // Official Domonap WHEP player is strictly RECV_ONLY (two-way talkback goes over SIP)
        peerConnection?.addTransceiver(
            MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO,
            RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY)
        )
        peerConnection?.addTransceiver(
            MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
            RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY)
        )

        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        }

        peerConnection?.createOffer(object : SdpObserver {
            override fun onCreateSuccess(offer: SessionDescription?) {
                if (isReleased || offer == null) return
                peerConnection?.setLocalDescription(object : SdpObserver {
                    override fun onCreateSuccess(p0: SessionDescription?) {}
                    override fun onSetSuccess() {
                        if (!isReleased) {
                            sendOfferToWhep(offer)
                        }
                    }

                    override fun onCreateFailure(p0: String?) {}
                    override fun onSetFailure(err: String?) {
                        Log.e("WebRtcManager", "setLocalDescription failed: $err")
                        _error.value = "Ошибка WebRTC (SDP)"
                    }
                }, offer)
            }

            override fun onSetSuccess() {}
            override fun onCreateFailure(err: String?) {
                Log.e("WebRtcManager", "createOffer failed: $err")
                _error.value = "Не удалось создать WebRTC offer"
            }

            override fun onSetFailure(p0: String?) {}
        }, constraints)
    }

    private fun sendOfferToWhep(offer: SessionDescription) {
        scope.launch {
            try {
                if (isReleased) return@launch
                val normalizedBase = videoUrl.trimEnd('/')
                val whepUrl = if (normalizedBase.endsWith("/whep", ignoreCase = true)) {
                    normalizedBase
                } else {
                    "$normalizedBase/whep"
                }

                val request = Request.Builder()
                    .url(whepUrl)
                    .post(offer.description.toRequestBody("application/sdp".toMediaType()))
                    .header("Authorization", "Bearer $token")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (isReleased) return@launch
                    if (!response.isSuccessful) {
                        Log.e("WebRtcManager", "WHEP Error: ${response.code} ${response.message}")
                        _error.value = "Видеопоток недоступен (${response.code})"
                        return@launch
                    }
                    val answerSdp = response.body?.string()
                    if (!answerSdp.isNullOrEmpty() && !isReleased) {
                        val answer = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
                        peerConnection?.setRemoteDescription(object : SdpObserver {
                            override fun onCreateSuccess(p0: SessionDescription?) {}
                            override fun onSetSuccess() {
                                Log.d("WebRtcManager", "Remote desc set successfully")
                            }

                            override fun onCreateFailure(p0: String?) {}
                            override fun onSetFailure(err: String?) {
                                Log.e("WebRtcManager", "setRemoteDescription failed: $err")
                                _error.value = "Ошибка установки видеопотока"
                            }
                        }, answer)
                    }
                }
            } catch (e: Exception) {
                if (!isReleased) {
                    Log.e("WebRtcManager", "WHEP Exception: ${e.message}")
                    _error.value = "Ошибка подключения к камере"
                }
            }
        }
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        scope.cancel()
        _videoTrack.value = null
        remoteAudioTrack = null
        try {
            peerConnection?.close()
            peerConnection?.dispose()
        } catch (_: Exception) {
        }
        try {
            peerConnectionFactory.dispose()
        } catch (_: Exception) {
        }
        try {
            eglBase.release()
        } catch (_: Exception) {
        }
    }

    companion object {
        @Volatile
        private var isFactoryInitialized = false

        private fun ensureInitialized(context: Context) {
            if (isFactoryInitialized) return
            synchronized(this) {
                if (!isFactoryInitialized) {
                    PeerConnectionFactory.initialize(
                        PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                            .setEnableInternalTracer(false)
                            .createInitializationOptions()
                    )
                    isFactoryInitialized = true
                }
            }
        }
    }
}
