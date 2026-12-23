package com.glancemap.glancemapwearos.presentation.features.recording

import com.glancemap.glancemapwearos.testing.TestAndroidContext
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mapsforge.core.model.LatLong
import java.io.File

class TraceRecordingDraftStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val store by lazy { TraceRecordingDraftStore(TestAndroidContext(folder.root)) }

    @Test
    fun aSavedDraftIsReadBackWithEveryPointAndCounter() =
        runBlocking {
            val state =
                TraceRecordingUiState(
                    active = true,
                    paused = true,
                    points = listOf(fullPoint, sparsePoint),
                    startedAtMillis = 1_700_000_000_000L,
                    accumulatedPausedMillis = 5_000L,
                    distanceMeters = 1_234.5,
                    stepCount = 321,
                )

            val stats = store.save(state, lastUiAction = "pause \"é\"")
            val draft = checkNotNull(store.load())

            assertEquals(state.points, draft.points)
            assertTrue(draft.active && draft.paused)
            assertEquals(1_700_000_000_000L, draft.startedAtMillis)
            assertEquals(5_000L, draft.accumulatedPausedMillis)
            assertEquals(1_234.5, draft.distanceMeters, 0.0)
            assertEquals(321, draft.stepCount)
            assertEquals("pause \"é\"", draft.lastUiAction)
            assertEquals(2, stats.pointCount)
            assertEquals(File(store.draftPath()).length(), stats.jsonBytesWritten.toLong())
        }

    @Test
    fun aDraftWithoutPointsIsReadBack() =
        runBlocking {
            store.save(TraceRecordingUiState(active = true, startedAtMillis = 1_000L), lastUiAction = null)

            assertEquals(emptyList<RecordedTracePoint>(), store.load()?.points)
        }

    @Test
    fun aDraftSavedByAnEarlierVersionIsStillReadable() =
        runBlocking {
            File(store.draftPath()).apply { parentFile?.mkdirs() }.writeText(
                """{"active":true,"points":[{"lat":45.5,"lon":6.5,"elevationMeters":null,"timeMillis":2000,
                "accuracyMeters":null,"speedMps":null,"effectiveAccuracyMeters":null,"accuracyInterpretation":"raw",
                "elevationSource":null,"heartRateBpm":null,"stepCount":null,"cadenceSpm":null,"powerWatts":null,
                "barometricPressureHpa":null,"startsNewSegment":false,"segmentStartReason":null,"gapDistanceMeters":null,
                "rawLatitude":null,"rawLongitude":null,"trajectoryFinalized":false,"locationQuality":null}],
                "startedAtMillis":1000,"recordingMetadata":null}""",
            )

            assertEquals(listOf(sparsePoint), store.load()?.points)
        }

    @Test
    fun aSaveThatFailsPartWayKeepsThePreviousDraft() =
        runBlocking {
            store.save(TraceRecordingUiState(active = true, points = listOf(fullPoint), startedAtMillis = 1L), null)
            val pointsThatFail =
                object : AbstractList<RecordedTracePoint>() {
                    override val size = 5_000

                    override fun get(index: Int) = if (index < 4_000) fullPoint else error("the save stops here")
                }

            val longerRecording = TraceRecordingUiState(active = true, points = pointsThatFail, startedAtMillis = 1L)
            val failure = runCatching { store.save(longerRecording, null) }

            assertTrue(failure.isFailure)
            assertEquals(listOf(fullPoint), store.load()?.points)
        }

    private val sparsePoint =
        RecordedTracePoint(
            latLong = LatLong(45.5, 6.5),
            elevationMeters = null,
            timeMillis = 2_000L,
            accuracyMeters = null,
            speedMps = null,
        )

    private val fullPoint =
        RecordedTracePoint(
            latLong = LatLong(45.123456789, 6.987654321),
            elevationMeters = 1_234.56,
            timeMillis = 1_700_000_001_000L,
            accuracyMeters = 4.5f,
            speedMps = 1.25f,
            effectiveAccuracyMeters = 6.5f,
            elevationSource = "HYBRID",
            heartRateBpm = 120,
            stepCount = 42,
            cadenceSpm = 110,
            powerWatts = 180,
            barometricPressureHpa = 913.42,
            startsNewSegment = true,
            segmentStartReason = "gps_gap",
            gapDistanceMeters = 12.5,
            rawLatLong = LatLong(45.1235, 6.9877),
            trajectoryFinalized = true,
            locationQuality = RecordedLocationQuality("gps", "WATCH_GPS", 4.5f, 0.25f, 120L),
        )

    @Test
    fun draftAccuracyMappingRoundTripPreservesAllFields() {
        val restored =
            restoreRecordingAccuracyProvenance(
                rawAccuracyMeters = 125f,
                effectiveAccuracyMeters = 18f,
                accuracyInterpretation = RECORDING_ACCURACY_INTERPRETATION_SUSPECT_CONSTANT_WATCH_GPS,
            )

        assertEquals(18f, restored.effectiveAccuracyMeters ?: -1f, 0f)
        assertEquals(
            RECORDING_ACCURACY_INTERPRETATION_SUSPECT_CONSTANT_WATCH_GPS,
            restored.interpretation,
        )
    }

    @Test
    fun legacyDraftDefaultsMissingProvenanceToRawAccuracy() {
        val restored =
            restoreRecordingAccuracyProvenance(
                rawAccuracyMeters = 125f,
                effectiveAccuracyMeters = null,
                accuracyInterpretation = null,
            )

        assertEquals(125f, restored.effectiveAccuracyMeters ?: -1f, 0f)
        assertEquals(RECORDING_ACCURACY_INTERPRETATION_RAW, restored.interpretation)
    }
}
