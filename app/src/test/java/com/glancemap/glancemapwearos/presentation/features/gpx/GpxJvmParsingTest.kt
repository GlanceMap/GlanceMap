package com.glancemap.glancemapwearos.presentation.features.gpx

import org.junit.Assert.assertEquals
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
}
