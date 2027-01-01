package com.glancemap.glancemapwearos.presentation.features.gpx

import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Guards the test-only XmlPull parser: without it GPX parsing silently returns an empty track on the JVM. */
class GpxJvmParsingTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun parsesTitleAndPointsOnTheJvm() {
        val file = folder.newFile("route.gpx")
        file.writeText(
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1" creator="test" xmlns="http://www.topografix.com/GPX/1/1">
              <trk><name>Col du Test</name><trkseg>
                <trkpt lat="45.0" lon="6.0"><ele>1000</ele></trkpt>
                <trkpt lat="45.001" lon="6.0"><ele>1010</ele></trkpt>
                <trkpt lat="45.002" lon="6.0"><ele>1020</ele></trkpt>
              </trkseg></trk>
            </gpx>
            """.trimIndent(),
        )

        val parsed = parseGpxData(file)

        assertEquals("Col du Test", parsed.title)
        assertEquals(3, parsed.points.size)
        assertTrue("distance ${parsed.totalDistance}", parsed.totalDistance in 200.0..250.0)
    }

    @Test
    fun nonFinitePointValuesAreReadAsMissing() {
        val file = folder.newFile("nan.gpx")
        file.writeText(
            gpx(
                """
                <trkpt lat="45.0" lon="6.0"><ele>NaN</ele><extensions>
                  <accuracyMeters>NaN</accuracyMeters>
                  <effectiveAccuracyMeters>Infinity</effectiveAccuracyMeters>
                  <speedMps>NaN</speedMps>
                  <pressureHpa>-Infinity</pressureHpa>
                </extensions></trkpt>
                <trkpt lat="45.001" lon="6.0"><ele>1010</ele></trkpt>
                <trkpt lat="45.002" lon="6.0"><ele>Infinity</ele></trkpt>
                """,
            ),
        )

        val points = parseGpxData(file).points

        assertEquals(listOf(null, 1010.0, null), points.map { it.elevation })
        assertNull(points.first().accuracyMeters)
        assertNull(points.first().effectiveAccuracyMeters)
        assertNull(points.first().speedMps)
        assertNull(points.first().barometricPressureHpa)
    }

    @Test
    fun aTrackWithNonFiniteElevationsStillGetsAnEtaAndGuidance() {
        val file = folder.newFile("nan-guidance.gpx")
        file.writeText(
            gpx(
                """
                <trkpt lat="45.0" lon="6.0"><ele>1000</ele></trkpt>
                <trkpt lat="45.001" lon="6.0"><ele>NaN</ele></trkpt>
                <trkpt lat="45.001" lon="6.002"><ele>1020</ele></trkpt>
                """,
            ),
        )
        val profile = buildProfile(sig = sigOf(file), pts = parseGpxData(file).points)

        val eta = buildEtaProjection(profile, flatSpeedMps = 1.2)
        val session =
            buildTurnByTurnGuidanceSessionFromProfile(
                trackId = file.absolutePath,
                trackTitle = "Route",
                profile = profile,
                startReached = false,
                reversed = false,
            )

        assertTrue(eta?.totalSeconds?.isFinite() == true)
        assertEquals(2, session.instructions.size)
    }

    @Test
    fun aPointWithInvalidCoordinatesIsSkippedAndKeepsItsSegmentBreak() {
        val file = folder.newFile("bad-coordinates.gpx")
        file.writeText(
            gpx(
                """
                <trkpt lat="45.0" lon="6.0"/>
                <trkpt lat="91.0" lon="6.0"/>
                <trkpt lat="45.001" lon="6.0"/>
                </trkseg><trkseg>
                <trkpt lat="NaN" lon="6.0"/>
                <trkpt lat="45.1" lon="6.0"/>
                <trkpt lat="45.101" lon="181.0"/>
                <trkpt lat="45.101" lon="6.0"/>
                """,
            ),
        )

        val parsed = parseGpxData(file)

        assertEquals(listOf(45.0, 45.001, 45.1, 45.101), parsed.points.map { it.latLong.latitude })
        assertEquals(listOf(false, false, true, false), parsed.points.map { it.startsNewSegment })
        assertTrue("distance ${parsed.totalDistance}", parsed.totalDistance in 200.0..250.0)
    }

    @Test
    fun anUnreadableGpxIsReportedWithoutItsNameOrContent() {
        val file = folder.newFile("Home of Alice.gpx")
        file.writeText("<gpx><trk><name>Secret place</name><trkseg><trkpt lat=")
        DebugTelemetry.clear()
        DebugTelemetry.setEnabledFromCaptureSettings(true)

        // The JVM has no android.util.Log; the line is buffered before that call fails.
        runCatching { parseGpxData(file) }
        DebugTelemetry.setEnabledFromCaptureSettings(false)

        val line = DebugTelemetry.snapshot().singleOrNull { "event=gpx_parse_failed" in it }
        DebugTelemetry.clear()
        assertTrue(parseGpxData(file).points.isEmpty())
        assertNotNull(line)
        assertFalse(line.orEmpty().contains("Alice"))
        assertFalse(line.orEmpty().contains("Secret"))
    }

    private fun gpx(points: String): String =
        """<?xml version="1.0" encoding="UTF-8"?>
        <gpx version="1.1" creator="test" xmlns="http://www.topografix.com/GPX/1/1">
          <trk><name>Route</name><trkseg>$points</trkseg></trk>
        </gpx>"""
}
