package com.glancemap.glancemapcompanionapp.map.offline.bundle

import com.glancemap.glancemapcompanionapp.brouter.BRouterTileMath
import com.glancemap.glancemapcompanionapp.library.phoneMapDataUnknownRequest
import com.glancemap.glancemapcompanionapp.library.phoneMapDataUpdateRequest
import com.glancemap.glancemapcompanionapp.map.PhoneMapDataRequest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class PhoneOfflineRoutingRefreshTest {
    @Test
    fun eachForcedRoutingFileIsRefreshedThroughAnAreaThatNamesOnlyThatFile() {
        val names = listOf("E5_N45.rd5", "W5_S10.rd5", "E175_N85.rd5")

        val areas = phoneRoutingFileBboxes(names + "not-a-routing-file.txt")

        assertEquals(names.map(::listOf), areas.map { BRouterTileMath.tileFileNamesForBbox(it) })
    }

    @Test
    fun updateRequestsForceOnlyTheChangedFilesAndRetryNewlyAvailableOnes() {
        val tile = file(PhoneMapDataFileKind.ELEVATION, "N45E006")
        val newTile = file(PhoneMapDataFileKind.ELEVATION, "N40E017")
        val routing = file(PhoneMapDataFileKind.ROUTING, "E5_N45.rd5")
        val unknown = file(PhoneMapDataFileKind.ROUTING, "E10_N45.rd5")
        val result =
            PhoneMapDataUpdateResult(
                mapOf(
                    tile to PhoneMapDataFileStatus.CHANGED,
                    newTile to PhoneMapDataFileStatus.NOW_AVAILABLE,
                    routing to PhoneMapDataFileStatus.CURRENT,
                    unknown to PhoneMapDataFileStatus.UNKNOWN,
                ),
            )

        assertEquals(
            PhoneMapDataRequest(
                includeElevation = true,
                includeRouting = false,
                retryUnavailable = true,
                forceDemTileIds = setOf("N45E006"),
            ),
            phoneMapDataUpdateRequest(result),
        )
        assertEquals(
            PhoneMapDataRequest(
                includeElevation = false,
                includeRouting = true,
                forceRoutingFileNames = setOf("E10_N45.rd5"),
            ),
            phoneMapDataUnknownRequest(result),
        )
    }

    private fun file(
        kind: PhoneMapDataFileKind,
        id: String,
    ) = PhoneMapDataUpdateFile(kind, id, PhoneOfflineRemoteFileRequest("https://example.test/$id", id), File(id))
}
