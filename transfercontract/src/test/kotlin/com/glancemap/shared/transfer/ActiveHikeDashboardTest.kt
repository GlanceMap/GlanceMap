package com.glancemap.shared.transfer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActiveHikeDashboardTest {
    @Test
    fun `codec round trips the watch dashboard without changing the wire version`() {
        val payload = ActiveHikeSnapshotCodec.encode(snapshot)

        assertTrue(String(payload).startsWith("version=2\n"))
        assertEquals(snapshot, ActiveHikeSnapshotCodec.decode(payload))
    }

    @Test
    fun `a malformed dashboard is dropped but the snapshot is kept`() {
        val payload =
            String(ActiveHikeSnapshotCodec.encode(snapshot))
                .replace("dash_values=distance:4820.0:0", "dash_values=distance:far:0")
                .toByteArray()

        val decoded = ActiveHikeSnapshotCodec.decode(payload)

        assertEquals(4_820.0, decoded?.distanceFromStartMeters)
        assertNull(decoded?.dashboard)
    }

    @Test
    fun `values for metrics off the dashboard round trip and an empty value means not available`() {
        val allMetrics =
            snapshot.copy(
                dashboard =
                    snapshot.dashboard?.copy(
                        recordingValues =
                            snapshot.dashboard!!.recordingValues +
                                mapOf(
                                    "calories" to ActiveHikeMetricValue(412.5),
                                    "current_elevation" to ActiveHikeMetricValue(1_840.0),
                                    "power" to ActiveHikeMetricValue(null),
                                ),
                    ),
            )

        val decoded = ActiveHikeSnapshotCodec.decode(ActiveHikeSnapshotCodec.encode(allMetrics))
        val values = decoded?.dashboard?.recordingValues.orEmpty()

        assertEquals(allMetrics, decoded)
        assertEquals(412.5, values["calories"]?.value)
        assertNull(values["power"]?.value)
    }

    @Test
    fun `an older watch line with values for its dashboard tiles only still decodes`() {
        val payload =
            String(ActiveHikeSnapshotCodec.encode(snapshot))
                .replace(Regex("dash_values=[^\\n]*"), "dash_values=distance:4820.0:0")
                .toByteArray()

        val values = ActiveHikeSnapshotCodec.decode(payload)?.dashboard?.recordingValues

        assertEquals(mapOf("distance" to ActiveHikeMetricValue(4_820.0)), values)
    }

    @Test
    fun `a snapshot from an older watch app has no dashboard`() {
        val decoded = ActiveHikeSnapshotCodec.decode(ActiveHikeSnapshotCodec.encode(snapshot.copy(dashboard = null)))

        assertNull(decoded?.dashboard)
    }

    private companion object {
        val snapshot =
            ActiveHikeSnapshot(
                phase = ActiveHikePhase.FOLLOWING_ROUTE,
                routeId = "ridge",
                routeTitle = "Ridge",
                distanceFromStartMeters = 4_820.0,
                distanceRemainingMeters = 5_600.0,
                progressFraction = 0.46,
                estimatedRemainingSeconds = 7_200L,
                remainingAscentMeters = 96.0,
                remainingDescentMeters = 140.0,
                offRoute = false,
                recordedAtEpochMillis = 1_000L,
                dashboard =
                    ActiveHikeDashboard(
                        activityProfile = "HIKE",
                        recording = ActiveHikeRecordingState.RUNNING,
                        recordingPages =
                            listOf(
                                listOf("distance", "elevation_gain", "elevation_loss", "duration"),
                                listOf("heart_rate"),
                            ),
                        guidancePages = listOf(listOf("remaining_distance", "eta")),
                        recordingValues =
                            mapOf(
                                "distance" to ActiveHikeMetricValue(4_820.0),
                                "heart_rate" to ActiveHikeMetricValue(128.0, bluetooth = true),
                                "elevation_gain" to ActiveHikeMetricValue(null),
                            ),
                    ),
            )
    }
}
