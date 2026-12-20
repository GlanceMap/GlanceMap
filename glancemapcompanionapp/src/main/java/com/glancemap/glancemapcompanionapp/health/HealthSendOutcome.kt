package com.glancemap.glancemapcompanionapp.health

import java.time.Duration
import java.time.Instant

/** Also counts a try that the system or a crash cut short, so one bad file cannot be tried for ever. */
internal const val HEALTH_SEND_MAX_ATTEMPTS = 5

/** Opening the app several times in a row counts as one retry. */
internal const val HEALTH_SEND_RETRY_GAP_MILLIS = 10 * 60_000L

/** A send that waits for access or storage longer than this is dropped. */
internal const val HEALTH_SEND_MAX_AGE_MILLIS = 30 * 24 * 60 * 60_000L

private val SHORTEST_RECORDING: Duration = Duration.ofMinutes(1)

/** How one automatic try to send a recording ended. */
internal sealed interface HealthSendOutcome {
    data class Sent(
        val notSent: List<HealthDataType>,
    ) : HealthSendOutcome

    data class Skipped(
        val reason: String,
    ) : HealthSendOutcome

    /** Access or storage is missing. That is not the recording's fault, so it does not use up a try. */
    data object Waiting : HealthSendOutcome

    data object Retry : HealthSendOutcome

    data object Failed : HealthSendOutcome
}

internal fun HealthShareResult.outcome(): HealthSendOutcome =
    when (this) {
        is HealthShareResult.Sent -> HealthSendOutcome.Sent(notSent)
        HealthShareResult.Failure.UNAVAILABLE,
        HealthShareResult.Failure.PERMISSION_REQUIRED,
        -> HealthSendOutcome.Waiting
        HealthShareResult.Failure.INVALID_ACTIVITY -> HealthSendOutcome.Failed
        HealthShareResult.Failure.FAILED -> HealthSendOutcome.Retry
    }

/** Null for a recording to send. A phone recording is always new: it was finished while the switch was on. */
internal fun HealthActivityFile.reasonToSkip(
    fromWatch: Boolean,
    enabledSince: Instant,
): String? =
    when {
        fromWatch && lastPointTime.isBefore(enabledSince) -> "before_switch"
        activeTime < SHORTEST_RECORDING -> "short"
        else -> null
    }

/** The last allowed try that fails is a failure. */
internal fun HealthSendOutcome.leftAfter(pending: PendingHealthSend): HealthSendOutcome =
    if (this == HealthSendOutcome.Retry && pending.attempts + 1 >= HEALTH_SEND_MAX_ATTEMPTS) {
        HealthSendOutcome.Failed
    } else {
        this
    }

internal fun HealthAutoSendState.withPending(changed: PendingHealthSend): HealthAutoSendState {
    val replaced = pending.map { if (it.routeId == changed.routeId) changed else it }
    return copy(pending = replaced)
}

/**
 * The state once [sent], as it was before the try, ended with [outcome]. Unchanged when the switch was turned off
 * meanwhile, which cleared the pending sends.
 */
internal fun HealthAutoSendState.after(
    sent: PendingHealthSend,
    outcome: HealthSendOutcome,
): HealthAutoSendState {
    if (pending.none { it.routeId == sent.routeId }) return this
    val others = pending.filterNot { it.routeId == sent.routeId }
    return when (outcome) {
        is HealthSendOutcome.Sent -> copy(pending = others, notSent = outcome.notSent, lastFailed = false)
        is HealthSendOutcome.Skipped -> copy(pending = others)
        HealthSendOutcome.Waiting -> withPending(sent)
        HealthSendOutcome.Retry -> this
        HealthSendOutcome.Failed -> copy(pending = others, lastFailed = true, failureToShow = true)
    }
}
