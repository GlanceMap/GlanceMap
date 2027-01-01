package com.glancemap.glancemapwearos.presentation

import com.glancemap.glancemapwearos.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchReleaseNotesTest {
    @Test
    fun updateToTwoShowsTheNotesOfTwo() {
        assertEquals(R.array.changelog_2_0_0_notes, watchReleaseHistory.forVersion("2.0.0")?.notesRes)
        assertEquals("2.0.0", watchReleaseHistory.first().versionName)
    }

    @Test
    fun aVersionWithoutNotesShowsNoOlderList() {
        assertNull(watchReleaseHistory.forVersion("2.0.1"))
    }

    @Test
    fun everyReleaseIsListedOnceWithItsOwnNotes() {
        assertEquals(watchReleaseHistory.size, watchReleaseHistory.distinctBy { it.versionName }.size)
        assertEquals(watchReleaseHistory.size, watchReleaseHistory.distinctBy { it.notesRes }.size)
    }
}
