package com.glancemap.glancemapcompanionapp.discovery

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.core.content.edit
import androidx.test.platform.app.InstrumentationRegistry
import com.glancemap.glancemapcompanionapp.filepicker.CompanionHomeArea
import com.glancemap.glancemapcompanionapp.filepicker.CompanionMenuActions
import com.glancemap.glancemapcompanionapp.filepicker.CompanionMenuState
import com.glancemap.glancemapcompanionapp.filepicker.CompanionNavigationDrawer
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.RouteLibrarySummary
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
        compose.onNodeWithText("Lake walk").performClick()

        compose.onNodeWithTag("trail-numbers").assertIsDisplayed()
        compose.onNodeWithContentDescription("Elevation profile").assertExists()
        compose.onNodeWithContentDescription("Save to Library").performClick()
        compose.onNodeWithText("Saved to your Library").assertIsDisplayed()
        compose.onNodeWithText("Open in Activity").performClick()
        compose.onNodeWithText("Trip Plan").performClick()
        compose.onNodeWithTag("hike-plan-trip-create").performClick()
        compose.onNodeWithContentDescription("Send to Watch").performClick()
        compose.onNodeWithText("Show in Library").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("open:route", "trip:1:route", "send:route", "library"), events) }

        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Lake walk").assertIsDisplayed()
    }

    @Test
    fun aFilterShowsItsValueAndCanBeCleared() {
        val model = show { Panel(it) }
        compose.runOnIdle { model.showArea(area) }
        compose.onNodeWithTag("trail-filter-DIFFICULTY").performClick()
        compose.onNodeWithTag("trail-filter-choices").assertIsDisplayed()
        compose.onNodeWithContentDescription("Alpine route").performClick()
        compose.onNodeWithContentDescription("Difficulty: Alpine").assertIsDisplayed()
        compose.onNodeWithText("No trails match your filters").performScrollTo().assertIsDisplayed()

        compose.onNodeWithText("Clear filters").performScrollTo().performClick()
        compose.onNodeWithText("Lake walk").assertIsDisplayed()
        compose.onNodeWithTag("trail-filter-choices").assertDoesNotExist()
    }

    @Test
    fun loopOrAToBIsTheFirstFilterAndATapOnTheChosenOneShowsBothAgain() {
        val model = show { Panel(it) }
        compose.runOnIdle { model.showArea(area) }
        compose.onNodeWithTag("trail-filter-SHAPE").performClick()
        compose.onNodeWithText("A to B").performClick()
        compose.onNodeWithContentDescription("Loop or A to B: A to B").assertIsDisplayed()
        compose.onNodeWithText("Lake walk").assertExists()
        compose.onNodeWithText("Loop").performClick()
        compose.runOnIdle { assertEquals(true, model.filtering.filters.value.loop) }
        compose.onNodeWithText("No trails match your filters").assertExists()
        compose.onNodeWithTag("trail-filter-choices").onChildren()[0].performClick()
        compose.runOnIdle { assertEquals(TrailFilters(), model.filtering.filters.value) }
    }

    @Test
    fun theSourceFilterShowsWhereSeveralSourcesHaveTrailsAndStaysInReachWithoutAny() {
        val model = show { Panel(it) }
        compose.runOnIdle { model.showArea(area) }
        compose.onNodeWithText("OpenStreetMap", substring = true, useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("trail-filter-SOURCE").performScrollTo().performClick()
        provider.empty = true
        compose.onNodeWithText("OpenStreetMap").performClick()
        compose.runOnIdle {
            assertEquals(setOf(TrailOrigin.OPEN_STREET_MAP), model.filtering.filters.value.sourcesOff)
        }
        compose.onNodeWithText("No trails match your filters").assertExists()
        compose.onNodeWithTag("trail-filters-clear").performClick()
        compose.runOnIdle { assertEquals(TrailFilters(), model.filtering.filters.value) }
    }

    @Test
    fun aRowKeepsItsHeightWhenItsFactsArrive() {
        val answer = CompletableDeferred<Unit>()
        provider.beforeDetail = { answer.await() }
        val model = show { Panel(it) }
        compose.runOnIdle { model.showArea(area) }
        val before = compose.onNodeWithText("Lake walk", substring = true).getUnclippedBoundsInRoot()
        answer.complete(Unit)
        compose.waitUntil(5_000) {
            model.summaries.values.value
                .isNotEmpty()
        }
        val row = compose.onNodeWithText("Lake walk", substring = true)
        row.assert(hasText("A\u00A0to\u00A0B", substring = true)).assert(hasText("climb", substring = true))
        assertEquals(before.height.value, row.getUnclippedBoundsInRoot().height.value, 0.5f)
    }

    @Test
    fun trailsPickedOnTheMapAreListedAloneUntilBack() {
        val model = show { Panel(it) }
        compose.runOnIdle { model.showArea(area) }
        compose.runOnIdle { model.onMap.pick(model.onMap.state.value.trails) }
        compose.onNodeWithText("1 trail here").assertIsDisplayed()
        compose.onNodeWithTag("trail-filter-SHAPE").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithTag("trail-filter-SHAPE").assertIsDisplayed()
    }

    @Test
    fun theClearButtonLinesUpWithTheListAndKeepsItsTouchArea() {
        val model = show { Panel(it) }
        compose.runOnIdle {
            model.showArea(area)
            model.filtering.change(TrailFilters(distanceMeters = TrailRange(max = 5_000.0)))
        }
        val button = compose.onNodeWithTag("trail-filters-clear").getUnclippedBoundsInRoot()
        val chip = compose.onNodeWithTag("trail-filter-SHAPE").getUnclippedBoundsInRoot()
        assertEquals(48f, button.width.value, 0.5f)
        // The panel's margin is 16 dp and the icon starts 12 dp into the button.
        assertEquals(4f, button.left.value, 0.5f)
        assertEquals(button.right.value, chip.left.value, 0.5f)
    }

    @Test
    fun ownNumbersCanBeWritten() {
        val model = show { Panel(it) }
        compose.runOnIdle { model.showArea(area) }
        compose.onNodeWithTag("trail-filter-DISTANCE").performClick()
        compose.onNodeWithTag("trail-filter-own").performClick()
        compose.onNodeWithText("From").performTextInput("15")
        compose.onNodeWithText("To").performTextInput("7")
        compose.onNodeWithText("OK").performClick()
        compose.onNodeWithText("“To” has to be a larger number than “From”.").assertIsDisplayed()
        compose.onNodeWithText("To").performTextReplacement("20.5")
        compose.onNodeWithText("OK").performClick()
        compose.runOnIdle {
            assertEquals(TrailRange(15_000.0, 20_500.0), model.filtering.filters.value.distanceMeters)
        }
    }

    @Test
    fun moreInfoShowsConditionsAndTheSourceAndClosesAgain() {
        val model = show { Panel(it) }
        compose.runOnIdle { model.openTrail(lakeWalk, 100.0) }
        val control = compose.onNodeWithTag("trail-more")
        control.performScrollTo().assertTextEquals("More info").assert(hasStateDescription("Collapsed"))
        compose.onNodeWithText("Conditions").assertDoesNotExist()

        control.performClick()
        control.performScrollTo().assertTextEquals("Less info").assert(hasStateDescription("Expanded"))
        compose.onNodeWithText("Hardest part").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Conditions").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("View source").performScrollTo().assertIsDisplayed()

        control.performScrollTo().performClick()
        compose.onNodeWithText("Conditions").assertDoesNotExist()
        compose.onNodeWithTag("trail-numbers").assertIsDisplayed()
        control.performScrollTo().assertTextEquals("More info")
        compose.runOnIdle { assertEquals(listOf("more", "less"), events) }
    }

    @Test
    fun problemsSayWhatToDoNext() {
        val model = show { Panel(it) }
        compose.runOnIdle { model.showArea(TrailMapView(area.center, 90_000.0)) }
        compose.onNodeWithText("Zoom in to see trails").assertIsDisplayed()
        compose.onNodeWithText("Pick on map").performClick()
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
        compose.runOnIdle { assertEquals(listOf("pick", "zoom", "library", "search"), events) }
    }

    @Test
    fun theTabMenuLooksForAnotherPlaceEvenFromAnOpenTrail() {
        val model = show { Panel(it) }
        compose.runOnIdle {
            model.showArea(area)
            model.openTrail(lakeWalk, 100.0)
        }
        compose.runOnIdle { model.placePick.ask(TrailPlaceWay.SEARCH) }
        compose.runOnIdle {
            assertEquals(listOf("search"), events)
            assertNull(model.open.value)
            assertNull(model.placePick.asked)
        }
        compose.runOnIdle { model.placePick.ask(TrailPlaceWay.PICK) }
        compose.runOnIdle { assertEquals(listOf("search", "pick"), events) }
    }

    @Test
    fun aLowPanelKeepsItsWordsAndPutsTheButtonsInOneRow() {
        val model = show { Box(Modifier.size(360.dp, 230.dp)) { Panel(it) } }
        compose.runOnIdle { model.showArea(TrailMapView(area.center, 90_000.0)) }
        compose.onNodeWithTag("trails-message-icon").assertDoesNotExist()
        compose.onNodeWithText("Zoom in to see trails").assertIsDisplayed()
        compose.onNodeWithText("This area is too large to show its trails.").assertIsDisplayed()
        val tops = listOf("Zoom in", "Search a place", "Pick on map").map { bounds(it).top.value }
        assertEquals(tops[0], tops[1], 0.5f)
        assertEquals(tops[0], tops[2], 0.5f)
    }

    @Test
    fun longButtonsWrapAndStayFullyTouchable() {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(328.dp)) {
                    TrailButtons(listOf("Ort suchen und anzeigen" to {}, "Auf der Karte wählen" to {}))
                }
            }
        }
        val first = bounds("Ort suchen und anzeigen")
        val second = bounds("Auf der Karte wählen")
        assertEquals(40f, first.height.value, 0.5f)
        assertEquals(48f, second.top.value - first.top.value, 0.5f)
    }

    private fun bounds(button: String) = compose.onNodeWithText(button).getUnclippedBoundsInRoot()

    @Test
    fun aTrailBeingSavedCannotBeSavedTwice() {
        val walk = lakeWalk.copy(geometry = lakeLine, geometryComplete = true)
        compose.setContent {
            MaterialTheme {
                TrailDetails(
                    OpenTrailState(walk, loading = false, saving = true),
                    savedRouteId = null,
                    display = FindTrailsDisplay(isMetric = true, expanded = false),
                    edits = TrailDetailsEdits({}, {}, {}, {}),
                    actions = actions(),
                )
            }
        }
        compose.onNodeWithContentDescription("Save to Library").assertIsNotEnabled()
        compose.onNodeWithText("Open in Activity").assertIsNotEnabled()
        compose.onNodeWithText("Trip Plan").assertIsNotEnabled()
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
                    library =
                        TrailLibraryAccess(
                            savedRoutes = { saved.toMap() },
                            changes = emptyFlow(),
                            save = { saved[it.id] = "route" },
                            route = { route },
                        ),
                    filters = TrailFilterPreferences(emptyPreferences()),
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
            onPickPlace = { events += "pick" },
            onZoomIn = { events += "zoom" },
            onOpenLibrary = { events += "library" },
            onMoreInfo = {
                events += if (it) "more" else "less"
                expanded.value = it
            },
            onHike = { route, trip -> events += (trip?.let { "trip:${it.days}:" } ?: "open:") + route.id },
            onSendRoute = { events += "send:$it" },
        )

    private fun emptyPreferences() =
        InstrumentationRegistry
            .getInstrumentation()
            .targetContext
            .getSharedPreferences("find_trails_panel_test", Context.MODE_PRIVATE)
            .also { it.edit(commit = true) { clear() } }

    private class LakeWalkProvider : PublishedTrailProvider {
        var failing = false
        var empty = false
        var beforeDetail: suspend () -> Unit = {}

        override suspend fun discover(query: TrailDiscoveryQuery): TrailSearchResult {
            if (failing) throw IOException("fixture")
            val found = FoundTrail(lakeWalk, listOf(lakeLine.map { it.location }))
            return TrailSearchResult(listOf(found).filterNot { empty })
        }

        override suspend fun detail(
            trail: PublishedTrail,
            heights: Boolean,
        ): PublishedTrail {
            beforeDetail()
            return trail.copy(geometry = lakeLine, geometryComplete = true, difficulty = TrailDifficulty.MOUNTAIN)
        }
    }

    private companion object {
        val area = TrailMapView(GeoPoint(46.0, 7.0), 5000.0)
        val route =
            RouteLibraryRoute(
                "route",
                "Lake walk",
                "route.gpx",
                1L,
                RouteLibrarySummary(2_200.0, 200.0, 0.0, 3_000.0, 0, 1_100.0, 100.0),
            )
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
