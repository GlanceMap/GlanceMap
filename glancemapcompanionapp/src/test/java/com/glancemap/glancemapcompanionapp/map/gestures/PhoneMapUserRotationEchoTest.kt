package com.glancemap.glancemapcompanionapp.map.gestures

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapUserRotationEchoTest {
    @Test
    fun aStateThatLagsBehindTheFingersDoesNotTurnTheMapBack() {
        val echo = PhoneMapUserRotationEcho()
        listOf(10f, 11f, 12f).forEach(echo::onUserBearingReported)
        echo.onUserBearingReported(12.3f) // the final bearing, reported at release
        assertTrue("The release render still holds an older report", echo.isStale(10f))
        assertTrue("The same lagging state can be applied twice", echo.isStale(10f))
        assertTrue(echo.isStale(11f))
        assertFalse("A state that already moved past a report does not hold it again", echo.wouldBeStale(10f))
        assertFalse("The final bearing applies", echo.isStale(12.3f))
        assertFalse("Once caught up, an older bearing is a new request", echo.isStale(11f))
    }

    @Test
    fun aBearingWithinTheSyncToleranceOfTheFinalReportCountsAsCaughtUp() {
        val echo = PhoneMapUserRotationEcho()
        echo.onUserBearingReported(20f)
        echo.onUserBearingReported(20.3f)
        assertFalse("Applying 20° next to 20.3° needs no visible turn", echo.isStale(20f))
        assertTrue(echo.needsFinalReport(20.3f))
    }

    @Test
    fun programmaticBearingsStillApply() {
        val echo = PhoneMapUserRotationEcho()
        listOf(40f, 45f, 50f).forEach(echo::onUserBearingReported)
        assertFalse("North-up, compass or a camera command is not an echo", echo.isStale(0f))
        assertFalse("The reports are dropped after a new request", echo.wouldBeStale(40f))
        assertFalse(echo.isStale(40f))
    }

    @Test
    fun aStateThatNeverGotTheRotationTurnsBackAsBefore() {
        val echo = PhoneMapUserRotationEcho()
        listOf(31f, 32f, 33f).forEach(echo::onUserBearingReported)
        assertFalse("The pre-gesture bearing is not tracked, so it still applies", echo.isStale(30f))
    }

    @Test
    fun bearingsWrapAroundNorth() {
        val echo = PhoneMapUserRotationEcho()
        listOf(359f, 0.8f, 2f).forEach(echo::onUserBearingReported)
        assertTrue(echo.isStale(-1f))
        assertTrue(echo.isStale(360.8f))
        assertFalse(echo.isStale(2f))
    }

    @Test
    fun theFinalBearingIsReportedOnlyWhenItDiffersFromTheLastReport() {
        val echo = PhoneMapUserRotationEcho()
        assertTrue(echo.needsFinalReport(5f))
        echo.onUserBearingReported(5f)
        assertFalse(echo.needsFinalReport(365f))
        assertTrue(echo.needsFinalReport(5.2f))
    }
}
