package com.glancemap.glancemapcompanionapp.map.source

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxCustomizationPreferences
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxFolderSource
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapFolderSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapStore
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleStore
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapUserPoiStore
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationFolderSource
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationRepository
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationStore
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneOnlineElevationRepository

internal data class PhoneMapFileServices(
    val offlineMaps: PhoneOfflineMapStore,
    val elevation: PhoneElevationStore,
    val elevationFolder: PhoneElevationFolderSource,
    val routingFolder: PhoneRoutingFolderSource,
    val mapFolder: PhoneOfflineMapFolderSource,
    val gpxFolder: PhoneGpxFolderSource,
    val data: PhoneMapFileDataServices,
)

internal data class PhoneMapFileDataServices(
    val bundles: PhoneOfflineBundleStore,
    val elevationRepository: PhoneElevationRepository,
    val onlineElevationRepository: PhoneOnlineElevationRepository,
    val offlineStorage: PhoneOfflineStorage,
    val userPois: PhoneMapUserPoiStore,
    val gpxSettings: PhoneMapGpxSettingsPreferences,
    val gpxCustomization: PhoneGpxCustomizationPreferences,
)

@Composable
internal fun rememberPhoneMapFileServices(context: Context): PhoneMapFileServices {
    val offlineMaps = remember(context) { PhoneOfflineMapStore(context.applicationContext) }
    val elevation = remember(context) { PhoneElevationStore(context.applicationContext) }
    val elevationFolder = remember(context) { PhoneElevationFolderSource(context.applicationContext) }
    val routingFolder = remember(context) { PhoneRoutingFolderSource(context.applicationContext) }
    val mapFolder =
        remember(context, offlineMaps) {
            PhoneOfflineMapFolderSource(context.applicationContext, offlineMaps)
        }
    val gpxFolder = remember(context) { PhoneGpxFolderSource(context.applicationContext) }
    val bundles = remember(context) { PhoneOfflineBundleStore(context.applicationContext) }
    val elevationRepository =
        remember(context) { PhoneElevationRepository(context.applicationContext, includeFine = true) }
    val onlineElevationRepository = remember(context) { PhoneOnlineElevationRepository(context.applicationContext) }
    val offlineStorage = remember(context) { PhoneOfflineStorage(context.applicationContext) }
    val userPois = remember(context) { PhoneMapUserPoiStore(context.applicationContext) }
    val gpxSettings = remember(context) { PhoneMapGpxSettingsPreferences(context.applicationContext) }
    val gpxCustomization = remember(context) { PhoneGpxCustomizationPreferences(context.applicationContext) }
    val data =
        PhoneMapFileDataServices(
            bundles = bundles,
            elevationRepository = elevationRepository,
            onlineElevationRepository = onlineElevationRepository,
            offlineStorage = offlineStorage,
            userPois = userPois,
            gpxSettings = gpxSettings,
            gpxCustomization = gpxCustomization,
        )
    return PhoneMapFileServices(offlineMaps, elevation, elevationFolder, routingFolder, mapFolder, gpxFolder, data)
}
