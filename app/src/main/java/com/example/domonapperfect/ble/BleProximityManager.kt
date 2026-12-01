package com.example.domonapperfect.ble

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.domonapperfect.BuildConfig
import com.example.domonapperfect.CallManager
import com.example.domonapperfect.R
import com.example.domonapperfect.data.repository.BleProximityEvaluator
import com.example.domonapperfect.data.repository.BleRepository
import com.example.domonapperfect.data.repository.IntercomRepository
import com.example.domonapperfect.data.repository.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

data class ScannedBleDevice(
    val macAddress: String,
    val name: String,
    val hasRealName: Boolean,
    val rssi: Int,
    val peakRssi: Int,
    val serviceUuids: List<String>,
    val isSmartAirKey: Boolean,
    val matchedPikKeyTitle: String?,
    val lastSeenMs: Long
)

class BleProximityManager(
    context: Context,
    private val bleRepository: BleRepository,
    private val intercomRepository: IntercomRepository,
    private val settingsRepository: SettingsRepository
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val evaluator = BleProximityEvaluator()
    private val devicesMap = ConcurrentHashMap<String, ScannedBleDevice>()

    private var scanCallback: ScanCallback? = null
    private var autoOpenMode = false

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _nearbyDevices = MutableStateFlow<List<ScannedBleDevice>>(emptyList())
    val nearbyDevices: StateFlow<List<ScannedBleDevice>> = _nearbyDevices.asStateFlow()

    private val _lastAutoOpenEvent = MutableStateFlow<String?>(null)
    val lastAutoOpenEvent: StateFlow<String?> = _lastAutoOpenEvent.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun clearNearbyDevices() {
        devicesMap.clear()
        _nearbyDevices.value = emptyList()
    }

    @SuppressLint("MissingPermission")
    fun startScanning(autoOpenEnabled: Boolean) {
        autoOpenMode = autoOpenEnabled
        if (!hasBlePermissions(appContext)) {
            _statusMessage.value = "Нет разрешений Bluetooth для сканирования"
            return
        }

        val btManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter: BluetoothAdapter? = btManager?.adapter
        if (adapter == null || !adapter.isEnabled) {
            _statusMessage.value = "Включите Bluetooth на устройстве"
            return
        }

        val scanner = adapter.bluetoothLeScanner ?: run {
            _statusMessage.value = "BLE-сканер недоступен"
            return
        }

        if (_isScanning.value && scanCallback != null) return

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                handleScanResult(result)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach { handleScanResult(it) }
            }

            override fun onScanFailed(errorCode: Int) {
                _isScanning.value = false
                _statusMessage.value = "Ошибка BLE-сканирования: код $errorCode"
            }
        }

        val settings = ScanSettings.Builder()
            .setScanMode(
                if (autoOpenEnabled) ScanSettings.SCAN_MODE_LOW_POWER
                else ScanSettings.SCAN_MODE_LOW_LATENCY
            )
            .build()

        try {
            scanner.startScan(null, settings, callback)
            scanCallback = callback
            _isScanning.value = true
            _statusMessage.value = if (autoOpenEnabled) "Мониторинг BLE активен" else "Поиск BLE-панелей..."
        } catch (e: SecurityException) {
            _isScanning.value = false
            _statusMessage.value = "Нет прав доступа к BLE"
        } catch (e: Exception) {
            _isScanning.value = false
            _statusMessage.value = e.message ?: "Не удалось запустить BLE-сканер"
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScanning() {
        val cb = scanCallback ?: run {
            _isScanning.value = false
            return
        }
        scanCallback = null
        _isScanning.value = false
        try {
            val btManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            btManager?.adapter?.bluetoothLeScanner?.stopScan(cb)
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) Log.w(TAG, "stopScan error", e)
        }
    }

    @SuppressLint("MissingPermission")
    private fun handleScanResult(result: ScanResult) {
        val device = result.device ?: return
        val mac = device.address ?: return
        val rawName = try {
            device.name ?: result.scanRecord?.deviceName
        } catch (_: SecurityException) {
            result.scanRecord?.deviceName
        }?.trim()
        val hasRealName = !rawName.isNullOrBlank()
        val name = rawName ?: "Без имени"

        val uuids = result.scanRecord?.serviceUuids?.map { it.uuid.toString() }.orEmpty()
        val syncedKey = bleRepository.findSyncedKeyForDevice(mac, rawName, uuids)
        val matchedPikKeyTitle = syncedKey?.title?.takeIf { it.isNotBlank() }

        val knownIntercomName = hasRealName && INTERCOM_NAME_PREFIXES.any { prefix ->
            name.contains(prefix, ignoreCase = true)
        }
        val isSmartAirKey = matchedPikKeyTitle != null ||
            uuids.any {
                it.equals(SMART_DOOR_UUID, ignoreCase = true) ||
                    it.equals(RAYONICS_UUID, ignoreCase = true)
            } ||
            knownIntercomName

        val nowMs = System.currentTimeMillis()
        val prev = devicesMap[mac]
        val peakRssi = maxOf(prev?.peakRssi ?: result.rssi, result.rssi)

        devicesMap[mac] = ScannedBleDevice(
            macAddress = mac,
            name = name,
            hasRealName = hasRealName,
            rssi = result.rssi,
            peakRssi = peakRssi,
            serviceUuids = uuids,
            isSmartAirKey = isSmartAirKey,
            matchedPikKeyTitle = matchedPikKeyTitle,
            lastSeenMs = nowMs
        )

        val fresh = devicesMap.values
            .filter { nowMs - it.lastSeenMs < 20_000L }
            .sortedWith(
                compareByDescending<ScannedBleDevice> { it.matchedPikKeyTitle != null }
                    .thenByDescending { it.isSmartAirKey }
                    .thenByDescending { it.rssi }
            )
        _nearbyDevices.value = fresh

        if (!autoOpenMode || !settingsRepository.isBleAutoOpenEnabled()) return

        val availableKeys = intercomRepository.getCachedKeys()
        val matchedKey = bleRepository.resolveKeyForDevice(
            macAddress = mac,
            deviceName = name,
            serviceUuids = uuids,
            availableKeys = availableKeys
        ) ?: return

        val threshold = settingsRepository.getBleRssiThreshold()
        val cooldown = settingsRepository.getBleCooldownSeconds()
        if (evaluator.shouldTrigger(matchedKey.id, result.rssi, threshold, cooldown, nowMs)) {
            scope.launch {
                val res = intercomRepository.openRelay(matchedKey.id)
                if (res.isSuccess) {
                    CallManager.markDoorOpened(matchedKey.id)
                    val msg = "Открыта дверь «${matchedKey.name}» по BLE (${result.rssi} dBm)"
                    _lastAutoOpenEvent.value = msg
                    notifyAutoOpened(matchedKey.name)
                } else {
                    _statusMessage.value = res.exceptionOrNull()?.message
                }
            }
        }
    }

    private fun notifyAutoOpened(doorName: String) {
        runCatching {
            val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val notif = NotificationCompat.Builder(appContext, "auto_open_channel")
                .setSmallIcon(R.drawable.ic_notification_intercom)
                .setContentTitle("Дверь открыта по BLE")
                .setContentText(doorName)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .build()
            nm.notify(doorName.hashCode() + 2000, notif)
        }
    }

    companion object {
        private const val TAG = "BleProximityManager"
        const val SMART_DOOR_UUID = "0bd51666-e7cb-469b-8e4d-2742f1ba77cc"
        const val RAYONICS_UUID = "0000ff12-0000-1000-8000-00805f9b34fb"
        private val INTERCOM_NAME_PREFIXES = listOf(
            "Domofon", "SmartAirKey", "SAK", "PIK", "Sputnik",
            "Beward", "Akuvox", "BasIP", "Eltis", "Metakom",
            "Vizit", "Cyfral", "Rubetek", "Intercom"
        )

        fun requiredPermissions(): Array<String> {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_CONNECT
                )
            } else {
                arrayOf(
                    Manifest.permission.BLUETOOTH,
                    Manifest.permission.BLUETOOTH_ADMIN,
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            }
        }

        fun hasBlePermissions(context: Context): Boolean {
            return requiredPermissions().all { perm ->
                ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
            }
        }
    }
}
