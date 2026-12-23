package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.library.PhoneOfflineDataCheckCache
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationFolderImporter
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationFolderInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream
import kotlin.io.path.createTempDirectory

class PhoneElevationFolderImporterTest {
    @Test
    fun importsOnlyValidElevationFilesIntoCanonicalDirectory() {
        withImporter { directory, importer ->
            val result =
                importer.synchronize(
                    listOf(
                        input("N45E010.hgt", "valid"),
                        input("notes.txt", "ignored"),
                        input("N46E010.hgt.gz", "bad"),
                    ),
                )

            assertEquals(1, result.importedCount)
            assertEquals(1, result.invalidCount)
            assertEquals("valid", File(directory, "N45E010.hgt").readText())
            assertFalse(File(directory, "notes.txt").exists())
        }
    }

    @Test
    fun keepsValidCanonicalElevationWithoutCopyingSourceAgain() {
        withImporter { directory, importer ->
            File(directory, "N45E010.hgt").apply {
                parentFile!!.mkdirs()
                writeText("valid target")
            }

            val result = importer.synchronize(listOf(input("N45E010.hgt", "valid source")))

            assertEquals(1, result.reusedCount)
            assertEquals(0, result.importedCount)
            assertEquals("valid target", File(directory, "N45E010.hgt").readText())
        }
    }

    @Test
    fun replacesInvalidCanonicalElevationOnlyAfterValidImportIsReady() {
        withImporter { directory, importer ->
            File(directory, "N45E010.hgt").apply {
                parentFile!!.mkdirs()
                writeText("bad")
            }

            val result = importer.synchronize(listOf(input("N45E010.hgt", "valid")))

            assertEquals(1, result.importedCount)
            assertEquals("valid", File(directory, "N45E010.hgt").readText())
            assertFalse(File(directory, "N45E010.hgt.import.part").exists())
        }
    }

    @Test
    fun anUnchangedInstalledTileIsCheckedOnceAcrossAppStartsAndAgainWhenItChanges() {
        withDirectory { root, directory ->
            val tile = File(directory, "mapzen/N45/N45E010.hgt.gz").apply { parentFile!!.mkdirs() }
            tile.writeText("valid")
            val checked = mutableListOf<String>()

            fun startApp() =
                PhoneOfflineDataCheckCache(File(root, "checks.json")).let { checks ->
                    PhoneElevationFolderImporter(directory, checks = checks) { file, name ->
                        checked += name
                        file.readText().startsWith("valid")
                    }.synchronize(listOf(input("N45E010.hgt.gz", "valid source"))).also { checks.save() }
                }

            assertEquals(1, startApp().reusedCount)
            assertEquals(1, startApp().reusedCount)
            assertEquals(listOf("N45E010.hgt.gz"), checked)

            // Damaged since: the copy from the folder replaces it, checked before and not after it is in place.
            tile.writeText("damaged")
            checked.clear()
            assertEquals(1, startApp().importedCount)
            assertEquals("valid source", tile.readText())
            assertEquals(2, checked.size)
            assertEquals(1, startApp().reusedCount)
            assertEquals(2, checked.size)
        }
    }

    @Test
    fun aCompressedTileIsImportedAndADamagedOneIsRejectedAtEveryStart() {
        withDirectory { root, directory ->
            val heights = ByteArray(1201 * 1201 * 2)
            val compressed =
                ByteArrayOutputStream()
                    .also { bytes -> GZIPOutputStream(bytes).use { it.write(heights) } }
                    .toByteArray()
            val inputs =
                listOf(
                    input("N45E010.hgt.gz", compressed),
                    input("N46E010.hgt.gz", compressed.copyOf(compressed.size - 20)),
                )

            fun startApp() =
                PhoneOfflineDataCheckCache(File(root, "checks.json")).let { checks ->
                    PhoneElevationFolderImporter(directory, checks = checks).synchronize(inputs).also { checks.save() }
                }

            val first = startApp()
            assertEquals(listOf(1, 0, 1), listOf(first.importedCount, first.reusedCount, first.invalidCount))
            val second = startApp()
            assertEquals(listOf(0, 1, 1), listOf(second.importedCount, second.reusedCount, second.invalidCount))
            assertEquals(listOf("N45E010.hgt.gz"), directory.list()!!.toList())
        }
    }

    private fun input(
        name: String,
        contents: ByteArray,
    ) = PhoneElevationFolderInput(name, isFile = true) { ByteArrayInputStream(contents) }

    private fun input(
        name: String,
        contents: String,
    ): PhoneElevationFolderInput =
        PhoneElevationFolderInput(name, isFile = true) {
            ByteArrayInputStream(contents.encodeToByteArray())
        }

    private fun withImporter(block: (File, PhoneElevationFolderImporter) -> Unit) =
        withDirectory { _, directory ->
            block(
                directory,
                PhoneElevationFolderImporter(directory) { file, _ ->
                    file.isFile && file.readText().startsWith("valid")
                },
            )
        }

    private fun withDirectory(block: (root: File, elevation: File) -> Unit) {
        val root = createTempDirectory(prefix = "phone-elevation-folder-").toFile()
        try {
            block(root, File(root, "elevation"))
        } finally {
            root.deleteRecursively()
        }
    }
}
