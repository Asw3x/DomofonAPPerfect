package com.example.domonapperfect

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.domonapperfect.data.network.NetworkModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File

data class UpdateInfo(
    val versionName: String,
    val downloadUrl: String,
    val releaseNotes: String
)

@Serializable
private data class GitHubAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = ""
)

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val body: String? = null,
    val assets: List<GitHubAssetDto> = emptyList()
)

object UpdateManager {
    private const val GITHUB_API_URL = "https://api.github.com/repos/Asw3x/DomofonAPPerfect/releases/latest"
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var downloadId: Long = -1L

    @Volatile
    private var activeReceiver: BroadcastReceiver? = null

    suspend fun checkForUpdates(currentVersion: String): UpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(GITHUB_API_URL)
                .header("Accept", "application/vnd.github.v3+json")
                .build()

            NetworkModule.sharedOkHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body?.string() ?: return@withContext null
                val release = json.decodeFromString<GitHubReleaseDto>(body)

                val latestVersion = release.tagName.removePrefix("v").removePrefix("V").trim()
                if (!isNewerVersion(currentVersion, latestVersion)) return@withContext null

                val apkAsset = release.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                    ?: return@withContext null
                if (apkAsset.browserDownloadUrl.isBlank()) return@withContext null

                val releaseNotes = release.body?.takeIf { it.isNotBlank() }
                    ?: "Доступна новая версия приложения."
                UpdateInfo(latestVersion, apkAsset.browserDownloadUrl, releaseNotes)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    internal fun isNewerVersion(current: String, latest: String): Boolean {
        val currentClean = current.removePrefix("v").removePrefix("V").trim()
        val latestClean = latest.removePrefix("v").removePrefix("V").trim()
        if (currentClean.isEmpty() || latestClean.isEmpty()) return false

        val currentParts = currentClean.split(".").mapNotNull { it.substringBefore("-").toIntOrNull() }
        val latestParts = latestClean.split(".").mapNotNull { it.substringBefore("-").toIntOrNull() }
        if (currentParts.isEmpty() || latestParts.isEmpty()) {
            return latestClean > currentClean
        }

        val maxLen = maxOf(currentParts.size, latestParts.size)
        for (i in 0 until maxLen) {
            val c = currentParts.getOrElse(i) { 0 }
            val l = latestParts.getOrElse(i) { 0 }
            if (l > c) return true
            if (l < c) return false
        }
        return false
    }

    fun downloadAndInstall(context: Context, url: String, version: String) {
        val appContext = context.applicationContext
        val fileName = "DomofonAPPerfect_v$version.apk"
        val targetDir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        val file = File(targetDir, fileName)
        if (file.exists()) {
            file.delete()
        }

        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("Обновление DomofonAppPerfect")
            .setDescription("Скачивание версии v$version...")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(appContext, Environment.DIRECTORY_DOWNLOADS, fileName)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(true)

        val downloadManager = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        downloadId = downloadManager.enqueue(request)

        activeReceiver?.let { prev ->
            try {
                appContext.unregisterReceiver(prev)
            } catch (_: IllegalArgumentException) {
            }
            activeReceiver = null
        }

        val onComplete = object : BroadcastReceiver() {
            override fun onReceive(ctxt: Context, intent: Intent) {
                val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                if (id != downloadId) return

                try {
                    appContext.unregisterReceiver(this)
                } catch (_: IllegalArgumentException) {
                }
                if (activeReceiver === this) {
                    activeReceiver = null
                }

                val query = DownloadManager.Query().setFilterById(id)
                val status = downloadManager.query(query)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                        if (idx >= 0) cursor.getInt(idx) else -1
                    } else {
                        -1
                    }
                } ?: -1

                if (status == DownloadManager.STATUS_SUCCESSFUL && file.exists()) {
                    installApk(appContext, file)
                } else {
                    Toast.makeText(appContext, "Не удалось скачать обновление", Toast.LENGTH_LONG).show()
                }
            }
        }

        activeReceiver = onComplete
        ContextCompat.registerReceiver(
            appContext,
            onComplete,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_EXPORTED
        )
    }

    private fun installApk(context: Context, apkFile: File) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
                Toast.makeText(
                    context,
                    "Разрешите установку из этого источника и повторите обновление",
                    Toast.LENGTH_LONG
                ).show()
                val settingsIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(settingsIntent)
                return
            }

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Ошибка запуска установщика: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}
