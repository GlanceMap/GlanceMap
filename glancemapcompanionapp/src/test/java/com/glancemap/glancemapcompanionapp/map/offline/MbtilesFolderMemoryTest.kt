package com.glancemap.glancemapcompanionapp.map.offline

import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Test

class MbtilesFolderMemoryTest {
    private val memory = MbtilesFolderMemory(InMemorySharedPreferences())
    private val document = MbtilesFolderDocument("content://maps/alps", sizeBytes = 5_000, modifiedMillis = 10)
    private var reads = 0

    @Test
    fun anUnchangedStoredMapIsNotReadAgain() {
        assertEquals(IMPORTED, sync(document, IMPORTED))
        assertEquals(SKIPPED, sync(document, IMPORTED, stored = setOf(5_000L)))
        assertEquals(1, reads)
    }

    @Test
    fun aChangedOrDeletedMapIsReadAgain() {
        sync(document, IMPORTED)
        sync(document.copy(modifiedMillis = 11), IMPORTED, stored = setOf(5_000L))
        assertEquals(2, reads)
        sync(document.copy(modifiedMillis = 11), IMPORTED)
        assertEquals(3, reads)
    }

    @Test
    fun aRefusedMapKeepsItsReasonWithoutBeingCopiedAgain() {
        val refused = PhoneOfflineMapFolderSyncResult(error = PhoneOfflineMapError.VECTOR_MBTILES)
        assertEquals(refused, sync(document, refused))
        assertEquals(refused, sync(document, IMPORTED))
        assertEquals(1, reads)
        assertEquals(IMPORTED, sync(document.copy(sizeBytes = 6_000), IMPORTED))
    }

    @Test
    fun temporaryFailuresAndUnknownRevisionsAreRetried() {
        val failed = PhoneOfflineMapFolderSyncResult(error = PhoneOfflineMapError.COPY_FAILED)
        sync(document, failed)
        sync(document, IMPORTED)
        assertEquals(2, reads)
        val unknown = document.copy(uri = "content://maps/other", modifiedMillis = 0)
        sync(unknown, IMPORTED, stored = setOf(5_000L))
        sync(unknown, IMPORTED, stored = setOf(5_000L))
        assertEquals(4, reads)
    }

    private fun sync(
        document: MbtilesFolderDocument,
        result: PhoneOfflineMapFolderSyncResult,
        stored: Set<Long> = emptySet(),
    ): PhoneOfflineMapFolderSyncResult =
        memory.synchronize(document, { stored }) {
            reads += 1
            result
        }

    private companion object {
        val IMPORTED = PhoneOfflineMapFolderSyncResult(importedCount = 1)
        val SKIPPED = PhoneOfflineMapFolderSyncResult(skippedCount = 1)
    }
}
