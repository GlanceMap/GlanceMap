package com.glancemap.glancemapcompanionapp.brouter

import com.glancemap.glancemapcompanionapp.R
import org.junit.Assert.assertEquals
import org.junit.Test

class RoutingMessagePartTest {
    private fun result(
        downloaded: Int,
        skipped: Int,
        available: Int,
        unavailable: Int,
    ) = RoutingTileDownloadResult(
        tileUris = emptyList(),
        tileNames = emptyList(),
        availableTileNames = List(available) { "E$it.rd5" },
        unavailableTileNames = List(unavailable) { "W$it.rd5" },
        bbox = "",
        downloadedCount = downloaded,
        skippedCount = skipped,
    )

    private fun part(
        resId: Int,
        vararg args: Int,
    ) = RoutingMessagePart(resId, args.toList())

    @Test
    fun `nothing available reports the unavailable packs only`() {
        assertEquals(
            listOf(
                part(R.string.phone_files_no_requested_routing_packs_are_available),
                part(R.string.phone_files_value_unavailable, 2),
            ),
            routingDownloadResultMessage(result(0, 0, 0, 2), forceRefresh = true),
        )
    }

    @Test
    fun `refresh with downloads reports updated packs`() {
        assertEquals(
            listOf(
                part(R.string.phone_files_routing_refreshed_value_pack_s_updated, 3),
                part(R.string.phone_files_value_unavailable_2, 1),
            ),
            routingDownloadResultMessage(result(3, 0, 3, 1), forceRefresh = true),
        )
        assertEquals(
            listOf(part(R.string.phone_files_routing_refreshed_value_pack_s_updated_2, 3)),
            routingDownloadResultMessage(result(3, 1, 4, 0), forceRefresh = true),
        )
    }

    @Test
    fun `download reports downloaded, present and unavailable packs`() {
        assertEquals(
            listOf(
                part(R.string.phone_files_routing_ready_value_downloaded, 2),
                part(R.string.phone_files_value_unavailable_2, 1),
            ),
            routingDownloadResultMessage(result(2, 1, 3, 1), forceRefresh = false),
        )
        assertEquals(
            listOf(part(R.string.phone_files_routing_ready_value_downloaded_value_already_present, 2, 1)),
            routingDownloadResultMessage(result(2, 1, 3, 0), forceRefresh = false),
        )
        assertEquals(
            listOf(part(R.string.phone_files_routing_ready_value_pack_s_downloaded, 2)),
            routingDownloadResultMessage(result(2, 0, 2, 0), forceRefresh = false),
        )
    }

    @Test
    fun `nothing downloaded reports packs already present`() {
        assertEquals(
            listOf(
                part(R.string.phone_files_routing_already_available_value_pack_s_already, 2),
                part(R.string.phone_files_value_unavailable_2, 1),
            ),
            routingDownloadResultMessage(result(0, 2, 2, 1), forceRefresh = true),
        )
        assertEquals(
            listOf(part(R.string.phone_files_routing_already_available_value_pack_s_already_2, 2)),
            routingDownloadResultMessage(result(0, 2, 2, 0), forceRefresh = false),
        )
    }
}
