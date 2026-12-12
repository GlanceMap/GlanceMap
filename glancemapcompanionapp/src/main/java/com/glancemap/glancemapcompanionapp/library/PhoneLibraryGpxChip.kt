package com.glancemap.glancemapcompanionapp.library

/** One filter chip of the Routes tab, in the order they are drawn. */
internal sealed interface PhoneLibraryGpxChip {
    /** The shown/total counter: only routes on the map. */
    data object OnMap : PhoneLibraryGpxChip

    data class Kind(
        val kind: PhoneLibraryGpxKind,
    ) : PhoneLibraryGpxChip

    data class Activity(
        val activity: PhoneLibraryActivity,
    ) : PhoneLibraryGpxChip

    /** The count of routes a paired watch holds: only those. */
    data object OnWatch : PhoneLibraryGpxChip

    /** Lists the trips' route folders instead of files; drawn last, and only where trips exist. */
    data object Trips : PhoneLibraryGpxChip
}

internal fun phoneLibraryGpxChips(tripsAvailable: Boolean): List<PhoneLibraryGpxChip> =
    buildList {
        add(PhoneLibraryGpxChip.OnMap)
        PhoneLibraryGpxKind.entries.mapTo(this, PhoneLibraryGpxChip::Kind)
        PhoneLibraryActivity.entries.mapTo(this, PhoneLibraryGpxChip::Activity)
        add(PhoneLibraryGpxChip.OnWatch)
        if (tripsAvailable) add(PhoneLibraryGpxChip.Trips)
    }

internal fun PhoneLibraryBrowseState.isSelected(chip: PhoneLibraryGpxChip): Boolean =
    when (chip) {
        PhoneLibraryGpxChip.OnMap -> onMapOnly && !trips
        is PhoneLibraryGpxChip.Kind -> kind == chip.kind && !trips
        is PhoneLibraryGpxChip.Activity -> activity == chip.activity && !trips
        PhoneLibraryGpxChip.OnWatch -> onWatchOnly && !trips
        PhoneLibraryGpxChip.Trips -> trips
    }

/**
 * Every chip toggles on a tap. The file chips filter files, which the trip list does not show, so
 * tapping one leaves the trip list; from the trip list it turns that filter on. On map stands alone: turning it on
 * clears the other file chips, and turning another on clears it.
 */
internal fun PhoneLibraryBrowseState.toggled(chip: PhoneLibraryGpxChip): PhoneLibraryBrowseState =
    when (chip) {
        PhoneLibraryGpxChip.Trips -> copy(trips = !trips)
        // On map outranks the others: it always lists every route on the map, so it clears them, and they clear it.
        PhoneLibraryGpxChip.OnMap ->
            if (isSelected(chip)) {
                copy(onMapOnly = false, trips = false)
            } else {
                copy(onMapOnly = true, onWatchOnly = false, kind = null, activity = null, trips = false)
            }
        PhoneLibraryGpxChip.OnWatch -> copy(onWatchOnly = !isSelected(chip), onMapOnly = false, trips = false)
        is PhoneLibraryGpxChip.Kind ->
            copy(kind = chip.kind.takeUnless { isSelected(chip) }, onMapOnly = false, trips = false)
        is PhoneLibraryGpxChip.Activity ->
            copy(activity = chip.activity.takeUnless { isSelected(chip) }, onMapOnly = false, trips = false)
    }
