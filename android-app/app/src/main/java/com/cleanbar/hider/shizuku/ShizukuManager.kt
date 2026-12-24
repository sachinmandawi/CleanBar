package com.cleanbar.hider.shizuku

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.cleanbar.hider.util.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

object ShizukuManager {

    const val SHIZUKU_REQ_CODE = 1001
    private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private val SHIZUKU_PACKAGES = listOf(
        SHIZUKU_PACKAGE,
        "af.shizuku.plus.api",
        "com.hamondev.shevery"
    )

    private val newProcessMethod by lazy {
        Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java
        ).apply { isAccessible = true }
    }

    private fun findInstalledShizukuPackage(context: Context): String? {
        for (pkg in SHIZUKU_PACKAGES) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.packageManager.getPackageInfo(
                        pkg,
                        PackageManager.PackageInfoFlags.of(0)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    context.packageManager.getPackageInfo(pkg, 0)
                }
                return pkg
            } catch (_: Exception) {
            }
        }
        return null
    }

    fun isShizukuInstalled(context: Context): Boolean {
        if (isShizukuAvailable()) return true
        return findInstalledShizukuPackage(context) != null
    }

    fun openShizuku(context: Context): Boolean {
        return try {
            val pkg = findInstalledShizukuPackage(context) ?: SHIZUKU_PACKAGE
            val intent = context.packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    fun openShizukuPlayStore(context: Context) {
        try {
            val intent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=$SHIZUKU_PACKAGE")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Throwable) {
        }
    }

    fun isShizukuAvailable(): Boolean {
        return try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
    }

    fun hasPermission(): Boolean {
        if (!isShizukuAvailable()) return false
        return try {
            if (Shizuku.isPreV11()) {
                false
            } else {
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun requestPermission(listener: Shizuku.OnRequestPermissionResultListener) {
        if (!isShizukuAvailable()) return
        val isPreV11 = try {
            Shizuku.isPreV11()
        } catch (e: Throwable) {
            AppLogger.w("ShizukuManager", "Failed to query Shizuku version", e)
            return
        }
        if (isPreV11) return

        try {
            Shizuku.removeRequestPermissionResultListener(listener)
        } catch (_: Throwable) {
        }

        try {
            Shizuku.addRequestPermissionResultListener(listener)
            Shizuku.requestPermission(SHIZUKU_REQ_CODE)
        } catch (e: Throwable) {
            AppLogger.w("ShizukuManager", "Failed to request Shizuku permission", e)
        }
    }

    /**
     * Safely awaits a [Process] using no-arg [Process.waitFor] inside a daemon waiter thread.
     * Avoids `waitFor(timeout, unit)` + `exitValue()` race bugs in `ShizukuRemoteProcess`
     * where `exitValue()` throws `IllegalThreadStateException: process hasn't exited`.
     */
    internal fun awaitProcessResult(process: Process, timeoutSeconds: Long): Result<String> {
        val output = StringBuilder()
        val errorOutput = StringBuilder()
        val finished = AtomicBoolean(false)
        val exitCodeRef = AtomicInteger(-1)
        val waitErrorRef = AtomicReference<Throwable?>(null)

        val stdoutThread = Thread {
            try {
                BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        synchronized(output) {
                            output.append(line).append('\n')
                        }
                    }
                }
            } catch (_: Throwable) {
            }
        }.apply { isDaemon = true; start() }

        val stderrThread = Thread {
            try {
                BufferedReader(InputStreamReader(process.errorStream)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        synchronized(errorOutput) {
                            errorOutput.append(line).append('\n')
                        }
                    }
                }
            } catch (_: Throwable) {
            }
        }.apply { isDaemon = true; start() }

        val waiterThread = Thread {
            try {
                exitCodeRef.set(process.waitFor())
                finished.set(true)
            } catch (t: Throwable) {
                waitErrorRef.set(t)
            }
        }.apply { isDaemon = true; start() }

        val safeTimeoutSeconds = timeoutSeconds.coerceAtLeast(1L)
        waiterThread.join(safeTimeoutSeconds * 1000L)

        if (!finished.get()) {
            val waitError = waitErrorRef.get()
            if (waitError != null) {
                return Result.failure(waitError)
            }
            try {
                process.destroy()
            } catch (_: Throwable) {
            }
            waiterThread.interrupt()
            return Result.failure(RuntimeException("Command timed out after ${safeTimeoutSeconds}s"))
        }

        stdoutThread.join(500)
        stderrThread.join(500)

        val exitCode = exitCodeRef.get()
        val outputStr = synchronized(output) { output.toString().trim() }
        val errStr = synchronized(errorOutput) { errorOutput.toString().trim() }

        return if (exitCode == 0) {
            Result.success(outputStr)
        } else {
            Result.failure(RuntimeException(errStr.ifEmpty { outputStr.ifEmpty { "Exit code: $exitCode" } }))
        }
    }

    /**
     * Executes shell command using Shizuku privileged binder process safely
     * with concurrent stdout/stderr draining and timeout protection.
     */
    suspend fun executeCommand(
        command: String,
        timeoutSeconds: Long = 6L
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!hasPermission()) {
            return@withContext Result.failure(IllegalStateException("Shizuku permission not granted"))
        }

        var process: Process? = null
        try {
            process = newProcessMethod.invoke(null, arrayOf("sh", "-c", command), null, null) as Process
            awaitProcessResult(process, timeoutSeconds)
        } catch (e: Throwable) {
            Result.failure(e)
        } finally {
            try {
                process?.destroy()
            } catch (_: Throwable) {
            }
        }
    }
}
