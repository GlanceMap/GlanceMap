package com.glancemap.glancemapcompanionapp.hike

/** Opens an adventure as the Mission tab and selects it; one adventure is open at a time. */
internal fun PhoneHikeWorkspaceData.openMission(
    adventureId: String,
    title: String,
): PhoneHikeWorkspaceData = copy(missionAdventureId = adventureId, missionTitle = title, missionSelected = true)

internal fun PhoneHikeWorkspaceData.selectMission(): PhoneHikeWorkspaceData =
    if (missionAdventureId == null) {
        this
    } else {
        copy(missionSelected = true)
    }

/** Closes the Mission tab; the route tab that was selected before it is selected again. */
internal fun PhoneHikeWorkspaceData.closeMission(): PhoneHikeWorkspaceData =
    copy(
        missionAdventureId = null,
        missionTitle = null,
        missionSelected = false,
    )
