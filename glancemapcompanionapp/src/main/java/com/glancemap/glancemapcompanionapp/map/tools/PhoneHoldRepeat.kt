package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The next repeat while a − or + is held: how long to wait for it, and how many steps it moves. */
internal data class PhoneHoldRepeatTick(
    val delayMillis: Long,
    val steps: Int,
)

/**
 * The repeat after [heldMillis] of holding: the first one after [HOLD_FIRST_REPEAT_MS], then one every
 * [HOLD_REPEAT_MS], every [HOLD_FAST_REPEAT_MS] once held [HOLD_FAST_AFTER_MS], and [HOLD_BIG_STEPS] steps at a
 * time once held [HOLD_BIG_AFTER_MS].
 */
internal fun phoneHoldRepeatTick(heldMillis: Long): PhoneHoldRepeatTick =
    when {
        heldMillis < HOLD_FIRST_REPEAT_MS -> PhoneHoldRepeatTick(HOLD_FIRST_REPEAT_MS - heldMillis, 1)
        heldMillis < HOLD_FAST_AFTER_MS -> PhoneHoldRepeatTick(HOLD_REPEAT_MS, 1)
        heldMillis < HOLD_BIG_AFTER_MS -> PhoneHoldRepeatTick(HOLD_FAST_REPEAT_MS, 1)
        else -> PhoneHoldRepeatTick(HOLD_FAST_REPEAT_MS, HOLD_BIG_STEPS)
    }

/**
 * Hold-to-repeat for a − or + button: give the button [PhoneHoldRepeat.interactionSource] and
 * [PhoneHoldRepeat.onClick]. A tap is still exactly one step; holding repeats [onStep] faster and faster until
 * the finger lifts, slides off the button, or the button is disabled. The caller clamps each step to its range.
 */
internal class PhoneHoldRepeat(
    val interactionSource: MutableInteractionSource,
    private val onTap: () -> Unit,
) {
    internal var repeated = false

    /** The button's click: skipped when the release ends a hold that already repeated. */
    fun onClick() {
        if (repeated) repeated = false else onTap()
    }
}

@Composable
internal fun rememberPhoneHoldRepeat(
    enabled: Boolean,
    onStep: (Int) -> Unit,
): PhoneHoldRepeat {
    val currentOnStep by rememberUpdatedState(onStep)
    val source = remember { MutableInteractionSource() }
    val hold = remember(source) { PhoneHoldRepeat(source) { currentOnStep(1) } }
    LaunchedEffect(source, enabled) {
        // A button disabled mid-hold (its end of the range) gets no click on release, so the next tap counts.
        hold.repeated = false
        if (!enabled) return@LaunchedEffect
        var job: Job? = null
        source.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    job?.cancel()
                    hold.repeated = false
                    job =
                        launch {
                            var held = 0L
                            while (true) {
                                val tick = phoneHoldRepeatTick(held)
                                delay(tick.delayMillis)
                                held += tick.delayMillis
                                hold.repeated = true
                                currentOnStep(tick.steps)
                            }
                        }
                }
                is PressInteraction.Release -> job?.cancel()
                is PressInteraction.Cancel -> {
                    job?.cancel()
                    hold.repeated = false
                }
            }
        }
    }
    return hold
}

private const val HOLD_FIRST_REPEAT_MS = 400L
private const val HOLD_REPEAT_MS = 100L
private const val HOLD_FAST_REPEAT_MS = 50L
private const val HOLD_FAST_AFTER_MS = 2_000L
private const val HOLD_BIG_AFTER_MS = 4_000L
private const val HOLD_BIG_STEPS = 5
