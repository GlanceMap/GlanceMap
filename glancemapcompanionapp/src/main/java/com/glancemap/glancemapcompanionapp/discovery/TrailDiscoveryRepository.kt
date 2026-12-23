package com.glancemap.glancemapcompanionapp.discovery

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/** Where published trails come from. Failures are [IOException]s without remote details. */
internal interface PublishedTrailProvider {
    suspend fun discover(query: TrailDiscoveryQuery): TrailSearchResult

    /** The whole trail; [heights] costs one more request. */
    suspend fun detail(
        trail: PublishedTrail,
        heights: Boolean,
    ): PublishedTrail
}

/** What a list row says about a trail once its details were read. */
internal data class TrailSummary(
    val distanceMeters: Double? = null,
    val difficulty: TrailDifficulty? = null,
    val transport: Set<TrailTransport> = emptySet(),
    val tooLong: Boolean = false,
    /** Null when it is unknown or not reliable; [heightsRead] says whether it was asked for. */
    val climb: TrailClimb? = null,
    val ends: TrailEnds? = null,
    val heightsRead: Boolean = false,
)

/** What a trail climbs and how long it takes, which depends on that. */
internal data class TrailClimb(
    val ascentMeters: Double,
    val seconds: Double,
)

/** Keeps what was asked for recently, so going back, zooming or reopening a trail does not ask the provider again. */
internal class TrailDiscoveryRepository(
    private val provider: PublishedTrailProvider,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    private val searches = RecentValues<TrailDiscoveryQuery, Pair<Long, TrailSearchResult>>(24)
    private val details = RecentValues<String, PublishedTrail>(8)
    private val summaries = RecentValues<String, TrailSummary>(400)

    suspend fun discover(query: TrailDiscoveryQuery): TrailSearchResult =
        withContext(io) {
            searches[query]?.takeIf { (at, _) -> nowMillis() - at < SEARCH_LIFETIME_MILLIS }?.second
                ?: withinDeadline { provider.discover(query) }.also {
                    // Without all its sources it is asked again next time.
                    if (it.failed.isEmpty()) searches[query] = nowMillis() to it
                }
        }

    suspend fun detail(trail: PublishedTrail): PublishedTrail =
        withContext(io) {
            details[trail.id] ?: withinDeadline { provider.detail(trail, heights = true) }.also {
                // Heights can fail on their own, so a trail without them is asked for again next time.
                if (it.canSave && it.hasElevation) details[trail.id] = it
                if (it.canSave) summaries[trail.id] = it.summary()
            }
        }

    /** Null when it cannot be read now; the row then simply says less. [heights] also reads the climb and time. */
    suspend fun summary(
        trail: PublishedTrail,
        heights: Boolean = false,
    ): TrailSummary? =
        withContext(io) {
            summaries[trail.id]?.takeIf { !heights || it.heightsRead || it.tooLong }
                ?: readSummary(trail, heights)?.also { summaries[trail.id] = it }
        }

    @Suppress("SwallowedException") // A row without its length is not an error worth showing.
    private suspend fun readSummary(
        trail: PublishedTrail,
        heights: Boolean,
    ): TrailSummary? =
        try {
            withinDeadline { provider.detail(trail, heights) }.summary()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: TrailDiscoveryException) {
            TrailSummary(tooLong = true).takeIf { failure.failure == TrailDiscoveryFailure.RESPONSE_TOO_LARGE }
        } catch (_: IOException) {
            null
        }

    private suspend fun <T : Any> withinDeadline(request: suspend () -> T): T =
        withTimeoutOrNull(REQUEST_DEADLINE_MILLIS) { readable(request) }
            ?: throw TrailDiscoveryException(TrailDiscoveryFailure.TIMED_OUT)

    /** A reply that is not what the parser expects fails like any other request, instead of closing the app. */
    @Suppress("TooGenericExceptionCaught", "SwallowedException") // Parser errors can quote the reply: drop them.
    private suspend fun <T : Any> readable(request: suspend () -> T): T =
        try {
            request()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: RuntimeException) {
            throw IOException("Unreadable trail reply")
        }

    private fun PublishedTrail.summary() =
        TrailSummary(
            distanceMeters = distanceMeters,
            difficulty = difficulty,
            transport = transport,
            ends = ends,
            climb =
                profile
                    ?.takeIf { hasReliableClimb }
                    ?.let { TrailClimb(it.totalAscentMeters, it.estimatedDurationSeconds) },
            heightsRead = hasElevation,
        )

    private companion object {
        const val SEARCH_LIFETIME_MILLIS = 300_000L
        const val REQUEST_DEADLINE_MILLIS = 25_000L
    }
}

/** A bounded map that drops its oldest entry; safe to use from several requests at once. */
private class RecentValues<K : Any, V : Any>(
    private val limit: Int,
) {
    private val values = linkedMapOf<K, V>()

    @Synchronized
    operator fun get(key: K): V? = values[key]

    @Synchronized
    operator fun set(
        key: K,
        value: V,
    ) {
        values.remove(key)
        values[key] = value
        if (values.size > limit) values.remove(values.keys.first())
    }
}
