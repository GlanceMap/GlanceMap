package com.glancemap.glancemapwearos.presentation.features.maps.online

import com.glancemap.glancemapwearos.core.maps.GeoBounds
import com.glancemap.glancemapwearos.core.maps.OnlineMap
import com.glancemap.glancemapwearos.data.repository.OnlineMapSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.mapsforge.core.model.LatLong

@OptIn(ExperimentalCoroutinesApi::class)
class OnlineMapChooserTest {
    private val alps = GeoBounds(minLat = 45.0, maxLat = 47.0, minLon = 6.0, maxLon = 8.0)
    private val online = OnlineMap.entries.last()
    private val settings = FakeOnlineMapSettings(lastUsed = online.id)
    private val chosen = MutableStateFlow<String?>(null)
    private var installed: Map<String, GeoBounds?>? = emptyMap()

    @Test
    fun withNoMapAnOnlineMapIsShownOnceThePositionIsKnown() =
        chooserTest { chooser ->
            assertNull(chooser.shownMap.value)
            chooser.onUserLocation(at(52.0))
            assertEquals(online.selection, chooser.shownMap.value)
        }

    @Test
    fun withAutoSwitchOffTheMapStaysBlack() =
        chooserTest { chooser ->
            settings.onlineOutsideMap.value = false
            chooser.onUserLocation(at(52.0))
            assertNull(chooser.shownMap.value)
        }

    @Test
    fun anInstalledMapLeftUnchosenIsRespectedOnlyWhereItCoversTheUser() =
        chooserTest { chooser ->
            installed = mapOf("/maps/alps.map" to alps)
            chooser.onUserLocation(at(46.0))
            assertNull(chooser.shownMap.value)
            chooser.onUserLocation(at(47.001))
            assertNull(chooser.shownMap.value)
            chooser.onUserLocation(at(47.003))
            assertEquals(online.selection, chooser.shownMap.value)
            chooser.onUserLocation(at(47.001))
            assertEquals(online.selection, chooser.shownMap.value)
            chooser.onUserLocation(at(46.999))
            assertNull(chooser.shownMap.value)
        }

    @Test
    fun mapsBeingReadOrWithAnUnknownAreaCauseNoSwitch() =
        chooserTest { chooser ->
            installed = null
            chooser.onUserLocation(at(52.0))
            assertNull(chooser.shownMap.value)
            installed = mapOf("/maps/alps.map" to alps, "/maps/unknown.map" to null)
            chooser.onUserLocation(at(52.0))
            assertNull(chooser.shownMap.value)

            installed = emptyMap()
            chooser.onUserLocation(at(52.0))
            installed = null
            chooser.onUserLocation(at(52.0))
            assertEquals("A new reading must not turn the map black", online.selection, chooser.shownMap.value)
        }

    @Test
    fun aMapChosenAfterwardsIsShownAtOnce() =
        chooserTest { chooser ->
            chooser.onUserLocation(at(52.0))
            installed = mapOf("/maps/alps.map" to alps)
            chooser.onMapPicked("/maps/alps.map")
            chosen.value = "/maps/alps.map"
            assertEquals("/maps/alps.map", chooser.shownMap.value)

            val picked = OnlineMap.entries.first().selection
            chooser.onMapPicked(picked)
            chosen.value = picked
            chooser.onUserLocation(at(52.0))
            assertEquals(picked, chooser.shownMap.value)
        }

    @Test
    fun aChosenMapFileStillGivesWayOutsideItsArea() =
        chooserTest { chooser ->
            installed = mapOf("/maps/alps.map" to alps)
            chosen.value = "/maps/alps.map"
            chooser.onUserLocation(at(46.0))
            assertEquals("/maps/alps.map", chooser.shownMap.value)
            chooser.onUserLocation(at(52.0))
            assertEquals(online.selection, chooser.shownMap.value)
        }

    private fun at(latitude: Double) = LatLong(latitude, 7.0)

    private fun chooserTest(block: suspend TestScope.(OnlineMapChooser) -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            val chooser =
                OnlineMapChooser(
                    settings = settings,
                    chosenMap = chosen,
                    areas = { installed.orEmpty() },
                    installedAreas = { installed?.values?.toList() },
                    scope = backgroundScope,
                )
            backgroundScope.launch { chooser.shownMap.collect {} }
            block(chooser)
        }
}

private class FakeOnlineMapSettings(
    lastUsed: String,
) : OnlineMapSettings {
    override val hiddenOnlineMaps = MutableStateFlow(emptySet<String>())
    override val lastOnlineMap = MutableStateFlow<String?>(lastUsed)
    override val onlineOutsideMap = MutableStateFlow(true)
    override val onlineElevation = MutableStateFlow(true)
    override val onlineRouting = MutableStateFlow(false)
    override val themeInfoShown = MutableStateFlow(true)

    override suspend fun setOnlineMapListed(
        mapId: String,
        listed: Boolean,
    ) = Unit

    override suspend fun setLastOnlineMap(mapId: String) = Unit

    override suspend fun setOnlineOutsideMap(enabled: Boolean) = Unit

    override suspend fun setOnlineElevation(enabled: Boolean) = Unit

    override suspend fun setOnlineRouting(enabled: Boolean) = Unit

    override suspend fun setThemeInfoShown() = Unit
}
