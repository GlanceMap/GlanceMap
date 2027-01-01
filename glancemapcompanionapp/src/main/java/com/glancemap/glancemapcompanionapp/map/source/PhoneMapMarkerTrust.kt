package com.glancemap.glancemapcompanionapp.map.source

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import com.glancemap.glancemapcompanionapp.map.compass.PHONE_COMPASS_TRUST_FRESHNESS_MAX_AGE_MILLIS
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassState
import com.glancemap.glancemapcompanionapp.map.compass.isPhoneCompassTrustworthyForCone
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.location.isPhoneMapLocationFreshForMarker
import com.glancemap.glancemapcompanionapp.map.location.phoneMapMarkerFreshnessMaxAgeMillis
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** Whether the marker may show its position as current, and the compass its cone. */
internal data class PhoneMapMarkerTrust(
    val locationFresh: Boolean,
    val compassTrustworthy: Boolean,
)

internal fun phoneMapMarkerTrust(
    location: PhoneMapLocation?,
    expectedGpsIntervalMillis: Long,
    compass: PhoneCompassState,
    nowElapsedRealtimeMillis: Long,
): PhoneMapMarkerTrust =
    PhoneMapMarkerTrust(
        locationFresh = isPhoneMapLocationFreshForMarker(location, nowElapsedRealtimeMillis, expectedGpsIntervalMillis),
        compassTrustworthy = isPhoneCompassTrustworthyForCone(compass, nowElapsedRealtimeMillis),
    )

/** When the fix or the heading next gets too old to trust, or null when neither will. */
internal fun nextPhoneMapMarkerTrustChangeMillis(
    location: PhoneMapLocation?,
    expectedGpsIntervalMillis: Long,
    compass: PhoneCompassState,
    nowElapsedRealtimeMillis: Long,
): Long? =
    listOfNotNull(
        location
            ?.fixElapsedRealtimeMillis
            ?.takeIf { it > 0L }
            ?.plus(phoneMapMarkerFreshnessMaxAgeMillis(expectedGpsIntervalMillis) + 1L),
        compass.sampleElapsedRealtimeMillis
            ?.takeIf { it > 0L }
            ?.plus(PHONE_COMPASS_TRUST_FRESHNESS_MAX_AGE_MILLIS + 1L),
    ).filter { it > nowElapsedRealtimeMillis }.minOrNull()

/** Checks the trust again for every fix, for every compass sample and when one gets old; composes only on a change. */
@Composable
internal fun rememberPhoneMapMarkerTrust(
    mapActive: Boolean,
    location: PhoneMapLocation?,
    expectedGpsIntervalMillis: Long,
    compass: State<PhoneCompassState>,
): PhoneMapMarkerTrust {
    fun trustNow(state: PhoneCompassState): PhoneMapMarkerTrust {
        val now = SystemClock.elapsedRealtime()
        return phoneMapMarkerTrust(location, expectedGpsIntervalMillis, state, now)
    }

    var trust by remember(mapActive, location, expectedGpsIntervalMillis, compass) {
        mutableStateOf(trustNow(Snapshot.withoutReadObservation { compass.value }))
    }
    LaunchedEffect(mapActive, location, expectedGpsIntervalMillis, compass) {
        if (!mapActive) return@LaunchedEffect
        snapshotFlow { compass.value }.collectLatest { state ->
            while (true) {
                trust = trustNow(state)
                val now = SystemClock.elapsedRealtime()
                val next =
                    nextPhoneMapMarkerTrustChangeMillis(location, expectedGpsIntervalMillis, state, now)
                        ?: return@collectLatest
                delay(next - now)
            }
        }
    }
    return trust
}
