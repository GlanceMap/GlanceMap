package com.glancemap.glancemapwearos.core.service.location.adapters

import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.NodeClient
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

private const val ENERGY_SAMPLE_PROBE_TIMEOUT_MS = 2_000L

internal class WearPhoneConnectionProbe(
    private val nodeClient: NodeClient,
) {
    suspend fun isPhoneConnected(): Boolean? =
        runCatching {
            hasNearbyPhone(nodeClient.connectedNodes.await())
        }.getOrNull()

    /** Diagnostics only: asks now, because the location service's own value can be old between requests. */
    suspend fun energySampleDetail(): String {
        val connected = withTimeoutOrNull(ENERGY_SAMPLE_PROBE_TIMEOUT_MS) { isPhoneConnected() }
        return "phoneConnected=${connected ?: "na"}"
    }
}

// Cloud reachability cannot stand in for the nearby phone used by assisted GPS.
internal fun hasNearbyPhone(nodes: List<Node>): Boolean = nodes.any { it.isNearby }
