package com.glancemap.glancemapcompanionapp.map.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.TemporalAccessor

/** The user profile's clock style. [SYSTEM] follows the phone's own 12/24-hour setting. */
internal enum class PhoneTimeFormat(
    val storageValue: String,
) {
    SYSTEM("system"),
    H24("24h"),
    H12("12h"),
    ;

    companion object {
        fun fromStorageValue(value: String?): PhoneTimeFormat = entries.find { it.storageValue == value } ?: SYSTEM
    }
}

internal fun phoneClockIs24Hour(
    setting: PhoneTimeFormat,
    systemIs24Hour: Boolean,
): Boolean =
    when (setting) {
        PhoneTimeFormat.SYSTEM -> systemIs24Hour
        PhoneTimeFormat.H24 -> true
        PhoneTimeFormat.H12 -> false
    }

/**
 * How the app shows clock times, resolved from the profile setting and the phone's setting.
 * [PhoneGeneralSettingsPreferences] keeps it current. It is Compose state, so anything that reads
 * it while composing or drawing updates when the setting changes. Stored times stay `HH:mm`;
 * only displayed times use this.
 */
internal object PhoneClockFormat {
    var is24Hour by mutableStateOf(true)
        private set

    fun apply(
        setting: PhoneTimeFormat,
        systemIs24Hour: Boolean,
    ) {
        is24Hour = phoneClockIs24Hour(setting, systemIs24Hour)
    }

    val timePattern: String
        get() = if (is24Hour) PATTERN_24 else PATTERN_12

    val time: DateTimeFormatter
        get() = if (is24Hour) FORMAT_24 else FORMAT_12

    /** A date pattern followed by the clock time, such as `"MMM d, "` then `14:35` or `2:35 PM`. */
    fun withDate(datePrefix: String): DateTimeFormatter = DateTimeFormatter.ofPattern(datePrefix + timePattern)

    /** A stored `HH:mm` time in the user's clock style; unparseable text is shown as it is. */
    fun displayLocalTime(stored: String): String {
        val parsed = runCatching { LocalTime.parse(stored) }.getOrNull()
        return parsed?.format(time) ?: stored
    }

    /** The locale's short date followed by the clock time in the user's style. */
    fun shortDateTime(value: TemporalAccessor): String {
        val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).format(value)
        return "$date ${time.format(value)}"
    }

    private const val PATTERN_24 = "HH:mm"
    private const val PATTERN_12 = "h:mm a"
    private val FORMAT_24: DateTimeFormatter = DateTimeFormatter.ofPattern(PATTERN_24)
    private val FORMAT_12: DateTimeFormatter = DateTimeFormatter.ofPattern(PATTERN_12)
}
