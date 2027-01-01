package com.glancemap.glancemapcompanionapp.map.gestures

import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeature
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureKind
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureQuery
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureType
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.trailcore.geo.GeoPoint
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class PhoneMapCheckpointPickTest {
    private val tap = PhoneMapCoordinate(45.0, 6.0)
    private val summit = GeoPoint(45.0001, 6.0001)
    private val picks = mutableListOf<String>()

    @Test
    fun aNamedPointUnderTheFingerBecomesTheCheckpoint() =
        runTest {
            val pick = pick(found = feature(PhoneOfflineMapFeatureKind.POINT))

            pick.tap(tap)
            pick.featureTap(query())
            runCurrent()
            advanceTimeBy(1_000)

            assertEquals(listOf("named Mont Joly ${phoneMapFeaturePlaceId(summit)}"), picks)
        }

    @Test
    fun aRoadOrNothingNamedKeepsTheTappedSpot() =
        runTest {
            listOf(feature(PhoneOfflineMapFeatureKind.LINE), null).forEach { found ->
                picks.clear()
                val pick = pick(found)
                pick.tap(tap)
                pick.featureTap(query())
                runCurrent()
                assertEquals(listOf("point 45.0,6.0"), picks)
            }
        }

    @Test
    fun withoutALookupTheTappedSpotIsUsedAfterAShortWait() =
        runTest {
            val pick = pick(found = feature(PhoneOfflineMapFeatureKind.POINT))

            pick.tap(tap)
            runCurrent()
            assertEquals(emptyList<String>(), picks)
            advanceTimeBy(700)

            assertEquals(listOf("point 45.0,6.0"), picks)
        }

    @Test
    fun theOnlineMapPicksTheSpotAtOnce() =
        runTest {
            val pick = pick(found = feature(PhoneOfflineMapFeatureKind.POINT), tappable = false)

            pick.tap(tap)

            assertEquals(listOf("point 45.0,6.0"), picks)
        }

    @Test
    fun aPoiMarkerWinsOverThePlainTapUnderIt() =
        runTest {
            val pick = pick(found = null)

            pick.tap(tap)
            pick.pickPoi(GeoPoint(45.0, 6.0), "Refuge", "poi/file/1")
            advanceTimeBy(1_000)

            assertEquals(listOf("named Refuge poi/file/1"), picks)
        }

    @Test
    fun nothingIsPickedOncePickingHasEnded() =
        runTest {
            var picking = true
            val pick = pick(found = null).also { it.picking = { picking } }

            pick.tap(tap)
            picking = false
            advanceTimeBy(1_000)

            assertEquals(emptyList<String>(), picks)
        }

    private fun TestScope.pick(
        found: PhoneOfflineMapFeature?,
        tappable: Boolean = true,
    ) = PhoneMapCheckpointPick(this, identify = { found }, nowMillis = { testScheduler.currentTime }).also {
        it.picking = { true }
        it.featuresTappable = { tappable }
        it.selectPoint = { point -> picks += "point ${point.latitude},${point.longitude}" }
        it.selectNamed = { _, name, id -> picks += "named $name $id" }
    }

    private fun feature(kind: PhoneOfflineMapFeatureKind) =
        PhoneOfflineMapFeature(
            kind = kind,
            type = PhoneOfflineMapFeatureType.PEAK,
            name = "Mont Joly",
            location = summit,
            elevationMeters = 2_525,
        )

    private fun query(): PhoneOfflineMapFeatureQuery {
        val file = File("test.map")
        return PhoneOfflineMapFeatureQuery(file, tap, zoom = 15, tileSizePx = 256, toleranceMeters = 30.0)
    }
}
