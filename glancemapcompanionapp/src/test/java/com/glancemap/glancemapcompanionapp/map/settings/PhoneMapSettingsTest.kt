package com.glancemap.glancemapcompanionapp.map.settings

import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapOrientation
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineDemSource
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.render.countryCode
import com.glancemap.glancemapcompanionapp.map.tools.phoneOnlineSourceDragShift
import com.glancemap.glancemapcompanionapp.map.tools.phoneOnlineSourceDragTargetIndex
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapSettingsTest {
    @Test
    fun markerStylesRoundTripThroughStorage() {
        PhoneMapMarkerStyle.entries.forEach { style ->
            assertEquals(style, PhoneMapMarkerStyle.fromStorageValue(style.storageValue))
        }
        // Same stored value as the watch's dot-only style.
        assertEquals("DOT_ONLY", PhoneMapMarkerStyle.DOT_ONLY.storageValue)
        assertEquals(PhoneMapMarkerStyle.DOT, PhoneMapMarkerStyle.fromStorageValue(null))
        assertEquals(PhoneMapMarkerStyle.DOT, PhoneMapMarkerStyle.fromStorageValue("UNKNOWN"))
    }

    @Test
    fun zoomButtonsModesRoundTripThroughStorage() {
        PhoneMapZoomButtonsMode.entries.forEach { mode ->
            assertEquals(mode, PhoneMapZoomButtonsMode.fromStorageValue(mode.storageValue))
        }
        assertEquals("HIDE_MINUS", PhoneMapZoomButtonsMode.HIDE_MINUS.storageValue)
        assertEquals(PhoneMapZoomButtonsMode.BOTH, PhoneMapZoomButtonsMode.fromStorageValue(null))
    }

    @Test
    fun defaultsMirrorWatchMapDisplayAndZoomDefaults() {
        val settings = PhoneMapSettings()

        assertEquals(PhoneMapMarkerAnchor.CENTER, settings.markerAnchor)
        assertFalse(settings.autoRecenterEnabled)
        assertEquals(5, settings.autoRecenterDelaySeconds)
        assertEquals(PhoneMapNorthIndicatorMode.ALWAYS, settings.northIndicatorMode)
        assertEquals(PhoneMapMarkerStyle.DOT, settings.markerStyle)
        assertEquals(PhoneMapZoomButtonsMode.BOTH, settings.zoomButtonsMode)
        assertFalse(settings.gpsAccuracyCircleEnabled)
        assertFalse(settings.liveElevationEnabled)
        assertFalse(settings.liveDistanceEnabled)
        assertFalse(settings.distanceMeasurementEnabled)
        assertFalse(settings.magnifierEnabled)
        assertFalse(settings.hillShadingEnabled)
        assertFalse(settings.tiltedViewEnabled)
        assertTrue(settings.onlineElevationEnabled)
        assertFalse(settings.reliefOverlayEnabled)
        assertFalse(settings.nightModeEnabled)
        assertEquals(PhoneMapNorthReferenceMode.TRUE, settings.northReferenceMode)
        assertEquals(PhoneOfflineDemSource.STANDARD, settings.demSource)
        assertTrue(settings.hiddenOnlineSources.isEmpty())
        assertEquals(PhoneOnlineMapSource.entries, settings.onlineSourceOrder)
    }

    @Test
    fun onlineSourceOrderRepairsMissingEntriesAndMovesVisibleMapsWithoutReorderingUnavailableMaps() {
        val allSources = PhoneOnlineMapSource.entries
        val normalized =
            normalizePhoneOnlineSourceOrder(
                listOf(PhoneOnlineMapSource.CYCLOSM, PhoneOnlineMapSource.CYCLOSM),
            )
        assertEquals(
            listOf(PhoneOnlineMapSource.CYCLOSM) + allSources.filterNot { it == PhoneOnlineMapSource.CYCLOSM },
            normalized,
        )

        val visible =
            listOf(PhoneOnlineMapSource.OPEN_TOPO, PhoneOnlineMapSource.CYCLOSM, PhoneOnlineMapSource.OPEN_STREET_MAP)
        val reordered =
            reorderPhoneOnlineSourceOrder(
                allSources,
                visible,
                PhoneOnlineMapSource.OPEN_TOPO,
                targetIndex = 1,
            )

        assertEquals(
            listOf(PhoneOnlineMapSource.OPEN_STREET_MAP, PhoneOnlineMapSource.OPEN_TOPO, PhoneOnlineMapSource.CYCLOSM),
            reordered.filter { it in visible },
        )
        assertEquals(allSources.filterNot { it in visible }, reordered.filterNot { it in visible })
    }

    @Test
    fun anUntouchedLegacyOrderMovesToTheGroupedDefaultAndACustomOrderIsKept() {
        val legacy = LEGACY_DEFAULT_ONLINE_SOURCE_ORDER.joinToString(",")
        assertEquals(PhoneOnlineMapSource.entries, normalizePhoneOnlineSourceOrder(parsePhoneOnlineSourceOrder(legacy)))

        val custom = listOf("CYCLOSM") + LEGACY_DEFAULT_ONLINE_SOURCE_ORDER.filterNot { it == "CYCLOSM" }
        val restored = normalizePhoneOnlineSourceOrder(parsePhoneOnlineSourceOrder(custom.joinToString(",")))
        assertEquals(custom, restored.map { it.name }.filter { it in custom })
        assertEquals(PhoneOnlineMapSource.entries.toSet(), restored.toSet())

        assertTrue(parsePhoneOnlineSourceOrder(null).isEmpty())
        assertEquals(listOf(PhoneOnlineMapSource.CYCLOSM), parsePhoneOnlineSourceOrder("CYCLOSM,REMOVED_MAP"))
    }

    @Test
    fun anUntouchedGroupedOrderBecomesAlphabeticalWithOrWithoutTheWinterMap() {
        val grouped = LEGACY_GROUPED_ONLINE_SOURCE_ORDER
        val winter = PhoneOnlineMapSource.SWISS_TOPO_WINTER.name
        val inPlace = grouped.flatMap { if (it == "SWISS_TOPO") listOf(it, winter) else listOf(it) }
        listOf(grouped, grouped + winter, inPlace).forEach { saved ->
            assertTrue(parsePhoneOnlineSourceOrder(saved.joinToString(",")).isEmpty())
        }

        val moved = grouped.reversed()
        assertEquals(moved, parsePhoneOnlineSourceOrder(moved.joinToString(",")).map { it.name })
    }

    @Test
    fun aNewInstallShowsTheWorldwideMapsExceptTheSeaMap() {
        val shown = PhoneOnlineMapSource.entries - parsePhoneHiddenOnlineSources(null, null, false, false)

        assertEquals(
            setOf(
                PhoneOnlineMapSource.CYCLOSM,
                PhoneOnlineMapSource.ESRI_WORLD_IMAGERY,
                PhoneOnlineMapSource.OPEN_FREE_MAP,
                PhoneOnlineMapSource.OPEN_STREET_MAP,
                PhoneOnlineMapSource.OPEN_TOPO,
                PhoneOnlineMapSource.SATELLITE,
                PhoneOnlineMapSource.TRACESTRACK_TOPO,
                PhoneOnlineMapSource.BKG_TOPPLUS_OPEN,
            ),
            shown.toSet(),
        )
    }

    @Test
    fun nationalMapsAddedSwitchedOnAreHiddenOnceAndOtherChoicesAreKept() {
        // CyclOSM was hidden by the user, and Plan IGN was turned on (it is not in the saved set).
        val preferences = InMemorySharedPreferences()
        preferences.edit().putStringSet("hidden_online_sources", setOf("CYCLOSM", "REMOVED_MAP")).apply()

        val updated = PhoneMapSettingsPreferences(preferences).load()
        val turnedOff = NATIONAL_SOURCES_ADDED_SWITCHED_ON + PhoneOnlineMapSource.OPEN_WATERS_SEAMAP
        assertEquals(turnedOff + newMaps + PhoneOnlineMapSource.CYCLOSM, updated.hiddenOnlineSources)

        val shown = updated.hiddenOnlineSources - PhoneOnlineMapSource.BASEMAP_AT
        PhoneMapSettingsPreferences(preferences).save(updated.copy(hiddenOnlineSources = shown))
        repeat(2) { assertEquals(shown, PhoneMapSettingsPreferences(preferences).load().hiddenOnlineSources) }
    }

    @Test
    fun theSeaMapIsHiddenOnceAlsoWhereTheNationalMapsAlreadyWere() {
        val seaMap = PhoneOnlineMapSource.OPEN_WATERS_SEAMAP
        val preferences = InMemorySharedPreferences()
        preferences
            .edit()
            .putStringSet("hidden_online_sources", setOf("CYCLOSM"))
            .putBoolean("national_maps_off_applied", true)
            .apply()

        val updated = PhoneMapSettingsPreferences(preferences).load()
        assertEquals(newMaps + PhoneOnlineMapSource.CYCLOSM + seaMap, updated.hiddenOnlineSources)

        // Turned on again by the user, it stays on.
        PhoneMapSettingsPreferences(preferences).save(updated.copy(hiddenOnlineSources = emptySet()))
        assertTrue(PhoneMapSettingsPreferences(preferences).load().hiddenOnlineSources.isEmpty())
    }

    @Test
    fun anUntouchedAlphabeticalOrderGetsTheOldWorldwideOrderBack() {
        val saved = LEGACY_ALPHABETICAL_ONLINE_SOURCE_ORDER
        assertEquals((PhoneOnlineMapSource.entries - newMaps).map { it.name }.toSet(), saved.toSet())
        assertTrue(parsePhoneOnlineSourceOrder(saved.joinToString(",")).isEmpty())
        assertEquals(
            LEGACY_DEFAULT_ONLINE_SOURCE_ORDER.filter { it in worldwideNames },
            PhoneOnlineMapSource.entries.map { it.name }.filter { it in worldwideNames },
        )
    }

    @Test
    fun newNationalMapsJoinTheirCountryAndStayOffOnAnExistingInstall() {
        val before = PhoneOnlineMapSource.entries - newMaps
        val french = listOf(PhoneOnlineMapSource.PLAN_IGN_V2, PhoneOnlineMapSource.IGN_ORTHOPHOTO)
        val hidden = setOf(PhoneOnlineMapSource.SWISS_TOPO, PhoneOnlineMapSource.CYCLOSM)

        fun updated(order: List<PhoneOnlineMapSource>): PhoneMapSettings {
            val preferences = InMemorySharedPreferences()
            preferences
                .edit()
                .putStringSet("hidden_online_sources", hidden.map { it.name }.toSet())
                .putString("online_source_order", order.joinToString(",") { it.name })
                .putBoolean("national_maps_off_applied", true)
                .putBoolean("sea_map_off_applied", true)
                .apply()
            val loaded = PhoneMapSettingsPreferences(preferences).load()
            assertEquals(hidden + newMaps, loaded.hiddenOnlineSources)

            // Turned on by the user, they stay on.
            PhoneMapSettingsPreferences(preferences).save(loaded.copy(hiddenOnlineSources = hidden))
            assertEquals(hidden, PhoneMapSettingsPreferences(preferences).load().hiddenOnlineSources)
            return loaded
        }

        assertEquals(PhoneOnlineMapSource.entries, updated(before).onlineSourceOrder)
        val frenchFirst = french + PhoneOnlineMapSource.IGN_TOPO_1950
        assertEquals(
            frenchFirst + (PhoneOnlineMapSource.entries - frenchFirst.toSet()),
            updated(french + (before - french.toSet())).onlineSourceOrder,
        )
    }

    /** National maps added after the last change of the default order. */
    private val newMaps =
        setOf(
            PhoneOnlineMapSource.IGN_TOPO_1950,
            PhoneOnlineMapSource.NSW_TOPO,
            PhoneOnlineMapSource.PIEDMONT_TOPO,
            PhoneOnlineMapSource.SOUTH_TYROL_TOPO,
            PhoneOnlineMapSource.SWISS_TOPO_10K,
        )

    private val worldwideNames = PhoneOnlineMapSource.entries.filter { it.countryCode == null }.map { it.name }

    @Test
    fun distanceMeasurementIsOptInFromMapSettings() {
        assertFalse(PhoneMapSettings().distanceMeasurementEnabled)
        assertTrue(PhoneMapSettings().copy(distanceMeasurementEnabled = true).distanceMeasurementEnabled)
    }

    @Test
    fun normalizationClampsTheRecenterDelay() {
        val normalized = PhoneMapSettings(autoRecenterDelaySeconds = 100).normalized()

        assertEquals(MAX_PHONE_MAP_AUTO_RECENTER_DELAY_SECONDS, normalized.autoRecenterDelaySeconds)
    }

    @Test
    fun terrain3dOptionsUseDefaultsAndReliefStrengthIsClamped() {
        val settings = PhoneMapSettings()
        assertFalse(settings.terrain3dHikingThemeEnabled)
        assertEquals(50, settings.terrain3dReliefStrengthPercent)
        assertFalse(
            "Elevation colours were removed from the 3D settings",
            PhoneMapSettings::class.java.declaredFields.any { it.name.contains("ElevationColors", ignoreCase = true) },
        )
        val tooStrong = PhoneMapSettings(terrain3dReliefStrengthPercent = 150).normalized()
        val negative = PhoneMapSettings(terrain3dReliefStrengthPercent = -5).normalized()
        assertEquals(100, tooStrong.terrain3dReliefStrengthPercent)
        assertEquals(0, negative.terrain3dReliefStrengthPercent)
    }

    @Test
    fun reliefStrengthDefaultsToHalfUntilChosenAndKeepsAChosenValue() {
        // Never saved: the new default.
        assertEquals(50, phoneTerrain3dReliefPercent(stored = null, legacy = null))
        // Saved under the current key, including off.
        assertEquals(0, phoneTerrain3dReliefPercent(stored = 0, legacy = null))
        assertEquals(80, phoneTerrain3dReliefPercent(stored = 80, legacy = 30))
        assertEquals(0, phoneTerrain3dReliefPercent(stored = 0, legacy = 70))
        // The first key always held 0 until the slider moved, so only a raised value is kept.
        assertEquals(30, phoneTerrain3dReliefPercent(stored = null, legacy = 30))
        assertEquals(50, phoneTerrain3dReliefPercent(stored = null, legacy = 0))
    }

    @Test
    fun northIndicatorModesOnlyShowInTheirConfiguredOrientation() {
        val northUp = PhoneMapMode(orientation = PhoneMapOrientation.NORTH_UP)
        val headingUp = PhoneMapMode(orientation = PhoneMapOrientation.HEADING_UP)

        assertEquals(true, PhoneMapNorthIndicatorMode.ALWAYS.isVisibleFor(northUp, false))
        assertEquals(true, PhoneMapNorthIndicatorMode.ALWAYS.isVisibleFor(headingUp, true))
        assertEquals(true, PhoneMapNorthIndicatorMode.NORTH_UP_ONLY.isVisibleFor(northUp, true))
        assertEquals(false, PhoneMapNorthIndicatorMode.NORTH_UP_ONLY.isVisibleFor(headingUp, true))
        assertEquals(true, PhoneMapNorthIndicatorMode.COMPASS_ONLY.isVisibleFor(headingUp, true))
        assertEquals(false, PhoneMapNorthIndicatorMode.COMPASS_ONLY.isVisibleFor(northUp, true))
        assertEquals(false, PhoneMapNorthIndicatorMode.COMPASS_ONLY.isVisibleFor(headingUp, false))
        assertEquals(false, PhoneMapNorthIndicatorMode.NEVER.isVisibleFor(northUp, true))
    }

    @Test
    fun draggedSourceTargetsTheSlotItPassesHalfwayAndStaysInTheList() {
        assertEquals(2, phoneOnlineSourceDragTargetIndex(2, dragOffsetPx = 49f, rowPitchPx = 100, count = 5))
        assertEquals(3, phoneOnlineSourceDragTargetIndex(2, dragOffsetPx = 51f, rowPitchPx = 100, count = 5))
        assertEquals(0, phoneOnlineSourceDragTargetIndex(2, dragOffsetPx = -260f, rowPitchPx = 100, count = 5))
        assertEquals(4, phoneOnlineSourceDragTargetIndex(2, dragOffsetPx = 900f, rowPitchPx = 100, count = 5))
        assertEquals(-1, phoneOnlineSourceDragTargetIndex(-1, dragOffsetPx = 300f, rowPitchPx = 100, count = 5))
    }

    @Test
    fun rowsBetweenTheDraggedRowAndItsTargetSlideTowardTheOldSlot() {
        // Dragging row 1 down to slot 3: rows 2 and 3 move up, the others stay.
        assertEquals(listOf(0, 0, -1, -1, 0), (0..4).map { phoneOnlineSourceDragShift(it, 1, 3) })
        // Dragging row 3 up to slot 1: rows 1 and 2 move down.
        assertEquals(listOf(0, 1, 1, 0, 0), (0..4).map { phoneOnlineSourceDragShift(it, 3, 1) })
        assertEquals(listOf(0, 0, 0), (0..2).map { phoneOnlineSourceDragShift(it, -1, -1) })
    }
}
