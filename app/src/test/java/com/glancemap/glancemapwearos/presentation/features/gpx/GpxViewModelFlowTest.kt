package com.glancemap.glancemapwearos.presentation.features.gpx

import androidx.lifecycle.viewModelScope
import com.glancemap.glancemapwearos.R
import com.glancemap.glancemapwearos.core.maps.DemSource
import com.glancemap.glancemapwearos.core.routing.RoutePlanner
import com.glancemap.glancemapwearos.data.repository.GpxExportRepository
import com.glancemap.glancemapwearos.data.repository.GpxRepositoryImpl
import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import com.glancemap.glancemapwearos.data.repository.internal.sha256Hex
import com.glancemap.glancemapwearos.presentation.SyncManager
import com.glancemap.glancemapwearos.presentation.features.recording.RecordingElevationProvider
import com.glancemap.glancemapwearos.presentation.features.routetools.RouteToolSaveResult
import com.glancemap.glancemapwearos.testing.FakeSettingsRepository
import com.glancemap.glancemapwearos.testing.TestAndroidContext
import com.glancemap.glancemapwearos.testing.TestIdResources
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.lang.reflect.Proxy

/**
 * Drives [GpxViewModel] over a real GPX folder: list, show on the map, delete and send to the phone.
 * GPX contents are parsed with the test-only kxml2 parser (see GpxJvmParsingTest).
 */
class GpxViewModelFlowTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var context: TestAndroidContext
    private lateinit var gpxRepository: GpxRepositoryImpl
    private lateinit var viewModel: GpxViewModel
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val sentToPhone = mutableListOf<Pair<String, String>>()
    private var sendResult: Result<Unit> = Result.success(Unit)

    private var demSource: Flow<DemSource> = flowOf(DemSource.DEFAULT)

    private val settings =
        FakeSettingsRepository(
            mapOf(
                "gpxLastVisitedListPage" to "",
                "gpxFlatSpeedMps" to SettingsRepository.DEFAULT_GPX_FLAT_SPEED_MPS,
                "gpxAdvancedEtaEnabled" to false,
                "gpxStaminaAdjustmentEnabled" to false,
                "gpxUphillVerticalMetersPerHour" to SettingsRepository.DEFAULT_GPX_UPHILL_VERTICAL_METERS_PER_HOUR,
                "gpxDownhillVerticalMetersPerHour" to SettingsRepository.DEFAULT_GPX_DOWNHILL_VERTICAL_METERS_PER_HOUR,
                "gpxElevationSmoothingDistanceMeters" to
                    SettingsRepository.DEFAULT_GPX_ELEVATION_SMOOTHING_DISTANCE_METERS,
                "gpxElevationNeutralDiffThresholdMeters" to
                    SettingsRepository.DEFAULT_GPX_ELEVATION_NEUTRAL_DIFF_THRESHOLD_METERS,
                "gpxElevationTrendActivationThresholdMeters" to
                    SettingsRepository.DEFAULT_GPX_ELEVATION_TREND_ACTIVATION_THRESHOLD_METERS,
                "gpxElevationAutoAdjustPerGpx" to SettingsRepository.DEFAULT_GPX_ELEVATION_AUTO_ADJUST_PER_GPX,
                "activityProfile" to SettingsRepository.ACTIVITY_PROFILE_HIKE,
                "userWeightKg" to SettingsRepository.DEFAULT_USER_WEIGHT_KG,
                "backpackWeightKg" to SettingsRepository.DEFAULT_BACKPACK_WEIGHT_KG,
                "bikeWeightKg" to SettingsRepository.DEFAULT_BIKE_WEIGHT_KG,
                "demSource" to flow { emitAll(demSource) },
                "linkGpxWaypointPoiFolders" to false,
                "turnByTurnActiveTrackPath" to null,
                "turnByTurnActiveTrackReversed" to false,
                "turnByTurnStartReached" to false,
            ),
        )

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = TestAndroidContext(folder.newFolder("watch"))
        gpxRepository = GpxRepositoryImpl(context)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): GpxViewModel =
        GpxViewModel(
            resources = TestIdResources(),
            gpxRepository = gpxRepository,
            gpxExportRepository =
                object : GpxExportRepository {
                    override suspend fun sendGpxToPhone(
                        file: File,
                        displayName: String,
                    ): Result<Unit> {
                        synchronized(sentToPhone) { sentToPhone += file.name to displayName }
                        return sendResult
                    }
                },
            syncManager = SyncManager(syncScope),
            settingsRepository = settings.repository,
            poiRepository = unused(),
            routeServices =
                GpxRouteServices(
                    planner = unused<RoutePlanner>(),
                    elevationProvider = RecordingElevationProvider(context),
                ),
        ).also { viewModel = it }

    private suspend fun shutdown() {
        viewModel.viewModelScope.coroutineContext.job
            .cancelAndJoin()
        syncScope.cancel()
    }

    private fun writeGpx(
        name: String,
        title: String,
        secondElevation: String = "<ele>1050</ele>",
    ): File =
        File(context.getDir("gpx", 0), name).apply {
            writeText(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <gpx version="1.1" creator="test" xmlns="http://www.topografix.com/GPX/1/1">
                  <metadata><name>$title</name></metadata>
                  <trk><name>$title</name><trkseg>
                    <trkpt lat="45.0000" lon="6.0000"><ele>1000</ele></trkpt>
                    <trkpt lat="45.0050" lon="6.0000">$secondElevation</trkpt>
                    <trkpt lat="45.0100" lon="6.0000"><ele>1080</ele></trkpt>
                  </trkseg></trk>
                </gpx>
                """.trimIndent(),
            )
        }

    /** The ViewModel loads files on Dispatchers.IO, so wait in real time rather than virtual time. */
    private suspend fun awaitCondition(condition: () -> Boolean) =
        withContext(Dispatchers.Default) {
            withTimeout(5_000L) {
                while (!condition()) delay(10L)
            }
        }

    @Test
    fun listsEveryGpxFileByItsFileNameWithTitleAndDistance() =
        runTest {
            writeGpx("alpha.gpx", "Alpha")
            writeGpx("beta.gpx", "Beta")
            createViewModel()

            awaitCondition { viewModel.gpxFiles.value.size == 2 }
            assertEquals(
                listOf("alpha", "beta"),
                viewModel.gpxFiles.value
                    .map { it.name }
                    .sorted(),
            )
            awaitCondition { viewModel.gpxFiles.value.all { it.title != null } }
            val alpha = viewModel.gpxFiles.value.first { it.name == "alpha" }
            assertEquals("Alpha", alpha.title)
            assertTrue("distance ${alpha.distance}", alpha.distance > 0.0)
            assertFalse(viewModel.gpxFiles.value.any { it.isActive })
            shutdown()
        }

    @Test
    fun aGpxWithANonNumericElevationIsListedWithTheOthersAndStartsGuidance() =
        runTest {
            writeGpx("alpha.gpx", "Alpha")
            val bad = writeGpx("bad.gpx", "Bad", secondElevation = "<ele>NaN</ele>")
            createViewModel()

            awaitCondition { viewModel.gpxFiles.value.size == 2 }
            val listed = viewModel.gpxFiles.value.first { it.path == bad.absolutePath }
            assertTrue("distance ${listed.distance}", listed.distance > 0.0)
            assertTrue(listed.estimatedDurationSec?.isFinite() == true)

            viewModel.startTurnByTurnGuidance(bad.absolutePath) {}
            awaitCondition { viewModel.turnByTurnGuidanceSession.value?.trackId == bad.absolutePath }
            shutdown()
        }

    @Test
    fun guidanceFollowsARouteThatIsReplacedWhileItRuns() =
        runTest {
            val route = writeGpx("alpha.gpx", "Alpha")
            createViewModel()
            awaitCondition { viewModel.gpxFiles.value.size == 1 }
            viewModel.startTurnByTurnGuidance(route.absolutePath) {}
            awaitCondition { viewModel.turnByTurnGuidanceSession.value != null }
            viewModel.markTurnByTurnStartReached()
            viewModel.pauseTurnByTurnGuidance()

            val lastPoint = "lat=\"45.0100\" lon="
            route.writeText(route.readText().replace("$lastPoint\"6.0000\"", "$lastPoint\"6.01234\""))
            viewModel.loadGpxFiles()

            awaitCondition {
                viewModel.turnByTurnGuidanceSession.value
                    ?.trackPoints
                    ?.last()
                    ?.latLong
                    ?.longitude == 6.01234
            }
            assertTrue(viewModel.turnByTurnGuidanceSession.value?.startReached == true)
            assertTrue(viewModel.turnByTurnGuidancePaused.value)
            shutdown()
        }

    @Test
    fun aRenamedRecordingRemembersTheChecksumThePhoneKnows() =
        runTest {
            val recording = writeGpx("Recording-1.gpx", "Morning hike")
            val before = recording.sha256Hex()
            createViewModel()
            awaitCondition { viewModel.gpxFiles.value.size == 1 }

            listOf("Recording-lake", "Recording-pass").forEach { name ->
                var renamed: Result<RouteToolSaveResult>? = null
                val path = gpxRepository.listGpxFiles().single().absolutePath
                viewModel.renameRouteToolResult(path, name) { renamed = it }
                awaitCondition { renamed != null }
                assertTrue(renamed?.isSuccess == true)
            }

            val after = gpxRepository.listGpxFiles().single().sha256Hex()
            val earlier = gpxRepository.renames.earlierThan(after)
            assertEquals(2, earlier.size)
            assertEquals(before, earlier.first())
            shutdown()
        }

    @Test
    fun aFileThatFailsToLoadStaysListedAndNeverHidesTheOthers() =
        runTest {
            demSource = flow { error("terrain source unavailable") }
            writeGpx("alpha.gpx", "Alpha")
            // Only an activity without elevations reads the terrain source.
            val failing = File(context.getDir("gpx", 0), "Recording-broken.gpx")
            failing.writeText(writeGpx("beta.gpx", "Beta").readText().replace(Regex("<ele>.*?</ele>"), ""))
            gpxRepository.setActiveGpxFiles(setOf(failing.absolutePath))
            createViewModel()

            awaitCondition { viewModel.gpxFiles.value.size == 3 }
            val placeholder = viewModel.gpxFiles.value.first { it.path == failing.absolutePath }
            assertEquals("Recording-broken", placeholder.name)
            assertTrue(placeholder.isActive)
            assertTrue(placeholder.isActivity)
            assertTrue(
                viewModel.gpxFiles.value
                    .filter { it.path != failing.absolutePath }
                    .all { it.distance > 0.0 },
            )
            shutdown()
        }

    @Test
    fun togglingShowsAndHidesTheTrackOnTheMap() =
        runTest {
            val alpha = writeGpx("alpha.gpx", "Alpha")
            createViewModel()
            awaitCondition { viewModel.gpxFiles.value.isNotEmpty() }

            viewModel.toggleGpxFile(alpha.absolutePath)
            awaitCondition { viewModel.activeGpxDetails.value.any { it.id == alpha.absolutePath } }
            assertEquals(setOf(alpha.absolutePath), gpxRepository.getActiveGpxFiles().first())
            assertTrue(
                viewModel.gpxFiles.value
                    .single()
                    .isActive,
            )

            viewModel.toggleGpxFile(alpha.absolutePath)
            awaitCondition { viewModel.activeGpxDetails.value.isEmpty() }
            assertEquals(emptySet<String>(), gpxRepository.getActiveGpxFiles().first())
            shutdown()
        }

    @Test
    fun deletingAnActiveTrackRemovesItFromDiskAndTheMap() =
        runTest {
            val alpha = writeGpx("alpha.gpx", "Alpha")
            writeGpx("beta.gpx", "Beta")
            createViewModel()
            awaitCondition { viewModel.gpxFiles.value.size == 2 }
            viewModel.toggleGpxFile(alpha.absolutePath)
            awaitCondition { viewModel.activeGpxDetails.value.isNotEmpty() }

            viewModel.deleteGpxFile(alpha.absolutePath)
            awaitCondition { viewModel.gpxFiles.value.size == 1 && viewModel.activeGpxDetails.value.isEmpty() }
            assertFalse(alpha.exists())
            assertEquals(emptySet<String>(), gpxRepository.getActiveGpxFiles().first())
            assertEquals(
                "beta",
                viewModel.gpxFiles.value
                    .single()
                    .name,
            )
            shutdown()
        }

    @Test
    fun sendingToThePhoneUsesTheListNameAndReportsTheOutcome() =
        runTest {
            val alpha = writeGpx("alpha.gpx", "Alpha")
            createViewModel()
            awaitCondition { viewModel.gpxFiles.value.isNotEmpty() }

            // runTest skips the 3 s that clears the message, so record every state instead of polling one.
            val messages = java.util.Collections.synchronizedList(mutableListOf<String?>())
            backgroundScope.launch { viewModel.exportUiState.collect { messages += it.message } }
            viewModel.sendGpxToPhone(alpha.absolutePath)
            awaitCondition { "string:${R.string.gpx_sent_to_phone}" in messages }
            // The phone gets the file name shown in the list, not the GPX <name>.
            assertEquals(listOf("alpha.gpx" to "alpha"), synchronized(sentToPhone) { sentToPhone.toList() })

            sendResult = Result.failure(IllegalStateException())
            viewModel.sendGpxToPhone(alpha.absolutePath)
            awaitCondition { "string:${R.string.gpx_send_failed}" in messages }
            shutdown()
        }
}

private inline fun <reified T> unused(): T =
    Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
        throw UnsupportedOperationException("GpxViewModelFlowTest does not expect ${method.name}")
    } as T
