package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneHikeCheckpointCalloutTest {
    private val model = PhoneHikeRouteModel(hikeRoute())

    @Test
    fun aheadMeasuresDistanceClimbAndTimeFromYourPosition() {
        val target = checkpoint(1, .5)
        val plan = PhoneHikePlan(model.route.id, checkpoints = listOf(target))
        val here = requireNotNull(model.position(0, .5))
        val there = requireNotNull(model.position(1, .5))

        val callout = requireNotNull(model.checkpointCallout(plan, target.id, here))

        assertEquals(PhoneHikeCheckpointCalloutState.AHEAD, callout.state)
        assertEquals(1, callout.number)
        assertEquals(there.distanceMeters - here.distanceMeters, callout.distanceMeters, .01)
        val climb = requireNotNull(there.ascentMeters) - requireNotNull(here.ascentMeters)
        val descent = requireNotNull(there.descentMeters) - requireNotNull(here.descentMeters)
        assertEquals(climb, callout.ascentMeters!!, .01)
        assertEquals(descent, callout.descentMeters!!, .01)
        assertEquals(there.elapsedSeconds - here.elapsedSeconds, callout.seconds!!, .01)
        assertEquals(0, callout.includedStopMinutes)
        assertEquals(there.elevationMeters, callout.elevationMeters)
    }

    @Test
    fun stopsBetweenYouAndTheCheckpointAddTimeButItsOwnStopDoesNot() {
        val stopOnTheWay = checkpoint(0, .75, stopMinutes = 15)
        val target = checkpoint(1, .5, stopMinutes = 30)
        val plan = PhoneHikePlan(model.route.id, checkpoints = listOf(target, stopOnTheWay))
        val here = requireNotNull(model.position(0, .5))
        val there = requireNotNull(model.position(1, .5))

        val callout = requireNotNull(model.checkpointCallout(plan, target.id, here))

        assertEquals(2, callout.number)
        assertEquals(15, callout.includedStopMinutes)
        assertEquals(there.elapsedSeconds - here.elapsedSeconds + 15 * 60.0, callout.seconds!!, .01)
    }

    @Test
    fun aCheckpointBehindYouIsPassed() {
        val target = checkpoint(0, .25)
        val plan = PhoneHikePlan(model.route.id, checkpoints = listOf(target))
        val here = requireNotNull(model.position(1, .25))
        val there = requireNotNull(model.position(0, .25))

        val callout = requireNotNull(model.checkpointCallout(plan, target.id, here))

        assertEquals(PhoneHikeCheckpointCalloutState.PASSED, callout.state)
        assertEquals(here.distanceMeters - there.distanceMeters, callout.distanceMeters, .01)
        assertNull(callout.seconds)
    }

    @Test
    fun standingOnTheCheckpointStillCountsAsAhead() {
        val target = checkpoint(0, .5)
        val plan = PhoneHikePlan(model.route.id, checkpoints = listOf(target))
        val there = requireNotNull(model.position(0, .5))

        val callout = requireNotNull(model.checkpointCallout(plan, target.id, there))

        assertEquals(PhoneHikeCheckpointCalloutState.AHEAD, callout.state)
        assertEquals(0.0, callout.distanceMeters, .01)
    }

    @Test
    fun offTheRouteGivesThePlannedTimeFromTheStart() {
        val firstStop = checkpoint(0, .25, stopMinutes = 10)
        val target = checkpoint(1, .5)
        val plan = PhoneHikePlan(model.route.id, checkpoints = listOf(firstStop, target))
        val there = requireNotNull(model.position(1, .5))

        val callout = requireNotNull(model.checkpointCallout(plan, target.id, current = null))

        assertEquals(PhoneHikeCheckpointCalloutState.OFF_ROUTE, callout.state)
        assertEquals(there.elapsedSeconds + 10 * 60.0, callout.seconds!!, .01)
    }

    @Test
    fun aRemovedCheckpointHasNoCallout() {
        val plan = PhoneHikePlan(model.route.id, checkpoints = listOf(checkpoint(0, .5)))

        assertNull(model.checkpointCallout(plan, "gone", current = null))
    }

    @Test
    fun aTapNearAFlagFindsTheNearestCheckpointWithinTolerance() {
        val near = checkpoint(0, .5)
        val far = checkpoint(1, .5)
        val plan = PhoneHikePlan(model.route.id, checkpoints = listOf(near, far))
        val flag = requireNotNull(model.position(0, .5)).coordinate
        val tap = GeoPoint(flag.latitude + 0.0001, flag.longitude)

        assertEquals(near.id, model.checkpointNear(plan, tap, toleranceMeters = 30.0))
        assertNull(model.checkpointNear(plan, tap, toleranceMeters = 5.0))
        assertNotNull(model.checkpointNear(plan, flag, toleranceMeters = 1.0))
    }
}
