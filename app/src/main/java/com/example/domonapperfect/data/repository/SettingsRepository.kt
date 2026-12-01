package com.example.domonapperfect.data.repository

import android.content.Context
import android.content.SharedPreferences
import java.util.UUID

class SettingsRepository(private val prefs: SharedPreferences) {

    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    fun getInstanceId(): String {
        val existing = prefs.getString(KEY_INSTANCE_ID, null)
        if (!existing.isNullOrBlank()) return existing
        val generated = UUID.randomUUID().toString()
        prefs.edit().putString(KEY_INSTANCE_ID, generated).apply()
        return generated
    }

    fun isAutoOpenEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_OPEN, false)

    fun setAutoOpenEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_OPEN, enabled).apply()
    }

    fun isCallNotificationOnly(): Boolean = prefs.getBoolean(KEY_CALL_NOTIFICATION_ONLY, false)

    fun setCallNotificationOnly(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CALL_NOTIFICATION_ONLY, enabled).apply()
    }

    fun isOpenButtonOnLeft(): Boolean = prefs.getBoolean(KEY_OPEN_BUTTON_LEFT, false)

    fun setOpenButtonOnLeft(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_OPEN_BUTTON_LEFT, enabled).apply()
    }

    fun isRingtoneEnabled(): Boolean = prefs.getBoolean(KEY_RINGTONE_ENABLED, true)

    fun setRingtoneEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_RINGTONE_ENABLED, enabled).apply()
    }

    fun isDoNotDisturbEnabled(): Boolean = prefs.getBoolean(KEY_DND_ENABLED, false)

    fun setDoNotDisturbEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DND_ENABLED, enabled).apply()
    }

    fun getCallWindowDelaySeconds(): Int = prefs.getInt(KEY_CALL_WINDOW_DELAY, 0)

    fun setCallWindowDelaySeconds(seconds: Int) {
        prefs.edit().putInt(KEY_CALL_WINDOW_DELAY, seconds.coerceIn(0, 15)).apply()
    }

    fun hasRequestedInitialNotificationPermission(): Boolean =
        prefs.getBoolean(KEY_INITIAL_NOTIF_PERM_REQUESTED, false)

    fun setInitialNotificationPermissionRequested() {
        prefs.edit().putBoolean(KEY_INITIAL_NOTIF_PERM_REQUESTED, true).apply()
    }

    fun isTelecomEnabled(): Boolean = prefs.getBoolean(KEY_TELECOM_ENABLED, true)

    fun setTelecomEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TELECOM_ENABLED, enabled).apply()
    }

    fun isBleAutoOpenEnabled(): Boolean = prefs.getBoolean(KEY_BLE_AUTO_OPEN, false)

    fun setBleAutoOpenEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BLE_AUTO_OPEN, enabled).apply()
    }

    fun getBleRssiThreshold(): Int = prefs.getInt(KEY_BLE_RSSI_THRESHOLD, -72).coerceIn(-95, -50)

    fun setBleRssiThreshold(rssi: Int) {
        prefs.edit().putInt(KEY_BLE_RSSI_THRESHOLD, rssi.coerceIn(-95, -50)).apply()
    }

    fun getBleCooldownSeconds(): Int = prefs.getInt(KEY_BLE_COOLDOWN_SECONDS, 25).coerceIn(5, 120)

    fun setBleCooldownSeconds(seconds: Int) {
        prefs.edit().putInt(KEY_BLE_COOLDOWN_SECONDS, seconds.coerceIn(5, 120)).apply()
    }

    companion object {
        private const val PREFS_NAME = "domonap_prefs"
        private const val KEY_INSTANCE_ID = "instance_id"
        private const val KEY_AUTO_OPEN = "auto_open_enabled"
        private const val KEY_CALL_NOTIFICATION_ONLY = "call_notification_only"
        private const val KEY_OPEN_BUTTON_LEFT = "open_button_on_left"
        private const val KEY_RINGTONE_ENABLED = "ringtone_enabled"
        private const val KEY_DND_ENABLED = "dnd_enabled"
        private const val KEY_CALL_WINDOW_DELAY = "call_window_delay_seconds"
        private const val KEY_INITIAL_NOTIF_PERM_REQUESTED = "initial_notif_perm_requested"
        private const val KEY_TELECOM_ENABLED = "telecom_enabled"
        private const val KEY_BLE_AUTO_OPEN = "ble_auto_open_enabled"
        private const val KEY_BLE_RSSI_THRESHOLD = "ble_rssi_threshold"
        private const val KEY_BLE_COOLDOWN_SECONDS = "ble_cooldown_seconds"
    }
}
