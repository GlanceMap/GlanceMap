package com.glancemap.glancemapcompanionapp.map.settings

import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class PhoneMapSourcePreferencesTest {
    @Test
    fun everyModeSurvivesASaveAndLoad() {
        PhoneMapSourcePreferenceMode.entries.forEach { mode ->
            val preference = PhoneMapSourcePreference(mode, "alps.map", PhoneOnlineMapSource.CYCLOSM)

            assertEquals(preference, phoneMapSourcePreferenceFrom(preference.toStoredValues()))
        }
    }

    @Test
    fun valuesSavedBeforeNoMapAreReadFromTheOfflineFlag() {
        val offline = phoneMapSourcePreferenceFrom(stored(mode = null, legacyOffline = true))
        val online = phoneMapSourcePreferenceFrom(stored(mode = null, legacyOffline = false))

        assertEquals(PhoneMapSourcePreferenceMode.OFFLINE, offline.mode)
        assertEquals("alps.map", offline.offlineMapName)
        assertEquals(PhoneOnlineMapSource.CYCLOSM, offline.onlineSource)
        assertEquals(PhoneMapSourcePreferenceMode.ONLINE, online.mode)
    }

    @Test
    fun anUnknownModeFallsBackToTheOfflineFlag() {
        assertEquals(
            PhoneMapSourcePreferenceMode.OFFLINE,
            phoneMapSourcePreferenceFrom(stored(mode = "FUTURE_MODE", legacyOffline = true)).mode,
        )
    }

    @Test
    fun theOfflineFlagStaysTrueOnlyForAnOfflineMapSoAnOlderVersionShowsOnlineForNoMap() {
        val noMap = PhoneMapSourcePreference(PhoneMapSourcePreferenceMode.NO_MAP, "alps.map").toStoredValues()

        assertEquals("NO_MAP", noMap.mode)
        assertFalse(noMap.legacyOffline)
        assertEquals("alps.map", noMap.offlineMapName)
        assertEquals(
            true,
            PhoneMapSourcePreference(PhoneMapSourcePreferenceMode.OFFLINE).toStoredValues().legacyOffline,
        )
    }

    @Test
    fun noMapStartsOnNoMapAndTheOtherModesStartOnline() {
        val startup =
            PhoneMapSourcePreferenceMode.entries.associateWith { PhoneMapSourcePreference(it).startupSource() }

        assertEquals(PhoneMapSource.NoMap, startup[PhoneMapSourcePreferenceMode.NO_MAP])
        assertEquals(PhoneMapSource.Online, startup[PhoneMapSourcePreferenceMode.ONLINE])
        assertEquals(PhoneMapSource.Online, startup[PhoneMapSourcePreferenceMode.OFFLINE])
    }

    @Test
    fun noMapAtStartupNeitherSelectsNorReportsAMissingMap() {
        val map = PhoneOfflineMap(File("alps.map"), contentRevision = "r")
        val selection =
            resolvePhoneMapOfflineStartupSelection(
                PhoneMapSourcePreference(PhoneMapSourcePreferenceMode.NO_MAP, map.displayName),
                PhoneMapSource.NoMap,
                listOf(map),
            )

        assertNull(selection.map)
        assertFalse(selection.missingMap)
    }

    @Test
    fun deletingTheRememberedMapKeepsNoMapButLeavesAnOfflineChoiceForOnline() {
        val noMap = PhoneMapSourcePreference(PhoneMapSourcePreferenceMode.NO_MAP, "alps.map").forgettingOfflineMap()
        val offline = PhoneMapSourcePreference(PhoneMapSourcePreferenceMode.OFFLINE, "alps.map").forgettingOfflineMap()

        assertEquals(PhoneMapSourcePreferenceMode.NO_MAP, noMap.mode)
        assertNull(noMap.offlineMapName)
        assertEquals(PhoneMapSourcePreferenceMode.ONLINE, offline.mode)
        assertNull(offline.offlineMapName)
    }

    private fun stored(
        mode: String?,
        legacyOffline: Boolean,
    ) = PhoneMapSourceStoredValues(mode, legacyOffline, "alps.map", PhoneOnlineMapSource.CYCLOSM.name)
}
