package com.cleanbar.hider.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.cleanbar.hider.util.AppLogger
import com.cleanbar.hider.util.UpdateChecker
import com.cleanbar.hider.util.UpdateNotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class UpdateNotificationReceiver : BroadcastReceiver() {

    companion object {
        private const val BROADCAST_TIMEOUT_MS = 8_500L
        private const val DOWNLOAD_TIMEOUT_MS = 120_000L
        private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val jobLock = Any()

        @Volatile
        private var activeDownloadJob: Job? = null
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appContext = context.applicationContext

        when (action) {
            UpdateNotificationHelper.ACTION_CHECK_UPDATE -> {
                val pendingResult = goAsync()
                val finished = AtomicBoolean(false)
                fun finishOnce() {
                    if (finished.compareAndSet(false, true)) {
                        try {
                            pendingResult.finish()
                        } catch (_: Throwable) {
                        }
                    }
                }
                val checkJob = downloadScope.launch {
                    try {
                        withTimeoutOrNull(BROADCAST_TIMEOUT_MS) {
                            UpdateNotificationHelper.checkAndNotifyIfNeeded(appContext)
                        }
                    } catch (_: CancellationException) {
                    } catch (e: Throwable) {
                        AppLogger.e("UpdateNotifReceiver", "Periodic update check failed", e)
                    } finally {
                        finishOnce()
                    }
                }
                downloadScope.launch {
                    delay(BROADCAST_TIMEOUT_MS)
                    if (!finished.get()) {
                        checkJob.cancel()
                        finishOnce()
                    }
                }
            }

            UpdateNotificationHelper.ACTION_DOWNLOAD_UPDATE -> {
                val downloadUrl = intent.getStringExtra(UpdateNotificationHelper.EXTRA_DOWNLOAD_URL)
                val latestTag = intent.getStringExtra(UpdateNotificationHelper.EXTRA_LATEST_TAG)
                if (downloadUrl.isNullOrBlank() || latestTag.isNullOrBlank()) return
                if (!UpdateNotificationHelper.isDirectApkDownloadUrl(downloadUrl)) {
                    UpdateNotificationHelper.showDownloadError(appContext)
                    return
                }

                val pendingResult = goAsync()
                val finished = AtomicBoolean(false)
                fun finishOnce() {
                    if (finished.compareAndSet(false, true)) {
                        try {
                            pendingResult.finish()
                        } catch (_: Throwable) {
                        }
                    }
                }
                val watchdog = downloadScope.launch {
                    delay(BROADCAST_TIMEOUT_MS)
                    finishOnce()
                }
                UpdateNotificationHelper.showDownloading(appContext, latestTag, 0)

                val lastPct = AtomicInteger(0)
                val lastNotifyAtMs = AtomicLong(System.currentTimeMillis())
                val job = downloadScope.launch(start = CoroutineStart.LAZY) {
                    val selfJob = coroutineContext[Job]
                    try {
                        val res = withTimeoutOrNull(DOWNLOAD_TIMEOUT_MS) {
                            UpdateChecker.downloadUpdateWithProgress(
                                appContext,
                                downloadUrl
                            ) { done, total ->
                                if (activeDownloadJob !== selfJob) return@downloadUpdateWithProgress
                                val pct = UpdateNotificationHelper.computeDownloadPercent(done, total)
                                val now = System.currentTimeMillis()
                                val prevPct = lastPct.get()
                                val prevAt = lastNotifyAtMs.get()
                                if (pct != prevPct && (pct == 100 || pct - prevPct >= 2 || now - prevAt >= 400L)) {
                                    lastPct.set(pct)
                                    lastNotifyAtMs.set(now)
                                    UpdateNotificationHelper.showDownloading(appContext, latestTag, pct)
                                }
                            }
                        } ?: Result.failure(Exception("Download timed out"))
                        if (!isActive || activeDownloadJob !== selfJob) return@launch
                        res.onSuccess { apkFile ->
                            UpdateNotificationHelper.showUpdateReady(appContext, latestTag, apkFile)
                        }.onFailure { err ->
                            if (err is CancellationException) {
                                if (activeDownloadJob === selfJob) {
                                    UpdateNotificationHelper.cancelNotification(appContext)
                                }
                            } else {
                                AppLogger.e("UpdateNotifReceiver", "Update download failed", err)
                                if (activeDownloadJob === selfJob) {
                                    UpdateNotificationHelper.showDownloadError(appContext)
                                }
                            }
                        }
                    } catch (_: CancellationException) {
                        if (activeDownloadJob === selfJob) {
                            UpdateNotificationHelper.cancelNotification(appContext)
                        }
                    } catch (e: Throwable) {
                        AppLogger.e("UpdateNotifReceiver", "Unexpected error downloading update", e)
                        if (activeDownloadJob === selfJob) {
                            UpdateNotificationHelper.showDownloadError(appContext)
                        }
                    } finally {
                        watchdog.cancel()
                        synchronized(jobLock) {
                            if (activeDownloadJob === selfJob) {
                                activeDownloadJob = null
                            }
                        }
                        finishOnce()
                    }
                }
                synchronized(jobLock) {
                    activeDownloadJob?.cancel()
                    activeDownloadJob = job
                }
                job.start()
            }

            UpdateNotificationHelper.ACTION_CANCEL_DOWNLOAD -> {
                synchronized(jobLock) {
                    activeDownloadJob?.cancel()
                    activeDownloadJob = null
                }
                UpdateNotificationHelper.cancelNotification(appContext)
            }

            UpdateNotificationHelper.ACTION_LATER_UPDATE -> {
                UpdateNotificationHelper.cancelNotification(appContext)
            }
        }
    }
}
