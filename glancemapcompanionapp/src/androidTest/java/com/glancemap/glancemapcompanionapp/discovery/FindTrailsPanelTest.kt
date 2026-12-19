package com.glancemap.glancemapcompanionapp.discovery

import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.glancemap.glancemapcompanionapp.filepicker.CompanionHomeArea
import com.glancemap.glancemapcompanionapp.filepicker.CompanionMenuActions
import com.glancemap.glancemapcompanionapp.filepicker.CompanionMenuState
import com.glancemap.glancemapcompanionapp.filepicker.CompanionNavigationDrawer
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.IOException

class FindTrailsPanelTest {
    @get:Rule val compose = createComposeRule()

    private val events = mutableListOf<String>()
    private val provider = LakeWalkProvider()
    private val saved = mutableMapOf<String, String>()
    private var online = true
    private val expanded = mutableStateOf(false)

    @Test
    fun aListedTrailOpensSavesAndOffersWhatComesNext() {
        val model = show { Panel(it) }
        compose.runOnIdle { model.showArea(area) }
        compose.onNodeWithText("Trails in this area").assertIsDisplayed()
        compose.onNodeWithText("Lake walk").performClick()

        compose.onNodeWithText("Length").assertIsDisplayed()
        compose.onNodeWithText("Climb").assertIsDisplayed()
        compose.onNodeWithText("Save to Library").performClick()
        compose.onNodeWithText("Saved to your Library").assertIsDisplayed()
        compose.onNodeWithText("Open in Activity").performScrollTo().performClick()
        compose.onNodeWithText("Send to Watch").performScrollTo().performClick()
        compose.onNodeWithText("Show in Library").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("open:route", "send:route", "library"), events) }

        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Trails in this area").assertIsDisplayed()
    }

    @Test
    fun moreInfoShowsConditionsAndTheSource() {
        val model = show { Panel(it) }
        compose.runOnIdle { model.openTrail(lakeWalk, 100.0) }
        compose.onNodeWithText("More info").performClick()
        compose.runOnIdle {
            assertEquals(listOf("more"), events)
            expanded.value = true
        }
        compose.onNodeWithText("Conditions").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Hardest part").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("View source").assertIsDisplayed()
    }

    @Test
    fun problemsSayWhatToDoNext() {
        val model = show { Panel(it) }
        compose.runOnIdle { model.showArea(TrailMapView(area.center, 90_000.0)) }
        compose.onNodeWithText("Zoom in to see trails").assertIsDisplayed()
        compose.onNodeWithText("Zoom in").performClick()

        provider.failing = true
        compose.runOnIdle { model.showArea(area) }
        compose.onNodeWithText("Trails can’t be loaded").assertIsDisplayed()

        online = false
        compose.onNodeWithText("Try again").performClick()
        compose.onNodeWithText("You’re offline").assertIsDisplayed()
        compose.onNodeWithText("Open Library").performClick()

        online = true
        provider.failing = false
        provider.empty = true
        compose.onNodeWithText("Try again").performClick()
        compose.onNodeWithText("No marked trails here").assertIsDisplayed()
        compose.onNodeWithText("Search a place").performClick()
        compose.runOnIdle { assertEquals(listOf("zoom", "library", "search"), events) }
    }

    @Test
    fun aTrailBeingSavedCannotBeSavedTwice() {
        val walk = lakeWalk.copy(geometry = lakeLine, geometryComplete = true)
        compose.setContent {
            MaterialTheme {
                TrailDetails(
                    OpenTrailState(walk, loading = false, saving = true),
                    savedRouteId = null,
                    display = FindTrailsDisplay(isMetric = true, expanded = false),
                    edits = TrailDetailsEdits({}, {}, {}),
                    actions = actions(),
                )
            }
        }
        compose.onNodeWithText("Save to Library").assertIsNotEnabled()
    }

    @Test
    fun theLeftMenuOpensFindTrails() {
        var destination: CompanionHomeArea? = null
        compose.setContent {
            MaterialTheme {
                CompanionNavigationDrawer(
                    DrawerState(DrawerValue.Open),
                    CompanionMenuState(CompanionHomeArea.MAP, false),
                    CompanionMenuActions({ destination = it }, {}, {}, {}),
                ) {}
            }
        }
        compose.onNodeWithText("Find trails").performClick()
        compose.runOnIdle { assertEquals(CompanionHomeArea.FIND_TRAILS, destination) }
    }

    private fun show(content: @Composable (FindTrailsViewModel) -> Unit): FindTrailsViewModel {
        val model =
            FindTrailsViewModel(
                FindTrailsDependencies(
                    repository = TrailDiscoveryRepository(provider),
                    isOnline = { online },
                    savedRoutes = { saved.toMap() },
                    libraryChanges = emptyFlow(),
                    save = { saved[it.id] = "route" },
                ),
            )
        compose.setContent { MaterialTheme { content(model) } }
        return model
    }

    @Composable
    private fun Panel(model: FindTrailsViewModel) = FindTrailsPanel(model, FindTrailsDisplay(isMetric = true, expanded = expanded.value), actions())

    private fun actions() =
        FindTrailsPanelActions(
            onClose = { events += "close" },
            onSearchPlace = { events += "search" },
            onZoomIn = { events += "zoom" },
            onOpenLibrary = { events += "library" },
            onMoreInfo = { events += "more" },
            onOpenRoute = { events += "open:$it" },
            onSendRoute = { events += "send:$it" },
        )

    private class LakeWalkProvider : PublishedTrailProvider {
        var failing = false
        var empty = false

        override suspend fun discover(query: TrailDiscoveryQuery): TrailSearchResult {
            if (failing) throw IOException("fixture")
            val found = FoundTrail(lakeWalk, listOf(lakeLine.map { it.location }))
            return TrailSearchResult(listOf(found).filterNot { empty })
        }

        override suspend fun detail(
            trail: PublishedTrail,
            heights: Boolean,
        ) = trail.copy(geometry = lakeLine, geometryComplete = true, difficulty = TrailDifficulty.MOUNTAIN)
    }

    private companion object {
        val area = TrailMapView(GeoPoint(46.0, 7.0), 5000.0)
        val lakeWalk =
            PublishedTrail(
                "fixture",
                "Lake walk",
                TrailSource("Waymarked Trails", "1", "https://example.org", "©", "ODbL"),
            )
        val lakeLine =
            listOf(TrailPoint(GeoPoint(46.0, 7.0), 1000.0), TrailPoint(GeoPoint(46.02, 7.0), 1200.0))
    }
}
