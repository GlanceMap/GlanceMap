package com.glancemap.glancemapcompanionapp.hike

/** Opens a trip as the Trip tab and selects it; one trip is open at a time. */
internal fun PhoneHikeWorkspaceData.openTrip(
    tripId: String,
    title: String,
): PhoneHikeWorkspaceData = copy(tripId = tripId, tripTitle = title, tripSelected = true, trailsSelected = false)

internal fun PhoneHikeWorkspaceData.selectTrip(): PhoneHikeWorkspaceData =
    if (tripId == null) {
        this
    } else {
        copy(tripSelected = true, trailsSelected = false)
    }

/** Closes the Trip tab; the route tab that was selected before it is selected again, else Find trails. */
internal fun PhoneHikeWorkspaceData.closeTrip(): PhoneHikeWorkspaceData =
    copy(
        tripId = null,
        tripTitle = null,
        tripSelected = false,
        trailsSelected = trailsSelected || tripSelected && trailsOpen && !previewSelected,
    )
