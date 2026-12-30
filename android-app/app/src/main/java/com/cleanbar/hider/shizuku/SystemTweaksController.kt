package com.cleanbar.hider.shizuku

import android.content.Context
import com.cleanbar.hider.util.AppLogger
import com.cleanbar.hider.util.PreferencesHelper
import com.cleanbar.hider.util.ScheduleHelper
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.abs

object SystemTweaksController {

    private val batteryMutex = Mutex()
    private val animMutex = Mutex()
    private var batteryWriteEpoch = 0L
    private var animWriteEpoch = 0L

    const val KEY_WINDOW_SCALE = "window_animation_scale"
    const val KEY_TRANSITION_SCALE = "transition_animation_scale"
    const val KEY_ANIMATOR_SCALE = "animator_duration_scale"

    private val LEVEL_REGEX = Regex("""\blevel:\s*(\d+)""")
    private val STATUS_REGEX = Regex("""\bstatus:\s*(\d+)""")
    private val POWERED_TRUE_REGEX = Regex("""\b(?:AC|USB|Wireless)\s+powered:\s*true""", RegexOption.IGNORE_CASE)

    data class BatterySpoofState(
        val isSpoofed: Boolean,
        val level: Int,
        val isCharging: Boolean
    )

    data class AnimationScalesState(
        val window: Float = 1f,
        val transition: Float = 1f,
        val animator: Float = 1f
    ) {
        fun isDefault(): Boolean = isScaleNear(window, 1f) && isScaleNear(transition, 1f) && isScaleNear(animator, 1f)

        fun badgeLabelOrNull(): String? {
            if (isDefault()) return null
            val allEqual = isScaleNear(window, transition) && isScaleNear(transition, animator)
            return if (allEqual) formatScaleLabel(window) else "Mix"
        }
    }

    val STANDARD_SCALES: List<Float> = listOf(0f, 0.5f, 1f)

    internal fun isScaleNear(a: Float, b: Float): Boolean = abs(a - b) < 0.02f

    internal fun buildBatterySpoofCommand(level: Int, charging: Boolean): String {
        val safeLevel = level.coerceIn(1, 100)
        return if (charging) {
            "dumpsys battery set level $safeLevel; dumpsys battery set usb 0; dumpsys battery set wireless 0; dumpsys battery set ac 1; dumpsys battery set status 2"
        } else {
            "dumpsys battery unplug; dumpsys battery set level $safeLevel; dumpsys battery set status 3"
        }
    }

    internal fun buildBatteryResetCommand(): String = "dumpsys battery reset"

    internal fun parseBatteryDump(output: String): BatterySpoofState? {
        if (output.isBlank()) return null
        val hasStatus = STATUS_REGEX.containsMatchIn(output)
        val hasPowered = output.contains("powered:", ignoreCase = true)
        if (!hasStatus || !hasPowered) return null
        val levelMatch = LEVEL_REGEX.find(output) ?: return null
        val level = levelMatch.groupValues[1].toIntOrNull()?.coerceIn(0, 100) ?: return null
        val isSpoofed = output.contains("UPDATES STOPPED", ignoreCase = true)
        val status = STATUS_REGEX.find(output)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val isCharging = (status == 2) || POWERED_TRUE_REGEX.containsMatchIn(output)
        return BatterySpoofState(
            isSpoofed = isSpoofed,
            level = level,
            isCharging = isCharging
        )
    }

    internal fun parseScaleValue(raw: String): Float {
        val cleaned = raw.trim()
        if (cleaned.isEmpty() || cleaned.equals("null", ignoreCase = true)) return 1f
        return (cleaned.toFloatOrNull()?.takeIf { it.isFinite() } ?: 1f).coerceIn(0f, 10f)
    }

    internal fun formatScaleArg(scale: Float): String {
        val safeScale = if (scale.isFinite()) scale.coerceIn(0f, 10f) else 1f
        val roundedInt = safeScale.toInt()
        return when {
            abs(safeScale) < 0.01f -> "0"
            abs(safeScale - roundedInt.toFloat()) < 0.02f -> roundedInt.toString()
            else -> safeScale.toString()
        }
    }

    internal fun formatScaleLabel(scale: Float): String {
        return if (abs(scale) < 0.01f) {
            "Off"
        } else {
            "${formatScaleArg(scale)}x"
        }
    }

    fun readCachedAnimationScales(context: Context): AnimationScalesState? {
        val triple = PreferencesHelper.getCachedAnimationScales(context) ?: return null
        return AnimationScalesState(
            window = triple.first,
            transition = triple.second,
            animator = triple.third
        )
    }

    internal fun buildSetAnimationScaleCommand(settingKey: String, scale: Float): String {
        require(
            settingKey == KEY_WINDOW_SCALE ||
                settingKey == KEY_TRANSITION_SCALE ||
                settingKey == KEY_ANIMATOR_SCALE
        ) { "Unsupported animation scale key: $settingKey" }
        return "settings put global $settingKey ${formatScaleArg(scale)}"
    }

    internal fun buildResetAnimationScalesCommand(): String {
        return "settings put global $KEY_WINDOW_SCALE 1; " +
            "settings put global $KEY_TRANSITION_SCALE 1; " +
            "settings put global $KEY_ANIMATOR_SCALE 1"
    }

    internal fun parseAnimationScalesDump(output: String): AnimationScalesState? {
        val wIdx = output.indexOf("===W===")
        val tIdx = output.indexOf("===T===")
        val aIdx = output.indexOf("===A===")
        if (wIdx < 0 || tIdx <= wIdx || aIdx <= tIdx) return null
        val wRaw = output.substringAfter("===W===", "").substringBefore("===T===", "").trim()
        val tRaw = output.substringAfter("===T===", "").substringBefore("===A===", "").trim()
        val aRaw = output.substringAfter("===A===", "").trim()
        if (wRaw.isEmpty() || tRaw.isEmpty() || aRaw.isEmpty()) return null
        return AnimationScalesState(
            window = parseScaleValue(wRaw),
            transition = parseScaleValue(tRaw),
            animator = parseScaleValue(aRaw)
        )
    }

    suspend fun applyBatterySpoof(
        context: Context,
        level: Int,
        charging: Boolean
    ): Result<String> {
        if (!ShizukuManager.hasPermission()) {
            return Result.failure(IllegalStateException("Shizuku permission not granted"))
        }
        return batteryMutex.withLock {
            val safeLevel = level.coerceIn(1, 100)
            val cmd = buildBatterySpoofCommand(safeLevel, charging)
            AppLogger.i("SystemTweaksController", "Applying battery spoof: $safeLevel% (charging=$charging)")
            val res = ShizukuManager.executeCommand(cmd)
            if (res.isSuccess) {
                batteryWriteEpoch++
                PreferencesHelper.setBatterySpoofEnabled(context, true)
                PreferencesHelper.setBatterySpoofLevel(context, safeLevel)
                PreferencesHelper.setBatterySpoofCharging(context, charging)
                Result.success("Battery set to $safeLevel%")
            } else {
                AppLogger.w("SystemTweaksController", "Battery spoof failed: ${res.exceptionOrNull()?.message}")
                res
            }
        }
    }

    suspend fun resetBattery(context: Context? = null): Result<String> {
        if (!ShizukuManager.hasPermission()) {
            return Result.failure(IllegalStateException("Shizuku permission not granted"))
        }
        return batteryMutex.withLock {
            AppLogger.i("SystemTweaksController", "Resetting battery service to real hardware state")
            val res = ShizukuManager.executeCommand(buildBatteryResetCommand())
            if (res.isSuccess) {
                batteryWriteEpoch++
                if (context != null) {
                    ScheduleHelper.cancelBatteryResetTimer(context)
                    PreferencesHelper.clearBatterySpoofState(context)
                }
                return@withLock Result.success("Battery reset to real")
            }
            AppLogger.w("SystemTweaksController", "Battery reset warning: ${res.exceptionOrNull()?.message}")
            res
        }
    }

    suspend fun readBatteryState(context: Context? = null): BatterySpoofState? {
        if (!ShizukuManager.hasPermission()) return null
        val epochBefore = batteryMutex.withLock { batteryWriteEpoch }
        val res = ShizukuManager.executeCommand("dumpsys battery 2>/dev/null || true", timeoutSeconds = 4L)
        val raw = res.getOrNull() ?: return null
        val parsed = parseBatteryDump(raw) ?: return null
        if (context != null) {
            batteryMutex.withLock {
                if (batteryWriteEpoch == epochBefore && !parsed.isSpoofed && PreferencesHelper.isBatterySpoofEnabled(context)) {
                    ScheduleHelper.cancelBatteryResetTimer(context)
                    PreferencesHelper.clearBatterySpoofState(context)
                }
            }
        }
        return parsed
    }

    suspend fun setAnimationScale(
        settingKey: String,
        scale: Float,
        context: Context? = null
    ): Result<String> {
        if (!ShizukuManager.hasPermission()) {
            return Result.failure(IllegalStateException("Shizuku permission not granted"))
        }
        val safeScale = if (scale.isFinite()) scale.coerceIn(0f, 10f) else {
            return Result.failure(IllegalArgumentException("Invalid animation scale"))
        }
        return animMutex.withLock {
            val cmd = buildSetAnimationScaleCommand(settingKey, safeScale)
            AppLogger.i("SystemTweaksController", "Setting $settingKey=${formatScaleArg(safeScale)}")
            val res = ShizukuManager.executeCommand(cmd)
            if (res.isSuccess) {
                animWriteEpoch++
                if (context != null) {
                    PreferencesHelper.setCachedAnimationScale(context, settingKey, safeScale)
                }
                Result.success("${formatScaleLabel(safeScale)} applied")
            } else {
                AppLogger.w("SystemTweaksController", "Animation scale error: ${res.exceptionOrNull()?.message}")
                res
            }
        }
    }

    suspend fun resetAnimationScales(context: Context? = null): Result<String> {
        if (!ShizukuManager.hasPermission()) {
            return Result.failure(IllegalStateException("Shizuku permission not granted"))
        }
        return animMutex.withLock {
            AppLogger.i("SystemTweaksController", "Resetting all animation scales to 1x")
            val res = ShizukuManager.executeCommand(buildResetAnimationScalesCommand())
            if (res.isSuccess) {
                animWriteEpoch++
                if (context != null) {
                    PreferencesHelper.setCachedAnimationScales(context, 1f, 1f, 1f)
                }
                Result.success("Animation scales reset to 1x")
            } else {
                res
            }
        }
    }

    suspend fun readAnimationScales(context: Context? = null): AnimationScalesState? {
        if (!ShizukuManager.hasPermission()) return null
        val epochBefore = animMutex.withLock { animWriteEpoch }
        val script = "echo \"===W===\"; settings get global $KEY_WINDOW_SCALE 2>/dev/null; " +
            "echo \"===T===\"; settings get global $KEY_TRANSITION_SCALE 2>/dev/null; " +
            "echo \"===A===\"; settings get global $KEY_ANIMATOR_SCALE 2>/dev/null"
        val res = ShizukuManager.executeCommand(script, timeoutSeconds = 4L)
        val raw = res.getOrNull() ?: return null
        val parsed = parseAnimationScalesDump(raw) ?: return null
        if (context != null) {
            animMutex.withLock {
                if (animWriteEpoch == epochBefore) {
                    PreferencesHelper.setCachedAnimationScales(
                        context,
                        parsed.window,
                        parsed.transition,
                        parsed.animator
                    )
                }
            }
        }
        return parsed
    }
}
