package com.glancemap.glancemapcompanionapp.brouter

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BundledProfileInstallTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val content = "assign validForFoot 1".toByteArray()

    @Test
    fun `a profile cut short is replaced`() {
        val target = File(folder.root, "profiles2/hiking-mountain.brf")
        installIfChanged(content, target)
        target.writeBytes(content.copyOf(5))

        installIfChanged(content, target)

        assertArrayEquals(content, target.readBytes())
        assertEquals(listOf(target.name), target.parentFile?.list()?.toList())
    }

    @Test
    fun `a profile of the same size with other content is replaced`() {
        val target = folder.newFile("trekking.brf")
        target.writeBytes(ByteArray(content.size))

        installIfChanged(content, target)

        assertArrayEquals(content, target.readBytes())
    }

    @Test
    fun `an unchanged profile keeps its date`() {
        val target = folder.newFile("trekking.brf")
        target.writeBytes(content)
        target.setLastModified(1_700_000_000_000L)

        installIfChanged(content, target)

        assertEquals(1_700_000_000_000L, target.lastModified())
    }
}
