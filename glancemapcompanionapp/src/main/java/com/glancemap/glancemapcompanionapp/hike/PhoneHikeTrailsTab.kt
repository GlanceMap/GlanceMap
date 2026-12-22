package com.glancemap.glancemapcompanionapp.hike

import kotlinx.coroutines.flow.first

/** Opens Find trails as its tab, or selects it when it is open. */
internal fun PhoneHikeWorkspaceData.openTrails(): PhoneHikeWorkspaceData =
    copy(
        trailsOpen = true,
        trailsSelected = true,
        tripSelected = false,
    )

/** Closes the Find trails tab; the route tab that was selected before it is selected again, else the trip. */
internal fun PhoneHikeWorkspaceData.closeTrails(): PhoneHikeWorkspaceData =
    copy(
        trailsOpen = false,
        trailsSelected = false,
        tripSelected = tripSelected || trailsSelected && tripId != null && !previewSelected,
    )

internal fun PhoneHikeViewModel.openTrails() = changeSpecialTab(PhoneHikeWorkspaceData::openTrails)

internal fun PhoneHikeViewModel.closeTrails() = changeSpecialTab(PhoneHikeWorkspaceData::closeTrails)

/** For the left menu, which can be used before the saved tabs are read. */
internal suspend fun PhoneHikeViewModel.openTrailsWhenReady() {
    state.first { it.ready }
    openTrails()
}
