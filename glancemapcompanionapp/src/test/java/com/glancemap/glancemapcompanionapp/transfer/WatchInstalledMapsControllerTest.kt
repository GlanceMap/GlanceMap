package com.glancemap.glancemapcompanionapp.transfer

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchInstalledMapsControllerTest {
    @Test
    fun `a watch selected while another one answers is asked too`() =
        runTest {
            var wanted: String? = "a"
            val asked = mutableListOf<String>()

            val answer =
                answerOfWantedWatch({ wanted }) { watchId ->
                    asked += watchId
                    wanted = "b"
                    "maps of $watchId"
                }

            assertEquals("maps of b", answer)
            assertEquals(listOf("a", "b"), asked)
        }

    @Test
    fun `an answer is dropped when no watch is selected any more`() =
        runTest {
            var wanted: String? = "a"

            val answer =
                answerOfWantedWatch({ wanted }) { watchId ->
                    wanted = null
                    watchId
                }

            assertNull(answer)
        }

    @Test
    fun `new selected watch forgets maps and status`() {
        assertEquals(
            WatchMapsReset(clearStatusMessage = true, clearMaps = true),
            watchMapsResetFor("a", true, "b", true),
        )
        assertEquals(
            WatchMapsReset(clearStatusMessage = true, clearMaps = true),
            watchMapsResetFor(null, false, "a", false),
        )
    }

    @Test
    fun `reachability change keeps maps only when the watch comes back`() {
        assertEquals(
            WatchMapsReset(clearStatusMessage = true, clearMaps = false),
            watchMapsResetFor("a", false, "a", true),
        )
        assertEquals(
            WatchMapsReset(clearStatusMessage = true, clearMaps = true),
            watchMapsResetFor("a", true, "a", false),
        )
    }

    @Test
    fun `unchanged selection keeps everything`() {
        assertEquals(
            WatchMapsReset(clearStatusMessage = false, clearMaps = false),
            watchMapsResetFor("a", true, "a", true),
        )
    }

    @Test
    fun `installed maps drop entries without bbox and sort by name ignoring case`() {
        val maps =
            listOf(
                WatchInstalledMap("beta.map", "/b", "1,2,3,4"),
                WatchInstalledMap("Alpha.map", "/a", "1,2,3,4"),
                WatchInstalledMap("none.map", "/n", " "),
            )

        assertEquals(listOf("Alpha.map", "beta.map"), sortedInstalledMaps(maps).map { it.fileName })
    }

    @Test
    fun `coverage areas sort by kind then name`() {
        val areas =
            listOf(
                WatchInstalledCoverageArea("b.rd5", "/b", "1,2,3,4", WatchInstalledCoverageKind.ROUTING),
                WatchInstalledCoverageArea("Z.poi", "/z", "1,2,3,4", WatchInstalledCoverageKind.POI),
                WatchInstalledCoverageArea("a.poi", "/a", "1,2,3,4", WatchInstalledCoverageKind.POI),
                WatchInstalledCoverageArea("x.poi", "/x", "", WatchInstalledCoverageKind.POI),
            )

        assertEquals(listOf("a.poi", "Z.poi", "b.rd5"), sortedCoverageAreas(areas).map { it.fileName })
    }
}
