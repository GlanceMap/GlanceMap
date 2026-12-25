package com.glancemap.glancemapwearos.domain.sensors

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@Suppress("LargeClass") // Keeps the integrity replay and concurrent lifecycle regressions together.
class FusedHeadingIntegrityEngineTest {
    @Test
    fun severeMagneticInterferenceUsesTheConfiguredHardLimits() {
        for ((fieldUt, severe) in listOf(9.9f to true, 10f to false, 120f to false, 120.1f to true)) {
            val engine = integrityEngine()
            assertEquals(severe, engine.onMagneticField(fieldUt, 1_000L).severeMagneticInterference)
        }
        val custom =
            FusedHeadingIntegrityEngine(
                relativeSensorAvailable = true,
                magnetometerAvailable = true,
                config = FusedHeadingIntegrityConfig(magneticHardMaximumUt = 250f),
            )
        assertFalse(custom.onMagneticField(200f, 1_000L).severeMagneticInterference)
        assertTrue(custom.onMagneticField(251f, 1_020L).severeMagneticInterference)
    }

    @Test
    fun severeMagneticInterferenceDoesNotSurviveStaleEvidenceOrAReset() {
        val engine = integrityEngine()
        engine.reset(100f, 1_000L, clearSensorEvidence = true)
        assertTrue(engine.onMagneticField(2_000f, 1_000L).severeMagneticInterference)
        val stale = engine.onAbsoluteHeading(FusedAbsoluteHeadingSample(100f, 25f, 180f, 2_001L))
        assertEquals(CompassMagneticQuality.UNKNOWN, stale.magneticQuality)
        assertFalse(stale.severeMagneticInterference)
        val unavailable = engine.onAbsoluteHeading(FusedAbsoluteHeadingSample(100f, 25f, 180f, 4_001L))
        assertEquals(CompassMagneticQuality.UNAVAILABLE, unavailable.magneticQuality)
        assertFalse(unavailable.severeMagneticInterference)
        assertTrue(engine.onMagneticField(2_000f, 4_002L).severeMagneticInterference)
        engine.reset(100f, 4_003L, clearSensorEvidence = true)
        assertFalse(engine.snapshot().severeMagneticInterference)
        val mild = engine.onMagneticField(90f, 4_004L)
        assertEquals(CompassMagneticQuality.INTERFERENCE, mild.magneticQuality)
        assertFalse(mild.severeMagneticInterference)
    }

    @Test
    fun concurrentLifecycleResetsAndSensorEvidenceDoNotCorruptHistory() {
        val engine = integrityEngine()
        val start = CountDownLatch(1)
        val workers = Executors.newFixedThreadPool(3)
        try {
            val operations =
                listOf<(Long) -> Unit>(
                    { at -> engine.reset(0f, at, clearSensorEvidence = true) },
                    { at ->
                        engine.onRelativeHeading(0f, atElapsedMs = at)
                        engine.onMagneticField(42f, atElapsedMs = at)
                    },
                    { at ->
                        engine.onAbsoluteHeading(FusedAbsoluteHeadingSample(0f, 8f, 30f, at))
                        engine.snapshot()
                    },
                )
            val results =
                operations.map { operation ->
                    workers.submit {
                        check(start.await(5, TimeUnit.SECONDS))
                        repeat(10_000) { index -> operation(index * 50L) }
                    }
                }
            start.countDown()
            results.forEach { it.get(10, TimeUnit.SECONDS) }
            engine.reset(32f, 600_000L, clearSensorEvidence = true)
            assertEquals(32f, requireNotNull(engine.snapshot().renderHeadingDeg), ANGLE_TOLERANCE_DEG)
        } finally {
            workers.shutdownNow()
        }
    }

    @Test
    fun normalMagneticWarmupIsNotReportedAsInterference() {
        val replay = Replay(integrityEngine())

        replay.magnetic(42f)
        val snapshot = replay.absolute(headingDeg = 32f)

        assertEquals(CompassTrackingState.ACQUIRING, snapshot.state)
        assertEquals(CompassTrackingReason.RECOVERING, snapshot.reason)
        assertFalse(snapshot.magneticQuality == CompassMagneticQuality.INTERFERENCE)
    }

    @Test
    fun stableAbsoluteAndRelativeEvidenceCompletesAcquisition() {
        val replay = Replay(integrityEngine())

        val snapshot = replay.acquireStableHeading(headingDeg = 32f)

        assertEquals(CompassTrackingState.TRACKING, snapshot.state)
        assertEquals(CompassTrackingReason.STABLE, snapshot.reason)
        assertTrue(snapshot.renderable)
        assertTrue(snapshot.trusted)
        assertEquals(32f, requireNotNull(snapshot.renderHeadingDeg), ANGLE_TOLERANCE_DEG)
        assertTrue(snapshot.relativeWitnessAvailable)
        assertTrue(snapshot.relativeWitnessSupportsHighRate)
        assertFalse(snapshot.relativeWitnessSuppressed)
        assertFalse(snapshot.heldOutput)
    }

    @Test
    fun acquiringDoesNotDisplaceSeedHeadingForAnUnverifiedFirstSample() {
        val engine = integrityEngine()
        engine.reset(
            seedHeadingDeg = 100f,
            atElapsedMs = 1_000L,
            clearSensorEvidence = true,
        )
        val replay = Replay(engine, nowElapsedMs = 1_000L)

        replay.magnetic(42f)
        replay.advance(200L)
        replay.magnetic(42f)
        val snapshot = replay.absolute(headingDeg = 2f)

        assertEquals(CompassTrackingState.ACQUIRING, snapshot.state)
        assertEquals(100f, requireNotNull(snapshot.renderHeadingDeg), ANGLE_TOLERANCE_DEG)
        assertFalse(snapshot.trusted)
        assertTrue(snapshot.heldOutput)
    }

    @Test
    fun unchangedAcquisitionSamplesKeepTheSeedUntilTheStableWindowCompletes() {
        val engine = FusedHeadingIntegrityEngine(relativeSensorAvailable = false, magnetometerAvailable = true)
        engine.reset(seedHeadingDeg = 100f, atElapsedMs = 1_000L, clearSensorEvidence = true)
        val replay = Replay(engine, relativeSensorAvailable = false)
        replay.magnetic(42f)
        replay.advance(200L)

        repeat(20) { index ->
            if (index > 0) replay.advance(20L)
            replay.magnetic(42f)
            val snapshot = replay.absolute(headingDeg = 260f, liveErrorDeg = 25f, conservativeErrorDeg = 180f)

            assertEquals(CompassTrackingState.ACQUIRING, snapshot.state)
            assertTrue(snapshot.heldOutput)
            assertEquals(100f, requireNotNull(snapshot.renderHeadingDeg), ANGLE_TOLERANCE_DEG)
        }

        replay.advance(20L)
        replay.magnetic(42f)
        val acquired = replay.absolute(headingDeg = 260f, liveErrorDeg = 25f, conservativeErrorDeg = 180f)

        assertEquals(CompassTrackingState.TRACKING, acquired.state)
        assertFalse(acquired.heldOutput)
        assertFalse(acquired.trusted)
        assertEquals(103.6f, requireNotNull(acquired.renderHeadingDeg), ANGLE_TOLERANCE_DEG)
    }

    @Test
    fun lowPowerAcquisitionRetainsEnoughSamplesToValidateStableEvidence() {
        val engine = integrityEngine()
        engine.reset(seedHeadingDeg = 100f, atElapsedMs = 1_000L, clearSensorEvidence = true)
        val replay = Replay(engine)
        replay.magnetic(42f)
        replay.advance(200L)

        repeat(7) { index ->
            if (index > 0) replay.advance(200L)
            replay.magnetic(42f)
            replay.relative(0f)
            val snapshot = replay.absolute(260f, 25f, 180f)
            assertEquals(CompassTrackingState.ACQUIRING, snapshot.state)
            assertTrue(snapshot.heldOutput)
            assertEquals(100f, requireNotNull(snapshot.renderHeadingDeg), ANGLE_TOLERANCE_DEG)
        }

        replay.advance(200L)
        replay.magnetic(42f)
        replay.relative(0f)
        val acquired = replay.absolute(260f, 25f, 180f)
        assertEquals(CompassTrackingState.TRACKING, acquired.state)
        assertFalse(acquired.heldOutput)
        assertFalse(acquired.trusted)
    }

    @Test
    fun unavailableWitnessDoesNotShortenUnstableAbsoluteAcquisition() {
        val engine = FusedHeadingIntegrityEngine(relativeSensorAvailable = false, magnetometerAvailable = true)
        engine.reset(seedHeadingDeg = 100f, atElapsedMs = 1_000L, clearSensorEvidence = true)
        val replay = Replay(engine, relativeSensorAvailable = false)
        replay.magnetic(42f)
        replay.advance(200L)

        repeat(25) { index ->
            if (index > 0) replay.advance(20L)
            replay.magnetic(42f)
            replay.absolute(100f + index, 25f, 180f)
        }

        var latest: FusedHeadingIntegritySnapshot? = null
        repeat(60) { index ->
            replay.advance(20L)
            replay.magnetic(42f)
            latest = replay.absolute(124f + (index + 1) * 0.4f, 25f, 180f)
        }

        val acquiring = requireNotNull(latest)
        assertEquals(CompassTrackingState.ACQUIRING, acquiring.state)
        assertFalse(acquiring.trusted)
        assertFalse(acquiring.relativeWitnessAvailable)
    }

    @Test
    fun acquisitionMotionCannotBypassAnIndependentContradiction() {
        val engine = integrityEngine()
        engine.reset(seedHeadingDeg = 100f, atElapsedMs = 1_000L, clearSensorEvidence = true)
        val replay = Replay(engine)
        replay.magnetic(42f)
        replay.advance(200L)
        replay.magnetic(42f)
        replay.relative(0f)
        replay.absolute(100f, liveErrorDeg = 25f, conservativeErrorDeg = 180f)

        repeat(6) { index ->
            replay.advance(200L)
            replay.magnetic(42f)
            replay.relative(0f)
            val snapshot =
                replay.absolute(100f + (index + 1) * 24f, liveErrorDeg = 25f, conservativeErrorDeg = 180f)

            assertTrue(snapshot.heldOutput)
            assertFalse(snapshot.trusted)
            assertEquals(100f, requireNotNull(snapshot.renderHeadingDeg), ANGLE_TOLERANCE_DEG)
        }
    }

    @Test
    fun acquiringWithoutCachedHeadingRendersFirstUsableSample() {
        val replay = Replay(integrityEngine())
        replay.magnetic(42f)
        replay.advance(200L)
        replay.magnetic(42f)

        val snapshot = replay.absolute(headingDeg = 72f)

        assertEquals(CompassTrackingState.ACQUIRING, snapshot.state)
        assertTrue(snapshot.renderable)
        assertEquals(72f, requireNotNull(snapshot.renderHeadingDeg), ANGLE_TOLERANCE_DEG)
        assertFalse(snapshot.heldOutput)
    }

    @Test
    fun weakLargeFusedJumpWithoutRelativeConfirmationIsHeld() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 10f)

        var latest: FusedHeadingIntegritySnapshot? = null
        repeat(12) {
            replay.advance(20L)
            replay.magnetic(42f)
            replay.relative(headingDeg = 0f)
            latest = replay.absolute(headingDeg = 100f, liveErrorDeg = 25f, conservativeErrorDeg = 180f)
            assertEquals(10f, requireNotNull(latest.renderHeadingDeg), ANGLE_TOLERANCE_DEG)
        }

        val snapshot = requireNotNull(latest)
        assertEquals(CompassTrackingState.TRACKING, snapshot.state)
        assertEquals(CompassTrackingReason.ABSOLUTE_RELATIVE_DISAGREEMENT, snapshot.reason)
        assertTrue(snapshot.quarantineActive)
        assertTrue(snapshot.heldOutput)
        assertTrue(snapshot.relativeWitnessSuppressed)
        assertTrue(snapshot.relativeWitnessAvailable)
        assertFalse(snapshot.relativeWitnessSupportsHighRate)
        assertTrue(snapshot.unresolvedIndependentDisagreement)

        replay.advance(20L)
        val sampledAfterSuppression = replay.relative(headingDeg = 12f)

        assertEquals(12f, requireNotNull(sampledAfterSuppression.relativeHeadingDeg), ANGLE_TOLERANCE_DEG)
        assertTrue(sampledAfterSuppression.relativeWitnessAvailable)
        assertTrue(sampledAfterSuppression.relativeWitnessSuppressed)
        assertFalse(sampledAfterSuppression.relativeWitnessSupportsHighRate)
    }

    @Test
    fun lowLiveButPoorConservativeConfidenceCannotAcceptAStationary180DegreeJump() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 0f)

        var latest: FusedHeadingIntegritySnapshot? = null
        repeat(12) {
            replay.advance(20L)
            replay.relative(headingDeg = 0f)
            latest = replay.absolute(headingDeg = 180f, liveErrorDeg = 8f, conservativeErrorDeg = 180f)
            assertEquals(0f, requireNotNull(requireNotNull(latest).renderHeadingDeg), ANGLE_TOLERANCE_DEG)
        }

        val snapshot = requireNotNull(latest)
        assertTrue(snapshot.quarantineActive)
        assertFalse(snapshot.trusted)
        assertFalse(snapshot.relativeWitnessSupportsHighRate)
    }

    @Test
    fun missingConservativeConfidenceRemainsRenderableButNotTrusted() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 0f)

        replay.advance(20L)
        replay.relative(headingDeg = 0f)
        val snapshot = replay.absolute(headingDeg = 4f, liveErrorDeg = 8f, conservativeErrorDeg = null)

        assertEquals(
            4f,
            requireNotNull(snapshot.renderHeadingDeg),
            ANGLE_TOLERANCE_DEG,
        )
        assertTrue(snapshot.renderable)
        assertFalse(snapshot.trusted)
    }

    @Test
    fun agreeingWitnessAllowsResponsiveButBoundedFusedCorrection() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 10f)

        replay.advance(20L)
        replay.magnetic(42f)
        replay.relative(headingDeg = 100f)
        val snapshot = replay.absolute(headingDeg = 100f)

        assertEquals(CompassTrackingState.TRACKING, snapshot.state)
        assertTrue(snapshot.relativeWitnessSupportsHighRate)
        assertEquals(
            MAX_VERIFIED_20_MS_CORRECTION_DEG,
            requireNotNull(snapshot.renderHeadingDeg) - 10f,
            ANGLE_TOLERANCE_DEG,
        )
    }

    @Test
    fun unavailableWitnessUsesBoundedFusedCorrectionWithoutBlockingTracking() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 10f)

        replay.advance(20L)
        replay.witnessUnavailable(horizontalProjection = 0.1f)
        val snapshot = replay.absolute(headingDeg = 100f)

        assertEquals(CompassTrackingState.TRACKING, snapshot.state)
        assertFalse(snapshot.relativeWitnessAvailable)
        assertFalse(snapshot.relativeWitnessSupportsHighRate)
        assertEquals(
            10f + MAX_UNVERIFIED_20_MS_CORRECTION_DEG,
            requireNotNull(snapshot.renderHeadingDeg),
            ANGLE_TOLERANCE_DEG,
        )
    }

    @Test
    fun implausibleLargeFusedStepWithoutFreshWitnessIsHeld() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 0f)

        replay.advance(20L)
        replay.witnessUnavailable(horizontalProjection = 0.9f)
        val snapshot =
            replay.absolute(
                headingDeg = 110f,
                liveErrorDeg = 25f,
                conservativeErrorDeg = 180f,
            )

        assertEquals(CompassTrackingReason.ABSOLUTE_RELATIVE_DISAGREEMENT, snapshot.reason)
        assertTrue(snapshot.quarantineActive)
        assertEquals(110f, snapshot.absoluteStepDeg ?: -1f, ANGLE_TOLERANCE_DEG)
        assertEquals(20L, snapshot.absoluteStepIntervalMs)
        assertEquals(0f, requireNotNull(snapshot.renderHeadingDeg), ANGLE_TOLERANCE_DEG)
    }

    @Test
    fun repeatedIdenticalWeakBadSamplesRemainHeldWithoutARealCorrection() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 0f)

        replay.advance(20L)
        replay.relative(headingDeg = 0f)
        val first = replay.absolute(headingDeg = 180f, liveErrorDeg = 25f, conservativeErrorDeg = 180f)

        replay.advance(20L)
        replay.relative(headingDeg = 0f)
        val second = replay.absolute(headingDeg = 180f, liveErrorDeg = 25f, conservativeErrorDeg = 180f)

        assertEquals(0f, requireNotNull(first.renderHeadingDeg), ANGLE_TOLERANCE_DEG)
        assertEquals(0f, requireNotNull(second.renderHeadingDeg), ANGLE_TOLERANCE_DEG)
        assertTrue(second.quarantineActive)
        assertFalse(second.trusted)
    }

    @Test
    fun magneticInterferenceCannotEraseAnExistingStationaryJumpHold() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 0f)
        replay.advance(20L)
        replay.relative(headingDeg = 0f)
        val held = replay.absolute(headingDeg = 180f, liveErrorDeg = 25f, conservativeErrorDeg = 180f)
        assertTrue(held.heldOutput)

        repeat(75) {
            replay.advance(20L)
            replay.magnetic(2_000f)
            replay.relative(headingDeg = 0f)
            val snapshot = replay.absolute(headingDeg = 180f, liveErrorDeg = 25f, conservativeErrorDeg = 180f)

            assertEquals(CompassTrackingState.DEGRADED, snapshot.state)
            assertEquals(0f, requireNotNull(snapshot.renderHeadingDeg), ANGLE_TOLERANCE_DEG)
            assertTrue(snapshot.heldOutput)
            assertFalse(snapshot.trusted)
        }
    }

    @Test
    fun strongConfidenceCannotAuthorizeAStationaryContradicted180DegreeJump() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 0f)

        repeat(75) {
            replay.advance(20L)
            replay.magnetic(42f)
            replay.relative(headingDeg = 0f)
            val snapshot = replay.absolute(headingDeg = 180f)

            assertEquals(0f, requireNotNull(snapshot.renderHeadingDeg), ANGLE_TOLERANCE_DEG)
            assertTrue(snapshot.heldOutput)
            assertFalse(snapshot.trusted)
        }
    }

    @Test
    fun stationary180DegreeJumpIsHeldWhenItStartsDuringMagneticInterference() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 0f)

        repeat(75) {
            replay.advance(20L)
            replay.magnetic(2_000f)
            replay.relative(headingDeg = 0f)
            val snapshot = replay.absolute(headingDeg = 180f, liveErrorDeg = 25f, conservativeErrorDeg = 180f)

            assertEquals(CompassTrackingState.DEGRADED, snapshot.state)
            assertEquals(0f, requireNotNull(snapshot.renderHeadingDeg), ANGLE_TOLERANCE_DEG)
            assertTrue(snapshot.heldOutput)
            assertFalse(snapshot.trusted)
        }
    }

    @Test
    fun degradedJumpHoldAllowsAStationaryAnchorReturnAfterWitnessLoss() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 0f)
        replay.advance(20L)
        replay.relative(headingDeg = 0f)
        replay.absolute(headingDeg = 180f, liveErrorDeg = 25f, conservativeErrorDeg = 180f)
        replay.advance(20L)
        replay.magnetic(2_000f)
        replay.relative(headingDeg = 0f)
        replay.absolute(headingDeg = 180f, liveErrorDeg = 25f, conservativeErrorDeg = 180f)
        replay.witnessUnavailable(horizontalProjection = 0.1f)

        var latest: FusedHeadingIntegritySnapshot? = null
        repeat(100) {
            replay.advance(20L)
            replay.magnetic(42f)
            latest = replay.absolute(headingDeg = 0f)
            assertEquals(0f, requireNotNull(latest.renderHeadingDeg), ANGLE_TOLERANCE_DEG)
        }

        val recovered = requireNotNull(latest)
        assertEquals(CompassTrackingState.TRACKING, recovered.state)
        assertFalse(recovered.quarantineActive)
        assertFalse(recovered.heldOutput)
    }

    @Test
    fun corroboratedPhysicalTurnCanReleaseAJumpHoldDuringMagneticInterference() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 0f)
        replay.advance(20L)
        replay.relative(headingDeg = 0f)
        replay.absolute(headingDeg = 180f, liveErrorDeg = 25f, conservativeErrorDeg = 180f)
        replay.advance(20L)
        replay.magnetic(2_000f)
        replay.relative(headingDeg = 90f)
        val held = replay.absolute(headingDeg = 90f)
        assertEquals(0f, requireNotNull(held.renderHeadingDeg), ANGLE_TOLERANCE_DEG)

        replay.advance(20L)
        replay.magnetic(2_000f)
        replay.relative(headingDeg = 180f)
        val corrected = replay.absolute(headingDeg = 180f)

        assertEquals(CompassTrackingState.DEGRADED, corrected.state)
        assertEquals(
            MAX_VERIFIED_20_MS_CORRECTION_DEG,
            kotlin.math.abs(shortestAngleDiffDeg(requireNotNull(corrected.renderHeadingDeg), 0f)),
            ANGLE_TOLERANCE_DEG,
        )
        assertFalse(corrected.trusted)
    }

    @Test
    fun strongConfidenceBelowTheJumpHoldSizeDoesNotHideAnIndependentContradiction() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 0f)
        replay.advance(20L)
        replay.relative(headingDeg = 0f)

        val snapshot = replay.absolute(headingDeg = 50f)

        assertFalse(snapshot.trusted)
        assertEquals(
            MAX_UNVERIFIED_20_MS_CORRECTION_DEG,
            requireNotNull(snapshot.renderHeadingDeg),
            ANGLE_TOLERANCE_DEG,
        )
    }

    @Test
    fun magneticDegradationWithoutIndependentContradictionKeepsBoundedMotion() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 0f)
        replay.witnessUnavailable(horizontalProjection = 0.1f)
        replay.advance(20L)
        replay.magnetic(2_000f)
        val first = replay.absolute(8f, liveErrorDeg = 25f, conservativeErrorDeg = 180f)
        replay.advance(20L)
        replay.magnetic(2_000f)
        val second = replay.absolute(16f, liveErrorDeg = 25f, conservativeErrorDeg = 180f)

        assertEquals(CompassTrackingState.DEGRADED, second.state)
        assertEquals(
            MAX_UNVERIFIED_20_MS_CORRECTION_DEG,
            requireNotNull(first.renderHeadingDeg),
            ANGLE_TOLERANCE_DEG,
        )
        assertEquals(
            MAX_UNVERIFIED_20_MS_CORRECTION_DEG + MAX_UNVERIFIED_FAST_TURN_20_MS_CORRECTION_DEG,
            requireNotNull(second.renderHeadingDeg),
            ANGLE_TOLERANCE_DEG,
        )
        assertFalse(second.trusted)
    }

    @Test
    fun stationaryReturnToThePreservedAnchorClearsQuarantineWithoutATurn() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 0f)

        replay.advance(20L)
        replay.relative(headingDeg = 0f)
        val held = replay.absolute(headingDeg = 180f, liveErrorDeg = 8f, conservativeErrorDeg = 180f)
        assertTrue(held.quarantineActive)

        replay.advance(20L)
        replay.relative(headingDeg = 0f)
        val recovered = replay.absolute(headingDeg = 0f)

        assertEquals(0f, requireNotNull(recovered.renderHeadingDeg), ANGLE_TOLERANCE_DEG)
        assertFalse(recovered.quarantineActive)
        assertTrue(recovered.trusted)
    }

    @Test
    fun circularJitterNearThePreservedAnchorDoesNotKeepQuarantineActive() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 0f)

        replay.advance(20L)
        replay.relative(headingDeg = 0f)
        replay.absolute(headingDeg = 180f, liveErrorDeg = 8f, conservativeErrorDeg = 180f)

        listOf(2f, 359f, 1f, 3f).forEach { headingDeg ->
            replay.advance(20L)
            replay.relative(headingDeg = 0f)
            val snapshot = replay.absolute(headingDeg = headingDeg)

            assertFalse(snapshot.quarantineActive)
            assertFalse(snapshot.quarantineActive && snapshot.trusted)
        }
    }

    @Test
    fun stationaryReturnKeepsTheUnresolvedDisagreementAfterWitnessSuppression() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 0f)

        var held: FusedHeadingIntegritySnapshot? = null
        repeat(12) {
            replay.advance(20L)
            replay.magnetic(42f)
            replay.relative(headingDeg = 0f)
            held = replay.absolute(headingDeg = 180f, liveErrorDeg = 8f, conservativeErrorDeg = 180f)
        }
        assertTrue(requireNotNull(held).relativeWitnessSuppressed)

        replay.advance(400L)
        replay.magnetic(42f)
        val recovered = replay.absolute(headingDeg = 0f)

        assertFalse(recovered.quarantineActive)
        assertTrue(recovered.unresolvedIndependentDisagreement)
        assertFalse(recovered.trusted)
        assertEquals(0f, requireNotNull(recovered.renderHeadingDeg), ANGLE_TOLERANCE_DEG)
    }

    @Test
    fun strongFusedSamplesCannotSelfCertifyAfterWitnessSuppression() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 0f)
        suppressRelativeWitness(replay)

        val unresolvedSnapshots =
            buildList {
                repeat(12) {
                    replay.advance(100L)
                    replay.magnetic(42f)
                    replay.relative(headingDeg = 0f)
                    add(replay.absolute(headingDeg = 180f, liveErrorDeg = 4f, conservativeErrorDeg = 10f))
                }
            }
        val latest = unresolvedSnapshots.last()

        assertEquals(CompassMagneticQuality.GOOD, latest.magneticQuality)
        assertTrue(latest.unresolvedIndependentDisagreement)
        assertTrue(latest.relativeWitnessSuppressed)
        assertFalse(latest.trusted)
        assertTrue(unresolvedSnapshots.all { !it.unresolvedIndependentDisagreement || !it.trusted })
    }

    @Test
    fun anchorReturnDoesNotClearUnresolvedDisagreementBeforeAnotherBadHeading() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 0f)
        suppressRelativeWitness(replay)

        replay.advance(20L)
        replay.relative(headingDeg = 0f)
        val anchorReturn = replay.absolute(headingDeg = 0f)
        assertFalse(anchorReturn.quarantineActive)
        assertTrue(anchorReturn.unresolvedIndependentDisagreement)
        assertFalse(anchorReturn.trusted)

        replay.advance(20L)
        replay.relative(headingDeg = 0f)
        val secondBadHeading = replay.absolute(headingDeg = 180f, liveErrorDeg = 4f, conservativeErrorDeg = 10f)

        assertTrue(secondBadHeading.unresolvedIndependentDisagreement)
        assertFalse(secondBadHeading.trusted)
    }

    @Test
    fun coherentPhysicalTurnRebaselinesAndRestoresTrustAfterWitnessSuppression() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 0f)
        suppressRelativeWitness(replay)

        replay.advance(20L)
        replay.relative(headingDeg = 0f)
        replay.absolute(headingDeg = 0f)

        var latest: FusedHeadingIntegritySnapshot? = null
        listOf(30f, 60f, 90f, 120f, 150f, 180f, 180f, 180f).forEach { headingDeg ->
            replay.advance(150L)
            replay.magnetic(42f)
            replay.relative(headingDeg)
            latest = replay.absolute(headingDeg)
        }

        val rebaselined = requireNotNull(latest)
        assertFalse(rebaselined.unresolvedIndependentDisagreement)
        assertFalse(rebaselined.relativeWitnessSuppressed)
        assertTrue(rebaselined.relativeWitnessAvailable)
        assertTrue(rebaselined.trusted)

        replay.advance(20L)
        replay.relative(headingDeg = 90f)
        val counterClockwiseTurn = replay.absolute(headingDeg = 90f)
        assertTrue(counterClockwiseTurn.trusted)
        assertTrue(counterClockwiseTurn.relativeWitnessSupportsHighRate)
    }

    @Test
    fun corroboratedPhysicalTurnStillReleasesQuarantineAtTheVerifiedRate() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 0f)

        replay.advance(20L)
        replay.relative(headingDeg = 0f)
        replay.absolute(headingDeg = 180f, liveErrorDeg = 8f, conservativeErrorDeg = 180f)

        replay.advance(20L)
        replay.relative(headingDeg = 90f)
        val intermediate = replay.absolute(headingDeg = 90f)
        assertTrue(intermediate.quarantineActive)

        replay.advance(20L)
        replay.relative(headingDeg = 180f)
        val recovered = replay.absolute(headingDeg = 180f)

        assertFalse(recovered.quarantineActive)
        assertTrue(recovered.relativeWitnessSupportsHighRate)
        assertEquals(
            MAX_VERIFIED_20_MS_CORRECTION_DEG,
            kotlin.math.abs(shortestAngleDiffDeg(requireNotNull(recovered.renderHeadingDeg), 0f)),
            ANGLE_TOLERANCE_DEG,
        )
    }

    @Test
    fun corroboratedRelativeCorrectionReleasesAQuarantinedHeading() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 0f)

        replay.advance(20L)
        replay.relative(headingDeg = 0f)
        val held = replay.absolute(headingDeg = 180f, liveErrorDeg = 25f, conservativeErrorDeg = 180f)
        assertTrue(held.quarantineActive)

        replay.advance(20L)
        replay.relative(headingDeg = 180f)
        replay.absolute(headingDeg = 180f)

        replay.advance(20L)
        replay.relative(headingDeg = 0f)
        val recovered = replay.absolute(headingDeg = 0f)

        assertEquals(0f, requireNotNull(recovered.renderHeadingDeg), ANGLE_TOLERANCE_DEG)
        assertFalse(recovered.quarantineActive)
        assertTrue(recovered.trusted)
    }

    @Test
    fun falseStartupHeadingsDoNotExtendTheStableAcquisitionWindow() {
        val engine = integrityEngine()
        engine.reset(seedHeadingDeg = 100f, atElapsedMs = 1_000L, clearSensorEvidence = true)
        val replay = Replay(engine)
        replay.magnetic(42f)
        replay.advance(200L)

        listOf(4.3f, 4.3f, 85.1f, 85.1f).forEach { falseHeadingDeg ->
            replay.magnetic(42f)
            replay.relative(0f)
            val snapshot = replay.absolute(falseHeadingDeg, 25f, 180f)
            assertTrue(snapshot.heldOutput)
            assertEquals(100f, requireNotNull(snapshot.renderHeadingDeg), ANGLE_TOLERANCE_DEG)
            replay.advance(20L)
        }

        // The configured 400 ms still has to pass in full after the last contradicted sample.
        repeat(20) {
            replay.magnetic(42f)
            replay.relative(0f)
            val snapshot = replay.absolute(120f, 25f, 180f)
            assertEquals(CompassTrackingState.ACQUIRING, snapshot.state)
            assertTrue(snapshot.heldOutput)
            replay.advance(20L)
        }
        replay.magnetic(42f)
        replay.relative(0f)
        val acquired = replay.absolute(120f, 25f, 180f)

        assertEquals(CompassTrackingState.TRACKING, acquired.state)
        assertFalse(acquired.heldOutput)
        assertFalse(acquired.trusted)
    }

    @Test
    fun falseStartupHeadingStillRequiresTheMinimumSampleCountAtLowPower() {
        val engine = integrityEngine()
        engine.reset(seedHeadingDeg = 100f, atElapsedMs = 1_000L, clearSensorEvidence = true)
        val replay = Replay(engine)
        replay.magnetic(42f)
        replay.advance(200L)
        replay.magnetic(42f)
        replay.relative(0f)
        replay.absolute(4.3f, 25f, 180f)

        repeat(8) { index ->
            replay.advance(200L)
            replay.magnetic(42f)
            replay.relative(0f)
            val snapshot = replay.absolute(120f, 25f, 180f)
            val expected = if (index < 7) CompassTrackingState.ACQUIRING else CompassTrackingState.TRACKING
            assertEquals(expected, snapshot.state)
        }
    }

    @Test
    fun slowCoherentTurnReleasesAHeldJumpAndRestoresTheWitness() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 0f)
        assertTrue(replay.holdStationaryJump(jumpDeg = 90f).headingJumpHeld)

        // 25 degrees per second is only 0.5 degrees between samples.
        val turn = replay.slowTurn(stepDeg = 0.5f, samples = 180, absoluteOffsetDeg = 90f)

        val releaseIndex = turn.indexOfFirst { !it.headingJumpHeld }
        assertTrue("Expected release after about 20 degrees, was sample $releaseIndex", releaseIndex in 38..42)
        val settled = turn.last()
        assertFalse(settled.quarantineActive)
        assertFalse(settled.unresolvedIndependentDisagreement)
        assertFalse(settled.relativeWitnessSuppressed)
        assertEquals(180f, requireNotNull(settled.renderHeadingDeg), 1f)
    }

    @Test
    fun smallMovementOrAProviderThatDoesNotTurnKeepsAJumpHeld() {
        val sway = Replay(integrityEngine())
        sway.acquireStableHeading(headingDeg = 0f)
        sway.holdStationaryJump(jumpDeg = 90f)
        repeat(300) { index ->
            val swayDeg = 6f * kotlin.math.sin(index * 0.12f)
            sway.advance(20L)
            sway.magnetic(42f)
            sway.relative(swayDeg)
            assertTrue(sway.absolute(90f + swayDeg, 25f, 180f).headingJumpHeld)
        }

        val frozenProvider = Replay(integrityEngine())
        frozenProvider.acquireStableHeading(headingDeg = 0f)
        frozenProvider.holdStationaryJump(jumpDeg = 90f)
        repeat(180) { index ->
            frozenProvider.advance(20L)
            frozenProvider.magnetic(42f)
            frozenProvider.relative((index + 1) * 0.5f)
            assertTrue(frozenProvider.absolute(90f, 25f, 180f).headingJumpHeld)
        }
    }

    @Test
    fun slowTurnDuringMagneticInterferenceKeepsAJumpHeldUntilTheFieldRecovers() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 0f)
        replay.holdStationaryJump(jumpDeg = 90f)

        val disturbed = replay.slowTurn(stepDeg = 0.5f, samples = 120, absoluteOffsetDeg = 90f, fieldUt = 200f)
        assertTrue(disturbed.all { it.headingJumpHeld })

        // The turn made in the disturbed field does not count after recovery.
        val recovered = replay.slowTurn(stepDeg = 0f, samples = 100, absoluteOffsetDeg = 90f, startDeg = 60f)
        assertTrue(recovered.all { it.headingJumpHeld })
        val fresh = replay.slowTurn(stepDeg = 0.5f, samples = 60, absoluteOffsetDeg = 90f, startDeg = 60f)
        assertFalse(fresh.last().headingJumpHeld)
    }

    @Test
    fun secondJumpBeforeTheFirstIsResolvedStillReleasesOnACoherentTurn() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 0f)
        replay.holdStationaryJump(jumpDeg = 90f)
        val returned = replay.slowTurn(stepDeg = 0f, samples = 100, absoluteOffsetDeg = 0f).last()
        assertFalse(returned.headingJumpHeld)
        assertTrue(returned.unresolvedIndependentDisagreement)

        assertTrue(replay.holdStationaryJump(jumpDeg = 90f, samples = 50).headingJumpHeld)
        val turn = replay.slowTurn(stepDeg = 1.8f, samples = 50, absoluteOffsetDeg = 90f)

        assertFalse("A 90 degree turn must be enough to release a repeated jump", turn.last().headingJumpHeld)
        assertEquals(180f, requireNotNull(turn.last().renderHeadingDeg), 4f)
    }

    @Test
    fun coherentFastTurnWithoutWitnessUsesResponsiveBoundedCorrection() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 0f)

        replay.advance(20L)
        replay.witnessUnavailable(horizontalProjection = 0.1f)
        val first = replay.absolute(headingDeg = 8f)
        replay.advance(20L)
        replay.witnessUnavailable(horizontalProjection = 0.1f)
        val second = replay.absolute(headingDeg = 16f)

        assertEquals(
            MAX_UNVERIFIED_20_MS_CORRECTION_DEG,
            requireNotNull(first.renderHeadingDeg),
            ANGLE_TOLERANCE_DEG,
        )
        assertEquals(
            MAX_UNVERIFIED_20_MS_CORRECTION_DEG + MAX_UNVERIFIED_FAST_TURN_20_MS_CORRECTION_DEG,
            requireNotNull(second.renderHeadingDeg),
            ANGLE_TOLERANCE_DEG,
        )
    }

    @Test
    fun magneticRecoveryStillRequiresItsLongerEvidenceWindow() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 40f)
        replay.advance(20L)
        replay.magnetic(2_000f)
        replay.relative(0f)
        replay.absolute(40f)

        var latest: FusedHeadingIntegritySnapshot? = null
        repeat(50) { index ->
            replay.advance(20L)
            replay.magnetic(42f)
            replay.relative(0f)
            latest = replay.absolute(40f)
            if (index < 49) {
                assertEquals(CompassTrackingState.DEGRADED, requireNotNull(latest).state)
                assertFalse(requireNotNull(latest).trusted)
            }
        }

        val recovered = requireNotNull(latest)
        assertEquals(CompassMagneticQuality.GOOD, recovered.magneticQuality)
        assertEquals(CompassTrackingState.TRACKING, recovered.state)
        assertFalse(recovered.heldOutput)
        assertFalse(recovered.quarantineActive)
    }

    @Test
    fun magneticInterferenceStillDegradesButNeverUsesTheRelativeHeadingAsMapHeading() {
        val replay = Replay(integrityEngine())
        replay.acquireStableHeading(headingDeg = 40f)

        replay.magnetic(2_000f)
        replay.advance(20L)
        replay.relative(headingDeg = 20f)
        val snapshot = replay.absolute(headingDeg = 60f)

        assertEquals(CompassTrackingState.DEGRADED, snapshot.state)
        assertEquals(CompassTrackingReason.MAGNETIC_INTERFERENCE, snapshot.reason)
        assertEquals(
            40f + MAX_VERIFIED_20_MS_CORRECTION_DEG,
            requireNotNull(snapshot.renderHeadingDeg),
            ANGLE_TOLERANCE_DEG,
        )
    }

    @Test
    fun genuineFullTurnTracksGoogleFusedWhenWitnessAgrees() {
        val replay = Replay(integrityEngine())
        var latest = replay.acquireStableHeading(headingDeg = 0f)

        val headings = (12..348 step 12).map(Int::toFloat) + 0f
        headings.forEach { headingDeg ->
            replay.advance(20L)
            replay.magnetic(42f)
            replay.relative(headingDeg)
            latest = replay.absolute(headingDeg)
            assertEquals(CompassTrackingState.TRACKING, latest.state)
            assertTrue(latest.relativeWitnessSupportsHighRate)
            assertEquals(headingDeg, requireNotNull(latest.renderHeadingDeg), ANGLE_TOLERANCE_DEG)
        }
    }

    @Test
    fun unavailableRelativeSensorStillAllowsStableAbsoluteAcquisition() {
        val engine = FusedHeadingIntegrityEngine(relativeSensorAvailable = false, magnetometerAvailable = false)
        val replay = Replay(engine, relativeSensorAvailable = false, magnetometerAvailable = false)

        val snapshot = replay.acquireStableHeading(headingDeg = 75f)

        assertEquals(CompassTrackingState.TRACKING, snapshot.state)
        assertEquals(CompassMagneticQuality.UNAVAILABLE, snapshot.magneticQuality)
        assertEquals(75f, requireNotNull(snapshot.renderHeadingDeg), ANGLE_TOLERANCE_DEG)
    }

    private fun integrityEngine(): FusedHeadingIntegrityEngine =
        FusedHeadingIntegrityEngine(
            relativeSensorAvailable = true,
            magnetometerAvailable = true,
        )

    private fun suppressRelativeWitness(replay: Replay): FusedHeadingIntegritySnapshot {
        var latest: FusedHeadingIntegritySnapshot? = null
        repeat(12) {
            replay.advance(20L)
            replay.magnetic(42f)
            replay.relative(headingDeg = 0f)
            latest = replay.absolute(headingDeg = 180f, liveErrorDeg = 8f, conservativeErrorDeg = 180f)
        }
        return requireNotNull(latest)
    }

    private class Replay(
        private val engine: FusedHeadingIntegrityEngine,
        private val relativeSensorAvailable: Boolean = true,
        private val magnetometerAvailable: Boolean = true,
        var nowElapsedMs: Long = 1_000L,
    ) {
        fun advance(durationMs: Long) {
            nowElapsedMs += durationMs
        }

        fun relative(headingDeg: Float): FusedHeadingIntegritySnapshot =
            engine.onRelativeHeading(
                headingDeg = headingDeg,
                horizontalProjection = 0.9f,
                atElapsedMs = nowElapsedMs,
            )

        fun witnessUnavailable(horizontalProjection: Float) = engine.onRelativeWitnessUnavailable(horizontalProjection)

        fun magnetic(strengthUt: Float): FusedHeadingIntegritySnapshot =
            engine.onMagneticField(
                strengthUt = strengthUt,
                atElapsedMs = nowElapsedMs,
            )

        fun absolute(
            headingDeg: Float,
            liveErrorDeg: Float = 8f,
            conservativeErrorDeg: Float? = 30f,
        ): FusedHeadingIntegritySnapshot =
            engine.onAbsoluteHeading(
                FusedAbsoluteHeadingSample(
                    headingDeg = headingDeg,
                    liveErrorDeg = liveErrorDeg,
                    conservativeErrorDeg = conservativeErrorDeg,
                    atElapsedMs = nowElapsedMs,
                ),
            )

        fun holdStationaryJump(
            jumpDeg: Float,
            samples: Int = 15,
        ): FusedHeadingIntegritySnapshot = slowTurn(stepDeg = 0f, samples = samples, absoluteOffsetDeg = jumpDeg).last()

        /** Turns the watch and the provider together; the provider keeps [absoluteOffsetDeg] throughout. */
        fun slowTurn(
            stepDeg: Float,
            samples: Int,
            absoluteOffsetDeg: Float,
            fieldUt: Float = 42f,
            startDeg: Float = 0f,
        ): List<FusedHeadingIntegritySnapshot> =
            List(samples) { index ->
                val turnedDeg = startDeg + (index + 1) * stepDeg
                advance(20L)
                magnetic(fieldUt)
                relative(turnedDeg)
                absolute(absoluteOffsetDeg + turnedDeg, liveErrorDeg = 25f, conservativeErrorDeg = 180f)
            }

        fun acquireStableHeading(headingDeg: Float): FusedHeadingIntegritySnapshot {
            if (magnetometerAvailable) {
                magnetic(42f)
                advance(200L)
                magnetic(42f)
            }
            var latest: FusedHeadingIntegritySnapshot? = null
            repeat(9) { index ->
                if (index > 0) advance(50L)
                if (magnetometerAvailable) magnetic(42f)
                if (relativeSensorAvailable) relative(0f)
                latest = absolute(headingDeg)
            }
            return requireNotNull(latest)
        }
    }

    private companion object {
        const val ANGLE_TOLERANCE_DEG = 0.01f
        const val MAX_VERIFIED_20_MS_CORRECTION_DEG = 14.4f
        const val MAX_UNVERIFIED_20_MS_CORRECTION_DEG = 3.6f
        const val MAX_UNVERIFIED_FAST_TURN_20_MS_CORRECTION_DEG = 7.2f
    }
}
