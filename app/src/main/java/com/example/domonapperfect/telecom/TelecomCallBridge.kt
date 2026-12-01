@file:Suppress("DEPRECATION")

package com.example.domonapperfect.telecom

import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.telecom.CallAudioState
import android.telecom.DisconnectCause
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.domonapperfect.BuildConfig
import com.example.domonapperfect.CallData
import com.example.domonapperfect.FloatingCallService
import com.example.domonapperfect.MainActivity
import com.example.domonapperfect.OpenDoorReceiver
import com.example.domonapperfect.R
import com.example.domonapperfect.ui.main.SipManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object TelecomCallBridge {

    private const val TAG = "TelecomCallBridge"
    private const val ACCOUNT_ID = "domonap_intercom_account"

    const val EXTRA_DOOR_ID = "telecom_door_id"
    const val EXTRA_CALL_ID = "telecom_call_id"
    const val EXTRA_ADDRESS = "telecom_address"
    const val EXTRA_WEBRTC_URL = "telecom_webrtc_url"
    const val EXTRA_VIDEO_PREVIEW = "telecom_video_preview"
    const val EXTRA_SIP_ACCOUNT = "telecom_sip_account"
    const val EXTRA_SIP_PASSWORD = "telecom_sip_password"
    const val EXTRA_SIP_DOMAIN = "telecom_sip_domain"
    const val EXTRA_SIP_PORT = "telecom_sip_port"

    @Volatile
    var activeConnection: IntercomCallConnection? = null

    private val _isCallRegistered = MutableStateFlow(false)
    val isCallRegistered: StateFlow<Boolean> = _isCallRegistered.asStateFlow()

    private val _currentAudioRoute = MutableStateFlow(CallAudioState.ROUTE_SPEAKER)
    val currentAudioRoute: StateFlow<Int> = _currentAudioRoute.asStateFlow()

    private val _supportedAudioRoutes = MutableStateFlow(
        CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_SPEAKER
    )
    val supportedAudioRoutes: StateFlow<Int> = _supportedAudioRoutes.asStateFlow()

    private val _isUiShownForActiveCall = MutableStateFlow(false)

    fun getPhoneAccountHandle(context: Context): PhoneAccountHandle {
        return PhoneAccountHandle(
            ComponentName(context.applicationContext, IntercomConnectionService::class.java),
            ACCOUNT_ID
        )
    }

    fun ensurePhoneAccountRegistered(context: Context): PhoneAccountHandle? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        return try {
            val tm = context.applicationContext.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                ?: return null
            val handle = getPhoneAccountHandle(context)
            val existing = tm.getPhoneAccount(handle)
            if (existing == null || !existing.isEnabled) {
                val account = PhoneAccount.builder(handle, "Домофон")
                    .setCapabilities(PhoneAccount.CAPABILITY_SELF_MANAGED)
                    .build()
                tm.registerPhoneAccount(account)
            }
            handle
        } catch (e: SecurityException) {
            if (BuildConfig.DEBUG) Log.w(TAG, "No MANAGE_OWN_CALLS permission", e)
            null
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) Log.w(TAG, "Failed to register PhoneAccount", e)
            null
        }
    }

    fun reportIncomingCall(context: Context, callData: CallData): Boolean {
        val handle = ensurePhoneAccountRegistered(context) ?: return false
        val tm = context.applicationContext.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            ?: return false

        _isUiShownForActiveCall.value = false

        val extras = Bundle().apply {
            val incomingBundle = Bundle().apply {
                putString(EXTRA_DOOR_ID, callData.doorId)
                callData.callId?.let { putString(EXTRA_CALL_ID, it) }
                callData.address?.let { putString(EXTRA_ADDRESS, it) }
                callData.webrtcVideoUrl?.let { putString(EXTRA_WEBRTC_URL, it) }
                callData.videoPreview?.let { putString(EXTRA_VIDEO_PREVIEW, it) }
                callData.sipCredentials?.let { sip ->
                    putString(EXTRA_SIP_ACCOUNT, sip.account)
                    putString(EXTRA_SIP_PASSWORD, sip.password)
                    putString(EXTRA_SIP_DOMAIN, sip.domain)
                    putString(EXTRA_SIP_PORT, sip.port)
                }
            }
            putParcelable(TelecomManager.EXTRA_INCOMING_CALL_ADDRESS, Uri.fromParts("sip", callData.doorId, null))
            putBundle(TelecomManager.EXTRA_INCOMING_CALL_EXTRAS, incomingBundle)
            putBundle("domonap_extras", incomingBundle)
        }

        return try {
            tm.addNewIncomingCall(handle, extras)
            _isCallRegistered.value = true
            true
        } catch (e: SecurityException) {
            if (BuildConfig.DEBUG) Log.w(TAG, "Telecom addNewIncomingCall SecurityException", e)
            false
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) Log.w(TAG, "Telecom addNewIncomingCall failed", e)
            false
        }
    }

    internal fun onConnectionCreated(connection: IntercomCallConnection) {
        activeConnection = connection
        _isCallRegistered.value = true
    }

    internal fun onConnectionAudioStateChanged(route: Int, supportedRoutes: Int) {
        _currentAudioRoute.value = route
        _supportedAudioRoutes.value = supportedRoutes
    }

    internal fun onConnectionDestroyed(connection: IntercomCallConnection) {
        if (activeConnection === connection) {
            activeConnection = null
        }
        _isCallRegistered.value = false
        _isUiShownForActiveCall.value = false
        _currentAudioRoute.value = CallAudioState.ROUTE_SPEAKER
    }

    fun markAnswered() {
        runCatching {
            activeConnection?.setActive()
        }
    }

    fun disconnect(causeCode: Int = DisconnectCause.LOCAL) {
        val conn = activeConnection
        activeConnection = null
        _isCallRegistered.value = false
        _isUiShownForActiveCall.value = false
        if (conn != null) {
            runCatching { conn.finishCall(causeCode) }
        }
    }

    fun setAudioRoute(route: Int) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                activeConnection?.setAudioRoute(route)
            }
            _currentAudioRoute.value = route
        }
    }

    fun toggleSpeakerOrBluetooth(context: Context) {
        val conn = activeConnection
        if (conn == null) {
            SipManager.getInstance(context).toggleSpeaker()
            return
        }
        val supported = _supportedAudioRoutes.value
        val current = _currentAudioRoute.value
        val nextRoute = when {
            (supported and CallAudioState.ROUTE_BLUETOOTH) != 0 && current != CallAudioState.ROUTE_BLUETOOTH ->
                CallAudioState.ROUTE_BLUETOOTH
            current == CallAudioState.ROUTE_SPEAKER ->
                if ((supported and CallAudioState.ROUTE_WIRED_HEADSET) != 0) CallAudioState.ROUTE_WIRED_HEADSET
                else CallAudioState.ROUTE_EARPIECE
            else -> CallAudioState.ROUTE_SPEAKER
        }
        setAudioRoute(nextRoute)
    }

    fun setMuted(context: Context, muted: Boolean) {
        val sip = SipManager.getInstance(context)
        if (sip.isMicMuted.value != muted) {
            sip.toggleMicrophone()
        }
    }

    fun showIncomingCallUi(
        context: Context,
        callData: CallData,
        doorName: String? = null,
        notificationOnly: Boolean = false
    ) {
        if (_isUiShownForActiveCall.value) return
        _isUiShownForActiveCall.value = true

        val appContext = context.applicationContext
        val displayDoorName = doorName?.takeIf { it.isNotBlank() }
            ?: callData.address?.takeIf { it.isNotBlank() }
            ?: "Домофон"

        val callIntent = Intent(appContext, MainActivity::class.java).apply {
            setPackage(appContext.packageName)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("from_call_notification", true)
            putExtra("DOOR_ID", callData.doorId)
            callData.callId?.let { putExtra("CALL_ID", it) }
            callData.address?.let { putExtra("ADDRESS", it) }
            callData.webrtcVideoUrl?.let { putExtra("WEBRTC_VIDEO_URL", it) }
            callData.videoPreview?.let { putExtra("VIDEO_PREVIEW", it) }
            callData.sipCredentials?.let { sip ->
                putExtra("SIP_ACCOUNT", sip.account)
                putExtra("SIP_PASSWORD", sip.password)
                putExtra("SIP_DOMAIN", sip.domain)
                putExtra("SIP_PORT", sip.port)
            }
        }

        val notificationId = callData.doorId.hashCode()
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            notificationId,
            callIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openIntent = Intent(appContext, OpenDoorReceiver::class.java).apply {
            setPackage(appContext.packageName)
            action = "com.example.domonapperfect.ACTION_OPEN_DOOR"
            putExtra("KEY_ID", callData.doorId)
            putExtra("DOOR_NAME", displayDoorName)
            putExtra("NOTIFICATION_ID", notificationId)
        }
        val openPendingIntent = PendingIntent.getBroadcast(
            appContext,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(appContext, "call_channel")
            .setSmallIcon(R.drawable.ic_notification_intercom)
            .setContentTitle("Звонок в домофон: $displayDoorName")
            .setContentText("Нажмите, чтобы ответить или открыть дверь")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(R.drawable.ic_notification_intercom, "Открыть дверь", openPendingIntent)

        val notificationManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (notificationOnly) {
            notificationManager.notify(notificationId, builder.build())
            return
        }

        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
        val keyguardManager = appContext.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val wasInteractive = powerManager.isInteractive
        val isLocked = keyguardManager.isKeyguardLocked

        builder.setFullScreenIntent(pendingIntent, true)
        val canOverlay = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(appContext)

        if (wasInteractive && !isLocked && canOverlay) {
            notificationManager.notify(notificationId, builder.build())
            try {
                val serviceIntent = Intent(appContext, FloatingCallService::class.java)
                ContextCompat.startForegroundService(appContext, serviceIntent)
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) Log.e(TAG, "Failed to start FloatingCallService", e)
                runCatching { appContext.startActivity(callIntent) }
            }
        } else {
            val wakeLock = powerManager.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                "DomonapPerfect:IncomingCall"
            )
            try {
                wakeLock.acquire(3_000L)
                notificationManager.notify(notificationId, builder.build())
                runCatching { appContext.startActivity(callIntent) }
            } finally {
                if (wakeLock.isHeld) {
                    wakeLock.release()
                }
            }
        }
    }
}
