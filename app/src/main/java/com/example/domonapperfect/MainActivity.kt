package com.example.domonapperfect

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.domonapperfect.telecom.TelecomCallBridge
import com.example.domonapperfect.theme.DomonapPerfectTheme
import com.example.domonapperfect.ui.main.IncomingCallScreen
import com.example.domonapperfect.ui.main.IntercomViewModel
import com.example.domonapperfect.ui.main.SipManager
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var fromCallNotificationState by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (intent?.action == ACTION_SHORTCUT_OPEN_DOOR) {
            val receiverIntent = Intent(this, OpenDoorReceiver::class.java).apply {
                action = "com.example.domonapperfect.ACTION_OPEN_DOOR"
                intent.extras?.let { putExtras(it) }
            }
            sendBroadcast(receiverIntent)
            finish()
            return
        }

        fromCallNotificationState = intent?.getBooleanExtra("from_call_notification", false) == true
        restoreCallStateFromIntent(intent)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        requestInitialNotificationPermissionOnce()
        TelecomCallBridge.ensurePhoneAccountRegistered(this)
        lifecycleScope.launch {
            ShortcutsHelper.updateShortcuts(this@MainActivity)
        }

        enableEdgeToEdge()
        setContent {
            val app = application as DomonapApplication
            val incomingCall by CallManager.incomingCall.collectAsState()
            var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }

            DisposableEffect(incomingCall != null) {
                if (incomingCall != null) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            LaunchedEffect(Unit) {
                try {
                    val packageInfo = packageManager.getPackageInfo(packageName, 0)
                    val currentVersion = packageInfo.versionName ?: "1.0"
                    val update = UpdateManager.checkForUpdates(currentVersion)
                    if (update != null) {
                        updateInfo = update
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            DomonapPerfectTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        MainNavigation(app)

                        updateInfo?.let { info ->
                            AlertDialog(
                                onDismissRequest = { updateInfo = null },
                                title = { Text("Доступно обновление v${info.versionName}") },
                                text = { Text(info.releaseNotes) },
                                confirmButton = {
                                    TextButton(onClick = {
                                        UpdateManager.downloadAndInstall(this@MainActivity, info.downloadUrl, info.versionName)
                                        updateInfo = null
                                    }) {
                                        Text("Обновить")
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { updateInfo = null }) {
                                        Text("Отмена")
                                    }
                                }
                            )
                        }

                        incomingCall?.let { callData ->
                            val callViewModel: IntercomViewModel = viewModel(
                                factory = IntercomViewModel.Factory(
                                    repository = app.intercomRepository,
                                    authRepository = app.authRepository,
                                    settingsRepository = app.settingsRepository,
                                    onShortcutsChanged = { ShortcutsHelper.updateShortcutsAsync(app) }
                                )
                            )

                            IncomingCallScreen(
                                callData = callData,
                                viewModel = callViewModel,
                                onAccept = {
                                    val delaySec = callViewModel.callWindowDelaySeconds.value
                                    callViewModel.openDoor(callData.doorId)
                                    CallManager.markDoorOpened(callData.doorId)
                                    CallManager.notifyCallEndedAsync(app.intercomRepository, callData.callId)
                                    TelecomCallBridge.disconnect()
                                    SipManager.getInstance(this@MainActivity).destroyCall()
                                    CallManager.startPostOpenCountdown(delaySec)
                                },
                                onReject = {
                                    CallManager.notifyCallEndedAsync(app.intercomRepository, callData.callId)
                                    TelecomCallBridge.disconnect()
                                    SipManager.getInstance(this@MainActivity).destroyCall()
                                    CallManager.rejectCall()
                                }
                            )
                        }

                        LaunchedEffect(incomingCall, fromCallNotificationState) {
                            if (incomingCall == null && fromCallNotificationState) {
                                fromCallNotificationState = false
                                SipManager.getInstance(this@MainActivity).destroyCall()
                                finishAndRemoveTask()
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)

        if (intent.action == ACTION_SHORTCUT_OPEN_DOOR) {
            val receiverIntent = Intent(this, OpenDoorReceiver::class.java).apply {
                action = "com.example.domonapperfect.ACTION_OPEN_DOOR"
                intent.extras?.let { putExtras(it) }
            }
            sendBroadcast(receiverIntent)
            SipManager.getInstance(this).destroyCall()
            CallManager.rejectCall()
            moveTaskToBack(true)
            return
        }

        fromCallNotificationState = intent.getBooleanExtra("from_call_notification", false)
        restoreCallStateFromIntent(intent)
    }

    private fun restoreCallStateFromIntent(intent: Intent?) {
        val doorId = intent?.getStringExtra("DOOR_ID") ?: return
        val callId = intent.getStringExtra("CALL_ID")
        val address = intent.getStringExtra("ADDRESS")
        val webrtcVideoUrl = intent.getStringExtra("WEBRTC_VIDEO_URL")
        val videoPreview = intent.getStringExtra("VIDEO_PREVIEW")
        val sipAccount = intent.getStringExtra("SIP_ACCOUNT")
        val sipPassword = intent.getStringExtra("SIP_PASSWORD")
        val sipDomain = intent.getStringExtra("SIP_DOMAIN")
        val sipPort = intent.getStringExtra("SIP_PORT")

        val sipCredentials = if (!sipAccount.isNullOrBlank() &&
            !sipPassword.isNullOrBlank() &&
            !sipDomain.isNullOrBlank() &&
            !sipPort.isNullOrBlank()
        ) {
            SipCredentials(sipAccount, sipPassword, sipDomain, sipPort)
        } else {
            null
        }

        if (CallManager.incomingCall.value == null && !CallManager.isRecentlyOpened(doorId)) {
            CallManager.setIncomingCall(
                doorId = doorId,
                callId = callId,
                address = address,
                webrtcVideoUrl = webrtcVideoUrl,
                videoPreview = videoPreview,
                sipCredentials = sipCredentials
            )
        }
        if (sipCredentials != null) {
            SipManager.getInstance(this).startCore(sipCredentials)
        }
    }

    private fun requestInitialNotificationPermissionOnce() {
        val app = application as DomonapApplication
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !app.settingsRepository.hasRequestedInitialNotificationPermission()
        ) {
            app.settingsRepository.setInitialNotificationPermissionRequested()
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }
    }

    companion object {
        const val ACTION_SHORTCUT_OPEN_DOOR = "com.example.domonapperfect.ACTION_SHORTCUT_OPEN_DOOR"
    }
}
