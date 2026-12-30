package com.cleanbar.hider.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class UpdateNotificationLogicTest {

    private val twelveHoursMs = 12L * 60L * 60L * 1000L

    @Test
    fun updateCheckIntervalIsTwelveHours() {
        assertEquals(twelveHoursMs, UpdateNotificationHelper.UPDATE_CHECK_INTERVAL_MS)
    }

    @Test
    fun shouldCheckForUpdate_respectsEnabledFlag() {
        assertFalse(UpdateNotificationHelper.shouldCheckForUpdate(nowMs = 1_000_000L, lastCheckMs = 0L, enabled = false))
        assertFalse(UpdateNotificationHelper.shouldCheckForUpdate(nowMs = twelveHoursMs * 2, lastCheckMs = 1L, enabled = false))
    }

    @Test
    fun shouldCheckForUpdate_checksWhenNeverCheckedOrIntervalElapsed() {
        assertTrue(UpdateNotificationHelper.shouldCheckForUpdate(nowMs = 1_000L, lastCheckMs = 0L, enabled = true))
        val base = 1_700_000_000_000L
        assertFalse(UpdateNotificationHelper.shouldCheckForUpdate(nowMs = base + twelveHoursMs - 1L, lastCheckMs = base, enabled = true))
        assertTrue(UpdateNotificationHelper.shouldCheckForUpdate(nowMs = base + twelveHoursMs, lastCheckMs = base, enabled = true))
        assertTrue(UpdateNotificationHelper.shouldCheckForUpdate(nowMs = base + twelveHoursMs + 60_000L, lastCheckMs = base, enabled = true))
    }

    @Test
    fun shouldCheckForUpdate_checksIfClockMovesBackward() {
        val base = 1_700_000_000_000L
        assertTrue(UpdateNotificationHelper.shouldCheckForUpdate(nowMs = base - 10_000L, lastCheckMs = base, enabled = true))
    }

    @Test
    fun shouldNotifyForVersion_respectsEnabledAndBlankTags() {
        assertFalse(UpdateNotificationHelper.shouldNotifyForVersion("v1.15.0", "1.14.5", null, enabled = false))
        assertFalse(UpdateNotificationHelper.shouldNotifyForVersion("", "1.14.5", null, enabled = true))
        assertFalse(UpdateNotificationHelper.shouldNotifyForVersion("   ", "1.14.5", null, enabled = true))
    }

    @Test
    fun shouldNotifyForVersion_onlyNotifiesOnceForNewerVersions() {
        assertFalse(UpdateNotificationHelper.shouldNotifyForVersion("v1.14.5", "1.14.5", null, enabled = true))
        assertFalse(UpdateNotificationHelper.shouldNotifyForVersion("v1.14.4", "1.14.5", null, enabled = true))
        assertTrue(UpdateNotificationHelper.shouldNotifyForVersion("v1.14.6", "1.14.5", null, enabled = true))
        assertFalse(UpdateNotificationHelper.shouldNotifyForVersion("v1.14.6", "1.14.5", "v1.14.6", enabled = true))
        assertFalse(UpdateNotificationHelper.shouldNotifyForVersion("v1.14.6", "1.14.5", "1.14.6", enabled = true))
        assertTrue(UpdateNotificationHelper.shouldNotifyForVersion("v1.15.0", "1.14.5", "v1.14.6", enabled = true))
        assertTrue(UpdateChecker.isNewerVersion("1.14.7+build2", "1.14.6"))
        assertFalse(UpdateChecker.isNewerVersion("1.14.7+build2", "1.14.7"))
        assertFalse(UpdateChecker.isNewerVersion("1.14.7+build.2", "1.14.7"))
        assertFalse(UpdateChecker.isNewerVersion("1.15.0-beta.1", "1.15.0"))
        assertTrue(UpdateChecker.isNewerVersion("1.15.0-beta.1", "1.14.9"))
    }

    @Test
    fun computeDownloadPercent_handlesBoundsAndZeroTotal() {
        assertEquals(0, UpdateNotificationHelper.computeDownloadPercent(500L, 0L))
        assertEquals(0, UpdateNotificationHelper.computeDownloadPercent(500L, -10L))
        assertEquals(50, UpdateNotificationHelper.computeDownloadPercent(500L, 1_000L))
        assertEquals(100, UpdateNotificationHelper.computeDownloadPercent(1_200L, 1_000L))
        assertEquals(0, UpdateNotificationHelper.computeDownloadPercent(-5L, 1_000L))
    }

    @Test
    fun shouldCheckForInAppDialog_handlesCooldownAndClockRollback() {
        val dayMs = UpdateNotificationHelper.IN_APP_UPDATE_CHECK_INTERVAL_MS
        assertEquals(24L * 60L * 60L * 1000L, dayMs)
        assertTrue(UpdateNotificationHelper.shouldCheckForInAppDialog(nowMs = 1_000L, lastCheckMs = 0L))
        val base = 1_700_000_000_000L
        assertFalse(UpdateNotificationHelper.shouldCheckForInAppDialog(nowMs = base + dayMs - 1L, lastCheckMs = base))
        assertTrue(UpdateNotificationHelper.shouldCheckForInAppDialog(nowMs = base + dayMs, lastCheckMs = base))
        assertTrue(UpdateNotificationHelper.shouldCheckForInAppDialog(nowMs = base - 10_000L, lastCheckMs = base))
    }

    @Test
    fun isDirectApkDownloadUrl_requiresHttpsAndApkPath() {
        assertTrue(UpdateNotificationHelper.isDirectApkDownloadUrl("https://github.com/sachinmandawi/CleanBar/releases/download/v1.14.7/CleanBar-v1.14.7.apk"))
        assertTrue(UpdateNotificationHelper.isDirectApkDownloadUrl("https://objects.githubusercontent.com/app.APK?response-content-disposition=attachment"))
        assertFalse(UpdateNotificationHelper.isDirectApkDownloadUrl("http://example.com/CleanBar.apk"))
        assertFalse(UpdateNotificationHelper.isDirectApkDownloadUrl("https://github.com/sachinmandawi/CleanBar/releases/latest"))
        assertFalse(UpdateNotificationHelper.isDirectApkDownloadUrl("javascript:alert(1)"))
    }

    @Test
    fun isValidDownloadedApk_validatesSizeAndManifestEntry() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "cleanbar-apk-test-${System.nanoTime()}").apply { mkdirs() }
        try {
            val emptyFile = File(tempDir, "empty.apk").apply { createNewFile() }
            assertFalse(UpdateChecker.isValidDownloadedApk(emptyFile, 0L, -1L, null))

            val corruptFile = File(tempDir, "corrupt.apk").apply { writeText("not a zip") }
            assertFalse(UpdateChecker.isValidDownloadedApk(corruptFile, corruptFile.length(), corruptFile.length(), null))

            val zipNoManifest = File(tempDir, "no-manifest.apk")
            ZipOutputStream(zipNoManifest.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("other.txt"))
                zos.write("hello".toByteArray())
                zos.closeEntry()
            }
            assertFalse(UpdateChecker.isValidDownloadedApk(zipNoManifest, zipNoManifest.length(), zipNoManifest.length(), null))

            val validApk = File(tempDir, "valid.apk")
            ZipOutputStream(validApk.outputStream()).use { zos ->
                zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
                zos.write(byteArrayOf(1, 2, 3, 4))
                zos.closeEntry()
            }
            assertTrue(UpdateChecker.isValidDownloadedApk(validApk, validApk.length(), validApk.length(), null))
            assertTrue(UpdateChecker.isValidDownloadedApk(validApk, validApk.length(), -1L, null))
            assertFalse(UpdateChecker.isValidDownloadedApk(validApk, validApk.length(), validApk.length() + 10L, null))
            assertTrue(UpdateChecker.isValidDownloadedApk(validApk, validApk.length(), validApk.length() + 10L, "gzip"))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
