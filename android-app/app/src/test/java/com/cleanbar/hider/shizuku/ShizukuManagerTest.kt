package com.cleanbar.hider.shizuku

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShizukuManagerTest {

    @Test
    fun awaitProcessResult_returnsStdoutOnZeroExit() {
        val process = ProcessBuilder("sh", "-c", "echo cleanbar_ok").start()
        val result = ShizukuManager.awaitProcessResult(process, timeoutSeconds = 5L)
        assertTrue(result.isSuccess)
        assertEquals("cleanbar_ok", result.getOrNull())
    }

    @Test
    fun awaitProcessResult_returnsFailureWithStderrOnNonZeroExit() {
        val process = ProcessBuilder("sh", "-c", "echo boom_err >&2; exit 42").start()
        val result = ShizukuManager.awaitProcessResult(process, timeoutSeconds = 5L)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("boom_err") == true)
    }

    @Test
    fun awaitProcessResult_timesOutWithoutIllegalThreadStateException() {
        val process = ProcessBuilder("sh", "-c", "sleep 5").start()
        val result = ShizukuManager.awaitProcessResult(process, timeoutSeconds = 1L)
        assertTrue(result.isFailure)
        val msg = result.exceptionOrNull()?.message.orEmpty()
        assertTrue("Expected timeout error, got: $msg", msg.contains("timed out"))
    }

    @Test
    fun awaitProcessResult_capsOversizedOutput() {
        val process = ProcessBuilder("sh", "-c", "yes cleanbar_payload_line | head -n 20000").start()
        val result = ShizukuManager.awaitProcessResult(process, timeoutSeconds = 5L)
        assertTrue(result.isSuccess)
        val out = result.getOrNull().orEmpty()
        assertTrue("Expected bounded output <= 262144, got ${out.length}", out.length <= 262_144)
    }
}
