package com.cleanbar.hider.shizuku

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemTweaksControllerTest {

    @Test
    fun buildBatterySpoofCommand_clampsAndSetsChargingFlags() {
        val chargingCmd = SystemTweaksController.buildBatterySpoofCommand(level = 150, charging = true)
        assertTrue(chargingCmd.contains("dumpsys battery set level 100"))
        assertTrue(chargingCmd.contains("dumpsys battery set usb 0"))
        assertTrue(chargingCmd.contains("dumpsys battery set wireless 0"))
        assertTrue(chargingCmd.contains("dumpsys battery set ac 1"))
        assertTrue(chargingCmd.contains("dumpsys battery set status 2"))

        val unpluggedCmd = SystemTweaksController.buildBatterySpoofCommand(level = 0, charging = false)
        assertTrue(unpluggedCmd.startsWith("dumpsys battery unplug;"))
        assertTrue(unpluggedCmd.contains("dumpsys battery set level 1"))
        assertTrue(unpluggedCmd.contains("dumpsys battery set status 3"))
    }

    @Test
    fun parseBatteryDump_detectsSpoofedChargingAndResetRealState() {
        val spoofedDump = """
            Current Battery Service state:
              (UPDATES STOPPED -- use 'reset' to restart)
              AC powered: true
              USB powered: false
              Wireless powered: false
              status: 2
              level: 88
              scale: 100
        """.trimIndent()
        val spoofed = SystemTweaksController.parseBatteryDump(spoofedDump)
        assertNotNull(spoofed)
        assertTrue(spoofed!!.isSpoofed)
        assertEquals(88, spoofed.level)
        assertTrue(spoofed.isCharging)

        val spoofedUnplugged = """
            Current Battery Service state:
              (UPDATES STOPPED -- use 'reset' to restart)
              AC powered: false
              USB powered: false
              status: 3
              level: 25
        """.trimIndent()
        val unplugged = SystemTweaksController.parseBatteryDump(spoofedUnplugged)
        assertNotNull(unplugged)
        assertTrue(unplugged!!.isSpoofed)
        assertEquals(25, unplugged.level)
        assertFalse(unplugged.isCharging)

        val realDump = """
            Current Battery Service state:
              AC powered: false
              USB powered: true
              status: 2
              level: 36
        """.trimIndent()
        val real = SystemTweaksController.parseBatteryDump(realDump)
        assertNotNull(real)
        assertFalse(real!!.isSpoofed)
        assertEquals(36, real.level)
        assertTrue(real.isCharging)
    }

    @Test
    fun animationScaleHelpers_parseFormatAndBuildCommands() {
        assertEquals(1f, SystemTweaksController.parseScaleValue("null"), 0.001f)
        assertEquals(0f, SystemTweaksController.parseScaleValue("0.0"), 0.001f)
        assertEquals(0.5f, SystemTweaksController.parseScaleValue("0.5"), 0.001f)

        assertEquals("Off", SystemTweaksController.formatScaleLabel(0f))
        assertEquals("0.5x", SystemTweaksController.formatScaleLabel(0.5f))
        assertEquals("1x", SystemTweaksController.formatScaleLabel(1f))
        assertEquals("1.5x", SystemTweaksController.formatScaleLabel(1.5f))
        assertEquals("2x", SystemTweaksController.formatScaleLabel(2f))
        assertEquals("5x", SystemTweaksController.formatScaleLabel(5f))
        assertEquals("10x", SystemTweaksController.formatScaleLabel(10f))
        assertEquals("2", SystemTweaksController.formatScaleArg(2.0f))
        assertEquals("10", SystemTweaksController.formatScaleArg(10.0f))
        assertEquals(listOf(0f, 0.5f, 1f), SystemTweaksController.STANDARD_SCALES)

        val cmd = SystemTweaksController.buildSetAnimationScaleCommand(
            SystemTweaksController.KEY_TRANSITION_SCALE,
            0.5f
        )
        assertEquals("settings put global transition_animation_scale 0.5", cmd)

        val parsed = SystemTweaksController.parseAnimationScalesDump(
            "===W===\n0.0\n===T===\n0.5\n===A===\nnull\n"
        )
        assertNotNull(parsed)
        assertEquals(0f, parsed!!.window, 0.001f)
        assertEquals(0.5f, parsed.transition, 0.001f)
        assertEquals(1f, parsed.animator, 0.001f)
        assertEquals("Mix", parsed.badgeLabelOrNull())

        val allHalf = SystemTweaksController.AnimationScalesState(0.5f, 0.5f, 0.5f)
        assertEquals("0.5x", allHalf.badgeLabelOrNull())

        val allDefault = SystemTweaksController.AnimationScalesState(1f, 1f, 1f)
        assertTrue(allDefault.isDefault())
        assertNull(allDefault.badgeLabelOrNull())
    }

    @Test
    fun parseAnimationScalesDump_returnsNullOnMalformedOutputAndRejectsNonFinite() {
        assertNull(SystemTweaksController.parseAnimationScalesDump(""))
        assertNull(SystemTweaksController.parseAnimationScalesDump("===W===\n0.5\n===A===\n1.0"))
        assertNull(SystemTweaksController.parseAnimationScalesDump("===T===\n0.5\n===W===\n0.0\n===A===\n1.0"))
        assertNull(SystemTweaksController.parseAnimationScalesDump("===W===\n\n===T===\n0.5\n===A===\n1.0"))
        assertNull(SystemTweaksController.parseBatteryDump("level: 50\n"))
        assertEquals("1", SystemTweaksController.formatScaleArg(Float.NaN))
        assertEquals("1", SystemTweaksController.formatScaleArg(Float.POSITIVE_INFINITY))

        assertEquals(1f, SystemTweaksController.parseScaleValue("NaN"), 0.001f)
        assertEquals(1f, SystemTweaksController.parseScaleValue("Infinity"), 0.001f)
        assertEquals(1f, SystemTweaksController.parseScaleValue("-Infinity"), 0.001f)
        assertEquals(0f, SystemTweaksController.parseScaleValue("-2.0"), 0.001f)
        assertEquals(10f, SystemTweaksController.parseScaleValue("99.0"), 0.001f)
    }
}
