package com.glancemap.glancemapcompanionapp.map.offline.bundle

import android.content.Context
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.brouter.BRouterTileDownloadException
import com.glancemap.glancemapcompanionapp.brouter.BRouterTileDownloader
import com.glancemap.glancemapcompanionapp.brouter.BRouterTileMath
import com.glancemap.glancemapcompanionapp.brouter.RoutingTileDownloadResult
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDownloadDiagnostics
import com.glancemap.glancemapcompanionapp.library.PhoneOfflineDataCheckCache
import com.glancemap.glancemapcompanionapp.map.PHONE_LOCAL_MAP_AREA_PREFIX
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapStore
import com.glancemap.glancemapcompanionapp.map.offline.availablePhoneRoutingFiles
import com.glancemap.glancemapcompanionapp.map.poi.isPhoneMapPoiFileValid
import com.glancemap.glancemapcompanionapp.map.poi.phoneMapPoiStorageDirectory
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.glancemap.glancemapcompanionapp.map.terrain.phoneDemTileIdsForBounds
import com.glancemap.glancemapcompanionapp.refuges.RefugesGeoJsonPoiImporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.map.reader.MapFile
import java.io.File
import java.io.IOException
import java.util.Locale

/** Phone OAM bundle downloader using the same map, routing, and DEM file conventions as the watch. */
@Suppress(
    "TooManyFunctions",
    "LargeClass",
) // Bundle download, validation, and atomic installation share one workflow.
internal class PhoneOfflineBundleDownloader(
    context: Context,
    private val mapStore: PhoneOfflineMapStore = PhoneOfflineMapStore(context),
    private val bundleStore: PhoneOfflineBundleStore = PhoneOfflineBundleStore(context),
    private val routingDownloader: BRouterTileDownloader = BRouterTileDownloader(context),
) {
    private val applicationContext = context.applicationContext
    private val storage = PhoneOfflineStorage(applicationContext)
    private val http = PhoneOfflineBundleHttpClient(applicationContext)
    private val archiveInstaller = PhoneOfflineBundleArchiveInstaller(applicationContext, mapStore, storage, http)
    private val checks = PhoneOfflineDataCheckCache.shared(applicationContext)
    private val unavailableTiles = PhoneOfflineUnavailableTiles.create(applicationContext, bundleStore)
    private val demDownloader =
        PhoneOfflineBundleDemDownloader(
            storage::elevationDirectory,
            http.demTransfer(),
            checks,
            unavailableTiles,
        )
    private val refugesImporter = RefugesGeoJsonPoiImporter(applicationContext)
    private val poiStage = PhoneOfflineBundlePoiStage(applicationContext, archiveInstaller)

    @Volatile
    private var activeRecovery: PhoneOfflineBundleRecovery? = null

    @Volatile
    private var activeFailureContext: PhoneOfflineBundleFailureContext? = null

    @Suppress("TooGenericExceptionCaught") // Keeps the existing failure handling unchanged.
    suspend fun download(
        selection: PhoneOfflineBundleSelection,
        forces: PhoneOfflineBundleRefreshForces = PhoneOfflineBundleRefreshForces(),
        onProgress: (PhoneOfflineBundleProgress) -> Unit,
    ): PhoneOfflineBundleOutcome =
        withContext(Dispatchers.IO) {
            try {
                downloadSelection(selection, onProgress, forces)
            } catch (exception: CancellationException) {
                PhoneDownloadDiagnostics.warn(
                    "Bundle",
                    "Cancelled ${bundleDiagnosticContext()}",
                )
                saveRecoveryFailure(PhoneOfflineBundleFailure.CANCELLED)
                throw exception
            } catch (exception: PhoneOfflineBundleDownloadException) {
                PhoneDownloadDiagnostics.error(
                    "Bundle",
                    "Failed reason=${exception.reason.name} ${bundleDiagnosticContext()}",
                    exception,
                )
                saveRecoveryFailure(exception.reason)
                PhoneOfflineBundleOutcome.Failure(exception.reason, failureContext(exception))
            } catch (exception: IOException) {
                if (!currentCoroutineContext().isActive) {
                    PhoneDownloadDiagnostics.warn(
                        "Bundle",
                        "Cancelled ${bundleDiagnosticContext()}",
                    )
                    saveRecoveryFailure(PhoneOfflineBundleFailure.CANCELLED)
                    throw CancellationException()
                }
                PhoneDownloadDiagnostics.error(
                    "Bundle",
                    "Failed ${bundleDiagnosticContext()}",
                    exception,
                )
                saveRecoveryFailure(PhoneOfflineBundleFailure.NETWORK)
                PhoneOfflineBundleOutcome.Failure(
                    PhoneOfflineBundleFailure.NETWORK,
                    failureContext(exception),
                )
            } catch (exception: Exception) {
                PhoneDownloadDiagnostics.error(
                    "Bundle",
                    "Failed ${bundleDiagnosticContext()}",
                    exception,
                )
                saveRecoveryFailure(PhoneOfflineBundleFailure.STORAGE)
                PhoneOfflineBundleOutcome.Failure(
                    PhoneOfflineBundleFailure.STORAGE,
                    failureContext(exception),
                )
            } finally {
                activeRecovery = null
                activeFailureContext = null
                checks.save()
            }
        }

    fun cancelActiveDownloads() {
        http.cancelActiveConnections()
        routingDownloader.cancelActiveDownload()
        refugesImporter.cancelActiveDownload()
        poiStage.cancelActiveImport()
    }

    @Suppress(
        "LongMethod",
        "CyclomaticComplexMethod",
    ) // The check intentionally combines local integrity and remote metadata results.
    suspend fun checkBundleUpdates(bundle: PhoneInstalledBundle): PhoneOfflineBundleUpdateCheck =
        withContext(Dispatchers.IO) {
            val area =
                com.glancemap.trailcore.oam.OamDownloadCatalog.areas
                    .firstOrNull { it.id == bundle.areaId }
                    ?: return@withContext PhoneOfflineBundleUpdateCheck(
                        bundle = bundle,
                        status = PhoneOfflineBundleUpdateStatus.UNKNOWN,
                        checkedFileCount = 0,
                        unknownFileNames = listOf(bundle.areaLabel),
                    )
            val localHealth =
                phoneOfflineBundleHealth(
                    context = applicationContext,
                    mapStore = mapStore,
                    bundle = bundle,
                    recovery = bundleStore.findRecovery(bundle.areaId),
                )
            val repairFileNames =
                phoneOfflineBundleRepairRemoteFileNames(
                    area = area,
                    bundle = bundle,
                    localFileNames = localHealth.invalidFileNames + localHealth.missingFileNames,
                )
            val requests = buildPhoneOfflineRemoteFileRequestsForBundle(area, bundle)
            val previousByUrl = bundle.remoteFiles.associateBy { it.url }
            val changedFileNames =
                phoneOfflineOutdatedDemFileNames(bundle, storage.elevationDirectory()).toMutableList()
            val unknownFileNames = mutableListOf<String>()
            var checkedFileCount = bundle.downloadedDemTileIds.size
            requests.forEach { request ->
                currentCoroutineContext().ensureActive()
                val previous = previousByUrl[request.url]
                if (previous == null || !previous.isComparable()) {
                    unknownFileNames += request.fileName
                    return@forEach
                }
                val current = http.fetchRemoteMetadataOrNull(request)
                if (current == null || !current.isComparable()) {
                    unknownFileNames += request.fileName
                    return@forEach
                }
                checkedFileCount += 1
                when (previous.compareWith(current)) {
                    PhoneOfflineRemoteMetadataComparison.CHANGED -> changedFileNames += request.fileName
                    PhoneOfflineRemoteMetadataComparison.UNKNOWN -> unknownFileNames += request.fileName
                    PhoneOfflineRemoteMetadataComparison.SAME -> Unit
                }
            }
            val distinctChanged = changedFileNames.distinct()
            val distinctUnknown = unknownFileNames.distinct()
            val status =
                phoneOfflineBundleUpdateStatus(
                    repairFileNames = repairFileNames,
                    changedFileNames = distinctChanged,
                    unknownFileNames = distinctUnknown,
                    requestCount = requests.size,
                    checkedFileCount = checkedFileCount,
                )
            PhoneDownloadDiagnostics.log(
                "Bundle",
                "Update check area=${bundle.areaId} status=$status checked=$checkedFileCount " +
                    "changed=${distinctChanged.size} repair=${repairFileNames.size} unknown=${distinctUnknown.size}",
            )
            PhoneOfflineBundleUpdateCheck(
                bundle = bundle,
                status = status,
                checkedFileCount = checkedFileCount,
                changedFileNames = distinctChanged,
                repairFileNames = repairFileNames,
                unknownFileNames = distinctUnknown,
            )
        }

    @Suppress(
        "LongMethod",
        "CyclomaticComplexMethod",
        "ThrowsCount",
        "TooGenericExceptionCaught",
        "NestedBlockDepth",
    ) // Coordinates optional map, routing, DEM, and Refuges stages.
    private suspend fun downloadSelection(
        selection: PhoneOfflineBundleSelection,
        onProgress: (PhoneOfflineBundleProgress) -> Unit,
        forces: PhoneOfflineBundleRefreshForces,
    ): PhoneOfflineBundleOutcome.Success {
        val area = selection.area
        activeFailureContext = null
        val existing = bundleStore.find(area.id)
        val recovery = bundleStore.findRecovery(area.id)
        val remoteFilesByUrl =
            existing
                ?.remoteFiles
                .orEmpty()
                .associateBy { it.url }
                .toMutableMap()
        val existingMap =
            if (forces.forceMap && selection.includeMap) {
                null
            } else {
                resolvePhoneOfflineBundleLocalAsset(
                    candidateFileNames =
                        listOf(selection.localMapFileName) +
                            phoneOfflineBundleMapCandidateFileNames(
                                area = area,
                                completedFileName = existing?.mapFileName,
                                recoveryFileName = recovery?.mapFileName,
                            ),
                    findValidAsset = mapStore::findValidBundleMap,
                )
            }
        val existingPoi = poiStage.findReusable(selection, forces, existing, recovery)
        var recoveryState =
            PhoneOfflineBundleRecovery(
                areaId = area.id,
                areaLabel = area.region,
                includeMap = selection.includeMap,
                includePoi = selection.includePoi,
                includeRouting = selection.includeRouting,
                includeDem = selection.includeDem,
                includeRefugesInfo = selection.includeRefugesInfo,
                demSource = selection.demSource,
                poiSource = selection.effectivePoiSource(existing),
                phase = PhoneOfflineBundlePhase.DOWNLOADING_MAP,
                mapFileName = existingMap?.displayName,
                poiFileName = existingPoi?.name,
            )

        fun checkpoint(update: PhoneOfflineBundleRecovery) {
            recoveryState = update.copy(updatedAtMillis = System.currentTimeMillis(), failure = null)
            activeRecovery = recoveryState
            bundleStore.saveRecovery(recoveryState)
        }
        checkpoint(recoveryState)

        val mapResult =
            existingMap?.let {
                onProgress(
                    PhoneOfflineBundleProgress(
                        phase = PhoneOfflineBundlePhase.DOWNLOADING_MAP,
                        detail = applicationContext.getString(R.string.offline_bundle_map_already_on_phone),
                        checking = true,
                    ),
                )
                PhoneOfflineInstalledMap(it.displayName, reusedExisting = true)
            }
                ?: if (selection.includeMap) {
                    setFailureContext(
                        phase = PhoneOfflineBundlePhase.DOWNLOADING_MAP,
                        component = PhoneOfflineBundleComponent.MAP,
                        fileName = phoneOfflineRemoteFileName(area.mapZipUrl),
                    )
                    archiveInstaller.downloadAndInstallMap(
                        url = area.mapZipUrl,
                        areaId = area.id,
                        replaceExisting = forces.forceMap,
                        expectedArchiveSize = remoteFilesByUrl[area.mapZipUrl]?.contentLengthBytes,
                        onResponseMetadata = { metadata -> remoteFilesByUrl[metadata.url] = metadata },
                        onProgress = onProgress,
                    )
                } else {
                    null
                }
        val mapFileName = mapResult?.fileName
        checkpoint(
            recoveryState.copy(
                phase = PhoneOfflineBundlePhase.DOWNLOADING_POI,
                mapFileName = mapFileName,
            ),
        )
        if (selection.includeRouting || selection.includeDem || selection.includeRefugesInfo) {
            checkNotNull(mapFileName) {
                applicationContext.getString(R.string.offline_bundle_maps_must_be_installed_before_routing_elevation)
            }
        }
        val poiResult =
            existingPoi?.let {
                onProgress(
                    PhoneOfflineBundleProgress(
                        phase = PhoneOfflineBundlePhase.DOWNLOADING_POI,
                        detail = applicationContext.getString(R.string.offline_bundle_poi_already_on_phone),
                        checking = true,
                    ),
                )
                PhoneOfflineInstalledPoi(it.name, reusedExisting = true)
            }
                ?: poiStage.download(
                    request =
                        PhoneOfflineBundlePoiRequest(
                            selection = selection,
                            replaceExisting = forces.forcePoi,
                            expectedArchiveSize = remoteFilesByUrl[area.poiZipUrl]?.contentLengthBytes,
                            previous = existing,
                            mapBounds = { mapFileName?.let(::mapBounds) },
                        ),
                    failureContext = { fileName, detail ->
                        setFailureContext(
                            phase = PhoneOfflineBundlePhase.DOWNLOADING_POI,
                            component = PhoneOfflineBundleComponent.POI,
                            fileName = fileName,
                            detail = detail,
                        )
                    },
                    onResponseMetadata = { metadata -> remoteFilesByUrl[metadata.url] = metadata },
                    onProgress = onProgress,
                )
        val poiFileName = poiResult?.fileName
        checkpoint(
            recoveryState.copy(
                phase = PhoneOfflineBundlePhase.DOWNLOADING_ROUTING,
                mapFileName = mapFileName,
                poiFileName = poiFileName,
            ),
        )
        val storedMapFileName = mapFileName ?: existing?.mapFileName.orEmpty()
        val storedPoiFileName = poiFileName ?: existing?.poiFileName.orEmpty()
        val mapBounds = mapFileName?.let(::mapBounds)
        val routingExpected =
            if (selection.includeRouting) {
                val bounds =
                    checkNotNull(
                        mapBounds,
                    ) { applicationContext.getString(R.string.offline_bundle_cannot_read_map_bounds_for_routing) }
                routingFileNamesForBounds(bounds)
            } else {
                existing?.routingFileNames.orEmpty().ifEmpty { recovery?.routingFileNames.orEmpty() }
            }
        val demExpected =
            if (selection.includeDem) {
                val bounds =
                    checkNotNull(
                        mapBounds,
                    ) { applicationContext.getString(R.string.offline_bundle_cannot_read_map_bounds_for_elevation) }
                phoneDemTileIdsForBounds(bounds)
            } else {
                existing?.demTileIds.orEmpty().ifEmpty { recovery?.demTileIds.orEmpty() }
            }
        val demSource =
            if (selection.includeDem) {
                selection.demSource
            } else {
                existing?.demSource ?: recovery?.demSource ?: selection.demSource
            }
        val availableRouting = availablePhoneRoutingFiles(routingExpected, storage.routingDirectory())
        val availableDem = demDownloader.checkTiles(demExpected, demSource, onProgress)
        var unavailableRouting =
            phoneOfflineSkippedUnavailable(
                phoneOfflineKnownUnavailableRoutingFileNames(existing, recovery, routingExpected, availableRouting),
                unavailableTiles.routing(),
                routingExpected,
                availableRouting,
                forces.retryUnavailable,
            )
        var unavailableDem =
            phoneOfflineSkippedUnavailable(
                phoneOfflineKnownUnavailableDemTileIds(existing, recovery, demSource, demExpected, availableDem),
                demDownloader.knownUnavailable(demSource),
                demExpected,
                availableDem,
                forces.retryUnavailable,
            )
        checkpoint(
            recoveryState.copy(
                phase =
                    if (selection.includeRouting) {
                        PhoneOfflineBundlePhase.DOWNLOADING_ROUTING
                    } else {
                        PhoneOfflineBundlePhase.DOWNLOADING_DEM
                    },
                routingFileNames = routingExpected,
                downloadedRoutingFileNames = availableRouting,
                demTileIds = demExpected,
                downloadedDemTileIds = availableDem,
                demSource = demSource,
                unavailableRoutingFileNames = unavailableRouting,
                unavailableDemTileIds = unavailableDem,
            ),
        )

        fun checkpointRoutingFailure(error: Throwable): Nothing {
            checkpoint(
                recoveryState.copy(
                    phase = PhoneOfflineBundlePhase.DOWNLOADING_ROUTING,
                    downloadedRoutingFileNames =
                        availablePhoneRoutingFiles(routingExpected, storage.routingDirectory()),
                    unavailableRoutingFileNames = unavailableRouting,
                    detail = activeFailureContext?.detail.orEmpty().ifBlank { error.message.orEmpty() },
                ),
            )
            throw error
        }
        val downloadedRoutingFileNames =
            if (selection.includeRouting) {
                val bounds =
                    checkNotNull(
                        mapBounds,
                    ) { applicationContext.getString(R.string.offline_bundle_cannot_read_map_bounds_for_routing) }
                setFailureContext(
                    phase = PhoneOfflineBundlePhase.DOWNLOADING_ROUTING,
                    component = PhoneOfflineBundleComponent.ROUTING,
                )
                try {
                    downloadRouting(
                        bounds = bounds,
                        forces = forces,
                        skipUnavailable = if (forces.forceRouting) emptySet() else unavailableRouting.toSet(),
                        onProgress =
                            phoneOfflineRoutingProgress(
                                onProgress,
                                routingExpected,
                                availableRouting + unavailableRouting,
                                forces,
                            ),
                        onTileUnavailable = { tileName, statusCode ->
                            unavailableRouting =
                                (unavailableRouting + tileName).distinct()
                            remoteFilesByUrl["$BROUTER_SEGMENTS_BASE_URL/$tileName"] =
                                phoneOfflineUnavailableRemoteFileMetadata(
                                    url = "$BROUTER_SEGMENTS_BASE_URL/$tileName",
                                    fileName = tileName,
                                    httpStatusCode = statusCode,
                                )
                            checkpoint(
                                recoveryState.copy(
                                    downloadedRoutingFileNames =
                                        availablePhoneRoutingFiles(routingExpected, storage.routingDirectory()),
                                    unavailableRoutingFileNames = unavailableRouting,
                                ),
                            )
                        },
                    ).let { result ->
                        val downloaded = availablePhoneRoutingFiles(routingExpected, storage.routingDirectory())
                        unavailableRouting =
                            (unavailableRouting + result.unavailableTileNames)
                                .filterNot(downloaded::contains)
                                .distinct()
                        check((downloaded + unavailableRouting).containsAll(routingExpected)) {
                            applicationContext.getString(R.string.offline_bundle_routing_bundle_is_incomplete)
                        }
                        checkpoint(
                            recoveryState.copy(
                                phase = PhoneOfflineBundlePhase.DOWNLOADING_DEM,
                                downloadedRoutingFileNames = downloaded,
                                unavailableRoutingFileNames = unavailableRouting,
                            ),
                        )
                        downloaded
                    }
                } catch (error: BRouterTileDownloadException) {
                    setFailureContext(
                        phase = PhoneOfflineBundlePhase.DOWNLOADING_ROUTING,
                        component = PhoneOfflineBundleComponent.ROUTING,
                        fileName = error.tileName,
                        detail = error.userMessage,
                    )
                    checkpointRoutingFailure(error)
                } catch (error: Throwable) {
                    checkpointRoutingFailure(error)
                }
            } else {
                availableRouting
            }
        val routingFileNames = routingExpected
        val downloadedDemTileIds =
            if (selection.includeDem) {
                val bounds =
                    checkNotNull(
                        mapBounds,
                    ) { applicationContext.getString(R.string.offline_bundle_cannot_read_map_bounds_for_elevation) }
                setFailureContext(
                    phase = PhoneOfflineBundlePhase.DOWNLOADING_DEM,
                    component = PhoneOfflineBundleComponent.DEM,
                )
                try {
                    demDownloader
                        .downloadDem(
                            request =
                                PhoneOfflineDemRequest(
                                    tileIds = phoneDemTileIdsForBounds(bounds),
                                    source = demSource,
                                    available = availableDem,
                                    forceTileIds = forces.forceDemTileIds,
                                    skipUnavailable = unavailableDem.toSet(),
                                ),
                            onProgress = onProgress,
                            onTileUnavailable = { tileId, statusCode, availableSoFar ->
                                unavailableDem = (unavailableDem + tileId).distinct()
                                remoteFilesByUrl[demSource.remoteUrl(tileId)] =
                                    phoneOfflineUnavailableRemoteFileMetadata(
                                        url = demSource.remoteUrl(tileId),
                                        fileName = demSource.remoteFileName(tileId),
                                        httpStatusCode = statusCode,
                                    )
                                checkpoint(
                                    recoveryState.copy(
                                        downloadedRoutingFileNames = downloadedRoutingFileNames,
                                        downloadedDemTileIds = availableSoFar,
                                        unavailableRoutingFileNames = unavailableRouting,
                                        unavailableDemTileIds = unavailableDem,
                                    ),
                                )
                            },
                        ).let { result ->
                            val downloaded = demDownloader.availableDemFiles(demExpected, demSource)
                            unavailableDem =
                                (unavailableDem + result.unavailableTileIds)
                                    .map { it.uppercase(Locale.ROOT) }
                                    .filterNot(downloaded::contains)
                                    .distinct()
                            checkpoint(
                                recoveryState.copy(
                                    phase = PhoneOfflineBundlePhase.DOWNLOADING_REFUGES,
                                    downloadedRoutingFileNames = downloadedRoutingFileNames,
                                    downloadedDemTileIds = downloaded,
                                    unavailableRoutingFileNames = unavailableRouting,
                                    unavailableDemTileIds = unavailableDem,
                                ),
                            )
                            downloaded
                        }
                } catch (error: Throwable) {
                    checkpoint(
                        recoveryState.copy(
                            phase = PhoneOfflineBundlePhase.DOWNLOADING_DEM,
                            downloadedRoutingFileNames = downloadedRoutingFileNames,
                            downloadedDemTileIds = demDownloader.availableDemFiles(demExpected, demSource),
                            unavailableRoutingFileNames = unavailableRouting,
                            unavailableDemTileIds = unavailableDem,
                            detail = error.message.orEmpty(),
                        ),
                    )
                    throw error
                }
            } else {
                availableDem
            }
        val existingRefugesInfo =
            resolvePhoneOfflineBundleLocalAsset(
                candidateFileNames = listOf(existing?.refugesInfoFileName, recovery?.refugesInfoFileName),
                findValidAsset = { fileName ->
                    File(phoneMapPoiStorageDirectory(applicationContext), fileName)
                        .takeIf(::isPhoneMapPoiFileValid)
                },
            )
        val refugesInfoFileName =
            if (selection.includeRefugesInfo) {
                val bounds =
                    checkNotNull(mapBounds) {
                        applicationContext.getString(R.string.offline_bundle_cannot_read_map_bounds_for_refuges_info)
                    }
                setFailureContext(
                    phase = PhoneOfflineBundlePhase.DOWNLOADING_REFUGES,
                    component = PhoneOfflineBundleComponent.REFUGES_INFO,
                    fileName = "${area.id}.refuges-info.poi",
                )
                checkpoint(
                    recoveryState.copy(
                        phase = PhoneOfflineBundlePhase.DOWNLOADING_REFUGES,
                        downloadedRoutingFileNames = downloadedRoutingFileNames,
                        downloadedDemTileIds = downloadedDemTileIds,
                    ),
                )
                try {
                    existingRefugesInfo
                        ?.takeUnless { forces.forceRefugesInfo }
                        ?.name
                        ?: refugesImporter
                            .importFromBbox(
                                bboxInput = bounds.asPhoneBbox(),
                                fileNameInput = "${area.id}.refuges-info.poi",
                                forceRefresh = forces.forceRefugesInfo,
                                reportProgress = { percent, detail ->
                                    onProgress(
                                        PhoneOfflineBundleProgress(
                                            phase = PhoneOfflineBundlePhase.DOWNLOADING_REFUGES,
                                            percent = percent.coerceIn(0, 100),
                                            detail = detail,
                                        ),
                                    )
                                },
                            ).fileName
                            .also { fileName ->
                                val file = File(phoneMapPoiStorageDirectory(applicationContext), fileName)
                                if (!isPhoneMapPoiFileValid(file)) {
                                    downloadFailure(PhoneOfflineBundleFailure.INVALID_REFUGES_INFO)
                                }
                                checkpoint(recoveryState.copy(refugesInfoFileName = fileName))
                            }
                } catch (error: Throwable) {
                    checkpoint(recoveryState.copy(detail = error.message.orEmpty()))
                    throw error
                }
            } else {
                existing?.refugesInfoFileName
            }

        val poiRecord =
            phoneOfflineBundlePoiRecord(selection, existing, poiResult, System.currentTimeMillis()) { fileName ->
                File(phoneMapPoiStorageDirectory(applicationContext), fileName).lastModified()
            }
        val bundle =
            PhoneInstalledBundle(
                areaId = area.id,
                areaLabel = area.region,
                mapFileName = storedMapFileName,
                poiFileName = storedPoiFileName,
                refugesInfoFileName = refugesInfoFileName,
                routingFileNames = routingFileNames,
                downloadedRoutingFileNames = downloadedRoutingFileNames,
                demSource = demSource,
                demTileIds = demExpected,
                downloadedDemTileIds = downloadedDemTileIds,
                installedAtMillis = System.currentTimeMillis(),
                remoteFiles = remoteFilesByUrl.values.sortedBy { it.url },
                unavailableRoutingFileNames = unavailableRouting,
                unavailableDemTileIds = unavailableDem,
                poiSource = poiRecord.source,
                poiFetchedAtMillis = poiRecord.fetchedAtMillis,
            )
        val completedBundle = bundle.copy(integrity = phoneOfflineBundleIntegrity(applicationContext, bundle))
        if (!area.id.startsWith(PHONE_LOCAL_MAP_AREA_PREFIX)) bundleStore.upsert(completedBundle)
        poiStage.removeReplacedPoi(existing, completedBundle)
        bundleStore.clearRecovery(area.id)
        return PhoneOfflineBundleOutcome.Success(
            bundle = completedBundle,
            reusedMap = mapResult?.reusedExisting == true,
            reusedPoi = poiResult?.reusedExisting == true,
        )
    }

    private fun saveRecoveryFailure(reason: PhoneOfflineBundleFailure) {
        activeRecovery?.let { recovery ->
            bundleStore.saveRecovery(
                recovery.copy(
                    failure = reason,
                    detail = recovery.detail.ifBlank { activeFailureContext?.detail.orEmpty().ifBlank { reason.name } },
                    failureComponent = activeFailureContext?.component,
                    failureFileName = activeFailureContext?.fileName,
                    updatedAtMillis = System.currentTimeMillis(),
                ),
            )
        }
    }

    private fun setFailureContext(
        phase: PhoneOfflineBundlePhase,
        component: PhoneOfflineBundleComponent,
        fileName: String? = null,
        detail: String = "",
    ) {
        activeFailureContext = PhoneOfflineBundleFailureContext(phase, component, fileName, detail)
    }

    private fun failureContext(error: Throwable): PhoneOfflineBundleFailureContext? =
        activeFailureContext?.copy(
            detail =
                activeFailureContext
                    ?.detail
                    .orEmpty()
                    .ifBlank { error.toPhoneOfflineBundleFailureDetail() },
        )

    private fun bundleDiagnosticContext(): String {
        val selectedStorage = runCatching { storage.location().name }.getOrDefault("UNKNOWN")
        val targetRoot =
            runCatching { storage.activeRoot().absolutePath }
                .getOrDefault("<unavailable>")
        return "stage=${activeRecovery?.phase?.name ?: "UNKNOWN"} " +
            "storage=$selectedStorage target=$targetRoot"
    }

    private fun routingFileNamesForBounds(bounds: BoundingBox): List<String> {
        val bbox = bounds.asPhoneBbox()
        return BRouterTileMath.tileFileNamesForBbox(bbox)
    }

    private fun mapBounds(fileName: String): BoundingBox? {
        val map = mapStore.findValidBundleMap(fileName) ?: return null
        val mapFile = MapFile(map.file)
        return try {
            mapFile.boundingBox()
        } finally {
            runCatching { mapFile.close() }
        }
    }

    private suspend fun downloadRouting(
        bounds: BoundingBox,
        forces: PhoneOfflineBundleRefreshForces,
        skipUnavailable: Set<String>,
        onProgress: (PhoneOfflineBundleProgress) -> Unit,
        onTileUnavailable: (String, Int) -> Unit,
    ): RoutingTileDownloadResult {
        val bbox = bounds.asPhoneBbox()
        val reportProgress = phoneOfflineRoutingProgressReporter(onProgress)
        val reportUnavailable = { tileName: String, statusCode: Int ->
            unavailableTiles.updateRouting(listOf(tileName), emptyList())
            onTileUnavailable(tileName, statusCode)
        }
        if (!forces.forceRouting) {
            // Files with a newer server copy are fetched one at a time; each old file stays until its
            // replacement has been checked.
            phoneRoutingFileBboxes(forces.forceRoutingFileNames).forEach { fileBbox ->
                routingDownloader.downloadForBbox(
                    bboxInput = fileBbox,
                    reportProgress = reportProgress,
                    forceRefresh = true,
                    includeFileUris = false,
                    onTileUnavailable = reportUnavailable,
                )
            }
        }
        val result =
            routingDownloader.downloadForBbox(
                bboxInput = bbox,
                forceRefresh = forces.forceRouting,
                includeFileUris = false,
                knownUnavailableTileNames = skipUnavailable,
                onTileUnavailable = reportUnavailable,
                reportProgress = reportProgress,
            )
        unavailableTiles.updateRouting(emptyList(), result.availableTileNames)
        return result
    }
}

private fun Throwable.toPhoneOfflineBundleFailureDetail(): String =
    when (this) {
        is BRouterTileDownloadException -> userMessage
        else -> ""
    }
