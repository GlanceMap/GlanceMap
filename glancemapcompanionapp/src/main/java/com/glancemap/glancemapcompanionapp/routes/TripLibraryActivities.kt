package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.library.PhoneLibraryActivity
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryEntryOrganization
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganization
import com.glancemap.glancemapcompanionapp.library.libraryActivity
import com.glancemap.glancemapcompanionapp.library.routeActivity
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile

/** The Hike | Bike of new day files, by key: their source route's own. A hike needs no entry. */
internal fun PhoneLibraryOrganization.activitiesOf(
    sources: Map<String, RouteLibraryRoute?>,
): Map<String, PhoneLibraryActivity> =
    sources
        .mapNotNull { (key, route) -> route?.let { key to PhoneLibraryItem.Gpx(it).routeActivity(this) } }
        .toMap()
        .filterValues { it != PhoneActivityProfile.HIKE }
        .mapValues { (_, activity) -> activity.libraryActivity() }

/** Gives the file with key [target] the Hike | Bike chosen for [source], when one was. */
internal fun PhoneLibraryOrganization.withActivityOf(
    source: String,
    target: String,
): PhoneLibraryOrganization {
    val activity = entries[source]?.activity ?: return this
    val entry = entries[target] ?: PhoneLibraryEntryOrganization()
    return copy(entries = entries + (target to entry.copy(activity = activity)))
}
