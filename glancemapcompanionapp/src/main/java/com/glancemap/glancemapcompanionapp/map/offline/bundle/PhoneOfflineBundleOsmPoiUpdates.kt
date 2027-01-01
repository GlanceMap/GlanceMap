package com.glancemap.glancemapcompanionapp.map.offline.bundle

import java.io.File
import java.util.concurrent.TimeUnit

/**
 * An OpenStreetMap POI file has no server copy with a date to compare. The bundle update check offers it again
 * once it was built this long ago, and an update the user starts for the bundle always builds it again
 * ([refreshForces]).
 */
internal val PHONE_OSM_POI_REFRESH_AFTER_MILLIS: Long = TimeUnit.DAYS.toMillis(30)

/** Whether a bundle's OpenStreetMap POI file is old enough to offer a refresh; never for OpenAndroMaps. */
internal fun isPhoneOsmPoiRefreshDue(
    bundle: PhoneInstalledBundle,
    nowMillis: Long,
): Boolean {
    val fetchedAt = bundle.poiFetchedAtMillis
    return bundle.poiSource.isOsm &&
        bundle.poiFileName.isNotBlank() &&
        (fetchedAt == null || nowMillis - fetchedAt >= PHONE_OSM_POI_REFRESH_AFTER_MILLIS)
}

/**
 * Adds a due OpenStreetMap POI refresh to a bundle's update check: the POI file is listed as changed and a bundle
 * otherwise up to date shows an update. Repairs and unknown results keep their status.
 */
internal fun PhoneOfflineBundleUpdateCheck.withOsmPoiRefresh(nowMillis: Long): PhoneOfflineBundleUpdateCheck {
    if (!isPhoneOsmPoiRefreshDue(bundle, nowMillis)) return this
    return copy(
        status =
            if (status == PhoneOfflineBundleUpdateStatus.UP_TO_DATE) {
                PhoneOfflineBundleUpdateStatus.UPDATE_AVAILABLE
            } else {
                status
            },
        changedFileNames = (changedFileNames + File(bundle.poiFileName).name).distinct(),
    )
}

/** A bundle can be picked for an update when it has one, or when its POI comes from OpenStreetMap. */
internal fun PhoneOfflineBundleUpdateCheck.canRefresh(): Boolean {
    val upToDate = status == PhoneOfflineBundleUpdateStatus.UP_TO_DATE
    return !upToDate || bundle.poiSource.isOsm
}
