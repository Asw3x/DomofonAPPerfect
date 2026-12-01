package com.example.domonapperfect.ble

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.domonapperfect.DomonapApplication
import com.example.domonapperfect.R

class BleProximityService : Service() {

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_BLE) {
            val app = applicationContext as? DomonapApplication
            app?.settingsRepository?.setBleAutoOpenEnabled(false)
            stopSelf()
            return START_NOT_STICKY
        }

        if (!BleProximityManager.hasBlePermissions(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        } else {
            0
        }

        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, createNotification(), fgsType)
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }

        val app = applicationContext as? DomonapApplication
        app?.bleProximityManager?.startScanning(autoOpenEnabled = true)
        return START_STICKY
    }

    override fun onDestroy() {
        val app = applicationContext as? DomonapApplication
        app?.bleProximityManager?.stopScanning()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "BLE-открытие по приближению",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }

        val stopIntent = Intent(this, BleProximityService::class.java).apply {
            action = ACTION_STOP_BLE
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            0,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_intercom)
            .setContentTitle("BLE-открытие дверей активно")
            .setContentText("Дверь откроется автоматически при приближении к панели")
            .setOngoing(true)
            .addAction(R.drawable.ic_notification_intercom, "Остановить", stopPendingIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "ble_proximity_channel"
        private const val NOTIFICATION_ID = 3042
        const val ACTION_STOP_BLE = "com.example.domonapperfect.ACTION_STOP_BLE"
    }
}
