package com.glancemap.glancemapcompanionapp.map.source

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxFolderScanResult
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationFolderSyncResult

internal data class PhoneMapFolderState(
    val mapSelected: MutableState<Boolean>,
    val gpxSelected: MutableState<Boolean>,
    val gpxScan: MutableState<PhoneGpxFolderScanResult>,
    val gpxScanLoaded: MutableState<Boolean>,
    val elevationSelected: MutableState<Boolean>,
    val elevationSync: MutableState<PhoneElevationFolderSyncResult>,
    val routingSelected: MutableState<Boolean>,
    val routingSync: MutableState<PhoneRoutingFolderSyncResult>,
    val routingVersion: MutableState<Long>,
)

@Composable
internal fun rememberPhoneMapFolderState(services: PhoneMapFileServices): PhoneMapFolderState {
    val mapSelected = remember(services.mapFolder) { mutableStateOf(services.mapFolder.hasSelectedFolder()) }
    val gpxSelected = remember(services.gpxFolder) { mutableStateOf(services.gpxFolder.hasSelectedFolder()) }
    val gpxScan = remember { mutableStateOf(PhoneGpxFolderScanResult()) }
    val gpxScanLoaded = remember { mutableStateOf(false) }
    val elevationSelected =
        remember(services.elevationFolder) { mutableStateOf(services.elevationFolder.hasSelectedFolder()) }
    val elevationSync = remember { mutableStateOf(PhoneElevationFolderSyncResult()) }
    val routingSelected =
        remember(services.routingFolder) { mutableStateOf(services.routingFolder.hasSelectedFolder()) }
    val routingSync = remember { mutableStateOf(PhoneRoutingFolderSyncResult()) }
    val routingVersion = remember { mutableStateOf(0L) }
    return PhoneMapFolderState(
        mapSelected,
        gpxSelected,
        gpxScan,
        gpxScanLoaded,
        elevationSelected,
        elevationSync,
        routingSelected,
        routingSync,
        routingVersion,
    )
}
