package com.example.domonapperfect.ui.main

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.domonapperfect.CallManager
import com.example.domonapperfect.DomonapApplication
import com.example.domonapperfect.ShortcutsHelper
import com.example.domonapperfect.data.network.KeyResponse
import com.example.domonapperfect.telecom.TelecomCallBridge

@Suppress("DEPRECATION")
@Composable
fun FloatingCallUI(onClose: () -> Unit) {
    val incomingCall by CallManager.incomingCall.collectAsState()
    val countdown by CallManager.closeCountdownSeconds.collectAsState()
    val callData = incomingCall ?: return

    val context = LocalContext.current
    val application = context.applicationContext as DomonapApplication
    val sipManager = remember(application) { SipManager.getInstance(application) }

    val viewModel: IntercomViewModel = viewModel(
        factory = IntercomViewModel.Factory(
            repository = application.intercomRepository,
            authRepository = application.authRepository,
            settingsRepository = application.settingsRepository,
            onShortcutsChanged = { ShortcutsHelper.updateShortcutsAsync(application) }
        )
    )

    val uiState by viewModel.uiState.collectAsState()
    val sipState by sipManager.callState.collectAsState()
    val isMicMuted by sipManager.isMicMuted.collectAsState()
    val isSpeakerOn by sipManager.isSpeakerOn.collectAsState()
    val sipError by sipManager.lastError.collectAsState()
    val currentAudioRoute by TelecomCallBridge.currentAudioRoute.collectAsState()
    val isBluetoothRoute = currentAudioRoute == android.telecom.CallAudioState.ROUTE_BLUETOOTH

    val matchedKey = uiState.keys.find { it.id == callData.doorId || it.doorId == callData.doorId }
    val camera = matchedKey ?: callData.webrtcVideoUrl?.takeIf { it.isNotBlank() }?.let { url ->
        KeyResponse(
            id = callData.doorId,
            name = callData.address ?: "Домофон",
            webrtcVideoUrl = url,
            videoPreview = callData.videoPreview,
            doorId = callData.doorId
        )
    }
    val token = viewModel.token

    LaunchedEffect(Unit) {
        if (uiState.keys.isEmpty()) {
            viewModel.loadKeys()
        }
    }

    LaunchedEffect(callData.sipCredentials) {
        callData.sipCredentials?.let { sipManager.startCore(it) }
    }

    val isSipVoiceActive = sipState == SipCallUiState.CONNECTING || sipState == SipCallUiState.CONNECTED
    val isRingtoneEnabled by viewModel.isRingtoneEnabled.collectAsState()
    DisposableEffect(isRingtoneEnabled, isSipVoiceActive, countdown != null) {
        var ringtone: Ringtone? = null
        if (isRingtoneEnabled && !isSipVoiceActive && countdown == null) {
            val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ringtone = RingtoneManager.getRingtone(context, ringtoneUri)
            ringtone?.play()
        }
        onDispose {
            ringtone?.stop()
        }
    }

    Card(
        modifier = Modifier
            .padding(16.dp)
            .fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF2A2A2A)),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val displayName = if (matchedKey != null) {
                uiState.customizations[matchedKey.id]?.customName?.takeIf { it.isNotBlank() } ?: matchedKey.name
            } else {
                callData.address ?: "Дверь ID: ${callData.doorId}"
            }
            Text(
                text = "Входящий вызов: $displayName",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )

            val statusBadge = when {
                countdown != null -> "Открыто • закрытие через ${countdown}с"
                sipState == SipCallUiState.CONNECTED && !isMicMuted -> "Связь установлена • говорите"
                sipState == SipCallUiState.CONNECTED && isMicMuted -> "Микрофон выключен"
                sipState == SipCallUiState.CONNECTING -> "Подключение голоса..."
                sipState == SipCallUiState.ERROR -> sipError ?: "Ошибка SIP"
                callData.sipCredentials == null -> "Только видео (нет SIP в пуше)"
                else -> null
            }

            statusBadge?.let { badge ->
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = when {
                        countdown != null || (sipState == SipCallUiState.CONNECTED && !isMicMuted) -> Color(0xFF2E7D32)
                        sipState == SipCallUiState.ERROR -> Color(0xFF8E2424)
                        else -> Color(0xFF3A3A3A)
                    }
                ) {
                    Text(
                        text = badge,
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (camera != null && (!camera.webrtcVideoUrl.isNullOrEmpty() || !camera.httpVideoUrl.isNullOrEmpty())) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                ) {
                    VideoPlayer(
                        camera = camera,
                        token = token,
                        isAudioMuted = isSipVoiceActive,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else if (uiState.isLoading) {
                CircularProgressIndicator(color = Color.White)
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Нет видео", color = Color.Gray)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                // Reject / Close Button
                Button(
                    onClick = {
                        CallManager.notifyCallEndedAsync(application.intercomRepository, callData.callId)
                        TelecomCallBridge.disconnect()
                        sipManager.destroyCall()
                        CallManager.rejectCall()
                        onClose()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                    modifier = Modifier.size(56.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Отклонить", tint = Color.White, modifier = Modifier.size(28.dp))
                }

                // Answer / Mic Toggle Button
                Button(
                    onClick = {
                        val hasMicPerm = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED

                        if (!hasMicPerm) {
                            Toast.makeText(
                                context,
                                "Выдайте разрешение на микрофон в настройках приложения",
                                Toast.LENGTH_LONG
                            ).show()
                            val settingsIntent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:${context.packageName}")
                            ).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching { context.startActivity(settingsIntent) }
                            return@Button
                        }

                        if (!isSipVoiceActive) {
                            TelecomCallBridge.markAnswered()
                            callData.sipCredentials?.let { sipManager.startCore(it) }
                            sipManager.acceptCall()
                        } else {
                            sipManager.toggleMicrophone()
                        }
                    },
                    enabled = callData.sipCredentials != null,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = when {
                            isSipVoiceActive && isMicMuted -> Color.Gray
                            isSipVoiceActive -> Color(0xFF2E7D32)
                            else -> Color(0xFF1976D2)
                        },
                        disabledContainerColor = Color(0xFF424242)
                    ),
                    modifier = Modifier.size(56.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(
                        imageVector = if (isSipVoiceActive && isMicMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = if (isSipVoiceActive) "Вкл/выкл микрофон" else "Ответить голосом",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }

                if (isSipVoiceActive) {
                    Button(
                        onClick = { TelecomCallBridge.toggleSpeakerOrBluetooth(context) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSpeakerOn || isBluetoothRoute) Color(0xFF1976D2) else Color(0xFF424242)
                        ),
                        modifier = Modifier.size(56.dp),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Icon(
                            imageVector = when {
                                isBluetoothRoute -> Icons.Default.BluetoothAudio
                                isSpeakerOn -> Icons.AutoMirrored.Filled.VolumeUp
                                else -> Icons.Default.PhoneInTalk
                            },
                            contentDescription = "Аудиовыход",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                // Open Door Button
                Button(
                    onClick = {
                        val delaySec = viewModel.callWindowDelaySeconds.value
                        viewModel.openDoor(callData.doorId)
                        CallManager.markDoorOpened(callData.doorId)
                        CallManager.notifyCallEndedAsync(application.intercomRepository, callData.callId)
                        TelecomCallBridge.disconnect()
                        sipManager.destroyCall()
                        CallManager.startPostOpenCountdown(delaySec)
                    },
                    enabled = countdown == null,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF2E7D32),
                        disabledContainerColor = Color(0xFF1B5E20)
                    ),
                    modifier = Modifier.size(56.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(Icons.Default.LockOpen, contentDescription = "Открыть", tint = Color.White, modifier = Modifier.size(28.dp))
                }
            }
        }
    }
}
