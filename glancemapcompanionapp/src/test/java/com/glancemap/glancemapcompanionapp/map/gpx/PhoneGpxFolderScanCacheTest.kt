package com.glancemap.glancemapcompanionapp.map.gpx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class PhoneGpxFolderScanCacheTest {
    private val cache = PhoneGpxFolderScanCache()
    private val scan =
        PhoneGpxFolderScanResult(
            files = listOf(PhoneGpxFolderFile("folder:a", "a.gpx", "content://tree/a")),
            folderName = "GPX",
        )

    @Test
    fun `an unchanged folder reuses the last scan`() {
        cache.store("tree", "f1", scan)

        assertSame(scan, cache.cached("tree", "f1"))
    }

    @Test
    fun `a changed fingerprint, another folder or an unknown fingerprint scans again`() {
        cache.store("tree", "f1", scan)

        assertNull(cache.cached("tree", "f2"))
        assertNull(cache.cached("other", "f1"))
        assertNull(cache.cached("tree", null))
    }

    @Test
    fun `failed scans and scans without a fingerprint are never kept`() {
        cache.store("tree", "f1", PhoneGpxFolderScanResult(error = PhoneGpxFolderError.SCAN_FAILED))
        assertNull(cache.cached("tree", "f1"))

        cache.store("tree", "f1", scan)
        cache.store("tree", null, scan)
        assertNull(cache.cached("tree", "f1"))
    }

    @Test
    fun `invalidating forgets the scan`() {
        cache.store("tree", "f1", scan)
        cache.invalidate()

        assertNull(cache.cached("tree", "f1"))
    }

    @Test
    fun `fingerprint ignores row order but sees an added, renamed or rewritten file`() {
        val rows = listOf("1|a.gpx|application/gpx+xml|100|10|6", "2|b.gpx|application/gpx+xml|200|20|6")
        val same = phoneGpxFolderFingerprint(rows)

        assertEquals(same, phoneGpxFolderFingerprint(rows.reversed()))
        assertNotEquals(same, phoneGpxFolderFingerprint(rows + "3|c.gpx|application/gpx+xml|300|30|6"))
        assertNotEquals(same, phoneGpxFolderFingerprint(listOf(rows[0], "2|c.gpx|application/gpx+xml|200|20|6")))
        assertNotEquals(same, phoneGpxFolderFingerprint(listOf(rows[0], "2|b.gpx|application/gpx+xml|201|21|6")))
    }
}
