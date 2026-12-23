package com.glancemap.glancemapcompanionapp.discovery

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

private const val OPTIONAL_REQUEST_TIMEOUT_MILLIS = 10_000L

/** Any provider failure as a result; cancellation always propagates. */
@Suppress("TooGenericExceptionCaught") // A malformed answer throws whatever the parser throws.
internal suspend fun <T> trailAttempt(request: suspend () -> T): Result<T> =
    try {
        Result.success(request())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        Result.failure(failure)
    }

/** For requests that only improve a result: a failure or a slow answer gives null instead of failing the trail. */
internal suspend fun <T : Any> optionalTrailRequest(request: suspend () -> T): T? {
    val answer = withTimeoutOrNull(OPTIONAL_REQUEST_TIMEOUT_MILLIS) { trailAttempt(request) }
    return answer?.getOrNull()
}
