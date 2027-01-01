package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneInstalledBundle
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleDownloadState
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleFailure
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundlePhase
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleProgress
import com.glancemap.glancemapcompanionapp.map.offline.bundle.fraction
import com.glancemap.glancemapcompanionapp.map.offline.bundle.needsBackgroundButton
import com.glancemap.glancemapcompanionapp.map.offline.bundle.phoneOfflineBundleFinished
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneOfflineBundleBackgroundTest {
    private val progress = PhoneOfflineBundleProgress(PhoneOfflineBundlePhase.DOWNLOADING_MAP)
    private val running = PhoneOfflineBundleDownloadState.Downloading("andorra", progress)
    private val bundle =
        PhoneInstalledBundle(
            areaId = "andorra",
            areaLabel = "Andorra",
            mapFileName = "a.map",
            poiFileName = "a.poi",
            installedAtMillis = 0L,
        )
    private val completed = PhoneOfflineBundleDownloadState.Completed(bundle)

    @Test
    fun `a download seen running and then finished is announced once`() {
        assertEquals(completed, phoneOfflineBundleFinished(running, completed))
    }

    @Test
    fun `a finished state restored later is not announced again`() {
        assertNull(phoneOfflineBundleFinished(PhoneOfflineBundleDownloadState.Idle, completed))
        assertNull(phoneOfflineBundleFinished(completed, completed))
        assertNull(phoneOfflineBundleFinished(running, PhoneOfflineBundleDownloadState.Cancelled))
    }

    @Test
    fun `the map button stays while the download needs the user`() {
        assertTrue(running.needsBackgroundButton())
        assertTrue(PhoneOfflineBundleDownloadState.Paused("andorra", progress).needsBackgroundButton())
        assertTrue(PhoneOfflineBundleDownloadState.Stopped("andorra", progress).needsBackgroundButton())
        assertTrue(PhoneOfflineBundleDownloadState.Failed(PhoneOfflineBundleFailure.NETWORK).needsBackgroundButton())
        assertFalse(PhoneOfflineBundleDownloadState.Idle.needsBackgroundButton())
        assertFalse(completed.needsBackgroundButton())
        assertFalse(PhoneOfflineBundleDownloadState.Cancelled.needsBackgroundButton())
    }

    @Test
    fun `progress uses the percent first, then the bytes, and stays within the ring`() {
        assertEquals(0.4f, progress.copy(percent = 40, bytesDownloaded = 1, totalBytes = 10).fraction()!!, 0.0001f)
        assertEquals(0.25f, progress.copy(bytesDownloaded = 25, totalBytes = 100).fraction()!!, 0.0001f)
        assertEquals(1f, progress.copy(bytesDownloaded = 200, totalBytes = 100).fraction()!!, 0.0001f)
        assertNull(progress.copy(bytesDownloaded = 25).fraction())
        assertNull(progress.copy(bytesDownloaded = 25, totalBytes = 0).fraction())
    }
}
