package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.map.PhoneMapDataRequest
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineDemSource

/**
 * What a download for one map would fetch, counted the way the downloader counts: elevation only in the selected
 * source's folder, and files the servers do not have left out unless the user asks to try them again.
 */
internal data class PhoneLibraryMapDataNeeds(
    val missingElevation: Int = 0,
    val unavailableElevation: Int = 0,
    val missingRouting: Int = 0,
    val unavailableRouting: Int = 0,
    /** The elevation badge is not ready, so elevation starts switched on. */
    val elevationIncomplete: Boolean = false,
) {
    val routingIncomplete: Boolean
        get() = missingRouting > 0

    /** Files the request would download. */
    fun toDownload(request: PhoneMapDataRequest): Int =
        (if (request.includeElevation) missingElevation else 0) +
            (if (request.includeRouting) missingRouting else 0) +
            (if (request.retryUnavailable) unavailableSelected(request) else 0)

    /** Files of the selected kinds the servers did not have. */
    fun unavailableSelected(request: PhoneMapDataRequest): Int =
        (if (request.includeElevation) unavailableElevation else 0) +
            (if (request.includeRouting) unavailableRouting else 0)

    fun action(request: PhoneMapDataRequest): PhoneLibraryMapDataAction =
        when {
            !request.includeElevation && !request.includeRouting -> PhoneLibraryMapDataAction.NOTHING_SELECTED
            toDownload(request) > 0 -> PhoneLibraryMapDataAction.DOWNLOAD
            else -> PhoneLibraryMapDataAction.ALREADY_ON_PHONE
        }
}

internal enum class PhoneLibraryMapDataAction {
    NOTHING_SELECTED,
    ALREADY_ON_PHONE,
    DOWNLOAD,
}

/** Whether any file of the map is on the phone or known missing at a server, so "Check for updates" has work. */
internal fun PhoneLibraryMapCoverage.hasDataOnPhone(source: PhoneOfflineDemSource): Boolean {
    val elevation = elevationSources[source] ?: PhoneLibraryElevationSourceCoverage()
    return elevation.inSourceFolder + elevation.unavailable + availableRoutingFiles + unavailableRoutingFiles > 0
}

internal fun PhoneLibraryMapCoverage.dataNeeds(source: PhoneOfflineDemSource): PhoneLibraryMapDataNeeds {
    val requiredElevation = requiredElevationTiles ?: 0
    val requiredRouting = requiredRoutingFiles ?: 0
    val elevation = elevationSources[source] ?: PhoneLibraryElevationSourceCoverage()
    val badge =
        phoneLibraryMapDataStatus(requiredElevationTiles, availableElevationTiles, elevation.unavailableNowhereElse)
    return PhoneLibraryMapDataNeeds(
        missingElevation = (requiredElevation - elevation.inSourceFolder - elevation.unavailable).coerceAtLeast(0),
        unavailableElevation = elevation.unavailable,
        missingRouting = (requiredRouting - availableRoutingFiles - unavailableRoutingFiles).coerceAtLeast(0),
        unavailableRouting = unavailableRoutingFiles,
        elevationIncomplete = badge == PhoneLibraryMapDataStatus.PARTIAL || badge == PhoneLibraryMapDataStatus.MISSING,
    )
}
