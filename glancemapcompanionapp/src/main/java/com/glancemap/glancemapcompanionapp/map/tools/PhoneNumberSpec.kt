package com.glancemap.glancemapcompanionapp.map.tools

import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToLong

/** What a typed number setting allows: its unit, the − / + step, the range and the decimals shown. */
internal data class PhoneNumberSpec(
    val unit: String,
    val step: Float,
    val range: ClosedFloatingPointRange<Float>,
    val decimals: Int = 0,
    /** Shown under the field, such as where an automatic value comes from. */
    val hint: String? = null,
)

/** [value] rounded to the decimals [spec] shows. */
internal fun phoneNumberRounded(
    value: Float,
    spec: PhoneNumberSpec,
): Float {
    val scale = 10.0.pow(spec.decimals)
    return ((value * scale).roundToLong() / scale).toFloat()
}

/** A typed value ("4.5" or "4,5"), rounded to the shown decimals; null when not a number or out of range. */
internal fun phoneNumberFromText(
    text: String,
    spec: PhoneNumberSpec,
): Float? {
    val typed =
        text
            .trim()
            .replace(',', '.')
            .toFloatOrNull()
            ?.takeIf { it.isFinite() } ?: return null
    return phoneNumberRounded(typed, spec).takeIf { it in spec.range }
}

/** The value after [steps] taps of + (or − when negative), kept inside the range. */
internal fun phoneNumberStepped(
    value: Float,
    spec: PhoneNumberSpec,
    steps: Int,
): Float = phoneNumberRounded(value + steps * spec.step, spec).coerceIn(spec.range)

internal fun phoneNumberText(
    value: Float,
    spec: PhoneNumberSpec,
): String = String.format(Locale.ROOT, "%.${spec.decimals}f", phoneNumberRounded(value, spec))
