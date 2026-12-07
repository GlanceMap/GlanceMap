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

    /** Lists the missions' route folders instead of files; drawn last, and only where missions exist. */
    data object Missions : PhoneLibraryGpxChip
}

internal fun phoneLibraryGpxChips(missionsAvailable: Boolean): List<PhoneLibraryGpxChip> =
    buildList {
        add(PhoneLibraryGpxChip.OnMap)
        PhoneLibraryGpxKind.entries.mapTo(this, PhoneLibraryGpxChip::Kind)
        PhoneLibraryActivity.entries.mapTo(this, PhoneLibraryGpxChip::Activity)
        if (missionsAvailable) add(PhoneLibraryGpxChip.Missions)
    }

internal fun PhoneLibraryBrowseState.isSelected(chip: PhoneLibraryGpxChip): Boolean =
    when (chip) {
        PhoneLibraryGpxChip.OnMap -> onMapOnly && !missions
        is PhoneLibraryGpxChip.Kind -> kind == chip.kind && !missions
        is PhoneLibraryGpxChip.Activity -> activity == chip.activity && !missions
        PhoneLibraryGpxChip.Missions -> missions
    }

/**
 * Every chip toggles on a tap. The file chips filter files, which the mission list does not show, so
 * tapping one leaves the mission list; from the mission list it turns that filter on.
 */
internal fun PhoneLibraryBrowseState.toggled(chip: PhoneLibraryGpxChip): PhoneLibraryBrowseState =
    when (chip) {
        PhoneLibraryGpxChip.Missions -> copy(missions = !missions)
        PhoneLibraryGpxChip.OnMap -> copy(onMapOnly = !isSelected(chip), missions = false)
        is PhoneLibraryGpxChip.Kind ->
            copy(kind = chip.kind.takeUnless { isSelected(chip) }, missions = false)
        is PhoneLibraryGpxChip.Activity ->
            copy(activity = chip.activity.takeUnless { isSelected(chip) }, missions = false)
    }
