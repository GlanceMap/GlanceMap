package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneLibraryOrganizationStoreTest {
    private val preferences = InMemorySharedPreferences()
    private val store = PhoneLibraryOrganizationStore(preferences) { "$it" }

    @Test
    fun onlyAChangedHikeOrBikeAsksForNewTimes() =
        runTest(UnconfinedTestDispatcher()) {
            var changes = 0
            backgroundScope.launch { store.activityChanges.collect { changes += 1 } }
            assertEquals(0, changes)

            store.update { it.withEntry(PhoneLibraryEntryOrganization(activity = PhoneLibraryActivity.BIKE)) }
            assertEquals(1, changes)

            // Moved to the root by the user: its times stay the same.
            store.update {
                it.withEntry(PhoneLibraryEntryOrganization(activity = PhoneLibraryActivity.BIKE, folderChosen = true))
            }
            assertEquals(1, changes)
        }

    @Test
    fun anUnreadableOrganizationFallsBackToTheDefaultOne() {
        preferences.edit().putString("organization", "not json").apply()

        assertEquals(emptyMap<String, PhoneLibraryEntryOrganization>(), store.loadOrDefault().entries)
    }

    private fun PhoneLibraryOrganization.withEntry(
        entry: PhoneLibraryEntryOrganization,
    ) = copy(entries = entries + ("gpx/tour" to entry))
}
