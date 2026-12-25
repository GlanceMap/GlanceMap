package com.glancemap.glancemapcompanionapp.livetracking

import com.glancemap.glancemapcompanionapp.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PhoneLiveTrackingTextTest {
    @Test
    fun translatesRetryErrorsWithoutChangingUnknownServerMessages() {
        val resources: (Int) -> String = { id ->
            when (id) {
                R.string.phone_tracking_stored_error -> "Stored: %1\$s"
                R.string.phone_arkluz_timeout -> "Localized timeout"
                R.string.phone_tracking_processing_error -> "Processing: %1\$s"
                R.string.phone_tracking_stopped_positions_retained -> "Retained: %1\$d"
                else -> error("Unexpected resource: $id")
            }
        }
        assertEquals(
            "Stored: Localized timeout",
            localizedLiveTrackingMessage("GPS stored for retry: Arkluz did not respond in time. Try again.", resources),
        )
        assertEquals("Server detail", localizedLiveTrackingMessage("Server detail", resources))
        assertEquals(
            "Processing: Localized timeout",
            localizedLiveTrackingMessage(
                "Tracking data could not be processed: Arkluz did not respond in time. Try again.",
                resources,
            ),
        )
        assertEquals("Retained: 3", localizedLiveTrackingMessage("Stopped; 3 positions retained for retry", resources))
    }

    @Test
    fun aFailureIsRecognisedInEveryLanguage() {
        val failures = listOf("send", "download", "delete", "save").map { "live_tracking_${it}_failed_value" }
        listOf("values", "values-de", "values-es", "values-fr", "values-it", "values-pl").forEach { folder ->
            val strings = File("src/main/res/$folder/strings.xml").readText()
            failures.forEach { name ->
                val template = Regex("<string name=\"$name\">\"?(.*?)\"?</string>").find(strings)!!.groupValues[1]
                assertTrue("$folder/$name", template.format("timeout").isMadeFrom(template))
                assertFalse("$folder/$name", "Position sent".isMadeFrom(template))
            }
        }
        assertFalse("Anything".isMadeFrom("%1\$s"))
    }

    @Test
    fun mapsKnownStatusesWithoutAlteringTheInternalStatus() {
        assertEquals(
            R.string.tracking_notification_waiting_for_gps_fix,
            liveTrackingMessageResource("Waiting for GPS fix"),
        )
        assertEquals(
            R.string.tracking_notification_waiting_for_gps_confirmation,
            liveTrackingMessageResource("Waiting for GPS confirmation"),
        )
        assertEquals(R.string.tracking_notification_tracking_active, liveTrackingMessageResource("Tracking active"))
        assertNull(liveTrackingMessageResource("A message from the server"))
    }
}
