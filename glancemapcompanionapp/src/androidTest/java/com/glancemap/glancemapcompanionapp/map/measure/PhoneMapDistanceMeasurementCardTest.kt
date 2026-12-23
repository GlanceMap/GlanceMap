package com.glancemap.glancemapcompanionapp.map.measure

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapMetricOverlayActions
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapMetricOverlayState
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapMetricOverlays
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationRepository
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneOnlineElevationRepository
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneTerrariumTile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.DataOutputStream
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(AndroidJUnit4::class)
class PhoneMapDistanceMeasurementCardTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun metricOverlayClearsMeasurementFromItsCard() {
        val measurement =
            mutableStateOf<PhoneMapDistanceMeasurement?>(
                PhoneMapDistanceMeasurement(PhoneMapCoordinate(0.25, 0.25), PhoneMapCoordinate(0.75, 0.75)),
            )
        val repository = PhoneElevationRepository(emptyList<File>())
        composeRule.setContent {
            val scope = rememberCoroutineScope()
            MaterialTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    PhoneMapMetricOverlays(
                        state =
                            PhoneMapMetricOverlayState(
                                measurement = measurement.value,
                                elevationRepository = repository,
                                terrainDataVersion = 0L,
                                isMetric = true,
                                onlineElevationRepository = null,
                                liveRoute = null,
                                location = null,
                                liveElevation = null,
                                livePosition = null,
                                mapMode = PhoneMapMode(),
                                mapSettings = PhoneMapSettings(),
                            ),
                        actions =
                            PhoneMapMetricOverlayActions(
                                saveScope = scope,
                                onClearMeasurement = { measurement.value = null },
                                onCloseLiveRoute = {},
                            ),
                    )
                }
            }
        }

        composeRule
            .onNodeWithContentDescription(composeRule.activity.getString(R.string.map_popup_clear))
            .performClick()
        composeRule.runOnIdle { assertTrue(measurement.value == null) }
    }

    @Test
    fun cardSamplesBothEndpointsRefreshesDemAndCloses() {
        val folder = temporaryFolder.newFolder()
        writeTile(folder, "N00E000.hgt", 0)
        writeTile(folder, "N01E000.hgt", -12)
        val repository = PhoneElevationRepository(listOf(folder))
        val measurement =
            mutableStateOf(
                PhoneMapDistanceMeasurement(PhoneMapCoordinate(0.25, 0.25), PhoneMapCoordinate(1.25, 0.25)),
            )
        val terrainVersion = mutableStateOf(0L)
        var cleared = false
        composeRule.setContent {
            MaterialTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    phoneMapDistanceMeasurementCard(
                        measurement = measurement.value,
                        elevationRepository = repository,
                        terrainDataVersion = terrainVersion.value,
                        isMetric = true,
                        onClear = { cleared = true },
                    )
                }
            }
        }
        awaitElevations("0 m", "-12 m")

        composeRule.runOnIdle {
            measurement.value = measurement.value.moveEndpoint(0, PhoneMapCoordinate(2.25, 0.25))
        }
        awaitElevations("—", "-12 m")

        writeTile(folder, "N01E000.hgt", 200)
        composeRule.runOnIdle {
            repository.invalidate()
            terrainVersion.value += 1L
        }
        awaitElevations("—", "200 m")

        composeRule
            .onNodeWithContentDescription(composeRule.activity.getString(R.string.map_popup_clear))
            .performClick()
        composeRule.runOnIdle { assertTrue(cleared) }
    }

    @Test
    fun movingAnEndpointWhileDemLoadsCannotPublishOldElevations() {
        val folder = temporaryFolder.newFolder()
        writeTile(folder, "N00E000.hgt", 100)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val blockFirstLookup = AtomicBoolean(true)
        val repository =
            PhoneElevationRepository {
                if (blockFirstLookup.compareAndSet(true, false)) {
                    started.countDown()
                    check(release.await(5, TimeUnit.SECONDS))
                }
                listOf(folder)
            }
        val measurement =
            mutableStateOf(
                PhoneMapDistanceMeasurement(PhoneMapCoordinate(0.25, 0.25), PhoneMapCoordinate(0.75, 0.75)),
            )
        composeRule.setContent {
            MaterialTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    phoneMapDistanceMeasurementCard(
                        measurement = measurement.value,
                        elevationRepository = repository,
                        terrainDataVersion = 0L,
                        isMetric = true,
                        onClear = {},
                    )
                }
            }
        }
        try {
            assertTrue(started.await(5, TimeUnit.SECONDS))
            composeRule.runOnIdle {
                measurement.value = measurement.value.moveEndpoint(0, PhoneMapCoordinate(2.25, 0.25))
            }
            awaitElevations("—", "100 m")
        } finally {
            release.countDown()
        }
        composeRule.waitForIdle()
        assertElevations("—", "100 m")
    }

    @Test
    fun aDraggedEndpointKeepsItsLastHeightBrieflyThenShowsADash() {
        val folder = temporaryFolder.newFolder()
        writeTile(folder, "N00E000.hgt", 100)
        val local = PhoneElevationRepository(listOf(folder))
        val online = PhoneOnlineElevationRepository(fetchTile = { awaitCancellation() })
        val measurement =
            mutableStateOf(
                PhoneMapDistanceMeasurement(PhoneMapCoordinate(0.25, 0.25), PhoneMapCoordinate(0.75, 0.75)),
            )
        composeRule.setContent {
            MaterialTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    phoneMapDistanceMeasurementCard(
                        measurement = measurement.value,
                        elevationRepository = local,
                        terrainDataVersion = 0L,
                        isMetric = true,
                        onClear = {},
                        onlineElevationRepository = online,
                    )
                }
            }
        }
        awaitElevations("100 m", "100 m")

        // The new place has no offline height, and its download does not finish.
        composeRule.mainClock.autoAdvance = false
        composeRule.runOnUiThread {
            measurement.value = measurement.value.moveEndpoint(0, PhoneMapCoordinate(2.25, 0.25))
        }
        composeRule.mainClock.advanceTimeBy(300)
        assertElevations("100 m", "100 m")
        composeRule.mainClock.advanceTimeBy(600)
        assertElevations("—", "100 m")
    }

    @Test
    fun movingPointsAndDisablingFallbackCancelPendingOnlineReadings() {
        val local = PhoneElevationRepository(listOf(temporaryFolder.newFolder()))
        val started = CountDownLatch(1)
        val release = CompletableDeferred<Unit>()
        val blockFirstLookup = AtomicBoolean(true)
        val online =
            PhoneOnlineElevationRepository(fetchTile = {
                if (blockFirstLookup.compareAndSet(true, false)) {
                    started.countDown()
                    release.await()
                    PhoneTerrariumTile(IntArray(4) { 0xff806400.toInt() }, 2)
                } else {
                    PhoneTerrariumTile(IntArray(4) { 0xff80c800.toInt() }, 2)
                }
            })
        val enabled = mutableStateOf(true)
        val measurement =
            mutableStateOf(
                PhoneMapDistanceMeasurement(PhoneMapCoordinate(0.25, 0.25), PhoneMapCoordinate(0.75, 0.75)),
            )
        composeRule.setContent {
            MaterialTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    phoneMapDistanceMeasurementCard(
                        measurement = measurement.value,
                        elevationRepository = local,
                        terrainDataVersion = 0L,
                        isMetric = true,
                        onClear = {},
                        onlineElevationRepository = online.takeIf { enabled.value },
                    )
                }
            }
        }
        try {
            assertTrue(started.await(5, TimeUnit.SECONDS))
            composeRule.runOnIdle { enabled.value = false }
            awaitElevations("—", "—")
            composeRule.runOnIdle {
                measurement.value =
                    PhoneMapDistanceMeasurement(
                        PhoneMapCoordinate(1.25, 0.25),
                        PhoneMapCoordinate(1.75, 0.75),
                    )
                enabled.value = true
            }
            awaitElevations("200 m", "200 m")
        } finally {
            release.complete(Unit)
        }
        composeRule.waitForIdle()
        assertElevations("200 m", "200 m")
    }

    private fun awaitElevations(
        first: String,
        second: String,
    ) {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodes(elevationTile("A", first)).fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodes(elevationTile("B", second)).fetchSemanticsNodes().isNotEmpty()
        }
        assertElevations(first, second)
    }

    private fun assertElevations(
        first: String,
        second: String,
    ) {
        composeRule.onNode(elevationTile("A", first)).assertIsDisplayed()
        composeRule.onNode(elevationTile("B", second)).assertIsDisplayed()
    }

    private fun elevationTile(
        endpoint: String,
        value: String,
    ): SemanticsMatcher = hasContentDescription("Elevation $endpoint $value")

    private fun writeTile(
        folder: File,
        name: String,
        elevation: Int,
    ) {
        DataOutputStream(File(folder, name).outputStream()).use { output ->
            repeat(4) { output.writeShort(elevation) }
        }
    }
}
