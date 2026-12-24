package com.cleanbar.hider.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.cleanbar.hider.util.AppLogger
import com.cleanbar.hider.util.UpdateChecker
import com.cleanbar.hider.util.UpdateNotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class UpdateNotificationReceiver : BroadcastReceiver() {

    companion object {
        private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        @Volatile
        private var activeDownloadJob: Job? = null
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appContext = context.applicationContext

        when (action) {
            UpdateNotificationHelper.ACTION_CHECK_UPDATE -> {
                val pendingResult = goAsync()
                downloadScope.launch {
                    try {
                        UpdateNotificationHelper.checkAndNotifyIfNeeded(appContext)
                    } catch (e: Throwable) {
                        AppLogger.e("UpdateNotifReceiver", "Periodic update check failed", e)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            UpdateNotificationHelper.ACTION_DOWNLOAD_UPDATE -> {
                val downloadUrl = intent.getStringExtra(UpdateNotificationHelper.EXTRA_DOWNLOAD_URL)
                val latestTag = intent.getStringExtra(UpdateNotificationHelper.EXTRA_LATEST_TAG)
                if (downloadUrl.isNullOrBlank() || latestTag.isNullOrBlank()) return

                activeDownloadJob?.cancel()
                val pendingResult = goAsync()
                UpdateNotificationHelper.showDownloading(appContext, latestTag, 0)

                var lastPct = 0
                var lastNotifyAtMs = System.currentTimeMillis()
                val job = downloadScope.launch {
                    val selfJob = coroutineContext[Job]
                    try {
                        val res = UpdateChecker.downloadUpdateWithProgress(
                            appContext,
                            downloadUrl
                        ) { done, total ->
                            val pct = UpdateNotificationHelper.computeDownloadPercent(done, total)
                            val now = System.currentTimeMillis()
                            if (pct != lastPct && (pct == 100 || pct - lastPct >= 2 || now - lastNotifyAtMs >= 400L)) {
                                lastPct = pct
                                lastNotifyAtMs = now
                                UpdateNotificationHelper.showDownloading(appContext, latestTag, pct)
                            }
                        }
                        res.onSuccess { apkFile ->
                            UpdateNotificationHelper.showUpdateReady(appContext, latestTag, apkFile)
                        }.onFailure { err ->
                            if (err is CancellationException) {
                                if (activeDownloadJob === selfJob) {
                                    UpdateNotificationHelper.cancelNotification(appContext)
                                }
                            } else {
                                AppLogger.e("UpdateNotifReceiver", "Update download failed", err)
                                UpdateNotificationHelper.showDownloadError(appContext)
                            }
                        }
                    } catch (_: CancellationException) {
                        if (activeDownloadJob === selfJob) {
                            UpdateNotificationHelper.cancelNotification(appContext)
                        }
                    } catch (e: Throwable) {
                        AppLogger.e("UpdateNotifReceiver", "Unexpected error downloading update", e)
                        UpdateNotificationHelper.showDownloadError(appContext)
                    } finally {
                        if (activeDownloadJob === selfJob) {
                            activeDownloadJob = null
                        }
                        pendingResult.finish()
                    }
                }
                activeDownloadJob = job
            }

            UpdateNotificationHelper.ACTION_CANCEL_DOWNLOAD -> {
                activeDownloadJob?.cancel()
                activeDownloadJob = null
                UpdateNotificationHelper.cancelNotification(appContext)
            }

            UpdateNotificationHelper.ACTION_LATER_UPDATE -> {
                UpdateNotificationHelper.cancelNotification(appContext)
            }
        }
    }
}
