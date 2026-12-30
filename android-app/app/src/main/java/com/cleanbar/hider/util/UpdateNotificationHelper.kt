package com.cleanbar.hider.util

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.cleanbar.hider.BuildConfig
import com.cleanbar.hider.MainActivity
import com.cleanbar.hider.R
import com.cleanbar.hider.receiver.UpdateNotificationReceiver
import kotlinx.coroutines.sync.Mutex
import java.io.File

object UpdateNotificationHelper {

    const val UPDATE_CHECK_INTERVAL_MS = 12L * 60L * 60L * 1000L
    const val IN_APP_UPDATE_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
    private const val RELEASES_FALLBACK_URL = "https://github.com/sachinmandawi/CleanBar/releases/latest"
    private val checkMutex = Mutex()

    const val CHANNEL_ID = "app_updates"
    const val CHANNEL_NAME = "App Updates"
    const val NOTIFICATION_ID = 9001
    const val ACCENT_COLOR = 0xFF529CCA.toInt()

    const val ACTION_CHECK_UPDATE = "com.cleanbar.hider.action.CHECK_UPDATE"
    const val ACTION_DOWNLOAD_UPDATE = "com.cleanbar.hider.action.DOWNLOAD_UPDATE"
    const val ACTION_LATER_UPDATE = "com.cleanbar.hider.action.LATER_UPDATE"
    const val ACTION_CANCEL_DOWNLOAD = "com.cleanbar.hider.action.CANCEL_DOWNLOAD"
    const val ACTION_INSTALL_UPDATE = "com.cleanbar.hider.action.INSTALL_UPDATE"

    const val EXTRA_DOWNLOAD_URL = "extra_download_url"
    const val EXTRA_LATEST_TAG = "extra_latest_tag"
    const val EXTRA_INSTALL_UPDATE_PATH = "extra_install_update_path"

    private const val REQ_ALARM_CHECK = 9000
    private const val REQ_ACTION_DOWNLOAD = 9002
    private const val REQ_ACTION_LATER = 9003
    private const val REQ_ACTION_CANCEL = 9004
    private const val REQ_OPEN_APP = 9005
    private const val REQ_INSTALL_ACTIVITY = 9006
    private const val REQ_OPEN_BROWSER = 9007

    internal fun shouldCheckForUpdate(
        nowMs: Long,
        lastCheckMs: Long,
        enabled: Boolean
    ): Boolean {
        if (!enabled) return false
        if (lastCheckMs <= 0L) return true
        if (nowMs < lastCheckMs) return true
        return (nowMs - lastCheckMs) >= UPDATE_CHECK_INTERVAL_MS
    }

    internal fun shouldCheckForInAppDialog(
        nowMs: Long,
        lastCheckMs: Long
    ): Boolean {
        if (lastCheckMs <= 0L) return true
        if (nowMs < lastCheckMs) return true
        return (nowMs - lastCheckMs) >= IN_APP_UPDATE_CHECK_INTERVAL_MS
    }

    internal fun isDirectApkDownloadUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        val pathOnly = trimmed.substringBefore('?').substringBefore('#')
        return pathOnly.endsWith(".apk", ignoreCase = true)
    }

    internal fun shouldNotifyForVersion(
        latestTag: String,
        currentVersion: String,
        lastNotifiedTag: String?,
        enabled: Boolean
    ): Boolean {
        if (!enabled) return false
        val trimmed = latestTag.trim()
        if (trimmed.isEmpty()) return false
        if (!UpdateChecker.isNewerVersion(trimmed, currentVersion)) return false
        val normalizedLatest = trimmed.removePrefix("v").removePrefix("V")
        val normalizedLast = lastNotifiedTag?.trim()?.removePrefix("v")?.removePrefix("V")
        return normalizedLatest.isNotEmpty() && normalizedLatest != normalizedLast
    }

    internal fun computeDownloadPercent(downloadedBytes: Long, totalBytes: Long): Int {
        if (totalBytes <= 0L) return 0
        return ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
    }

    fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }
        }
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val channel = nm?.getNotificationChannel(CHANNEL_ID)
            if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) {
                return false
            }
        }
        return true
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Silent notifications when a new CleanBar update is available"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(true)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildCheckPendingIntent(
        context: Context,
        flags: Int = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    ): PendingIntent? {
        val intent = Intent(context, UpdateNotificationReceiver::class.java).apply {
            action = ACTION_CHECK_UPDATE
        }
        return PendingIntent.getBroadcast(context, REQ_ALARM_CHECK, intent, flags)
    }

    fun schedulePeriodicCheck(context: Context, force: Boolean = false) {
        if (!PreferencesHelper.isUpdateNotificationsEnabled(context)) {
            cancelPeriodicCheck(context)
            return
        }
        if (!force) {
            val existing = buildCheckPendingIntent(
                context,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (existing != null) return
        }
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildCheckPendingIntent(context) ?: return
        val triggerAt = System.currentTimeMillis() + UPDATE_CHECK_INTERVAL_MS
        try {
            alarmManager.setInexactRepeating(
                AlarmManager.RTC_WAKEUP,
                triggerAt,
                UPDATE_CHECK_INTERVAL_MS,
                pi
            )
            AppLogger.i("UpdateNotifier", "Scheduled 12h inexact update check")
        } catch (e: Throwable) {
            AppLogger.e("UpdateNotifier", "Failed to schedule periodic update check", e)
        }
    }

    fun cancelPeriodicCheck(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildCheckPendingIntent(
            context,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        try {
            alarmManager.cancel(pi)
            pi.cancel()
            AppLogger.i("UpdateNotifier", "Cancelled periodic update check")
        } catch (e: Throwable) {
            AppLogger.e("UpdateNotifier", "Failed to cancel periodic update check", e)
        }
    }

    private fun openMainActivityPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        return PendingIntent.getActivity(
            context,
            REQ_OPEN_APP,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun notifySafe(context: Context, builder: NotificationCompat.Builder): Boolean {
        if (!canPostNotifications(context)) return false
        ensureChannel(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        return try {
            nm.notify(NOTIFICATION_ID, builder.build())
            true
        } catch (e: SecurityException) {
            AppLogger.w("UpdateNotifier", "POST_NOTIFICATIONS denied", e)
            false
        } catch (e: Throwable) {
            AppLogger.e("UpdateNotifier", "Failed to post notification", e)
            false
        }
    }

    fun showUpdateAvailable(
        context: Context,
        latestTag: String,
        downloadUrl: String
    ): Boolean {
        val updateActionPi = if (isDirectApkDownloadUrl(downloadUrl)) {
            val downloadIntent = Intent(context, UpdateNotificationReceiver::class.java).apply {
                action = ACTION_DOWNLOAD_UPDATE
                putExtra(EXTRA_DOWNLOAD_URL, downloadUrl)
                putExtra(EXTRA_LATEST_TAG, latestTag)
            }
            PendingIntent.getBroadcast(
                context,
                REQ_ACTION_DOWNLOAD,
                downloadIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            val safeBrowserUrl = if (
                downloadUrl.startsWith("https://", ignoreCase = true) ||
                downloadUrl.startsWith("http://", ignoreCase = true)
            ) {
                downloadUrl
            } else {
                RELEASES_FALLBACK_URL
            }
            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(safeBrowserUrl)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            PendingIntent.getActivity(
                context,
                REQ_OPEN_BROWSER,
                browserIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val laterIntent = Intent(context, UpdateNotificationReceiver::class.java).apply {
            action = ACTION_LATER_UPDATE
        }
        val laterPi = PendingIntent.getBroadcast(
            context,
            REQ_ACTION_LATER,
            laterIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_cleanbar_logo_vector)
            .setColor(ACCENT_COLOR)
            .setContentTitle("Update Available: $latestTag")
            .setContentText("New version is ready to download")
            .setSubText("v${BuildConfig.VERSION_NAME} → $latestTag")
            .setContentIntent(openMainActivityPendingIntent(context))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .addAction(0, "Update Now", updateActionPi)
            .addAction(0, "Later", laterPi)

        return notifySafe(context, builder)
    }

    fun showDownloading(
        context: Context,
        latestTag: String,
        progressPercent: Int
    ): Boolean {
        val pct = progressPercent.coerceIn(0, 100)
        val cancelIntent = Intent(context, UpdateNotificationReceiver::class.java).apply {
            action = ACTION_CANCEL_DOWNLOAD
        }
        val cancelPi = PendingIntent.getBroadcast(
            context,
            REQ_ACTION_CANCEL,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_cleanbar_logo_vector)
            .setColor(ACCENT_COLOR)
            .setContentTitle("Downloading $latestTag…")
            .setContentText("$pct%")
            .setProgress(100, pct, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setAutoCancel(false)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .addAction(0, "Cancel", cancelPi)

        return notifySafe(context, builder)
    }

    fun showUpdateReady(
        context: Context,
        latestTag: String,
        apkFile: File
    ): Boolean {
        val installIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_INSTALL_UPDATE
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_INSTALL_UPDATE_PATH, apkFile.absolutePath)
        }
        val installPi = PendingIntent.getActivity(
            context,
            REQ_INSTALL_ACTIVITY,
            installIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_cleanbar_logo_vector)
            .setColor(ACCENT_COLOR)
            .setContentTitle("CleanBar $latestTag Ready")
            .setContentText("Tap Install to update")
            .setContentIntent(installPi)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .addAction(0, "Install", installPi)

        return notifySafe(context, builder)
    }

    fun showDownloadError(context: Context): Boolean {
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_cleanbar_logo_vector)
            .setColor(ACCENT_COLOR)
            .setContentTitle("Update Download Failed")
            .setContentText("Tap to retry in CleanBar")
            .setContentIntent(openMainActivityPendingIntent(context))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)

        return notifySafe(context, builder)
    }

    fun cancelNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        try {
            nm.cancel(NOTIFICATION_ID)
        } catch (_: Throwable) {
        }
    }

    internal fun notifyIfNeeded(context: Context, update: UpdateChecker.UpdateResult): Boolean {
        val appContext = context.applicationContext
        val stillEnabled = PreferencesHelper.isUpdateNotificationsEnabled(appContext)
        val lastNotified = PreferencesHelper.getLastNotifiedUpdateVersion(appContext)
        if (!update.hasUpdate ||
            !shouldNotifyForVersion(
                latestTag = update.latestVersion,
                currentVersion = UpdateChecker.CURRENT_VERSION,
                lastNotifiedTag = lastNotified,
                enabled = stillEnabled
            )
        ) {
            return false
        }
        val posted = showUpdateAvailable(
            context = appContext,
            latestTag = update.latestVersion,
            downloadUrl = update.downloadUrl
        )
        if (posted) {
            PreferencesHelper.setLastNotifiedUpdateVersion(appContext, update.latestVersion)
        }
        return posted
    }

    suspend fun runCoordinatedCheck(block: suspend () -> Unit) {
        if (!checkMutex.tryLock()) return
        try {
            block()
        } finally {
            checkMutex.unlock()
        }
    }

    suspend fun checkAndNotifyIfNeeded(context: Context) {
        if (!checkMutex.tryLock()) return
        try {
            val appContext = context.applicationContext
            val enabled = PreferencesHelper.isUpdateNotificationsEnabled(appContext)
            val nowMs = System.currentTimeMillis()
            val lastCheckMs = PreferencesHelper.getLastUpdateNotifCheckMs(appContext)
            if (!shouldCheckForUpdate(nowMs, lastCheckMs, enabled)) return

            val result = UpdateChecker.checkForUpdates(UpdateChecker.CURRENT_VERSION)
            result.onSuccess { update ->
                PreferencesHelper.setLastUpdateNotifCheckMs(appContext, System.currentTimeMillis())
                notifyIfNeeded(appContext, update)
            }.onFailure { err ->
                AppLogger.w("UpdateNotifier", "Background update check failed: ${err.message}")
            }
        } finally {
            checkMutex.unlock()
        }
    }
}
