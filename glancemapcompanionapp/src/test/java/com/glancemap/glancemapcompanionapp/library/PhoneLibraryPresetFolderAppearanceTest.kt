package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_GPX_BLUE_ARGB
import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_GPX_COLOR_PALETTE_ARGB
import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_GPX_ORANGE_ARGB
import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_GPX_RED_ARGB
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxAppearanceEditState
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxAppearanceOverride
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxCustomizationState
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.gpx.enabledOverlays
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneLibraryPresetFolderAppearanceTest {
    private val general = PhoneMapGpxSettings(trackColorArgb = PHONE_GPX_COLOR_PALETTE_ARGB.first(), trackWidth = 5f)
    private val organization = PhoneLibraryOrganization()
    private val recording = PhoneLibraryRouteSortFacts(isRecording = true)
    private val ride = PhoneLibraryRouteSortFacts(isRecording = true, activityProfile = "BIKE")
    private val drawn = PhoneLibraryRouteSortFacts(isRecording = false, createdInApp = true)

    @Test
    fun eachPresetFolderHasItsOwnPaletteColourByDefault() {
        val colours = PhoneLibraryPresetFolder.entries.map(PhoneLibraryPresetFolder::defaultTrackColorArgb)

        // In folder order: My creation, Hike, Bike.
        assertEquals(listOf(PHONE_GPX_RED_ARGB, PHONE_GPX_ORANGE_ARGB, PHONE_GPX_BLUE_ARGB), colours)
        assertEquals(colours.size, colours.toSet().size)
        assertTrue(colours.all { it in PHONE_GPX_COLOR_PALETTE_ARGB && it != general.trackColorArgb })
    }

    @Test
    fun anUnmovedRouteTakesItsPresetFoldersDefaultColour() {
        val styles = PhoneGpxCustomizationState()

        assertEquals(PHONE_GPX_ORANGE_ARGB, styles.colourOf("gpx/walk", recording))
        assertEquals(PHONE_GPX_BLUE_ARGB, styles.colourOf("gpx/ride", ride))
        assertEquals(PHONE_GPX_RED_ARGB, styles.colourOf("gpx/drawn", drawn))
        // An import stays at the root, and a track without facts keeps its saved placement only.
        assertEquals(general.trackColorArgb, styles.colourOf("gpx/imported", PhoneLibraryRouteSortFacts(false)))
        assertEquals(general.trackColorArgb, styles.colourOf("gpx/walk", null))
    }

    @Test
    fun theUsersFolderAppearanceReplacesTheDefaultAndSurvivesSaving() {
        val hike = PhoneLibraryPresetFolder.ACTIVITY_HIKE.id
        val custom = PhoneGpxAppearanceOverride(trackColorArgb = PHONE_GPX_RED_ARGB, trackWidth = 9f)
        val gson = Gson()
        val saved =
            gson.fromJson(
                gson.toJson(PhoneGpxCustomizationState(folderStyles = mapOf(hike to custom))),
                PhoneGpxCustomizationState::class.java,
            )

        assertEquals(custom, saved.folderStyle(hike))
        assertEquals(PHONE_GPX_RED_ARGB, saved.colourOf("gpx/walk", recording))
        assertEquals(9f, saved.settingsForFile("gpx/walk", general, organization, recording).trackWidth)
        // A saved style without a colour, as Apply to all leaves it, shows the general one.
        val inherited = PhoneGpxCustomizationState(folderStyles = mapOf(hike to PhoneGpxAppearanceOverride()))
        assertEquals(general.trackColorArgb, inherited.colourOf("gpx/walk", recording))
        // Other presets keep their defaults.
        assertEquals(PHONE_GPX_BLUE_ARGB, saved.colourOf("gpx/ride", ride))
    }

    @Test
    fun resetColorBringsAPresetFoldersOwnColourBack() {
        PhoneLibraryPresetFolder.entries.forEach { preset ->
            val state = editState(preset.id, isFolder = true)
            val recoloured = PhoneGpxAppearanceOverride(trackColorArgb = general.trackColorArgb, trackWidth = 9f)
            val reset = state.withDefaultColor(recoloured)

            assertEquals(recoloured.copy(trackColorArgb = preset.defaultTrackColorArgb), reset)
            // After Apply to all the folder has no colour of its own; its default can still come back.
            assertEquals(preset.defaultAppearance, state.withDefaultColor(PhoneGpxAppearanceOverride()))
            // Nothing to reset on an untouched folder, so no button.
            assertNull(state.withDefaultColor(preset.defaultAppearance))
        }
    }

    @Test
    fun resetColorOnARouteOrUserFolderFollowsTheFolderAbove() {
        listOf(editState("gpx/walk", isFolder = false), editState("mine", isFolder = true)).forEach { state ->
            val reset = state.withDefaultColor(PhoneGpxAppearanceOverride(trackColorArgb = PHONE_GPX_RED_ARGB))

            assertEquals(PhoneGpxAppearanceOverride(), reset)
            assertNull(state.withDefaultColor(PhoneGpxAppearanceOverride(trackWidth = 9f)))
        }
    }

    @Test
    fun aMovedRouteFollowsItsChosenFolderNotItsPreset() {
        val walk = "gpx/walk"
        val atRoot = organization.copy(entries = mapOf(walk to PhoneLibraryEntryOrganization(folderChosen = true)))
        val inBike =
            organization.copy(
                entries = mapOf(walk to PhoneLibraryEntryOrganization(PhoneLibraryPresetFolder.ACTIVITY_BIKE.id)),
            )
        val styles = PhoneGpxCustomizationState()

        assertNull(atRoot.folderIdForFile(walk, recording))
        assertEquals(general.trackColorArgb, styles.settingsForFile(walk, general, atRoot, recording).trackColorArgb)
        assertEquals(PHONE_GPX_BLUE_ARGB, styles.settingsForFile(walk, general, inBike, recording).trackColorArgb)
    }

    @Test
    fun applyingAGeneralColourToAllAlsoReachesThePresetFolders() {
        val newGeneral = general.copy(trackColorArgb = PHONE_GPX_BLUE_ARGB)
        val updated = PhoneGpxCustomizationState().applyGeneralToAll(general, newGeneral)

        assertEquals(
            PHONE_GPX_BLUE_ARGB,
            updated.settingsForFile("gpx/drawn", newGeneral, organization, drawn).trackColorArgb,
        )
        // A width-only change leaves the preset colours in place.
        val widened = PhoneGpxCustomizationState().applyGeneralToAll(general, general.copy(trackWidth = 9f))
        assertEquals(PHONE_GPX_RED_ARGB, widened.folderStyle(PhoneLibraryPresetFolder.MY_CREATION.id)?.trackColorArgb)
    }

    @Test
    fun mapTracksCarryTheirSortFactsIntoTheirAppearance() {
        val item =
            PhoneMapGpxItem(
                "ride",
                "ride",
                PhoneMapGpxTrack("ride", listOf(TrailPoint(GeoPoint(46.0, 7.0)), TrailPoint(GeoPoint(46.01, 7.01)))),
                enabled = true,
                isRecording = true,
                sortFacts = ride,
            )
        val overlay =
            listOf(item)
                .enabledOverlays(
                    true,
                    customization = PhoneGpxCustomizationState(),
                    generalSettings = general,
                    organization = organization,
                ).single()

        assertEquals(PHONE_GPX_BLUE_ARGB, overlay.settings?.trackColorArgb)
    }

    private fun editState(
        key: String,
        isFolder: Boolean,
    ): PhoneGpxAppearanceEditState {
        val target = PhoneLibraryGpxAppearanceTarget(key, key, isFolder, parentId = null)
        return PhoneGpxAppearanceEditState(
            general,
            PhoneGpxAppearanceOverride(),
            defaultColorArgb = target.defaultColorArgb,
        )
    }

    private fun PhoneGpxCustomizationState.colourOf(
        key: String,
        facts: PhoneLibraryRouteSortFacts?,
    ): Int = settingsForFile(key, general, organization, facts).trackColorArgb
}
