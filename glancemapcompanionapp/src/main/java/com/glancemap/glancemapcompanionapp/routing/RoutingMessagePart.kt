package com.glancemap.glancemapcompanionapp.routing

import com.glancemap.glancemapcompanionapp.R

/** One string resource of a composed message, with its format arguments. */
internal data class RoutingMessagePart(
    val resId: Int,
    val args: List<Int> = emptyList(),
)

/**
 * The parts of the message shown when a routing download finishes, joined without a separator. Packs the server
 * does not offer are reported as a suffix after what was downloaded, refreshed or already present.
 */
internal fun routingDownloadResultMessage(
    result: RoutingTileDownloadResult,
    forceRefresh: Boolean,
): List<RoutingMessagePart> {
    val unavailableCount = result.unavailableTileNames.size
    if (result.availableTileNames.isEmpty() && unavailableCount > 0) {
        return listOf(
            RoutingMessagePart(R.string.phone_files_no_requested_routing_packs_are_available),
            RoutingMessagePart(R.string.phone_files_value_unavailable, listOf(unavailableCount)),
        )
    }
    val unavailableSuffix =
        if (unavailableCount > 0) {
            listOf(RoutingMessagePart(R.string.phone_files_value_unavailable_2, listOf(unavailableCount)))
        } else {
            emptyList()
        }
    return when {
        result.downloadedCount > 0 && forceRefresh -> refreshedMessage(result.downloadedCount, unavailableSuffix)
        result.downloadedCount > 0 -> downloadedMessage(result, unavailableSuffix)
        unavailableSuffix.isNotEmpty() ->
            listOf(
                RoutingMessagePart(
                    R.string.phone_files_routing_already_available_value_pack_s_already,
                    listOf(result.skippedCount),
                ),
            ) + unavailableSuffix
        else ->
            listOf(
                RoutingMessagePart(
                    R.string.phone_files_routing_already_available_value_pack_s_already_2,
                    listOf(result.skippedCount),
                ),
            )
    }
}

private fun refreshedMessage(
    downloadedCount: Int,
    unavailableSuffix: List<RoutingMessagePart>,
): List<RoutingMessagePart> =
    if (unavailableSuffix.isNotEmpty()) {
        listOf(
            RoutingMessagePart(R.string.phone_files_routing_refreshed_value_pack_s_updated, listOf(downloadedCount)),
        ) + unavailableSuffix
    } else {
        listOf(
            RoutingMessagePart(R.string.phone_files_routing_refreshed_value_pack_s_updated_2, listOf(downloadedCount)),
        )
    }

private fun downloadedMessage(
    result: RoutingTileDownloadResult,
    unavailableSuffix: List<RoutingMessagePart>,
): List<RoutingMessagePart> =
    when {
        unavailableSuffix.isNotEmpty() ->
            listOf(
                RoutingMessagePart(R.string.phone_files_routing_ready_value_downloaded, listOf(result.downloadedCount)),
            ) + unavailableSuffix
        result.skippedCount > 0 ->
            listOf(
                RoutingMessagePart(
                    R.string.phone_files_routing_ready_value_downloaded_value_already_present,
                    listOf(result.downloadedCount, result.skippedCount),
                ),
            )
        else ->
            listOf(
                RoutingMessagePart(
                    R.string.phone_files_routing_ready_value_pack_s_downloaded,
                    listOf(result.downloadedCount),
                ),
            )
    }
