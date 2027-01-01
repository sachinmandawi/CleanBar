package com.cleanbar.hider.util

import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import com.cleanbar.hider.BuildConfig
import com.cleanbar.hider.shizuku.ImmersiveController
import com.cleanbar.hider.shizuku.ShizukuManager
import com.cleanbar.hider.shizuku.SystemTweaksController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

object AppLogger {

    private const val MAX_LOGS = 150
    private const val MAX_CRASH_BYTES = 32 * 1024
    private const val CRASH_FILE = "last_crash.txt"
    private val crashCaptureInstalled = AtomicBoolean(false)
    private val logQueue = ArrayDeque<LogEntry>()
    private val lock = Any()
    // NOTE: no shared SimpleDateFormat field — it is not thread-safe and
    // getFormattedDiagnosticReport() can be called from concurrent coroutines.

    data class LogEntry(
        val timestamp: Long,
        val level: String,
        val tag: String,
        val message: String
    )

    fun d(tag: String, message: String) = log("DEBUG", tag, message)
    fun i(tag: String, message: String) = log("INFO", tag, message)
    fun w(tag: String, message: String, throwable: Throwable? = null) {
        val extra = throwable?.let { " [${it.javaClass.simpleName}: ${it.message}]" } ?: ""
        log("WARN", tag, message + extra)
    }
    fun e(tag: String, message: String, throwable: Throwable? = null) {
        val stack = throwable?.let { "\n${android.util.Log.getStackTraceString(it)}" } ?: ""
        log("ERROR", tag, message + stack)
    }

    private fun log(level: String, tag: String, message: String) {
        synchronized(lock) {
            if (logQueue.size >= MAX_LOGS) {
                logQueue.pollFirst()
            }
            logQueue.addLast(LogEntry(System.currentTimeMillis(), level, tag, message))
        }
        when (level) {
            "DEBUG" -> android.util.Log.d(tag, message)
            "INFO" -> android.util.Log.i(tag, message)
            "WARN" -> android.util.Log.w(tag, message)
            "ERROR" -> android.util.Log.e(tag, message)
        }
    }

    fun getLogs(): List<LogEntry> {
        synchronized(lock) {
            return logQueue.toList()
        }
    }

    fun clearLogs() {
        synchronized(lock) {
            logQueue.clear()
        }
    }

    /**
     * Persists the last uncaught exception (with recent log snapshot) to disk so it
     * survives process death and appears in the next diagnostic report. Install once
     * per process, as early as possible (MainActivity.onCreate).
     */
    fun installCrashCapture(context: Context) {
        if (!crashCaptureInstalled.compareAndSet(false, true)) return
        val appContext = context.applicationContext

        Thread({
            try {
                val crashFile = File(appContext.filesDir, CRASH_FILE)
                if (crashFile.exists() && crashFile.length() > 0L) {
                    val sample = readCappedUtf8(crashFile, 256)
                    if (sample.isNotBlank()) {
                        log("ERROR", "CrashCapture", "Previous crash restored from disk (see Last Crash section in diagnostic report)")
                    }
                }
            } catch (_: Throwable) {
            }
        }, "cleanbar-crash-probe").apply { isDaemon = true; start() }

        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val report = buildString {
                    append("Time: ").append(Date(System.currentTimeMillis())).append("\n")
                    append("Thread: ").append(thread.name).append("\n")
                    append(android.util.Log.getStackTraceString(throwable))
                    append("\n--- Recent logs ---\n")
                    getLogs().takeLast(50).forEach { entry ->
                        append("[${entry.level}] [${entry.tag}] ${entry.message}\n")
                    }
                }
                File(appContext.filesDir, CRASH_FILE).writeText(report)
            } catch (_: Throwable) {
            } finally {
                previous?.uncaughtException(thread, throwable)
            }
        }
    }

    private fun readCappedUtf8(file: File, maxBytes: Int): String {
        val len = file.length()
        if (len <= 0L) return ""
        val toRead = minOf(len, maxBytes.toLong()).toInt()
        val buf = ByteArray(toRead)
        var offset = 0
        FileInputStream(file).use { input ->
            while (offset < toRead) {
                val read = input.read(buf, offset, toRead - offset)
                if (read <= 0) break
                offset += read
            }
        }
        val text = String(buf, 0, offset, Charsets.UTF_8)
        return if (len > maxBytes) "$text\n... (truncated, ${len} bytes total)" else text
    }

    fun wipePersistedCrash(context: Context) {
        try {
            File(context.applicationContext.filesDir, CRASH_FILE).delete()
        } catch (_: Throwable) {
        }
    }

    suspend fun getFormattedDiagnosticReport(context: Context): String = withContext(Dispatchers.IO) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isBatteryExempt = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        val areNotificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        val canExactAlarms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager
            am?.canScheduleExactAlarms() ?: false
        } else {
            true
        }

        val sb = StringBuilder()
        sb.append("### CleanBar Diagnostic Report\n")
        sb.append("```yaml\n")
        sb.append("App Version: ").append(BuildConfig.VERSION_NAME).append(" (").append(BuildConfig.VERSION_CODE).append(")\n")
        sb.append("Device Manufacturer: ").append(Build.MANUFACTURER).append("\n")
        sb.append("Device Model: ").append(Build.MODEL).append(" (").append(Build.DEVICE).append(")\n")
        sb.append("Android Version: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
        sb.append("Build Fingerprint: ").append(Build.FINGERPRINT).append("\n")
        val shizukuRunning = ShizukuManager.isShizukuAvailable()
        sb.append("Shizuku Installed: ").append(ShizukuManager.isShizukuInstalled(context)).append("\n")
        sb.append("Shizuku Running: ").append(shizukuRunning).append("\n")
        sb.append("Shizuku Permission: ").append(ShizukuManager.hasPermission()).append("\n")
        if (shizukuRunning) {
            sb.append("Shizuku Version: ").append(ShizukuManager.getVersionOrNull() ?: "unknown").append("\n")
            sb.append("Shizuku isPreV11: ").append(ShizukuManager.isPreV11OrNull() ?: "unknown").append("\n")
            sb.append("Shizuku Rationale: ").append(ShizukuManager.shouldShowRequestPermissionRationaleOrNull() ?: "unknown").append("\n")
            sb.append("Shizuku checkSelfPermission: ").append(ShizukuManager.rawCheckSelfPermissionOrNull() ?: "unknown").append("\n")
        }
        sb.append("Shizuku Last Permission Event: ").append(ShizukuManager.lastPermissionEvent).append("\n")
        sb.append("Battery Optimization Exempt: ").append(isBatteryExempt).append("\n")
        sb.append("Notifications Enabled: ").append(areNotificationsEnabled).append("\n")
        sb.append("Exact Alarms Allowed: ").append(canExactAlarms).append("\n")
        sb.append("Target Status Bar Hidden: ").append(PreferencesHelper.isTargetHidden(context)).append("\n")
        sb.append("Auto-Reapply on Unlock: ").append(PreferencesHelper.isPersistentModeEnabled(context)).append("\n")
        sb.append("Reveal Clock in Shade: ").append(PreferencesHelper.isRevealInShadeEnabled(context)).append("\n")
        sb.append("Show on Lock Screen: ").append(PreferencesHelper.isShowOnLockScreenEnabled(context)).append("\n")
        sb.append("OEM Clock Guard (auto): ").append(PreferencesHelper.isOemClockGuardEnabled(context)).append("\n")
        sb.append("Daily Schedule Enabled: ").append(PreferencesHelper.isScheduleEnabled(context)).append("\n")
        sb.append("App Rules Enabled: ").append(PreferencesHelper.isAppRulesEnabled(context)).append("\n")
        sb.append("App Rules Mode: ").append(PreferencesHelper.getAppRulesGlobalMode(context).name).append("\n")
        sb.append("App Rules Count: ").append(PreferencesHelper.getSelectedAppPackages(context).size).append("\n")
        sb.append("Pending Target Hidden: ").append(PreferencesHelper.getPendingTargetHidden(context) ?: "none").append("\n")
        sb.append("Single Icon Hidden: ").append(PreferencesHelper.getSingleIconHidden(context).sorted().joinToString(",").ifEmpty { "none" }).append("\n")
        val resetAt = PreferencesHelper.getBatteryResetAtMillis(context)
        sb.append("Battery Spoof Pref: ").append(PreferencesHelper.isBatterySpoofEnabled(context)).append("\n")
        sb.append("Battery Auto-Reset: ").append(
            if (resetAt > System.currentTimeMillis()) ScheduleLogic.formatRemainingDuration(resetAt - System.currentTimeMillis())
            else "${PreferencesHelper.getBatteryResetMinutes(context)}m"
        ).append("\n")

        if (ShizukuManager.hasPermission()) {
            val state = ImmersiveController.readSystemState()
            val policy = state?.first.orEmpty()
            val blacklist = state?.second.orEmpty()
            val disabled = state?.third.orEmpty().replace("\n", "; ")
            sb.append("policy_control: ").append(policy.ifEmpty { "null" }).append("\n")
            sb.append("icon_blacklist (secure): ").append(blacklist.ifEmpty { "null" }).append("\n")
            sb.append("StatusBar mDisabled1: ").append(disabled.ifEmpty { "null" }).append("\n")

            val bat = SystemTweaksController.readBatteryState()
            if (bat != null) {
                sb.append("Battery Service: level=").append(bat.level)
                    .append(", charging=").append(bat.isCharging)
                    .append(", spoofed=").append(bat.isSpoofed).append("\n")
            }
            val anim = SystemTweaksController.readAnimationScales()
            if (anim != null) {
                sb.append("Animation Scales: w=").append(SystemTweaksController.formatScaleArg(anim.window))
                    .append(" t=").append(SystemTweaksController.formatScaleArg(anim.transition))
                    .append(" a=").append(SystemTweaksController.formatScaleArg(anim.animator)).append("\n")
            }
        }
        sb.append("```\n\n")

        val currentLogs = getLogs()
        sb.append("#### Recent Event Logs (Last ").append(currentLogs.size).append("):\n")
        sb.append("```text\n")
        if (currentLogs.isEmpty()) {
            sb.append("No events logged yet.\n")
        } else {
            val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())
            for (entry in currentLogs) {
                val time = timeFormat.format(Date(entry.timestamp))
                sb.append("[").append(time).append("] [").append(entry.level).append("] [")
                    .append(entry.tag).append("] ").append(entry.message).append("\n")
            }
        }
        sb.append("```\n")

        try {
            val crashFile = File(context.applicationContext.filesDir, CRASH_FILE)
            if (crashFile.exists()) {
                val crashText = readCappedUtf8(crashFile, MAX_CRASH_BYTES)
                if (crashText.isNotBlank()) {
                    sb.append("\n#### Last Crash (from previous run)\n")
                    sb.append("```text\n")
                    sb.append(crashText)
                    if (!crashText.endsWith("\n")) sb.append("\n")
                    sb.append("```\n")
                }
            }
        } catch (_: Throwable) {
        }

        sb.toString()
    }
}
