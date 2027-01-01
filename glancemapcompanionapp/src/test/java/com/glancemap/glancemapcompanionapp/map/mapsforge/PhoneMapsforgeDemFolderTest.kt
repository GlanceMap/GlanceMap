package com.glancemap.glancemapcompanionapp.map.mapsforge

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mapsforge.map.layer.hills.DemFileFS
import org.mapsforge.map.layer.hills.HgtFileInfo
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

class PhoneMapsforgeDemFolderTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun downsampledTileKeepsItsFirstAndLastRows() {
        // 7 x 7 samples numbered from 0, so the source rows start at 0, 7, 14 ... 42.
        val tile = DemFileFS(numberedTile(axisLength = 6))

        val limited = limitPhoneHillshadeDemFileInput(tile, maxAxisLength = 3)

        assertEquals(3, HgtFileInfo.computeAxisLen(limited.size))
        DataInputStream(limited.asStream()).use { input ->
            val rows = List(4) { List(4) { input.readShort().toInt() } }
            assertEquals(
                listOf(
                    listOf(0, 2, 4, 6),
                    listOf(14, 16, 18, 20),
                    listOf(28, 30, 32, 34),
                    listOf(42, 44, 46, 48),
                ),
                rows,
            )
            assertEquals(-1, input.read())
        }
    }

    private fun numberedTile(axisLength: Int): File =
        temporaryFolder.newFile("N00E000.hgt").also { file ->
            DataOutputStream(file.outputStream().buffered()).use { out ->
                repeat((axisLength + 1) * (axisLength + 1)) { out.writeShort(it) }
            }
        }
}
