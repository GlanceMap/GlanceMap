package com.glancemap.glancemapcompanionapp.map.routeanalysis

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeRoute
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeRouteModel
import com.glancemap.glancemapcompanionapp.hike.phoneHikeOnRoutePosition
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.gpx.toTrailPacingConfig
import com.glancemap.glancemapcompanionapp.map.guidance.phoneGuidanceEtaConfig
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailRouteProfile
import com.glancemap.trailcore.profile.buildTrailRouteProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Your position on the analysed track: its leg from the start, and the Activity model's distance for the next fix. */
internal data class PhoneMapRouteAnalysisYou(
    val fromStart: PhoneMapRouteAnalysisLeg,
    val routeDistanceMeters: Double,
)

/**
 * Places your position on the analysed GPX with exactly the Activity screen's on-route rule
 * ([phoneHikeOnRoutePosition]), then measures it with the analysis's own profile so its sections match A and B.
 */
internal class PhoneMapRouteAnalysisLocator private constructor(
    private val model: PhoneHikeRouteModel,
    private val profile: TrailRouteProfile,
) {
    fun locate(
        location: PhoneMapLocation,
        previous: PhoneMapRouteAnalysisYou?,
    ): PhoneMapRouteAnalysisYou? =
        phoneHikeOnRoutePosition(
            model,
            GeoPoint(location.latitude, location.longitude),
            previous?.routeDistanceMeters,
        )?.let { position ->
            PhoneMapRouteAnalysisYou(
                fromStart =
                    phoneMapRouteAnalysisLegFromStart(
                        profile,
                        PhoneMapRouteAnalysisPosition(position.segmentIndex, position.fraction),
                    ),
                routeDistanceMeters = position.distanceMeters,
            )
        }

    companion object {
        /** Null when the track cannot be followed (fewer than two points or no usable pacing). */
        fun create(
            track: PhoneMapGpxTrack,
            analysis: PhoneMapRouteAnalysis,
        ): PhoneMapRouteAnalysisLocator? {
            val points = track.points
            if (points.size < 2) return null
            return try {
                PhoneMapRouteAnalysisLocator(
                    model =
                        PhoneHikeRouteModel(
                            PhoneHikeRoute(
                                id = track.id,
                                trackId = track.id,
                                title = analysis.displayName,
                                points = points,
                                routeOffsetMeters = 0.0,
                                etaConfig =
                                    analysis.run { phoneGuidanceEtaConfig(settings, generalSettings, activity) },
                            ),
                        ),
                    profile =
                        buildTrailRouteProfile(
                            points,
                            analysis.settings.toTrailPacingConfig(points, analysis.activity),
                        ),
                )
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }
}

/**
 * Your position on [analysis]'s track while the card is open, or null when off the track or without a location.
 * It follows the map location the Activity screen also follows, so both update at the same pace.
 */
@Composable
internal fun rememberPhoneMapRouteAnalysisYou(
    analysis: PhoneMapRouteAnalysis,
    gpxItems: List<PhoneMapGpxItem>,
    location: PhoneMapLocation?,
): PhoneMapRouteAnalysisYou? {
    val track = gpxItems.firstOrNull { it.enabled && it.id == analysis.trackId }?.track
    val locator by produceState<PhoneMapRouteAnalysisLocator?>(
        null,
        track,
        analysis.settings,
        analysis.generalSettings,
    ) {
        value = null
        value = track?.let { withContext(Dispatchers.Default) { PhoneMapRouteAnalysisLocator.create(it, analysis) } }
    }
    val you = remember(locator) { mutableStateOf<PhoneMapRouteAnalysisYou?>(null) }
    LaunchedEffect(locator, location) {
        val current = locator
        you.value =
            if (current == null || location == null) {
                null
            } else {
                withContext(Dispatchers.Default) { current.locate(location, you.value) }
            }
    }
    return you.value
}
