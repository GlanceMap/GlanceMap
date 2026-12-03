package com.glancemap.glancemapcompanionapp.map

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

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
    val elevationRepository = remember(context) { PhoneElevationRepository(context.applicationContext) }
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
