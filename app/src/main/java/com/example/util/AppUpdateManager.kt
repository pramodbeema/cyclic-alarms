package com.example.util

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class FDroidUpdateInfo(
    val latestVersionName: String,
    val latestVersionCode: Long,
    val apkUrl: String,
    val fdroidPageUrl: String
)

sealed class UpdateCheckResult {
    data object Idle : UpdateCheckResult()
    data object Checking : UpdateCheckResult()
    data class UpdateAvailable(val info: FDroidUpdateInfo) : UpdateCheckResult()
    data object UpToDate : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

object AppUpdateManager {
    private const val PACKAGE_ID = "com.beemasfincon.cyclicalarms"
    private const val FDROID_API_URL = "https://f-droid.org/api/v1/packages/$PACKAGE_ID"
    const val FDROID_PAGE_URL = "https://f-droid.org/en/packages/$PACKAGE_ID/"

    suspend fun checkFDroidUpdate(currentVersionCode: Long): UpdateCheckResult = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL(FDROID_API_URL)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "CyclicAlarms-Android")
            }

            val code = conn.responseCode
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error("F-Droid server returned HTTP $code")
            }

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val suggestedCode = json.optLong("suggestedVersionCode", 0L)
            val packages = json.optJSONArray("packages")

            var latestVersionCode = suggestedCode
            var latestVersionName = suggestedCode.toString()

            if (packages != null && packages.length() > 0) {
                var matched: JSONObject? = null
                for (i in 0 until packages.length()) {
                    val pkg = packages.optJSONObject(i) ?: continue
                    if (pkg.optLong("versionCode", 0L) == suggestedCode) {
                        matched = pkg
                        break
                    }
                }
                val chosen = matched ?: packages.optJSONObject(0)
                if (chosen != null) {
                    latestVersionCode = chosen.optLong("versionCode", suggestedCode)
                    latestVersionName = chosen.optString("versionName", latestVersionCode.toString())
                }
            }

            if (latestVersionCode > currentVersionCode) {
                val apkUrl = "https://f-droid.org/repo/${PACKAGE_ID}_${latestVersionCode}.apk"
                UpdateCheckResult.UpdateAvailable(
                    FDroidUpdateInfo(
                        latestVersionName = latestVersionName,
                        latestVersionCode = latestVersionCode,
                        apkUrl = apkUrl,
                        fdroidPageUrl = FDROID_PAGE_URL
                    )
                )
            } else {
                UpdateCheckResult.UpToDate
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.localizedMessage ?: "Network error")
        } finally {
            conn?.disconnect()
        }
    }

    fun downloadApk(
        context: Context,
        info: FDroidUpdateInfo,
        onComplete: (Uri?) -> Unit
    ) {
        try {
            val appContext = context.applicationContext
            val fileName = "CyclicAlarms_v${info.latestVersionName}_${info.latestVersionCode}.apk"
            val destDir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            val destFile = File(destDir, fileName)
            if (destFile.exists()) destFile.delete()

            val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val req = DownloadManager.Request(Uri.parse(info.apkUrl))
                .setTitle("Cyclic Alarms v${info.latestVersionName}")
                .setDescription("Downloading update from F-Droid…")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationUri(Uri.fromFile(destFile))
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(true)

            val downloadId = dm.enqueue(req)

            val receiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    val id = intent?.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L) ?: -1L
                    if (id != downloadId) return
                    try {
                        appContext.unregisterReceiver(this)
                    } catch (_: Exception) {}

                    val query = DownloadManager.Query().setFilterById(downloadId)
                    dm.query(query)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                            val status = if (statusIdx >= 0) cursor.getInt(statusIdx) else -1
                            if (status == DownloadManager.STATUS_SUCCESSFUL && destFile.exists()) {
                                val contentUri = FileProvider.getUriForFile(
                                    appContext,
                                    "${appContext.packageName}.fileprovider",
                                    destFile
                                )
                                onComplete(contentUri)
                                return
                            }
                        }
                    }
                    onComplete(null)
                }
            }

            ContextCompat.registerReceiver(
                appContext,
                receiver,
                IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                ContextCompat.RECEIVER_EXPORTED
            )
        } catch (_: Exception) {
            onComplete(null)
        }
    }

    fun promptInstallApk(context: Context, apkUri: Uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(permIntent)
            return
        }

        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(installIntent)
    }

    fun openFDroidPage(context: Context, url: String = FDROID_PAGE_URL) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (_: Exception) {}
    }
}
