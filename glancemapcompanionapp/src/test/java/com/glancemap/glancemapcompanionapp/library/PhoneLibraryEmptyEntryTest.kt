package com.glancemap.glancemapcompanionapp.library

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneLibraryEmptyEntryTest {
    @Test
    fun mapsWithoutAnyOfflineMapOnlyShowTheLineOfTheirSection() {
        assertFalse(libraryShowsEmptyEntry(PhoneLibraryFilter.MAPS, hasOfflineMaps = false, loading = false))
    }

    @Test
    fun mapsThatDoNotMatchTheSearchOrFolderStillSaySo() {
        assertTrue(libraryShowsEmptyEntry(PhoneLibraryFilter.MAPS, hasOfflineMaps = true, loading = false))
    }

    @Test
    fun mapsStillShowThatTheyAreLoading() {
        assertTrue(libraryShowsEmptyEntry(PhoneLibraryFilter.MAPS, hasOfflineMaps = false, loading = true))
    }

    @Test
    fun routesKeepTheEmptyTextAndPoisTheirOwn() {
        assertTrue(libraryShowsEmptyEntry(PhoneLibraryFilter.GPX, hasOfflineMaps = false, loading = false))
        assertFalse(libraryShowsEmptyEntry(PhoneLibraryFilter.POIS, hasOfflineMaps = false, loading = false))
    }
}
