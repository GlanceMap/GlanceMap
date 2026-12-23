package com.glancemap.glancemapcompanionapp.discovery

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * Asks every source of a search at the same time and shows a trail that two of them publish once. A source that fails
 * is named in the result and does not hide the others; only when all fail does the search fail.
 */
internal class CombinedTrailProvider(
    private val providers: Map<TrailOrigin, PublishedTrailProvider>,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) : PublishedTrailProvider {
    private class Answer(
        val query: TrailDiscoveryQuery,
        val atMillis: Long,
        val result: TrailSearchResult,
    )

    /** The last answer of each source, so switching one of them off or on does not ask the others again. */
    private val latest = ConcurrentHashMap<TrailOrigin, Answer>()

    override suspend fun discover(query: TrailDiscoveryQuery): TrailSearchResult {
        val asked = providers.filterKeys { it in query.origins }
        val answers =
            coroutineScope {
                asked.map { (origin, provider) -> async { origin to answer(origin, provider, query) } }.awaitAll()
            }
        val found = answers.mapNotNull { (origin, answer) -> answer.getOrNull()?.let { origin to it } }.toMap()
        if (found.isEmpty()) {
            throw answers.firstNotNullOfOrNull { (_, answer) -> answer.exceptionOrNull() } ?: IOException("No source")
        }
        return TrailSearchResult(
            trails = trailsShownOnce(found.values.map { it.trails }, query),
            complete = found.values.all { it.complete },
            failed = asked.keys - found.keys,
        )
    }

    private suspend fun answer(
        origin: TrailOrigin,
        provider: PublishedTrailProvider,
        query: TrailDiscoveryQuery,
    ): Result<TrailSearchResult> {
        val area = query.copy(origins = setOf(origin))
        latest[origin]?.takeIf { it.query == area && nowMillis() - it.atMillis < ANSWER_LIFETIME_MILLIS }?.let {
            return Result.success(it.result)
        }
        // A slow source is left behind before the whole search runs out of time.
        val result =
            trailAttempt {
                withTimeoutOrNull(SOURCE_DEADLINE_MILLIS) { provider.discover(area) }
                    ?: throw TrailDiscoveryException(TrailDiscoveryFailure.TIMED_OUT)
            }
        result.onSuccess { latest[origin] = Answer(area, nowMillis(), it) }
        return result
    }

    override suspend fun detail(
        trail: PublishedTrail,
        heights: Boolean,
    ): PublishedTrail = providers.getValue(trail.source.origin).detail(trail, heights)

    private companion object {
        const val ANSWER_LIFETIME_MILLIS = 300_000L
        const val SOURCE_DEADLINE_MILLIS = 18_000L
    }
}
