package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.transfer.WatchActivityWatch
import com.glancemap.shared.transfer.WatchActivityEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneWatchActivitySyncTest {
    private fun entry(
        sha: String,
        recordedAt: Long,
    ) = WatchActivityEntry(
        fileName = "Recording-$sha.gpx",
        title = null,
        recordedAtEpochMillis = recordedAt,
        distanceMeters = 1_000.0,
        durationSeconds = 600.0,
        sizeBytes = 10L,
        sha256 = sha,
    )

    private val old = entry("aa", recordedAt = 100L)
    private val recent = entry("bb", recordedAt = 300L)
    private val newest = entry("cc", recordedAt = 500L)

    private fun watch(
        id: String,
        vararg activities: WatchActivityEntry,
    ) = WatchActivityWatch(id = id, name = "Watch $id", activities = activities.toList())

    @Test
    fun `rows leave out recordings already on the phone and list newest first`() {
        val rows = watchActivityRows(listOf(old, newest, recent), phoneShas = setOf("bb"), emptySet(), emptySet())

        assertEquals(listOf("cc", "aa"), rows.map { it.entry.sha256 })
        assertTrue(rows.all { it.status == WatchActivityRowStatus.MISSING })
    }

    @Test
    fun `rows show importing, added this session and failed states`() {
        val rows =
            watchActivityRows(
                listOf(old, recent, newest),
                phoneShas = setOf("cc"),
                requested = setOf("bb", "cc"),
                failed = setOf("aa"),
            )

        assertEquals(
            listOf(WatchActivityRowStatus.ADDED, WatchActivityRowStatus.IMPORTING, WatchActivityRowStatus.FAILED),
            rows.map { it.status },
        )
    }

    @Test
    fun `a recording the watch holds under two names is listed once, as first saved`() {
        val sentBack = entry("AA", recordedAt = 900L).copy(fileName = "Sunday hike.gpx")

        val rows = watchActivityRows(listOf(sentBack, recent, old), emptySet(), emptySet(), emptySet())

        assertEquals(listOf(recent, old), rows.map { it.entry })
    }

    @Test
    fun `a recording renamed on the watch is not offered to a phone that has it`() {
        val renamed = recent.copy(fileName = "Sunday hike.gpx", sha256 = "ee", earlierSha256s = listOf("BB"))

        assertEquals(0, watchActivityRows(listOf(renamed), setOf("bb"), emptySet(), emptySet()).size)
        assertEquals(1, watchActivityRows(listOf(renamed), setOf("aa"), emptySet(), emptySet()).size)
        val state = WatchActivitySyncUiState(watches = listOf(watch("w1", renamed)))
        assertEquals(setOf("ee", "bb"), state.watchShas)
    }

    @Test
    fun `checksums match whatever case the watch sends`() {
        val rows = watchActivityRows(listOf(entry("AB", 1L)), phoneShas = setOf("ab"), emptySet(), emptySet())

        assertTrue(rows.isEmpty())
    }

    @Test
    fun `missing count includes failed rows but not importing ones`() {
        val state =
            WatchActivitySyncUiState(
                status = WatchActivityListStatus.READY,
                watches = listOf(watch("a", old, recent, newest)),
                requested = setOf("cc"),
                failed = setOf("aa"),
            )

        assertEquals(2, state.missingCount)
        assertTrue(state.showsBanner)
        assertTrue(!state.copy(bannerDismissed = true).showsBanner)
    }

    @Test
    fun `automatic import takes only missing recordings made since it was turned on`() {
        val state =
            WatchActivitySyncUiState(
                status = WatchActivityListStatus.READY,
                watches = listOf(watch("a", old, recent, newest)),
                phoneShas = setOf("cc"),
                phoneRoutesLoaded = true,
                autoImport = true,
                autoSinceMillis = 200L,
            )

        assertEquals(mapOf("a" to listOf(recent)), watchActivityAutoImports(state))
    }

    @Test
    fun `automatic import waits for the route library, a fresh list and the setting`() {
        val ready =
            WatchActivitySyncUiState(
                status = WatchActivityListStatus.READY,
                watches = listOf(watch("a", newest)),
                phoneRoutesLoaded = true,
                autoImport = true,
            )

        assertEquals(mapOf("a" to listOf(newest)), watchActivityAutoImports(ready))
        assertTrue(watchActivityAutoImports(ready.copy(phoneRoutesLoaded = false)).isEmpty())
        assertTrue(watchActivityAutoImports(ready.copy(status = WatchActivityListStatus.NO_WATCH)).isEmpty())
        assertTrue(watchActivityAutoImports(ready.copy(autoImport = false)).isEmpty())
        assertTrue(watchActivityAutoImports(ready.copy(requested = setOf("cc"))).isEmpty())
    }

    @Test
    fun `the sheet shows the selected watch and the banner counts every watch once`() {
        val state =
            WatchActivitySyncUiState(
                status = WatchActivityListStatus.READY,
                watches = listOf(watch("a", old, recent), watch("b", recent, newest)),
                selectedWatchId = "b",
            )

        assertEquals(listOf("cc", "bb"), state.rows.map { it.entry.sha256 })
        assertEquals(3, state.missingCount)
        assertEquals(2, state.missingCount(state.watches.first()))
        assertEquals("a", state.copy(selectedWatchId = "gone").selectedWatch?.id)
    }

    @Test
    fun `automatic import asks each watch for its own recordings and a shared one only once`() {
        val state =
            WatchActivitySyncUiState(
                status = WatchActivityListStatus.READY,
                watches = listOf(watch("a", old, recent), watch("b", recent, newest)),
                phoneRoutesLoaded = true,
                autoImport = true,
            )

        assertEquals(mapOf("a" to listOf(recent, old), "b" to listOf(newest)), watchActivityAutoImports(state))
    }

    @Test
    fun `a save failure ends the wait for that recording at once while the others carry on`() {
        val state =
            WatchActivitySyncUiState(
                status = WatchActivityListStatus.READY,
                watches = listOf(watch("a", recent, newest)),
                requested = setOf("bb", "cc"),
            )

        val failed = state.afterSaveFailure("BB")

        assertEquals(
            listOf(WatchActivityRowStatus.IMPORTING, WatchActivityRowStatus.SAVE_FAILED),
            failed.rows.map { it.status },
        )
        assertTrue(failed.rows.last().importable)
        assertEquals(1, failed.missingCount)
    }

    @Test
    fun `one of two recordings saved and the other refused shows both outcomes`() {
        val state =
            WatchActivitySyncUiState(
                status = WatchActivityListStatus.READY,
                watches = listOf(watch("a", recent, newest)),
                requested = setOf("bb", "cc"),
            ).afterSaveFailure("bb").copy(phoneShas = setOf("cc"))

        assertEquals(
            listOf(WatchActivityRowStatus.ADDED, WatchActivityRowStatus.SAVE_FAILED),
            state.rows.map { it.status },
        )
        // The import timeout that follows leaves both outcomes as they are.
        assertEquals(state, state.afterImportTimeout(setOf("bb", "cc")))
    }

    @Test
    fun `a save failure for a recording not asked for or already added changes nothing`() {
        val state = WatchActivitySyncUiState(requested = setOf("cc"), phoneShas = setOf("cc"))

        assertEquals(state, state.afterSaveFailure("cc"))
        assertEquals(state, state.afterSaveFailure("zz"))
    }

    @Test
    fun `the import timeout fails only recordings still awaited`() {
        val state = WatchActivitySyncUiState(requested = setOf("aa", "bb"), phoneShas = setOf("bb"))

        val timedOut = state.afterImportTimeout(setOf("aa", "bb", "cc"))

        assertEquals(setOf("bb"), timedOut.requested)
        assertEquals(setOf("aa"), timedOut.failed)
        assertTrue(timedOut.saveFailed.isEmpty())
    }
}
