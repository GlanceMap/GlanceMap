package com.glancemap.glancemapcompanionapp.diagnostics

import android.content.ComponentCallbacks2
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class PhoneMemoryPressureDiagnosticsTest {
    private lateinit var directory: File

    @Before
    fun setUp() {
        directory = File(System.getProperty("java.io.tmpdir"), "phone-memory-pressure-${System.nanoTime()}")
        PhoneDebugCapture.useTestStorage(directory)
    }

    @After
    fun tearDown() {
        PhoneDebugCapture.stop()
        directory.deleteRecursively()
    }

    @Test
    fun trimLevelsAreNamedWithTheirNumber() {
        assertEquals("UI_HIDDEN(20)", phoneTrimMemoryLevelName(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN))
        assertEquals("BACKGROUND(40)", phoneTrimMemoryLevelName(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND))
        assertEquals("MODERATE(60)", phoneTrimMemoryLevelName(ComponentCallbacks2.TRIM_MEMORY_MODERATE))
        assertEquals("COMPLETE(80)", phoneTrimMemoryLevelName(ComponentCallbacks2.TRIM_MEMORY_COMPLETE))
        @Suppress("DEPRECATION")
        assertEquals(
            "RUNNING_CRITICAL(15)",
            phoneTrimMemoryLevelName(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL),
        )
        assertEquals("UNKNOWN(42)", phoneTrimMemoryLevelName(42))
    }

    @Test
    fun memoryFieldsCarryOnlyCounts() {
        assertEquals(
            "javaHeapUsedBytes=1 nativeHeapAllocatedBytes=2 availableMemoryBytes=3 lowMemory=true",
            phoneMemoryFields(1L, 2L, 3L, lowMemory = true),
        )
    }

    @Test
    fun nothingIsLoggedWithoutAnActiveCapture() {
        PhoneMemoryPressureDiagnostics.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
        PhoneMemoryPressureDiagnostics.onLowMemory()
        assertTrue(PhoneDebugCapture.snapshot().isEmpty())
    }
}
