package com.glancemap.glancemapcompanionapp.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMainThreadWatchdogTest {
    @Test
    fun aQuickAnswerLogsNothing() {
        val block = PhoneMainThreadBlock()

        assertTrue(block.ask(nowMs = 1_000))
        assertNull(block.sampleDue(nowMs = 1_250))
        assertNull(block.answer(answeredAtMs = 1_300, mainCpuMs = 50))
        assertTrue("answered, so it asks again", block.ask(nowMs = 1_500))
    }

    @Test
    fun aFreezeIsSampledAtEachStepAndSummedUpAtItsEnd() {
        val block = PhoneMainThreadBlock()
        block.ask(nowMs = 0)
        block.answer(answeredAtMs = 1, mainCpuMs = 100)
        block.ask(nowMs = 250)

        assertFalse("one question at a time", block.ask(nowMs = 500))
        val samples = (500L..8_250L step 250L).mapNotNull(block::sampleDue)

        assertEquals(listOf(750L, 2_000L, 5_000L), samples)
        assertEquals(
            "event=main_unblocked blocked_ms=8100 main_cpu_ms=20",
            block.answer(answeredAtMs = 8_350, mainCpuMs = 120),
        )
    }

    @Test
    fun callsKeepTheInnermostOnesAndDropThePlatformFurtherOut() {
        val platform = StackTraceElement("android.os.Handler", "dispatch", "Handler.java", 10)
        val native = StackTraceElement("org.example.NativeMap", "query", "NativeMap.java", -2)
        val app = StackTraceElement("a.b", "c", "SourceFile", 42)
        val stack = arrayOf(native, platform, platform, platform, platform, platform, app, platform)

        assertEquals(
            "org.example.NativeMap.query:native<" + "android.os.Handler.dispatch:10<".repeat(4) + "a.b.c:42",
            phoneMainThreadCalls(stack),
        )
        assertEquals("none", phoneMainThreadCalls(emptyArray()))
    }
}
