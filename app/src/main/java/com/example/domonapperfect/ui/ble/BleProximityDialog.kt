package com.example.domonapperfect.ui.ble

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.domonapperfect.DomonapApplication
import com.example.domonapperfect.ble.BleProximityManager
import com.example.domonapperfect.ble.BleProximityService
import com.example.domonapperfect.ble.ScannedBleDevice
import com.example.domonapperfect.data.network.BleDoorBinding
import com.example.domonapperfect.data.network.KeyResponse
import kotlinx.coroutines.launch

private enum class BleScanFilterMode {
    INTERCOMS,
    VERY_CLOSE,
    ALL_NAMED
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BleProximityDialog(
    availableDoors: List<KeyResponse>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as DomonapApplication
    val bleRepository = app.bleRepository
    val bleManager = app.bleProximityManager
    val settings = app.settingsRepository
    val scope = rememberCoroutineScope()

    val isScanning by bleManager.isScanning.collectAsState()
    val nearbyDevices by bleManager.nearbyDevices.collectAsState()
    val statusMsg by bleManager.statusMessage.collectAsState()
    val lastOpenEvent by bleManager.lastAutoOpenEvent.collectAsState()

    var autoOpenEnabled by remember { mutableStateOf(settings.isBleAutoOpenEnabled()) }
    var rssiThreshold by remember { mutableIntStateOf(settings.getBleRssiThreshold()) }
    var cooldownSeconds by remember { mutableIntStateOf(settings.getBleCooldownSeconds()) }
    var syncedKeys by remember { mutableStateOf(bleRepository.getSyncedBleKeys()) }
    var bindings by remember { mutableStateOf(bleRepository.getBindings()) }
    var isSyncing by remember { mutableStateOf(false) }

    var filterMode by remember { mutableStateOf(BleScanFilterMode.INTERCOMS) }
    var showUnnamed by remember { mutableStateOf(false) }
    var showServerKeys by remember { mutableStateOf(false) }
    var bindingDevice by remember { mutableStateOf<ScannedBleDevice?>(null) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results.values.all { it }
        if (granted) {
            bleManager.startScanning(autoOpenEnabled = autoOpenEnabled)
            if (autoOpenEnabled) {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, BleProximityService::class.java)
                )
            }
        } else {
            autoOpenEnabled = false
            settings.setBleAutoOpenEnabled(false)
            Toast.makeText(context, "Выдайте разрешения Bluetooth для BLE-открытия", Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(Unit) {
        if (syncedKeys.isEmpty()) {
            isSyncing = true
            bleRepository.syncBleKeysFromServer().onSuccess { list ->
                syncedKeys = list
                if (list.isEmpty()) {
                    filterMode = BleScanFilterMode.VERY_CLOSE
                }
            }
            isSyncing = false
        }
    }

    LaunchedEffect(lastOpenEvent) {
        lastOpenEvent?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (!settings.isBleAutoOpenEnabled()) {
                bleManager.stopScanning()
            }
        }
    }

    val filteredDevices = remember(nearbyDevices, filterMode, showUnnamed) {
        nearbyDevices.filter { dev ->
            when (filterMode) {
                BleScanFilterMode.INTERCOMS -> dev.matchedPikKeyTitle != null || dev.isSmartAirKey
                BleScanFilterMode.VERY_CLOSE -> {
                    (dev.rssi >= -62 && (dev.hasRealName || dev.isSmartAirKey || showUnnamed)) ||
                        dev.rssi >= -55
                }
                BleScanFilterMode.ALL_NAMED -> {
                    dev.hasRealName || dev.isSmartAirKey || dev.matchedPikKeyTitle != null || showUnnamed
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("BLE-открытие дверей") },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Закрыть")
                        }
                    }
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Открытие по приближению",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Фоновый сервис ищет привязанные BLE-панели рядом и открывает дверь",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = autoOpenEnabled,
                                    onCheckedChange = { enabled ->
                                        autoOpenEnabled = enabled
                                        settings.setBleAutoOpenEnabled(enabled)
                                        if (enabled) {
                                            if (BleProximityManager.hasBlePermissions(context)) {
                                                ContextCompat.startForegroundService(
                                                    context,
                                                    Intent(context, BleProximityService::class.java)
                                                )
                                            } else {
                                                permLauncher.launch(BleProximityManager.requiredPermissions())
                                            }
                                        } else {
                                            context.stopService(Intent(context, BleProximityService::class.java))
                                            bleManager.stopScanning()
                                        }
                                    }
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            Text("Порог сигнала RSSI: $rssiThreshold dBm", style = MaterialTheme.typography.labelLarge)
                            Slider(
                                value = rssiThreshold.toFloat(),
                                onValueChange = {
                                    rssiThreshold = it.toInt()
                                    settings.setBleRssiThreshold(rssiThreshold)
                                },
                                valueRange = -95f..-50f
                            )

                            Text("Пауза между срабатываниями: $cooldownSeconds сек", style = MaterialTheme.typography.labelLarge)
                            Slider(
                                value = cooldownSeconds.toFloat(),
                                onValueChange = {
                                    cooldownSeconds = it.toInt()
                                    settings.setBleCooldownSeconds(cooldownSeconds)
                                },
                                valueRange = 5f..120f
                            )
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            enabled = !isSyncing,
                            onClick = {
                                scope.launch {
                                    isSyncing = true
                                    val res = bleRepository.syncBleKeysFromServer()
                                    res.onSuccess { list ->
                                        syncedKeys = list
                                        showServerKeys = true
                                        Toast.makeText(
                                            context,
                                            "Синхронизировано BLE-ключей: ${list.size}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }.onFailure { e ->
                                        Toast.makeText(
                                            context,
                                            e.message ?: "Ошибка синхронизации BLE",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    isSyncing = false
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ключи ПИК (${syncedKeys.size})")
                        }

                        Button(
                            onClick = {
                                if (isScanning) {
                                    bleManager.stopScanning()
                                } else if (BleProximityManager.hasBlePermissions(context)) {
                                    bleManager.clearNearbyDevices()
                                    bleManager.startScanning(autoOpenEnabled = autoOpenEnabled)
                                } else {
                                    permLauncher.launch(BleProximityManager.requiredPermissions())
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isScanning) "Стоп поиск" else "Сканировать")
                        }
                    }
                }

                if (syncedKeys.isNotEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "BLE-ключи с сервера ПИК: ${syncedKeys.size}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    TextButton(onClick = { showServerKeys = !showServerKeys }) {
                                        Text(if (showServerKeys) "Скрыть" else "Показать")
                                    }
                                }
                                if (showServerKeys) {
                                    syncedKeys.forEach { ble ->
                                        val liveDevice = nearbyDevices.firstOrNull { dev ->
                                            (!ble.macAddress.isNullOrBlank() && ble.macAddress.equals(dev.macAddress, ignoreCase = true)) ||
                                                (!ble.deviceName.isNullOrBlank() && ble.deviceName.equals(dev.name, ignoreCase = true))
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "${ble.title.ifBlank { ble.id }} • ${ble.deviceName ?: ble.macAddress ?: "без MAC"}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium
                                        )
                                        if (liveDevice != null) {
                                            Text(
                                                text = "Рядом сейчас: ${liveDevice.rssi} dBm (${liveDevice.macAddress})",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF2E7D32)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else if (!isSyncing) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Text(
                                text = "Подсказка: чтобы не искать панель среди ~30 чужих устройств в подъезде, выберите фильтр «Вплотную (> -62)» и поднесите телефон на 10–20 см к вызывной панели.",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                statusMsg?.let { msg ->
                    item {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (bindings.isNotEmpty()) {
                    item {
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Привязанные BLE-метки", style = MaterialTheme.typography.titleSmall)
                    }
                    items(bindings, key = { it.keyId }) { binding ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(binding.doorName, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = binding.macAddress ?: binding.deviceName ?: "BLE",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                TextButton(onClick = {
                                    scope.launch {
                                        val res = app.intercomRepository.openRelay(binding.keyId)
                                        Toast.makeText(
                                            context,
                                            if (res.isSuccess) "Открытие сработало!" else "Ошибка: ${res.exceptionOrNull()?.message}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }) {
                                    Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Тест")
                                }
                                IconButton(onClick = {
                                    bleRepository.removeBinding(binding.keyId)
                                    bindings = bleRepository.getBindings()
                                }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Удалить", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }

                item {
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Найденные устройства (${filteredDevices.size} из ${nearbyDevices.size})",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = filterMode == BleScanFilterMode.INTERCOMS,
                            onClick = { filterMode = BleScanFilterMode.INTERCOMS },
                            label = { Text("Домофоны") }
                        )
                        FilterChip(
                            selected = filterMode == BleScanFilterMode.VERY_CLOSE,
                            onClick = { filterMode = BleScanFilterMode.VERY_CLOSE },
                            label = { Text("Вплотную (> -62)") }
                        )
                        FilterChip(
                            selected = filterMode == BleScanFilterMode.ALL_NAMED,
                            onClick = { filterMode = BleScanFilterMode.ALL_NAMED },
                            label = { Text("Все с именем") }
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = showUnnamed,
                            onCheckedChange = { showUnnamed = it }
                        )
                        Text("Показывать безымянные устройства", style = MaterialTheme.typography.bodySmall)
                    }
                }

                if (filteredDevices.isEmpty() && isScanning) {
                    item {
                        Text(
                            text = when (filterMode) {
                                BleScanFilterMode.INTERCOMS -> "Панели SmartAirKey/ПИК пока не обнаружены. Попробуйте вкладку «Вплотную (> -62)» прямо у домофона."
                                BleScanFilterMode.VERY_CLOSE -> "Поднесите телефон ближе к панели домофона (нужен сигнал сильнее -62 dBm)."
                                BleScanFilterMode.ALL_NAMED -> "Пока нет найденных устройств по текущему фильтру."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                items(filteredDevices, key = { it.macAddress }) { device ->
                    ScannedBleDeviceCard(
                        device = device,
                        hasDoors = availableDoors.isNotEmpty(),
                        onBind = { bindingDevice = device }
                    )
                }
            }
        }
    }

    bindingDevice?.let { device ->
        var selectedDoor by remember(device.macAddress) { mutableStateOf(availableDoors.firstOrNull()) }
        AlertDialog(
            onDismissRequest = { bindingDevice = null },
            title = { Text("Привязать ${device.name}") },
            text = {
                Column {
                    Text(
                        text = "Выберите дверь, которая откроется при приближении (${device.macAddress}):",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    availableDoors.forEach { door ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = selectedDoor?.id == door.id,
                                onClick = { selectedDoor = door }
                            )
                            Text(door.name)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = selectedDoor != null,
                    onClick = {
                        val door = selectedDoor ?: return@TextButton
                        bleRepository.bindDeviceToDoor(
                            BleDoorBinding(
                                keyId = door.id,
                                doorName = door.name,
                                macAddress = device.macAddress,
                                deviceName = if (device.hasRealName) device.name else null,
                                serviceUuid = device.serviceUuids.firstOrNull()
                            )
                        )
                        bindings = bleRepository.getBindings()
                        bindingDevice = null
                    }
                ) {
                    Text("Сохранить")
                }
            },
            dismissButton = {
                TextButton(onClick = { bindingDevice = null }) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
private fun ScannedBleDeviceCard(
    device: ScannedBleDevice,
    hasDoors: Boolean,
    onBind: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = when {
                device.matchedPikKeyTitle != null -> Color(0xFFE8F5E9)
                device.isSmartAirKey -> MaterialTheme.colorScheme.primaryContainer
                device.rssi >= -60 -> MaterialTheme.colorScheme.secondaryContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = device.name,
                    fontWeight = FontWeight.Medium
                )
                val badge = when {
                    device.matchedPikKeyTitle != null -> "ПИК: ${device.matchedPikKeyTitle}"
                    device.isSmartAirKey -> "SmartAirKey / Домофон"
                    device.rssi >= -60 -> "Вплотную к телефону"
                    else -> null
                }
                if (badge != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        color = Color(0xFF1B5E20).copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF1B5E20),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${device.macAddress} • ${device.rssi} dBm (пик: ${device.peakRssi})",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            TextButton(
                enabled = hasDoors,
                onClick = onBind
            ) {
                Text("Привязать")
            }
        }
    }
}
