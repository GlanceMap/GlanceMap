package com.glancemap.glancemapcompanionapp.hike

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat
import com.glancemap.glancemapcompanionapp.weather.weatherConditionText
import com.glancemap.glancemapcompanionapp.weather.weatherTemperature
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val shareDay: DateTimeFormatter get() = PhoneClockFormat.withDate("EEE d MMM, ")

internal class PhoneHikeSharePlan(
    /** Route title, then distance and duration, already formatted; one line each. */
    val heading: List<String>,
    val departure: Instant?,
    val finish: Instant?,
    val sun: PhoneHikeSunTimes?,
    val stops: List<PhoneHikeRouteWeatherStop>,
    val zone: ZoneId,
)

/** The plan as plain text for a message: route, times, each stop with its arrival and forecast, and sunset. */
internal fun phoneHikeShareText(
    resources: Resources,
    plan: PhoneHikeSharePlan,
): String {
    val time = { instant: Instant -> instant.atZone(plan.zone).format(PhoneClockFormat.time) }
    val stops =
        plan.stops.filter { it.kind == PhoneHikeStopKind.CHECKPOINT }.map { stop ->
            val name =
                listOfNotNull(
                    stop.name,
                    stop.checkpoint?.stopMinutes?.takeIf { it > 0 }?.let {
                        resources.getString(R.string.hike_stop_minutes, it)
                    },
                    stop.outlook?.let { outlook ->
                        listOfNotNull(
                            weatherConditionText(resources, outlook.weatherCode),
                            outlook.temperatureCelsius?.let { weatherTemperature(it, withUnit = true) },
                        ).joinToString(" ")
                    },
                ).joinToString(" · ")
            resources.getString(R.string.hike_share_stop, stop.arrival?.let(time) ?: "–", name)
        }
    val times =
        if (plan.departure != null && plan.finish != null) {
            val start = plan.departure.atZone(plan.zone).format(shareDay)
            resources.getString(R.string.hike_share_times, start, time(plan.finish))
        } else {
            null
        }
    val sunset = plan.sun?.let { sun -> sun.sunset?.let { resources.getString(sun.shareTextRes, time(it)) } }
    return (plan.heading + listOfNotNull(times) + stops + listOfNotNull(sunset)).joinToString("\n")
}

internal fun sharePhoneHikePlan(
    context: Context,
    text: String,
) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { context.startActivity(Intent.createChooser(send, context.getString(R.string.hike_share_plan))) }
}
