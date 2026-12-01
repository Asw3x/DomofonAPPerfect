package com.example.domonapperfect

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.telecom.DisconnectCause
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.domonapperfect.telecom.TelecomCallBridge
import com.example.domonapperfect.ui.main.SipManager
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MyFirebaseMessagingService : FirebaseMessagingService() {

    private val tokenScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        if (BuildConfig.DEBUG) {
            Log.d("FCM", "Refreshed FCM token received")
        }
        val app = applicationContext as? DomonapApplication ?: return
        app.authRepository.saveFcmToken(token)
        if (app.authRepository.isAuthorized()) {
            tokenScope.launch {
                app.authRepository.updateDeviceToken(token)
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        if (BuildConfig.DEBUG) {
            Log.d("FCM", "Message received from: ${message.from}, data=${message.data}")
        }

        val data = message.data
        fun field(name: String): String? =
            data.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

        val eventMessage = field("EventMessage")
        val title = field("title")
        val doorId = field("DoorId") ?: field("KeyId")
        val address = field("Address")
        val webrtcVideoUrl = field("WebrtcVideoUrl")
        val videoPreview = field("VideoPreview")
        val sipAccount = field("SipAccount")
        val sipPassword = field("SipPassword")
        val sipDomain = field("SipDomain")
        val sipPort = field("SipPort")
        val callId = field("CallId") ?: sipAccount

        val sipCredentials = if (!sipAccount.isNullOrBlank() &&
            !sipPassword.isNullOrBlank() &&
            !sipDomain.isNullOrBlank() &&
            !sipPort.isNullOrBlank()
        ) {
            SipCredentials(
                account = sipAccount,
                password = sipPassword,
                domain = sipDomain,
                port = sipPort
            )
        } else {
            null
        }

        val isEndedEvent = eventMessage.equals("DomofonCallEnded", ignoreCase = true) ||
            eventMessage.equals("DomofonCallAnswered", ignoreCase = true) ||
            title?.contains("завершён", ignoreCase = true) == true ||
            title?.contains("завершен", ignoreCase = true) == true ||
            title?.contains("принят", ignoreCase = true) == true ||
            title?.contains("отвечен", ignoreCase = true) == true

        if (isEndedEvent) {
            TelecomCallBridge.disconnect(DisconnectCause.REMOTE)
            SipManager.getInstance(applicationContext).destroyCall()
            CallManager.rejectCall()
            return
        }

        if (doorId != null) {
            handleIncomingCall(
                doorId = doorId,
                callId = callId,
                address = address,
                webrtcVideoUrl = webrtcVideoUrl,
                videoPreview = videoPreview,
                sipCredentials = sipCredentials
            )
        } else if (BuildConfig.DEBUG) {
            Log.d("FCM", "Ignored push without DoorId")
        }
    }

    private fun handleIncomingCall(
        doorId: String,
        callId: String?,
        address: String?,
        webrtcVideoUrl: String?,
        videoPreview: String?,
        sipCredentials: SipCredentials?
    ) {
        val app = applicationContext as? DomonapApplication ?: return

        runBlocking {
            withTimeoutOrNull(15_000L) {
                withContext(Dispatchers.IO) {
                    val autoOpen = app.settingsRepository.isAutoOpenEnabled()
                    val isCallNotificationOnly = app.settingsRepository.isCallNotificationOnly()
                    val isDnd = app.settingsRepository.isDoNotDisturbEnabled()

                    if (!autoOpen && isDnd) {
                        if (callId != null) {
                            app.intercomRepository.notifyCallEnded(callId)
                        }
                        return@withContext
                    }

                    val cachedKeys = app.intercomRepository.getCachedKeys()
                    var targetKey = cachedKeys.find { it.doorId == doorId || it.id == doorId }
                    if (targetKey == null) {
                        val fetchedKeys = app.intercomRepository.getKeys().getOrNull() ?: emptyList()
                        targetKey = fetchedKeys.find { it.doorId == doorId || it.id == doorId }
                    }
                    val keyIdToOpen = targetKey?.id ?: doorId
                    val customName = app.intercomRepository.getDoorCustomizations()[keyIdToOpen]?.customName
                    val doorNameStr = customName?.takeIf { it.isNotBlank() }
                        ?: targetKey?.name
                        ?: address?.takeIf { it.isNotBlank() }
                        ?: "Дверь"

                    if (autoOpen) {
                        val openResult = app.intercomRepository.openRelay(keyIdToOpen)
                        if (callId != null) {
                            app.intercomRepository.notifyCallEnded(callId)
                        }
                        val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        val statusTitle = if (openResult.isSuccess) {
                            "Авто-открытие сработало"
                        } else {
                            "Не удалось открыть дверь автоматически"
                        }
                        val builder = NotificationCompat.Builder(this@MyFirebaseMessagingService, "auto_open_channel")
                            .setSmallIcon(R.drawable.ic_notification_intercom)
                            .setContentTitle(statusTitle)
                            .setContentText("$doorNameStr — $timeStr")
                            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                            .setAutoCancel(true)

                        notificationManager.notify(doorId.hashCode() + 1000, builder.build())
                        return@withContext
                    }

                    if (CallManager.isRecentlyOpened(keyIdToOpen)) {
                        return@withContext
                    }

                    CallManager.setIncomingCall(
                        doorId = keyIdToOpen,
                        callId = callId,
                        address = address,
                        webrtcVideoUrl = webrtcVideoUrl ?: targetKey?.webrtcVideoUrl,
                        videoPreview = videoPreview ?: targetKey?.videoPreview,
                        sipCredentials = sipCredentials
                    )

                    if (sipCredentials != null) {
                        SipManager.getInstance(applicationContext).startCore(sipCredentials)
                    }

                    val activeCall = CallManager.incomingCall.value ?: CallData(
                        doorId = keyIdToOpen,
                        callId = callId,
                        address = address ?: doorNameStr,
                        webrtcVideoUrl = webrtcVideoUrl ?: targetKey?.webrtcVideoUrl,
                        videoPreview = videoPreview ?: targetKey?.videoPreview,
                        sipCredentials = sipCredentials
                    )

                    val telecomReported = !isCallNotificationOnly &&
                        app.settingsRepository.isTelecomEnabled() &&
                        TelecomCallBridge.reportIncomingCall(applicationContext, activeCall)

                    if (!telecomReported) {
                        TelecomCallBridge.showIncomingCallUi(
                            context = applicationContext,
                            callData = activeCall,
                            doorName = doorNameStr,
                            notificationOnly = isCallNotificationOnly
                        )
                    }
                }
            }
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val callChannel = NotificationChannel(
                "call_channel",
                "Входящие звонки",
                NotificationManager.IMPORTANCE_HIGH
            )
            val autoOpenChannel = NotificationChannel(
                "auto_open_channel",
                "Авто-открытие двери",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(callChannel)
            manager.createNotificationChannel(autoOpenChannel)
        }
    }
}
