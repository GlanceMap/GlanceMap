package com.glancemap.glancemapcompanionapp.library

import android.app.Application
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapStore
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleStore
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineDemSource
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineUnavailableTiles
import com.glancemap.glancemapcompanionapp.map.offline.bundle.phoneOfflineBundleHealth
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageLocation
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive

/**
 * Elevation archives are decompressed on the CPU during the integrity check; four workers shorten
 * the first scan on current phones without taking every core from the UI.
 */
internal const val OFFLINE_DATA_CHECK_PARALLELISM = 4

/** The files the phone library lists; tests pass a fixed list. */
internal interface PhoneLibraryItemSource {
    /**
     * Scans the phone's files. [previousItems] is read while listing maps, so their saved bounds are reused;
     * [scan] stops the scan at its next file once cancelled.
     */
    suspend fun load(
        previousItems: () -> List<PhoneLibraryItem>,
        scan: Job?,
    ): List<PhoneLibraryItem>

    /** Saves the offline data checks made so far, even after a cancelled scan. */
    fun saveChecks()
}

/** Lists received GPX files, offline maps, installed areas and offline data from the phone's storage. */
internal class PhoneLibraryItemsLoader(
    private val application: Application,
) : PhoneLibraryItemSource {
    private val storage = PhoneOfflineStorage(application)
    private val maps = PhoneOfflineMapStore(application)
    private val bundles = PhoneOfflineBundleStore(application)
    private val offlineChecks = PhoneOfflineDataCheckCache.shared(application)
    private val unavailableTiles = PhoneOfflineUnavailableTiles.create(application, bundles)

    @Suppress("LongMethod") // Keeps the existing branch order unchanged.
    override suspend fun load(
        previousItems: () -> List<PhoneLibraryItem>,
        scan: Job?,
    ): List<PhoneLibraryItem> {
        val installed = bundles.list()
        // Check new or changed files together first; the listing below then reads cached results.
        offlineChecks.checkUncached(
            phoneLibraryOfflineDataFiles(storage.elevationDirectory(), storage.routingDirectory()),
            parallelism = OFFLINE_DATA_CHECK_PARALLELISM,
        ) { file, section ->
            scan?.ensureActive()
            checkPhoneLibraryOfflineFile(file, section)
        }
        val root = storage.activeRoot().absolutePath
        val internalRoot = application.filesDir.absolutePath
        val location =
            if (root == internalRoot || root.startsWith(internalRoot + java.io.File.separator)) {
                PhoneOfflineStorageLocation.INTERNAL
            } else {
                PhoneOfflineStorageLocation.EXTERNAL
            }
        val data =
            discoverPhoneLibraryOfflineData(
                storage.elevationDirectory(),
                storage.routingDirectory(),
                installed,
                location,
            ) { file, section ->
                scan?.ensureActive()
                offlineChecks.isUsable(file) { checkPhoneLibraryOfflineFile(it, section) }
            }
        offlineChecks.save(data.mapTo(HashSet()) { it.file.absolutePath })
        val verified = data.associate { it.file.absolutePath to it.isUsable }
        val unavailable = phoneLibraryUnavailableData(unavailableTiles)
        val areas =
            installed.map { bundle ->
                val health =
                    phoneOfflineBundleHealth(
                        application,
                        maps,
                        bundle,
                        bundles.findRecovery(bundle.areaId),
                        verified,
                    )
                PhoneLibraryItem.Bundle(
                    bundle,
                    health,
                    maps.findValidBundleMap(bundle.mapFileName),
                    phoneLibraryBundleCapabilities(bundle, health, data),
                )
            }
        return receivedPhoneLibraryFiles(storage.watchGpxExportsDirectory()) +
            maps.discover().map { map ->
                val previous =
                    previousItems()
                        .filterIsInstance<PhoneLibraryItem.OfflineMap>()
                        .firstOrNull { it.map.rendererIdentity == map.rendererIdentity }
                val bounds = previous?.coverage?.bounds ?: readLibraryMapBounds(map)
                PhoneLibraryItem.OfflineMap(
                    map,
                    map.file.length(),
                    phoneLibraryMapCoverage(bounds, data, unavailable)
                        .copy(fileStamp = phoneLibraryMapFileStamp(map.file)),
                )
            } + areas +
            data
    }

    override fun saveChecks() {
        offlineChecks.save()
    }
}

/** What the download servers are known not to have, for every elevation source and for routing. */
internal fun phoneLibraryUnavailableData(tiles: PhoneOfflineUnavailableTiles): PhoneLibraryUnavailableData =
    PhoneLibraryUnavailableData(
        dem = PhoneOfflineDemSource.entries.associateWith(tiles::dem),
        routing = tiles.routing(),
    )
