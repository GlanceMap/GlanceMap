package com.glancemap.glancemapcompanionapp.transfer.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferFilesLocalIpCandidateTest {
    @Test
    fun `prefers wlan candidate over hotspot candidate`() {
        val hotspot =
            TransferFiles.buildLocalIpCandidate(
                ifName = "ap0",
                ip = "192.168.43.1",
                source = "interfaces",
            )
        val wifi =
            TransferFiles.buildLocalIpCandidate(
                ifName = "wlan0",
                ip = "192.168.0.189",
                source = "interfaces",
            )

        val best = TransferFiles.selectBestLocalIpCandidate(listOfNotNull(hotspot, wifi))

        assertEquals("192.168.0.189", best?.ip)
    }

    @Test
    fun `keeps hotspot candidate when it is the only option`() {
        val hotspot =
            TransferFiles.buildLocalIpCandidate(
                ifName = "softap0",
                ip = "192.168.43.1",
                source = "interfaces",
            )

        val best = TransferFiles.selectBestLocalIpCandidate(listOfNotNull(hotspot))

        assertEquals("192.168.43.1", best?.ip)
    }

    @Test
    fun `wifi interface scores above hotspot interface`() {
        val wifiScore = TransferFiles.scoreLocalIpCandidate("wlan0", "192.168.0.189")
        val hotspotScore = TransferFiles.scoreLocalIpCandidate("ap0", "192.168.43.1")

        assertTrue(wifiScore > hotspotScore)
    }

    @Test
    fun `local http interface filter rejects cellular style interfaces`() {
        assertTrue(TransferFiles.isLocalPeerInterfaceName("wlan0"))
        assertTrue(TransferFiles.isLocalPeerInterfaceName("softap0"))
        assertTrue(TransferFiles.isLocalPeerInterfaceName("rndis0"))
        assertFalse(TransferFiles.isLocalPeerInterfaceName("rmnet_data0"))
        assertFalse(TransferFiles.isLocalPeerInterfaceName("ccmni0"))
    }

    @Test
    fun `adds gpx extension when provider exposes gpx mime without extension`() {
        assertEquals(
            "shared-route.gpx",
            TransferFiles.resolveTransferDisplayName(
                rawName = "shared-route",
                mimeType = "application/gpx+xml",
            ),
        )
    }

    @Test
    fun `keeps existing gpx display name`() {
        assertEquals(
            "track.gpx",
            TransferFiles.resolveTransferDisplayName(
                rawName = "track.gpx",
                mimeType = "application/gpx+xml",
            ),
        )
    }
}
