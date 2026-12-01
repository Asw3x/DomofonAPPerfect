@file:Suppress("DEPRECATION")

package com.example.domonapperfect.telecom

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telecom.CallAudioState
import android.telecom.Connection
import android.telecom.ConnectionRequest
import android.telecom.ConnectionService
import android.telecom.DisconnectCause
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.domonapperfect.BuildConfig
import com.example.domonapperfect.CallData
import com.example.domonapperfect.CallManager
import com.example.domonapperfect.DomonapApplication
import com.example.domonapperfect.FloatingCallService
import com.example.domonapperfect.SipCredentials
import com.example.domonapperfect.ui.main.SipManager

class IntercomConnectionService : ConnectionService() {

    override fun onCreateIncomingConnection(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?
    ): Connection {
        val extras = request?.extras?.getBundle(TelecomManager.EXTRA_INCOMING_CALL_EXTRAS)
            ?: request?.extras?.getBundle("domonap_extras")
            ?: request?.extras

        val fallbackCall = CallManager.incomingCall.value
        val doorId = extras?.getString(TelecomCallBridge.EXTRA_DOOR_ID) ?: fallbackCall?.doorId ?: "door"
        val callId = extras?.getString(TelecomCallBridge.EXTRA_CALL_ID) ?: fallbackCall?.callId
        val address = extras?.getString(TelecomCallBridge.EXTRA_ADDRESS) ?: fallbackCall?.address
        val webrtcUrl = extras?.getString(TelecomCallBridge.EXTRA_WEBRTC_URL) ?: fallbackCall?.webrtcVideoUrl
        val videoPreview = extras?.getString(TelecomCallBridge.EXTRA_VIDEO_PREVIEW) ?: fallbackCall?.videoPreview

        val sipAccount = extras?.getString(TelecomCallBridge.EXTRA_SIP_ACCOUNT)
        val sipPassword = extras?.getString(TelecomCallBridge.EXTRA_SIP_PASSWORD)
        val sipDomain = extras?.getString(TelecomCallBridge.EXTRA_SIP_DOMAIN)
        val sipPort = extras?.getString(TelecomCallBridge.EXTRA_SIP_PORT)

        val sipCreds = if (!sipAccount.isNullOrBlank() &&
            !sipPassword.isNullOrBlank() &&
            !sipDomain.isNullOrBlank() &&
            !sipPort.isNullOrBlank()
        ) {
            SipCredentials(sipAccount, sipPassword, sipDomain, sipPort)
        } else {
            fallbackCall?.sipCredentials
        }

        val callData = CallData(
            doorId = doorId,
            callId = callId,
            address = address,
            webrtcVideoUrl = webrtcUrl,
            videoPreview = videoPreview,
            sipCredentials = sipCreds
        )

        val connection = IntercomCallConnection(callData, applicationContext).apply {
            setRinging()
            setInitialized()
        }
        TelecomCallBridge.onConnectionCreated(connection)
        return connection
    }

    override fun onCreateIncomingConnectionFailed(
        connectionManagerPhoneAccount: PhoneAccountHandle?,
        request: ConnectionRequest?
    ) {
        if (BuildConfig.DEBUG) {
            Log.w("IntercomConnectionSvc", "onCreateIncomingConnectionFailed -> fallback UI")
        }
        TelecomCallBridge.disconnect(DisconnectCause.ERROR)
        val callData = CallManager.incomingCall.value ?: return
        TelecomCallBridge.showIncomingCallUi(applicationContext, callData)
    }
}

class IntercomCallConnection(
    val callData: CallData,
    private val appContext: Context
) : Connection() {

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            connectionProperties = PROPERTY_SELF_MANAGED
        }
        connectionCapabilities = CAPABILITY_MUTE
        audioModeIsVoip = true
        setAddress(Uri.fromParts("sip", callData.doorId, null), TelecomManager.PRESENTATION_ALLOWED)
        setCallerDisplayName(
            callData.address?.takeIf { it.isNotBlank() } ?: "Домофон",
            TelecomManager.PRESENTATION_ALLOWED
        )
    }

    override fun onShowIncomingCallUi() {
        val app = appContext as? DomonapApplication
        val notificationOnly = app?.settingsRepository?.isCallNotificationOnly() == true
        TelecomCallBridge.showIncomingCallUi(
            context = appContext,
            callData = callData,
            doorName = callData.address,
            notificationOnly = notificationOnly
        )
    }

    override fun onAnswer() {
        onAnswer(0)
    }

    override fun onAnswer(videoState: Int) {
        setActive()
        val hasMic = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            callData.sipCredentials?.let { SipManager.getInstance(appContext).startCore(it) }
            SipManager.getInstance(appContext).acceptCall()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val supported = TelecomCallBridge.supportedAudioRoutes.value
            if ((supported and CallAudioState.ROUTE_BLUETOOTH) != 0) {
                setAudioRoute(CallAudioState.ROUTE_BLUETOOTH)
            } else {
                setAudioRoute(CallAudioState.ROUTE_SPEAKER)
            }
        }
    }

    override fun onReject() {
        finishCall(DisconnectCause.REJECTED)
        cleanupAppCallState()
    }

    override fun onDisconnect() {
        finishCall(DisconnectCause.LOCAL)
        cleanupAppCallState()
    }

    override fun onAbort() {
        finishCall(DisconnectCause.CANCELED)
        cleanupAppCallState()
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onCallAudioStateChanged(state: CallAudioState?) {
        if (state == null) return
        TelecomCallBridge.onConnectionAudioStateChanged(state.route, state.supportedRouteMask)
        SipManager.getInstance(appContext).syncAudioRouteFromTelecom(state.route, state.isMuted)
    }

    internal fun finishCall(causeCode: Int) {
        if (state != STATE_DISCONNECTED) {
            setDisconnected(DisconnectCause(causeCode))
        }
        TelecomCallBridge.onConnectionDestroyed(this)
        destroy()
    }

    private fun cleanupAppCallState() {
        SipManager.getInstance(appContext).destroyCall()
        val app = appContext as? DomonapApplication
        if (app != null) {
            CallManager.notifyCallEndedAsync(app.intercomRepository, callData.callId)
        }
        CallManager.rejectCall()
        runCatching { appContext.stopService(Intent(appContext, FloatingCallService::class.java)) }
    }
}
