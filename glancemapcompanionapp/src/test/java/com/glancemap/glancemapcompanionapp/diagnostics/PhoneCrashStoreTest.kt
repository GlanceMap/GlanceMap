package com.glancemap.glancemapcompanionapp.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneOffset

class PhoneCrashStoreTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val at = Instant.parse("2026-12-23T09:57:37Z")

    @Test
    fun theLastCrashReplacesTheOneBefore() {
        val directory = File(temporaryFolder.root, "not/created/yet")
        assertNull(PhoneCrashStore.read(directory))

        PhoneCrashStore.save(directory, phoneCrashReport(IllegalArgumentException(), "main", at))
        PhoneCrashStore.save(directory, phoneCrashReport(IllegalStateException(), "main", at))

        val kept = PhoneCrashStore.read(directory)!!
        assertTrue(kept.contains("Exception: java.lang.IllegalStateException"))
        assertFalse(kept.contains("IllegalArgumentException"))
    }

    @Test
    fun aReportSaysWhenWhereAndWhyWithoutAnyMessage() {
        val cause = IOException("/storage/emulated/0/Secret walk.gpx: open failed: ENOSPC (No space left on device)")
        val report = phoneCrashReport(IllegalStateException("Secret walk", cause), "main", at, ZoneOffset.UTC)

        val lines = report.lines()
        assertEquals("Last Crash", lines.first())
        assertTrue(report.contains("CrashedAt: 2026-12-23 09:57:37"))
        assertTrue(report.contains("Thread: main"))
        assertTrue(report.contains("Exception: java.lang.IllegalStateException errno=na"))
        assertTrue(report.contains("Caused by: java.io.IOException errno=ENOSPC"))
        assertTrue(lines.any { it.startsWith("    at ") && "PhoneCrashStoreTest" in it })
        assertFalse(report.contains("Secret"))
        assertFalse(report.contains("/storage"))
    }

    @Test
    fun anEndlessCauseChainAndADeepStackStayShort() {
        val first = IllegalStateException()
        val second = IllegalStateException(first)
        first.initCause(second)
        val deep = Array(5_000) { StackTraceElement("Deep", "call", "Deep.kt", it) }
        listOf(first, second).forEach { it.stackTrace = deep }

        assertTrue(phoneCrashReport(first, "main", at).lines().size < 400)
    }

    @Test
    fun aFolderThatCannotBeWrittenDoesNotThrow() {
        val file = temporaryFolder.newFile()

        PhoneCrashStore.save(file, "Last Crash")

        assertNull(PhoneCrashStore.read(file))
    }
}
