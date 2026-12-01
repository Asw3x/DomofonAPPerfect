package com.example.domonapperfect.ui.main

import android.Manifest
import android.content.pm.PackageManager
import android.media.Ringtone
import android.media.RingtoneManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.domonapperfect.CallData
import com.example.domonapperfect.CallManager
import com.example.domonapperfect.data.network.KeyResponse
import com.example.domonapperfect.telecom.TelecomCallBridge

@Suppress("DEPRECATION")
@Composable
fun IncomingCallScreen(
    callData: CallData,
    viewModel: IntercomViewModel,
    onAccept: () -> Unit,
    onReject: () -> Unit
) {
    val context = LocalContext.current
    val sipManager = remember(context) { SipManager.getInstance(context) }

    val uiState by viewModel.uiState.collectAsState()
    val countdown by CallManager.closeCountdownSeconds.collectAsState()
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
        callData.sipCredentials?.let { sip ->
            sipManager.startCore(sip)
        }
    }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        if (granted) {
            callData.sipCredentials?.let { sipManager.startCore(it) }
            sipManager.acceptCall()
        }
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE6000000))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Входящий вызов",
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(10.dp))
            val displayName = if (matchedKey != null) {
                uiState.customizations[matchedKey.id]?.customName?.takeIf { it.isNotBlank() } ?: matchedKey.name
            } else {
                callData.address ?: "Дверь ID: ${callData.doorId}"
            }
            Text(
                text = displayName,
                style = MaterialTheme.typography.titleLarge,
                color = Color.LightGray,
                textAlign = TextAlign.Center
            )

            val voiceBadgeText = when {
                countdown != null -> "Дверь открыта • закрытие через ${countdown}с"
                sipState == SipCallUiState.CONNECTED && !isMicMuted -> "Связь установлена • говорите"
                sipState == SipCallUiState.CONNECTED && isMicMuted -> "Микрофон выключен"
                sipState == SipCallUiState.CONNECTING -> "Подключение голосовой связи..."
                sipState == SipCallUiState.ERROR -> sipError ?: "Ошибка голосовой связи"
                callData.sipCredentials == null -> "Нет SIP-данных в пуше (только видео)"
                !hasAudioPermission -> "Нажмите на микрофон и разрешите доступ"
                else -> "Нажмите на микрофон, чтобы ответить"
            }

            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = when {
                    countdown != null || (sipState == SipCallUiState.CONNECTED && !isMicMuted) -> Color(0xFF2E7D32)
                    sipState == SipCallUiState.ERROR -> Color(0xFF8E2424)
                    else -> Color(0xFF2C2C2C)
                }
            ) {
                Text(
                    text = voiceBadgeText,
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (camera != null && (!camera.webrtcVideoUrl.isNullOrEmpty() || !camera.httpVideoUrl.isNullOrEmpty())) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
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
                Text("Нет видео", color = Color.White)
            }

            Spacer(modifier = Modifier.height(40.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                // Reject Button
                Button(
                    onClick = {
                        TelecomCallBridge.disconnect()
                        sipManager.destroyCall()
                        onReject()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                    modifier = Modifier.size(72.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Отклонить", tint = Color.White, modifier = Modifier.size(34.dp))
                }

                // Mic / Answer SIP Call Button
                Button(
                    onClick = {
                        if (!hasAudioPermission) {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        } else if (!isSipVoiceActive) {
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
                    modifier = Modifier.size(72.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(
                        imageVector = if (isSipVoiceActive && isMicMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = if (isSipVoiceActive) "Вкл/выкл микрофон" else "Ответить голосом",
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }

                // Audio route (Bluetooth / Speaker / Earpiece) when voice call is active
                if (isSipVoiceActive) {
                    Button(
                        onClick = { TelecomCallBridge.toggleSpeakerOrBluetooth(context) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSpeakerOn || isBluetoothRoute) Color(0xFF1976D2) else Color(0xFF424242)
                        ),
                        modifier = Modifier.size(72.dp),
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
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                // Open Door Button
                Button(
                    onClick = {
                        TelecomCallBridge.disconnect()
                        sipManager.destroyCall()
                        onAccept()
                    },
                    enabled = countdown == null,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF2E7D32),
                        disabledContainerColor = Color(0xFF1B5E20)
                    ),
                    modifier = Modifier.size(72.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(Icons.Default.LockOpen, contentDescription = "Открыть дверь", tint = Color.White, modifier = Modifier.size(34.dp))
                }
            }
        }
    }
}
