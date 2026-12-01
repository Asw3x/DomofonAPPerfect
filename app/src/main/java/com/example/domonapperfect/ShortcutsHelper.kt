package com.example.domonapperfect

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object ShortcutsHelper {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun updateShortcutsAsync(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            updateShortcuts(appContext)
        }
    }

    suspend fun updateShortcuts(context: Context) = withContext(Dispatchers.IO) {
        val app = context.applicationContext as? DomonapApplication ?: return@withContext
        if (!app.authRepository.isAuthorized()) {
            ShortcutManagerCompat.removeAllDynamicShortcuts(app)
            return@withContext
        }

        val keys = app.intercomRepository.getCachedKeys().ifEmpty {
            app.intercomRepository.getKeys().getOrNull() ?: emptyList()
        }
        if (keys.isEmpty()) return@withContext

        val customizations = app.intercomRepository.getDoorCustomizations()
        val sortedKeys = keys.sortedBy { customizations[it.id]?.orderIndex ?: 0 }.take(4)

        val shortcuts = sortedKeys.map { key ->
            val customName = customizations[key.id]?.customName
            val displayName = customName?.takeIf { it.isNotBlank() } ?: key.name

            val activityIntent = Intent(app, MainActivity::class.java).apply {
                action = MainActivity.ACTION_SHORTCUT_OPEN_DOOR
                putExtra("KEY_ID", key.id)
                putExtra("DOOR_NAME", displayName)
            }

            ShortcutInfoCompat.Builder(app, key.id)
                .setShortLabel(displayName)
                .setLongLabel("Открыть $displayName")
                .setIcon(IconCompat.createWithResource(app, R.drawable.ic_notification_intercom))
                .setIntent(activityIntent)
                .build()
        }

        ShortcutManagerCompat.setDynamicShortcuts(app, shortcuts)
    }
}
