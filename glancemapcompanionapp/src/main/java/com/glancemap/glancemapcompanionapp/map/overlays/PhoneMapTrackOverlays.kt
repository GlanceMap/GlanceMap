package com.glancemap.glancemapcompanionapp.map.overlays

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.gpxopen.PhoneGpxOpenFile
import com.glancemap.glancemapcompanionapp.gpxopen.phoneGpxOpenOverlays
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeRouteModel
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganization
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxCustomizationState
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.gpx.enabledOverlays
import com.glancemap.glancemapcompanionapp.map.gpx.phoneRecordingOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.withAppearance
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingUiState

internal data class PhoneMapTrackOverlayInputs(
    val items: List<PhoneMapGpxItem>,
    val showTracks: Boolean,
    val showSavedActivities: Boolean,
    val customization: PhoneGpxCustomizationState,
    val settings: PhoneMapGpxSettings,
    val organization: PhoneLibraryOrganization,
    /** Find trails' lines and the Snap to trails preview; shown even while the tracks layer is off. */
    val previewLines: List<PhoneMapGpxOverlay>,
    val recording: PhoneRecordingUiState,
    val hike: PhoneHikeRouteModel?,
    val tripOverlays: List<PhoneMapGpxOverlay>?,
    /** The activity's line in the colours of the weather met on it, drawn over the line itself. */
    val weatherOverlays: List<PhoneMapGpxOverlay> = emptyList(),
    /** GPX files opened with Just look; shown even while the tracks layer is off. */
    val openedFiles: List<PhoneGpxOpenFile> = emptyList(),
)

internal data class PhoneMapTrackOverlays(
    val savedGeometry: List<PhoneMapGpxOverlay>,
    val fitSegments: List<PhoneMapRouteSegment>,
    val overlays: List<PhoneMapGpxOverlay>,
    val hasTemporaryOverlays: Boolean,
)

/** Builds route overlays outside the map screen's JVM method. */
@Suppress("LongMethod") // Keeps the existing branch order unchanged.
@Composable
internal fun rememberPhoneMapTrackOverlays(inputs: PhoneMapTrackOverlayInputs): PhoneMapTrackOverlays {
    val recordingDisplayName = stringResource(R.string.phone_rec_activity_name)
    val savedGeometry =
        remember(inputs.items, inputs.showTracks, inputs.showSavedActivities) {
            inputs.items.enabledOverlays(
                globalVisible = inputs.showTracks,
                showSavedActivities = inputs.showSavedActivities,
            )
        }
    val savedOverlays =
        remember(savedGeometry, inputs.customization, inputs.settings, inputs.organization) {
            savedGeometry.withAppearance(inputs.items, inputs.customization, inputs.settings, inputs.organization)
        }
    val openedOverlays =
        remember(inputs.openedFiles, inputs.settings) { phoneGpxOpenOverlays(inputs.openedFiles, inputs.settings) }
    val temporaryOverlays = remember(inputs.previewLines, openedOverlays) { inputs.previewLines + openedOverlays }
    val fitSegments =
        remember(savedGeometry) {
            savedGeometry.flatMap { it.segments }
        }
    val recordingOverlay =
        remember(
            inputs.recording.pointsRevision,
            inputs.recording.session.isActive,
            recordingDisplayName,
            inputs.settings,
        ) {
            phoneRecordingOverlay(inputs.recording, recordingDisplayName, inputs.settings)
        }
    val hikeGeometry =
        remember(inputs.hike) {
            inputs.hike?.let { model ->
                PhoneMapGpxOverlay("hike/${model.route.id}", model.route.title, model.mapSegments)
            }
        }
    val hikeTrackId =
        inputs.hike
            ?.route
            ?.trackId
            ?.removePrefix("gpx/")
    // Drawn instead of the route's own line, so it has the same look.
    val hikeOverlay =
        remember(hikeGeometry, inputs.items, inputs.customization, inputs.settings, inputs.organization) {
            listOfNotNull(hikeGeometry)
                .withAppearance(inputs.items, inputs.customization, inputs.settings, inputs.organization) {
                    hikeTrackId.orEmpty()
                }.singleOrNull()
        }
    // Trip stages bring their own colours and widths, but direction arrows follow the GPX settings.
    val tripOverlays =
        remember(inputs.tripOverlays, inputs.settings.directionArrowsEnabled) {
            inputs.tripOverlays.orEmpty().withDirectionArrows(inputs.settings.directionArrowsEnabled)
        }
    val overlays =
        remember(
            savedOverlays,
            recordingOverlay,
            hikeOverlay,
            temporaryOverlays,
            inputs.showTracks,
            tripOverlays,
            inputs.weatherOverlays,
        ) {
            if (!inputs.showTracks && temporaryOverlays.isNotEmpty()) {
                temporaryOverlays
            } else {
                // The recording comes last, so it is drawn over the route it follows.
                savedOverlays.filterNot { hikeOverlay != null && it.id == hikeTrackId } +
                    listOfNotNull(hikeOverlay) + temporaryOverlays + tripOverlays +
                    inputs.weatherOverlays.takeIf { hikeOverlay != null }.orEmpty() + listOfNotNull(recordingOverlay)
            }
        }
    return PhoneMapTrackOverlays(savedGeometry, fitSegments, overlays, temporaryOverlays.isNotEmpty())
}

internal fun List<PhoneMapGpxOverlay>.withDirectionArrows(enabled: Boolean): List<PhoneMapGpxOverlay> =
    map { overlay ->
        val settings = overlay.settings
        if (settings == null || settings.directionArrowsEnabled == enabled) {
            overlay
        } else {
            overlay.copy(settings = settings.copy(directionArrowsEnabled = enabled))
        }
    }
