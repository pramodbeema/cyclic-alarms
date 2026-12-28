package com.example.util

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class FDroidUpdateInfo(
    val latestVersionName: String,
    val latestVersionCode: Long,
    val apkUrl: String,
    val fdroidPageUrl: String,
    val source: String = "F-Droid (f-droid.org)"
)

sealed class UpdateCheckResult {
    data object Idle : UpdateCheckResult()
    data object Checking : UpdateCheckResult()
    data class UpdateAvailable(val info: FDroidUpdateInfo) : UpdateCheckResult()
    data object UpToDate : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

sealed class UpdateInstallState {
    data object Idle : UpdateInstallState()
    data class Downloading(
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val statusText: String
    ) : UpdateInstallState()
    data class ReadyToInstall(
        val apkFile: File,
        val info: FDroidUpdateInfo
    ) : UpdateInstallState()
    data class WaitingForPermission(
        val apkFile: File,
        val info: FDroidUpdateInfo
    ) : UpdateInstallState()
    data class Installing(val info: FDroidUpdateInfo) : UpdateInstallState()
    data class Error(val message: String) : UpdateInstallState()
}

object AppUpdateManager {
    private const val PACKAGE_ID = "com.beemasfincon.cyclicalarms"
    private const val FDROID_API_URL = "https://f-droid.org/api/v1/packages/$PACKAGE_ID"
    const val FDROID_PAGE_URL = "https://f-droid.org/en/packages/$PACKAGE_ID/"
    const val SOURCE_FDROID = "F-Droid (f-droid.org)"

    suspend fun checkFDroidUpdate(currentVersionCode: Long): UpdateCheckResult = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL(FDROID_API_URL)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 10_000
                readTimeout = 10_000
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
                var highest: JSONObject? = null
                var highestCode = 0L
                for (i in 0 until packages.length()) {
                    val pkg = packages.optJSONObject(i) ?: continue
                    val vCode = pkg.optLong("versionCode", 0L)
                    if (vCode > highestCode) {
                        highestCode = vCode
                        highest = pkg
                    }
                    if (suggestedCode > 0L && vCode == suggestedCode) {
                        matched = pkg
                    }
                }
                val chosen = matched ?: highest ?: packages.optJSONObject(0)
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
                        fdroidPageUrl = FDROID_PAGE_URL,
                        source = SOURCE_FDROID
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

    /**
     * Downloads the APK via DownloadManager while emitting live progress updates.
     * Validates the resulting APK archive before returning the File.
     */
    suspend fun downloadApkWithProgress(
        context: Context,
        info: FDroidUpdateInfo,
        onProgress: (UpdateInstallState.Downloading) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val appContext = context.applicationContext
            val fileName = "CyclicAlarms_v${info.latestVersionName}_${info.latestVersionCode}.apk"
            val destDir = appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: return@withContext Result.failure(IllegalStateException("Storage directory unavailable"))
            if (!destDir.exists()) destDir.mkdirs()

            // Remove old versions to save space and avoid confusion
            destDir.listFiles()?.forEach { old ->
                if (old.name.startsWith("CyclicAlarms_v") && old.name.endsWith(".apk")) {
                    old.delete()
                }
            }

            val destFile = File(destDir, fileName)
            if (destFile.exists()) {
                destFile.delete()
            }

            var downloadManagerSucceeded = false
            try {
                val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                val req = DownloadManager.Request(Uri.parse(info.apkUrl))
                    .setTitle("Cyclic Alarms v${info.latestVersionName}")
                    .setDescription("Downloading update from ${info.source}…")
                    .setMimeType("application/vnd.android.package-archive")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationUri(Uri.fromFile(destFile))
                    .setAllowedOverMetered(true)
                    .setAllowedOverRoaming(true)

                val downloadId = dm.enqueue(req)
                onProgress(UpdateInstallState.Downloading(0, 0L, 0L, "Starting download…"))

                var completed = false
                var failedReason: String? = null
                var lastTick = System.currentTimeMillis()

                while (!completed && failedReason == null) {
                    delay(400)
                    val query = DownloadManager.Query().setFilterById(downloadId)
                    dm.query(query)?.use { cursor ->
                        if (!cursor.moveToFirst()) {
                            failedReason = "Download cancelled or removed."
                            return@use
                        }
                        val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                        val dlIdx = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                        val totalIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                        val reasonIdx = cursor.getColumnIndex(DownloadManager.COLUMN_REASON)

                        val status = if (statusIdx >= 0) cursor.getInt(statusIdx) else -1
                        val downloaded = if (dlIdx >= 0) cursor.getLong(dlIdx).coerceAtLeast(0L) else 0L
                        val total = if (totalIdx >= 0) cursor.getLong(totalIdx).coerceAtLeast(0L) else 0L
                        val percent = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else -1

                        when (status) {
                            DownloadManager.STATUS_PENDING -> {
                                onProgress(UpdateInstallState.Downloading(0, 0L, total, "Queued…"))
                            }
                            DownloadManager.STATUS_PAUSED -> {
                                onProgress(UpdateInstallState.Downloading(percent, downloaded, total, "Paused — waiting for network…"))
                            }
                            DownloadManager.STATUS_RUNNING -> {
                                lastTick = System.currentTimeMillis()
                                val label = if (total > 0L) {
                                    "Downloading… ${formatBytes(downloaded)} / ${formatBytes(total)}"
                                } else {
                                    "Downloading… ${formatBytes(downloaded)}"
                                }
                                onProgress(UpdateInstallState.Downloading(percent, downloaded, total, label))
                            }
                            DownloadManager.STATUS_SUCCESSFUL -> {
                                completed = true
                            }
                            DownloadManager.STATUS_FAILED -> {
                                val reason = if (reasonIdx >= 0) cursor.getInt(reasonIdx) else -1
                                failedReason = "Download failed (${downloadErrorText(reason)})."
                            }
                        }
                    }
                    if (System.currentTimeMillis() - lastTick > 180_000L && !completed) {
                        failedReason = "Download timed out."
                    }
                }

                if (completed && validateApkFile(appContext, destFile) == null) {
                    downloadManagerSucceeded = true
                }
            } catch (_: Exception) {
                downloadManagerSucceeded = false
            }

            // Fallback: direct HTTP stream download (handles devices with disabled/restricted DownloadManager)
            if (!downloadManagerSucceeded) {
                if (destFile.exists()) destFile.delete()
                onProgress(UpdateInstallState.Downloading(0, 0L, 0L, "Downloading directly from F-Droid…"))
                var httpConn: HttpURLConnection? = null
                try {
                    val url = URL(info.apkUrl)
                    httpConn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        instanceFollowRedirects = true
                        connectTimeout = 15_000
                        readTimeout = 30_000
                        setRequestProperty("User-Agent", "CyclicAlarms-Android")
                    }
                    val respCode = httpConn.responseCode
                    if (respCode !in 200..299) {
                        return@withContext Result.failure(IllegalStateException("Server returned HTTP $respCode"))
                    }
                    val totalBytes = httpConn.contentLengthLong.coerceAtLeast(0L)
                    var downloadedBytes = 0L
                    var lastEmit = 0L
                    httpConn.inputStream.use { input ->
                        destFile.outputStream().use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                downloadedBytes += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= 200L) {
                                    lastEmit = now
                                    val pct = if (totalBytes > 0L) ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100) else -1
                                    val lbl = if (totalBytes > 0L) {
                                        "Downloading… ${formatBytes(downloadedBytes)} / ${formatBytes(totalBytes)}"
                                    } else {
                                        "Downloading… ${formatBytes(downloadedBytes)}"
                                    }
                                    onProgress(UpdateInstallState.Downloading(pct, downloadedBytes, totalBytes, lbl))
                                }
                            }
                            output.flush()
                        }
                    }
                } finally {
                    httpConn?.disconnect()
                }
            }

            val validation = validateApkFile(appContext, destFile)
            if (validation != null) {
                return@withContext Result.failure(IllegalStateException(validation))
            }

            Result.success(destFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Validates that the file exists, is non-empty, and is a parseable APK for this package.
     * Returns null when valid, or a human-readable error message when invalid.
     */
    fun validateApkFile(context: Context, apkFile: File): String? {
        if (!apkFile.exists() || apkFile.length() <= 1024L) {
            return "Downloaded APK file is missing or incomplete. Please download again."
        }
        return try {
            val pm = context.packageManager
            val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }
            when {
                archiveInfo == null -> "Invalid APK package. Please re-download from F-Droid."
                archiveInfo.packageName != context.packageName ->
                    "Downloaded APK belongs to a different app (${archiveInfo.packageName})."
                else -> null
            }
        } catch (_: Exception) {
            "Could not verify the APK file. Please re-download."
        }
    }

    fun getFileProviderUri(context: Context, apkFile: File): Uri {
        return FileProvider.getUriForFile(
            context.applicationContext,
            "${context.packageName}.fileprovider",
            apkFile
        )
    }

    fun canInstallPackages(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(permIntent)
        }
    }

    /**
     * Result of attempting to launch the system package installer.
     */
    sealed class InstallLaunchResult {
        data object Launched : InstallLaunchResult()
        data object PermissionRequired : InstallLaunchResult()
        data class InvalidApk(val message: String) : InstallLaunchResult()
    }

    fun promptInstallApkFile(context: Context, apkFile: File): InstallLaunchResult {
        val validationError = validateApkFile(context, apkFile)
        if (validationError != null) {
            return InstallLaunchResult.InvalidApk(validationError)
        }
        if (!canInstallPackages(context)) {
            openInstallPermissionSettings(context)
            return InstallLaunchResult.PermissionRequired
        }
        return try {
            val contentUri = getFileProviderUri(context, apkFile)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            context.startActivity(installIntent)
            InstallLaunchResult.Launched
        } catch (e: Exception) {
            InstallLaunchResult.InvalidApk(e.localizedMessage ?: "Failed to launch installer.")
        }
    }

    fun openFDroidPage(context: Context, url: String = FDROID_PAGE_URL) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (_: Exception) {}
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        return String.format("%.1f MB", mb)
    }

    private fun downloadErrorText(reason: Int): String = when (reason) {
        DownloadManager.ERROR_CANNOT_RESUME -> "cannot resume"
        DownloadManager.ERROR_DEVICE_NOT_FOUND -> "storage unavailable"
        DownloadManager.ERROR_FILE_ERROR -> "file error"
        DownloadManager.ERROR_HTTP_DATA_ERROR -> "network data error"
        DownloadManager.ERROR_INSUFFICIENT_SPACE -> "insufficient storage"
        DownloadManager.ERROR_TOO_MANY_REDIRECTS -> "too many redirects"
        DownloadManager.ERROR_UNHANDLED_HTTP_CODE -> "unexpected server response"
        else -> "error $reason"
    }
}
