package com.cleanbar.hider.shizuku

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.cleanbar.hider.util.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.lang.reflect.InvocationTargetException
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

sealed class ShizukuPermissionRequestResult {
    data class Requested(val rationaleShown: Boolean) : ShizukuPermissionRequestResult()
    data object AlreadyGranted : ShizukuPermissionRequestResult()
    data object Unavailable : ShizukuPermissionRequestResult()
    data object PreV11 : ShizukuPermissionRequestResult()
    data class Error(val throwable: Throwable) : ShizukuPermissionRequestResult()
}

object ShizukuManager {

    const val SHIZUKU_REQ_CODE = 1001
    private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val MAX_OUTPUT_CHARS = 256 * 1024
    private const val MAX_CONCURRENT_COMMANDS = 4
    private val commandSlots = Semaphore(MAX_CONCURRENT_COMMANDS, true)
    private val SHIZUKU_PACKAGES = listOf(
        SHIZUKU_PACKAGE,
        "af.shizuku.plus.api",
        "com.hamondev.shevery"
    )

    private val threadCounter = AtomicInteger(0)
    private val processIoPool = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "cleanbar-shz-${threadCounter.incrementAndGet()}").apply {
            isDaemon = true
        }
    }

    @Volatile
    var lastPermissionEvent: String = "none"
        private set

    internal fun recordPermissionEvent(event: String) {
        lastPermissionEvent = event
    }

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
                AppLogger.w("ShizukuManager", "No launch intent for Shizuku package: $pkg")
                false
            }
        } catch (e: Throwable) {
            AppLogger.w("ShizukuManager", "Failed to open Shizuku", e)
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
        } catch (e: Throwable) {
            AppLogger.w("ShizukuManager", "Failed to open Shizuku Play Store link", e)
        }
    }

    fun isShizukuAvailable(): Boolean {
        return try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
    }

    fun getVersionOrNull(): Int? {
        if (!isShizukuAvailable()) return null
        return try {
            Shizuku.getVersion()
        } catch (_: Throwable) {
            null
        }
    }

    fun isPreV11OrNull(): Boolean? {
        if (!isShizukuAvailable()) return null
        return try {
            Shizuku.isPreV11()
        } catch (_: Throwable) {
            null
        }
    }

    fun shouldShowRequestPermissionRationaleOrNull(): Boolean? {
        if (!isShizukuAvailable()) return null
        return try {
            Shizuku.shouldShowRequestPermissionRationale()
        } catch (_: Throwable) {
            null
        }
    }

    fun rawCheckSelfPermissionOrNull(): Int? {
        if (!isShizukuAvailable()) return null
        return try {
            Shizuku.checkSelfPermission()
        } catch (_: Throwable) {
            null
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

    /**
     * Dispatches Shizuku's runtime permission request without churning listeners
     * owned by MainActivity, returning a typed result with diagnostic logging.
     */
    fun requestPermission(): ShizukuPermissionRequestResult {
        if (!isShizukuAvailable()) {
            lastPermissionEvent = "request:unavailable"
            AppLogger.w("ShizukuManager", "requestPermission skipped: binder unavailable")
            return ShizukuPermissionRequestResult.Unavailable
        }
        val version = getVersionOrNull()
        val isPreV11 = try {
            Shizuku.isPreV11()
        } catch (e: Throwable) {
            lastPermissionEvent = "request:version_error:${e.javaClass.simpleName}"
            AppLogger.w("ShizukuManager", "Failed to query Shizuku version", e)
            return ShizukuPermissionRequestResult.Error(e)
        }
        if (isPreV11) {
            lastPermissionEvent = "request:pre_v11(v=$version)"
            AppLogger.w("ShizukuManager", "requestPermission skipped: Shizuku pre-v11 (v=$version)")
            return ShizukuPermissionRequestResult.PreV11
        }
        val selfPerm = try {
            Shizuku.checkSelfPermission()
        } catch (e: Throwable) {
            lastPermissionEvent = "request:check_error:${e.javaClass.simpleName}"
            AppLogger.w("ShizukuManager", "Failed to check Shizuku permission", e)
            return ShizukuPermissionRequestResult.Error(e)
        }
        if (selfPerm == PackageManager.PERMISSION_GRANTED) {
            lastPermissionEvent = "request:already_granted"
            AppLogger.i("ShizukuManager", "requestPermission: already granted (v=$version)")
            return ShizukuPermissionRequestResult.AlreadyGranted
        }
        val rationale = shouldShowRequestPermissionRationaleOrNull() == true
        return try {
            lastPermissionEvent = "request:dispatched(v=$version,rationale=$rationale,self=$selfPerm)"
            AppLogger.i(
                "ShizukuManager",
                "Dispatching Shizuku.requestPermission($SHIZUKU_REQ_CODE) v=$version rationale=$rationale self=$selfPerm"
            )
            Shizuku.requestPermission(SHIZUKU_REQ_CODE)
            ShizukuPermissionRequestResult.Requested(rationaleShown = rationale)
        } catch (e: Throwable) {
            lastPermissionEvent = "request:error:${e.javaClass.simpleName}"
            AppLogger.w("ShizukuManager", "Failed to request Shizuku permission", e)
            ShizukuPermissionRequestResult.Error(e)
        }
    }

    private fun closeQuietly(stream: InputStream?) {
        try {
            stream?.close()
        } catch (_: Throwable) {
        }
    }

    private fun drainBounded(stream: InputStream, target: StringBuilder) {
        try {
            BufferedReader(InputStreamReader(stream)).use { reader ->
                val buf = CharArray(4096)
                while (!Thread.currentThread().isInterrupted) {
                    val read = reader.read(buf)
                    if (read == -1) break
                    if (read == 0) continue
                    synchronized(target) {
                        val remaining = MAX_OUTPUT_CHARS - target.length
                        if (remaining > 0) {
                            target.append(buf, 0, minOf(read, remaining))
                        }
                    }
                }
            }
        } catch (_: Throwable) {
        }
    }

    /**
     * Safely awaits a [Process] using no-arg [Process.waitFor] on a shared cached daemon pool.
     * Avoids `waitFor(timeout, unit)` + `exitValue()` race bugs in `ShizukuRemoteProcess`,
     * caps captured output to prevent OOM, and closes streams / destroys the process on timeout.
     */
    internal fun awaitProcessResult(
        process: Process,
        timeoutSeconds: Long,
        cancelled: AtomicBoolean = AtomicBoolean(false)
    ): Result<String> {
        val output = StringBuilder()
        val errorOutput = StringBuilder()
        val finished = AtomicBoolean(false)
        val exitCodeRef = AtomicInteger(-1)
        val waitErrorRef = AtomicReference<Throwable?>(null)

        val stdoutFuture = processIoPool.submit { drainBounded(process.inputStream, output) }
        val stderrFuture = processIoPool.submit { drainBounded(process.errorStream, errorOutput) }
        val doneSignal = Object()
        val waiterFuture = processIoPool.submit {
            try {
                exitCodeRef.set(process.waitFor())
                finished.set(true)
            } catch (t: Throwable) {
                waitErrorRef.set(t)
            } finally {
                synchronized(doneSignal) { doneSignal.notifyAll() }
            }
        }

        val safeTimeoutMs = timeoutSeconds.coerceAtLeast(1L) * 1000L
        val deadlineNs = System.nanoTime() + safeTimeoutMs * 1_000_000L
        var interrupted = false
        synchronized(doneSignal) {
            while (!finished.get() && waitErrorRef.get() == null && !cancelled.get()) {
                val remainingNs = deadlineNs - System.nanoTime()
                if (remainingNs <= 0L) break
                val waitMs = (remainingNs / 1_000_000L).coerceAtLeast(1L)
                try {
                    doneSignal.wait(waitMs)
                } catch (_: InterruptedException) {
                    interrupted = true
                    break
                }
            }
        }

        if (!finished.get()) {
            try {
                process.destroy()
            } catch (_: Throwable) {
            }
            closeQuietly(process.inputStream)
            closeQuietly(process.errorStream)
            waiterFuture.cancel(true)
            stdoutFuture.cancel(true)
            stderrFuture.cancel(true)
            if (interrupted) Thread.currentThread().interrupt()
            val waitError = waitErrorRef.get()
            if (waitError != null) return Result.failure(waitError)
            if (cancelled.get() || interrupted) {
                return Result.failure(kotlinx.coroutines.CancellationException("Command cancelled"))
            }
            return Result.failure(RuntimeException("Command timed out after ${timeoutSeconds.coerceAtLeast(1L)}s"))
        }

        try {
            stdoutFuture.get(500, java.util.concurrent.TimeUnit.MILLISECONDS)
        } catch (_: Throwable) {
            closeQuietly(process.inputStream)
            stdoutFuture.cancel(true)
        }
        try {
            stderrFuture.get(500, java.util.concurrent.TimeUnit.MILLISECONDS)
        } catch (_: Throwable) {
            closeQuietly(process.errorStream)
            stderrFuture.cancel(true)
        }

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
     * with concurrent bounded stdout/stderr draining, cancellation, and timeout protection.
     */
    suspend fun executeCommand(
        command: String,
        timeoutSeconds: Long = 6L
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!hasPermission()) {
            return@withContext Result.failure(IllegalStateException("Shizuku permission not granted"))
        }

        if (!commandSlots.tryAcquire()) {
            return@withContext Result.failure(IllegalStateException("Too many concurrent Shizuku commands"))
        }
        val procRef = AtomicReference<Process?>(null)
        val cancelled = AtomicBoolean(false)
        val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause != null) {
                cancelled.set(true)
                val p = procRef.get()
                if (p != null) {
                    processIoPool.execute {
                        try {
                            p.destroy()
                        } catch (_: Throwable) {
                        }
                        closeQuietly(p.inputStream)
                        closeQuietly(p.errorStream)
                    }
                }
            }
        }
        try {
            val process = newProcessMethod.invoke(null, arrayOf("sh", "-c", command), null, null) as Process
            procRef.set(process)
            if (cancelled.get()) {
                return@withContext Result.failure(kotlinx.coroutines.CancellationException("Command cancelled"))
            }
            awaitProcessResult(process, timeoutSeconds, cancelled)
        } catch (e: InvocationTargetException) {
            Result.failure(e.targetException ?: e)
        } catch (e: Throwable) {
            Result.failure(e)
        } finally {
            cancelHandle?.dispose()
            procRef.get()?.let { p ->
                try {
                    p.destroy()
                } catch (_: Throwable) {
                }
            }
            commandSlots.release()
        }
    }
}
