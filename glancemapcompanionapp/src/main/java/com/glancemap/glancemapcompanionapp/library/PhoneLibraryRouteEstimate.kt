package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.routes.estimateSeconds

/** The Hike | Bike a GPX is timed and followed with: the one chosen in the Library, else its own, else Hike. */
internal fun PhoneLibraryItem.routeActivity(organization: PhoneLibraryOrganization): PhoneActivityProfile {
    if (this is PhoneLibraryItem.FolderGpx) return item.routeActivity(organization)
    val chosen = organization.entries[organizationKey()]?.activity
    return (chosen ?: defaultActivity()).pacing()
}

/** The same for a GPX on the map, which the Library may list as a saved route or as a file of the GPX folder. */
internal fun PhoneMapGpxItem.routeActivity(organization: PhoneLibraryOrganization): PhoneActivityProfile {
    val chosen = organization.entries[libraryKey]?.activity ?: sortFacts?.defaultActivity
    return chosen?.pacing() ?: PhoneActivityProfile.HIKE
}

/** The pacing of a planned GPX's estimate; null for what is not a GPX. */
internal fun PhoneLibraryItem.estimateActivity(organization: PhoneLibraryOrganization): PhoneActivityProfile? {
    if (filter != PhoneLibraryFilter.GPX) return null
    return routeActivity(organization)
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
