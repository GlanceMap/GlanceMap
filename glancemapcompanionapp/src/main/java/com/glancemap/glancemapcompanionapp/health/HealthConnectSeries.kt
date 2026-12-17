package com.glancemap.glancemapcompanionapp.health

import androidx.health.connect.client.records.CyclingPedalingCadenceRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.PowerRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SpeedRecord
import androidx.health.connect.client.records.StepsCadenceRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Power
import androidx.health.connect.client.units.Velocity
import java.time.Instant

/** Keeps each record, and each request, well under Health Connect's size limits. */
internal const val HEALTH_SAMPLES_PER_RECORD = 10_000

// Health Connect refuses the whole request when one sample is outside these.
private val HEART_RATES = 1L..300L
private val CADENCES = 1.0..10_000.0
private val POWERS = 0.0..100_000.0
private val SPEEDS = 0.0..1_000.0

/** The per-point measurements of a recording as series; a point without a measurement has no sample. */
internal class HealthConnectSeries(
    private val points: List<HealthRoutePoint>,
    private val isBike: Boolean,
    private val metadata: (String) -> Metadata,
) {
    fun heartRate(): List<Record> =
        series("heart-rate", { it.heartRateBpm?.takeIf(HEART_RATES::contains) }) { from, to, samples, metadata ->
            val beats = samples.map { (time, value) -> HeartRateRecord.Sample(time, value) }
            HeartRateRecord(from, null, to, null, beats, metadata)
        }

    fun speed(): List<Record> =
        series("speed", { it.speedMps?.takeIf(SPEEDS::contains) }) { from, to, samples, metadata ->
            val speeds = samples.map { (time, value) -> SpeedRecord.Sample(time, Velocity.metersPerSecond(value)) }
            SpeedRecord(from, null, to, null, speeds, metadata)
        }

    fun power(): List<Record> =
        series("power", { it.powerWatts?.takeIf(POWERS::contains) }) { from, to, samples, metadata ->
            val powers = samples.map { (time, value) -> PowerRecord.Sample(time, Power.watts(value)) }
            PowerRecord(from, null, to, null, powers, metadata)
        }

    /** Empty for a bike, whose recorded cadence counts crank turns. */
    fun stepCadence(): List<Record> =
        series("step-cadence", { cadence(it, ofBike = false) }) { from, to, samples, metadata ->
            val rates = samples.map { (time, value) -> StepsCadenceRecord.Sample(time, value) }
            StepsCadenceRecord(from, null, to, null, rates, metadata)
        }

    fun pedallingCadence(): List<Record> =
        series("pedalling-cadence", { cadence(it, ofBike = true) }) { from, to, samples, metadata ->
            val rates = samples.map { (time, value) -> CyclingPedalingCadenceRecord.Sample(time, value) }
            CyclingPedalingCadenceRecord(from, null, to, null, rates, metadata)
        }

    private fun cadence(
        point: HealthRoutePoint,
        ofBike: Boolean,
    ): Double? = point.cadence?.takeIf { isBike == ofBike && it in CADENCES }

    private fun <T : Any> series(
        name: String,
        value: (HealthRoutePoint) -> T?,
        record: (Instant, Instant, List<Pair<Instant, T>>, Metadata) -> Record,
    ): List<Record> =
        points
            .mapNotNull { point -> value(point)?.let { point.time to it } }
            .chunked(HEALTH_SAMPLES_PER_RECORD)
            .mapIndexed { index, samples ->
                record(samples.first().first, samples.last().first.plusMillis(1), samples, metadata("$name-$index"))
            }
}
