package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class PhoneLibraryGpxSummaryStoreTest {
    private val gpxSettings = PhoneMapGpxSettings()
    private val generalSettings = PhoneGeneralSettings()

    @Test
    fun goingBackToTheLibraryReadsNoGpxAgain() =
        runBlocking {
            val store = PhoneLibraryGpxSummaryStore()
            val file = routeFile()
            val inputs = inputs(file)
            val first = store.summaries(inputs, gpxSettings, generalSettings)
            val key = inputs.single().second.key
            assertNotNull(first[key])

            // A later visit: the file is no longer readable, so any re-read would lose its summary.
            file.delete()
            assertSame(first[key], store.known(inputs.map { it.first }, gpxSettings, generalSettings)[key])
            assertSame(first[key], store.summaries(inputs, gpxSettings, generalSettings)[key])
        }

    @Test
    fun aNewFileIsStillSummarisedAndASettingsChangeStartsAgain() =
        runBlocking {
            val store = PhoneLibraryGpxSummaryStore()
            val old = routeFile()
            val new = routeFile()
            try {
                store.summaries(inputs(old), gpxSettings, generalSettings)
                val both = inputs(old, new)
                val summaries = store.summaries(both, gpxSettings, generalSettings)
                assertEquals(both.map { it.second.key }.toSet(), summaries.keys)
                assertTrue(summaries.values.all { it != null })

                val otherSettings = gpxSettings.copy(advancedEtaEnabled = !gpxSettings.advancedEtaEnabled)
                assertTrue(store.known(both.map { it.first }, otherSettings, generalSettings).isEmpty())
            } finally {
                old.delete()
                new.delete()
            }
        }

    @Test
    fun aMapCardReadsItsOwnItemAndKeepsTheLibrarysSummaries() =
        runBlocking {
            val store = PhoneLibraryGpxSummaryStore()
            val listed = routeFile()
            val tapped = routeFile()
            val library = inputs(listed)
            val card = inputs(tapped).single()
            val first = store.summaries(library, gpxSettings, generalSettings)
            assertNotNull(store.summary(card, gpxSettings, generalSettings))

            // Neither file can be read again: both summaries have to come from the store.
            listed.delete()
            tapped.delete()
            assertNotNull(store.summary(card, gpxSettings, generalSettings))
            val key = library.single().second.key
            assertSame(first[key], store.summaries(library, gpxSettings, generalSettings)[key])
        }

    private fun routeFile(): File =
        Files.createTempFile("route", ".gpx").toFile().apply {
            writeText("<gpx><rte><rtept lat=\"47\" lon=\"11\"/><rtept lat=\"47.01\" lon=\"11\"/></rte></gpx>")
        }

    private fun inputs(vararg files: File): List<Pair<PhoneLibrarySummaryKey, PhoneLibraryItem>> =
        files.map { file ->
            val item = PhoneLibraryItem.ReceivedGpx(file, file.length(), file.lastModified())
            requireNotNull(item.summaryKey()) to item
        }
}
