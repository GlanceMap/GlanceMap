package com.glancemap.glancemapcompanionapp.library

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.phoneGpxFolderFile
import com.glancemap.glancemapcompanionapp.map.gpx.phoneGpxFolderTrackItem
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The details of a planned route keep the Hike | Bike switch; every kind of recording has its real time instead. */
@RunWith(AndroidJUnit4::class)
class PhoneLibraryRecordingDetailsUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private val organization = mutableStateOf(PhoneLibraryOrganization().withPresetFolders())
    private val file by lazy { File(compose.activity.cacheDir, "recording-details-test.gpx") }

    @After
    fun deleteFile() {
        file.delete()
    }

    @Test
    fun aPlannedRouteKeepsTheSwitch() {
        show(PhoneLibraryItem.Gpx(libraryTestRoute()))
        compose.onNodeWithTag("library-classify-HIKE").assertIsSelected()
        compose.onNodeWithTag("library-details-recorded-time").assertDoesNotExist()
        compose.onNodeWithTag("library-recording-activity").assertDoesNotExist()
    }

    @Test
    fun aSavedRecordingShowsItsRecordedTimeAndCorrectsItsActivityOnASmallLine() {
        val route = libraryTestRoute()
        val summary = route.summary.copy(recordedDurationSeconds = RECORDED_SECONDS)
        val item = PhoneLibraryItem.Gpx(route.copy(isRecording = true, summary = summary))
        show(item)
        assertRecordingThenCorrectToBike(item)
    }

    @Test
    fun aRecordingInTheGpxFolderIsShownTheSameWithItsStatisticsAndActions() {
        file.writeText(RECORDED_HIKE)
        val source = phoneGpxFolderFile("hike.gpx", isFile = true, documentUri = Uri.fromFile(file).toString())
        val track = phoneGpxFolderTrackItem(requireNotNull(source)) { file.inputStream() }
        val item = summarised(PhoneLibraryItem.FolderGpx(requireNotNull(track)))
        show(item)
        assertRecordingThenCorrectToBike(item)
        assertStatisticsAndActions()
    }

    @Test
    fun aRecordingReceivedFromTheWatchIsShownTheSame() {
        file.writeText(RECORDED_HIKE)
        val item = summarised(PhoneLibraryItem.ReceivedGpx(file, file.length(), file.lastModified()))
        show(item)
        assertRecordingThenCorrectToBike(item)
        assertStatisticsAndActions()
    }

    @Test
    fun aBikeRideReceivedFromTheWatchStartsAsBike() {
        file.writeText(RECORDED_HIKE.replace("HIKE", "BIKE"))
        show(summarised(PhoneLibraryItem.ReceivedGpx(file, file.length(), file.lastModified())))
        val line = compose.onNodeWithTag("library-recording-activity")
        line.assertTextEquals(activityLine(R.string.library_activity_bike))
    }

    private fun assertRecordingThenCorrectToBike(item: PhoneLibraryItem) {
        val recorded = label(R.string.library_route_recorded_time, "1 h 16")
        compose.onNodeWithTag("library-details-recorded-time").assertTextEquals(recorded)
        compose.onNodeWithTag("library-classify-HIKE").assertDoesNotExist()
        val line = compose.onNodeWithTag("library-recording-activity")
        line.assertHeightIsAtLeast(48.dp).assertTextEquals(activityLine(R.string.library_activity_hike))

        line.performClick()
        compose.onNodeWithTag("library-recording-activity-HIKE").assertIsSelected()
        compose.onNodeWithTag("library-recording-activity-BIKE").assertIsNotSelected().performClick()

        compose.runOnIdle { assertEquals(PhoneLibraryActivity.BIKE, organization.value.entry(item).activity) }
        line.assertTextEquals(activityLine(R.string.library_activity_bike))
        compose.onNodeWithTag("library-details-recorded-time").assertTextEquals(recorded)
        compose.onNodeWithTag("library-recording-activity-BIKE").assertDoesNotExist()
    }

    /** The statistics are read from the file, so they appear a moment later. */
    private fun assertStatisticsAndActions() {
        val title = label(R.string.activity_details_title)
        compose.waitUntil(STATISTICS_TIMEOUT_MS) { compose.onAllNodesWithText(title).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("library-details-snap-trails").performScrollTo().assertExists()
        compose.onNodeWithText(label(R.string.health_connect_send)).performScrollTo().assertExists()
    }

    private fun summarised(item: PhoneLibraryItem): PhoneLibraryItem =
        runBlocking {
            val key = requireNotNull(item.summaryKey(organization.value))
            val summaries = calculatePhoneLibrarySummaries(listOf(key to item), mutableMapOf(), PhoneMapGpxSettings())
            item.withSummary(summaries[item.key])
        }

    private fun show(item: PhoneLibraryItem) {
        val choices =
            PhoneLibraryOrganizationActions(
                onActivity = { changed, activity -> organization.value = organization.value.classify(changed, activity) },
            )
        compose.setContent {
            MaterialTheme {
                LibraryItemDetails(
                    item = item,
                    actions = libraryTestActions().copy(organization = choices, onSnapToTrails = { _, _ -> }),
                    onOpenOfflineMap = {},
                    onDismiss = {},
                    organization = organization.value,
                )
            }
        }
    }

    private fun activityLine(activity: Int) = label(R.string.library_recording_activity, label(activity))

    private fun label(
        resource: Int,
        vararg arguments: Any,
    ) = compose.activity.getString(resource, *arguments)

    private companion object {
        const val RECORDED_SECONDS = 4_560.0
        const val STATISTICS_TIMEOUT_MS = 10_000L

        val RECORDED_HIKE =
            """
            <gpx version="1.1" xmlns:gmap="https://glancemap.app/gpx/extensions/1">
              <metadata><extensions>
                <gmap:activityType>recording</gmap:activityType>
                <gmap:activityProfile>HIKE</gmap:activityProfile>
                <gmap:durationSeconds>4560</gmap:durationSeconds>
              </extensions></metadata>
              <trk><trkseg>
                <trkpt lat="46.0" lon="11.0"><ele>400</ele><time>2026-01-01T10:00:00Z</time></trkpt>
                <trkpt lat="46.01" lon="11.0"><ele>520</ele><time>2026-01-01T10:38:00Z</time></trkpt>
                <trkpt lat="46.02" lon="11.0"><ele>450</ele><time>2026-01-01T11:16:00Z</time></trkpt>
              </trkseg></trk>
            </gpx>
            """.trimIndent()
    }
}
