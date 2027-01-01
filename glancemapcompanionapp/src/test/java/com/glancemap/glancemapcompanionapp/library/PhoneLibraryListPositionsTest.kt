package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.saveable.SaverScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class PhoneLibraryListPositionsTest {
    private val positions = PhoneLibraryListPositions()

    @Test
    fun `going back finds the list where it was and opening it again starts at the top`() {
        val root = positions.at(PhoneLibraryFilter.MAPS, "maps")
        val opened = positions.at(PhoneLibraryFilter.MAPS, "offline data")

        assertNotSame(root, opened)
        assertSame(root, positions.at(PhoneLibraryFilter.MAPS, "maps"))
        assertNotSame(opened, positions.at(PhoneLibraryFilter.MAPS, "offline data"))
    }

    @Test
    fun `each tab keeps its own place`() {
        val folder = folderIn(PhoneLibraryFilter.GPX)

        positions.at(PhoneLibraryFilter.POIS, "root")

        assertSame(folder, positions.at(PhoneLibraryFilter.GPX, "folder"))
    }

    @Test
    fun `going back over several folders finds the first one`() {
        val root = positions.at(PhoneLibraryFilter.GPX, "root")
        positions.at(PhoneLibraryFilter.GPX, "folder")
        positions.at(PhoneLibraryFilter.GPX, "subfolder")

        assertSame(root, positions.at(PhoneLibraryFilter.GPX, "root"))
    }

    @Test
    fun `a screen built again finds every list where it was`() {
        val saved = listOf<Any>("GPX", "root", 7, 30, "GPX", "folder", 2, 0, "MAPS", "root", 1, 12)

        val restored = checkNotNull(PhoneLibraryListPositions.Saver.restore(saved))

        assertEquals(saved, with(PhoneLibraryListPositions.Saver) { SaverScope { true }.save(restored) })
        val root = restored.at(PhoneLibraryFilter.GPX, "root")
        assertEquals(7 to 30, root.firstVisibleItemIndex to root.firstVisibleItemScrollOffset)
    }

    private fun folderIn(tab: PhoneLibraryFilter): LazyListState {
        positions.at(tab, "root")
        return positions.at(tab, "folder")
    }
}
