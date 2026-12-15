package com.glancemap.glancemapcompanionapp.map.recording

import android.annotation.SuppressLint
import android.location.Location
import android.os.Looper
import com.glancemap.trailcore.recording.orderRecordingFixBatch
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.Priority
import kotlin.math.max

/** What the provider is asked for; an equal request needs no new registration. */
internal data class PhoneLocationRequest(
    val intervalMillis: Long,
    val batchDelayMillis: Long,
)

/** How the service reads the fixes: its current generation and the intervals they are judged by. */
internal data class PhoneLocationDelivery(
    val generation: Long,
    /** [Long.MAX_VALUE] marks fixes for guidance only. */
    val recordingIntervalMillis: Long,
    val deliveryIntervalMillis: Long,
)

/**
 * Owns the service's GPS registration. Every [update] changes how fixes are delivered, so a batch queued before a
 * start, pause, resume or discard still carries the old generation and is dropped. The registration itself may be kept
 * when the request is unchanged. Fixes measured before that change but delivered after it then go to guidance only,
 * so they never enter a new or resumed recording.
 */
internal class PhoneLocationSubscription<T>(
    private val fixElapsedMillis: (T) -> Long,
    private val nowElapsedMillis: () -> Long,
    private val onFixes: (PhoneLocationDelivery, List<T>) -> Unit,
    /** Registers with the provider and returns how to unregister. */
    private val register: (PhoneLocationRequest, Connection<T>) -> () -> Unit,
) {
    /** One registration; the provider's callback hands it fixes ordered by measurement time. */
    internal class Connection<T>(
        private val owner: PhoneLocationSubscription<T>,
        val request: PhoneLocationRequest,
        delivery: PhoneLocationDelivery,
        startedAtMillis: Long,
    ) {
        @Volatile var target = PhoneLocationTarget(delivery)

        @Volatile var lastActiveMillis = startedAtMillis
            private set

        fun offer(fixes: List<T>) {
            val current = target
            fixes.lastOrNull()?.let { lastActiveMillis = max(lastActiveMillis, owner.fixElapsedMillis(it)) }
            val (earlier, later) =
                fixes.partition { owner.fixElapsedMillis(it) < current.recordingFromElapsedMillis }
            if (earlier.isNotEmpty()) {
                owner.onFixes(current.delivery.copy(recordingIntervalMillis = Long.MAX_VALUE), earlier)
            }
            if (later.isNotEmpty()) owner.onFixes(current.delivery, later)
        }
    }

    @Volatile private var connection: Connection<T>? = null
    private var unregister: () -> Unit = {}

    val isConnected: Boolean get() = connection != null

    fun isCurrent(candidate: Connection<T>): Boolean = connection === candidate

    /**
     * Delivers fixes as [delivery] from now on. Keeps the registration only when [request] is unchanged and it
     * was active within [keepWithinMillis]; a null limit always registers again. Returns whether it registered.
     */
    @Synchronized
    fun update(
        request: PhoneLocationRequest,
        delivery: PhoneLocationDelivery,
        keepWithinMillis: Long?,
    ): Boolean {
        val now = nowElapsedMillis()
        val kept =
            connection?.takeIf {
                keepWithinMillis != null && it.request == request && now - it.lastActiveMillis <= keepWithinMillis
            }
        if (kept != null) {
            kept.target = PhoneLocationTarget(delivery, recordingFromElapsedMillis = now)
            return false
        }
        disconnect()
        val next = Connection(this, request, delivery, now)
        unregister = register(request, next)
        connection = next
        return true
    }

    @Synchronized
    fun disconnect() {
        if (connection == null) return
        connection = null
        runCatching(unregister)
        unregister = {}
    }
}

/** Read as one value by the provider's callback, which runs on another thread than the service's updates. */
internal data class PhoneLocationTarget(
    val delivery: PhoneLocationDelivery,
    val recordingFromElapsedMillis: Long = 0L,
)

/** Registers [connection] with the fused provider. Throws [SecurityException] without location permission. */
@SuppressLint("MissingPermission")
internal fun FusedLocationProviderClient.registerPhoneLocation(
    request: PhoneLocationRequest,
    connection: PhoneLocationSubscription.Connection<Location>,
    onFailure: () -> Unit,
): () -> Unit {
    val callback =
        object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                connection.offer(orderRecordingFixBatch(result.locations) { it.elapsedRealtimeNanos })
            }
        }
    requestLocationUpdates(
        LocationRequest
            .Builder(Priority.PRIORITY_HIGH_ACCURACY, request.intervalMillis)
            .setMinUpdateIntervalMillis(locationMinUpdateMillis(request.intervalMillis))
            .setMaxUpdateDelayMillis(request.batchDelayMillis)
            .build(),
        callback,
        Looper.getMainLooper(),
    ).addOnFailureListener { onFailure() }
    return { removeLocationUpdates(callback) }
}

/**
 * Recording keeps a fix only when it comes at least this long after its last point: the requested interval less 500 ms
 * of delivery jitter, and never under 850 ms.
 */
internal fun recordingAcceptIntervalMillis(interval: Long) = max(MIN_ACCEPT_MILLIS, interval - ACCEPT_TOLERANCE_MILLIS)

/**
 * The provider may deliver no sooner than recording would keep the fix, and never faster than 1 s. With half the
 * interval allowed, an SM-G892A sent a fix about 2.9 s into each 5 s screen-off interval; recording dropped it and the
 * next fix came about 10 s after the last kept point. A faster guidance request lowers [interval] and so this minimum.
 */
internal fun locationMinUpdateMillis(interval: Long) = max(MIN_UPDATE_MILLIS, recordingAcceptIntervalMillis(interval))

private const val MIN_UPDATE_MILLIS = 1_000L
private const val MIN_ACCEPT_MILLIS = 850L
private const val ACCEPT_TOLERANCE_MILLIS = 500L
