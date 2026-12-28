package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.routes.estimateSeconds

/** The pacing of a planned GPX's estimate: its Hike | Bike, whatever the settings' own activity is. */
internal fun PhoneLibraryItem.estimateActivity(organization: PhoneLibraryOrganization): PhoneActivityProfile? {
    if (filter != PhoneLibraryFilter.GPX) return null
    return organization.entry(this).activity?.pacing()
}

/**
 * A saved planned route with its time in its own Hike | Bike and the present speed settings. It comes from the
 * route's saved totals, so no GPX is read; other items are returned as they are.
 */
internal fun PhoneLibraryItem.withSavedRouteEstimate(
    organization: PhoneLibraryOrganization,
    gpxSettings: PhoneMapGpxSettings,
): PhoneLibraryItem {
    val activity = estimateActivity(organization)
    if (this !is PhoneLibraryItem.Gpx || route.isRecording || activity == null) return this
    return copy(activityEstimateSeconds = route.summary.estimateSeconds(gpxSettings, activity))
}
