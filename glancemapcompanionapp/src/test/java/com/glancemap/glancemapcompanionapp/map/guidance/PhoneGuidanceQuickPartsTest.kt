package com.glancemap.glancemapcompanionapp.map.guidance

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Straight
import androidx.compose.material.icons.filled.TurnSharpLeft
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.guidance.TrailGuidanceCommand
import com.glancemap.trailcore.guidance.TrailGuidanceInstruction
import com.glancemap.trailcore.guidance.TrailGuidanceMode
import com.glancemap.trailcore.guidance.TrailGuidanceState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneGuidanceQuickPartsTest {
    @Test
    fun followingTurnShowsOnlyWhenItComesSoonAfterTheNextOne() {
        assertEquals(
            TrailGuidanceCommand.RIGHT to 60.0,
            phoneGuidanceFollowingTurn(state(next = 180.0, following = 240.0)),
        )
        assertEquals(
            TrailGuidanceCommand.RIGHT to 150.0,
            phoneGuidanceFollowingTurn(state(next = 100.0, following = 250.0)),
        )
        assertNull(phoneGuidanceFollowingTurn(state(next = 100.0, following = 251.0)))
    }

    @Test
    fun followingTurnIsHiddenWhenItIsAContinueOrGuidanceIsNotFollowing() {
        assertNull(
            phoneGuidanceFollowingTurn(
                state(next = 100.0, following = 150.0, followingCommand = TrailGuidanceCommand.CONTINUE),
            ),
        )
        assertNull(
            phoneGuidanceFollowingTurn(state(next = 100.0, following = 150.0, mode = TrailGuidanceMode.TO_START)),
        )
        assertNull(phoneGuidanceFollowingTurn(state(next = 100.0, following = null)))
    }

    @Test
    fun turnIconFollowsTheNextCommandAndTheGuidanceMode() {
        assertEquals(Icons.Filled.TurnSharpLeft, guidanceTurnIcon(state(nextCommand = TrailGuidanceCommand.SHARP_LEFT)))
        assertEquals(Icons.Filled.Flag, guidanceTurnIcon(state(mode = TrailGuidanceMode.FINISHED)))
        assertEquals(Icons.Filled.Straight, guidanceTurnIcon(state(mode = TrailGuidanceMode.TO_START)))
        assertEquals(Icons.Filled.Straight, guidanceTurnIcon(null))
    }

    private fun instruction(
        command: TrailGuidanceCommand,
        distanceFromStart: Double,
    ) = TrailGuidanceInstruction(
        command = command,
        message = command.name,
        location = GeoPoint(46.0, 11.0),
        trackPointIndex = 1,
        distanceFromStartMeters = distanceFromStart,
        turnAngleDegrees = null,
    )

    private fun state(
        next: Double? = 100.0,
        following: Double? = null,
        nextCommand: TrailGuidanceCommand = TrailGuidanceCommand.LEFT,
        followingCommand: TrailGuidanceCommand = TrailGuidanceCommand.RIGHT,
        mode: TrailGuidanceMode = TrailGuidanceMode.FOLLOW_ROUTE,
    ) = TrailGuidanceState(
        active = true,
        mode = mode,
        trackTitle = "Route",
        nextInstruction = instruction(nextCommand, 1_000.0),
        distanceToInstructionMeters = next,
        distanceToStartMeters = null,
        bearingToStartDegrees = null,
        distanceToRouteMeters = null,
        bearingToRouteDegrees = null,
        distanceRemainingMeters = null,
        routeProgressFraction = null,
        offRoute = false,
        followingInstruction = following?.let { instruction(followingCommand, 1_100.0) },
        distanceToFollowingInstructionMeters = following,
    )
}
