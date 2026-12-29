package com.glancemap.trailcore.guidance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrailGuidanceEtaTest {
    @Test
    fun aRideClimbsAsSlowlyWithTheLuggageOnTheBikeAsInTheBackpack() {
        val light = TrailGuidanceEtaConfig(flatSpeedMps = 4.2, activityProfile = "BIKE", backpackWeightKg = 8.0)
        val allInTheBackpack = light.copy(backpackWeightKg = 20.0)
        val both = light.copy(luggageWeightKg = 12.0)

        assertEquals(climbSpeed(allInTheBackpack), climbSpeed(both), 1e-9)
        assertTrue(climbSpeed(both) < climbSpeed(light))
    }

    private fun climbSpeed(config: TrailGuidanceEtaConfig): Double {
        val grade = 0.03
        return applyBikePhysicsSpeedAdjustment(config.flatSpeedMps, grade, config)
    }
}
