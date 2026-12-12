package com.glancemap.glancemapcompanionapp.map.guidance

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.measure.formatPhoneMapElevation
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapSettingPicker
import com.glancemap.trailcore.guidance.TrailGuidanceState
import java.util.Date
import kotlin.math.roundToInt

@Composable
internal fun PhoneGuidanceDashboardDisplay(
    context: Context,
    guidance: TrailGuidanceState,
    isMetric: Boolean,
    profile: PhoneActivityProfile,
) {
    val preferences = remember(context) { PhoneGuidanceDashboardPreferences(context) }
    val revision by PhoneGuidanceDashboardChanges.revision.collectAsStateWithLifecycle()
    val pages = remember(profile, revision) { preferences.load(profile) }
    var selectedPage by remember { mutableIntStateOf(0) }
    val index = selectedPage.coerceIn(pages.indices)
    if (pages.size > 1) {
        MapToolsMapSettingPicker(
            label = stringResource(R.string.phone_rec_dashboard),
            selectedLabel = stringResource(R.string.phone_guidance_dashboard_page, index + 1, pages.size),
            options =
                pages.indices.map {
                    it to stringResource(R.string.phone_guidance_dashboard_page, it + 1, pages.size)
                },
            onSelect = { selectedPage = it },
        )
    }
    pages[index].chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            row.forEach { metric ->
                val value = guidanceMetricText(context, metric, guidance, isMetric)
                if (value != null) Text(value, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Suppress("CyclomaticComplexMethod") // One branch per dashboard metric keeps the watch metric names in one place.
internal fun guidanceMetricText(
    context: Context,
    name: String,
    guidance: TrailGuidanceState,
    metric: Boolean,
): String? =
    when (name) {
        "REMAINING" ->
            context.getString(
                R.string.phone_guidance_remaining,
                formatGuidanceDistance(context, guidance.distanceRemainingMeters, metric),
            )
        "TIME" ->
            guidance.estimatedRemainingSeconds?.let {
                context.getString(R.string.phone_guidance_time, formatGuidanceDuration(context, it))
            }
        "ASCENT" ->
            context.getString(
                R.string.phone_guidance_ascent,
                formatGuidanceDistance(context, guidance.remainingAscentMeters, metric),
            )
        "DESCENT" ->
            context.getString(
                R.string.phone_guidance_descent,
                formatGuidanceDistance(context, guidance.remainingDescentMeters, metric),
            )
        "DISTANCE_TRAVELLED" ->
            context.getString(
                R.string.phone_guidance_metric_value,
                context.getString(R.string.phone_guidance_metric_travelled),
                formatGuidanceDistance(context, guidance.distanceFromStartMeters, metric),
            )
        "ALTITUDE" ->
            context.getString(
                R.string.phone_guidance_metric_value,
                context.getString(R.string.phone_guidance_metric_altitude),
                formatPhoneMapElevation(guidance.currentAltitudeMeters ?: Double.NaN, metric),
            )
        "PROGRESS" -> {
            val progress =
                guidance.routeProgressFraction?.takeIf { it.isFinite() }?.let {
                    context.getString(R.string.phone_guidance_progress_value, (it.coerceIn(0f, 1f) * 100).roundToInt())
                } ?: "—"
            context.getString(
                R.string.phone_guidance_metric_value,
                context.getString(R.string.phone_guidance_metric_progress),
                progress,
            )
        }
        "ETA" ->
            guidance.estimatedRemainingSeconds?.takeIf { it >= 0L }?.let { seconds ->
                val arrival = Date(System.currentTimeMillis() + seconds * 1_000L)
                context.getString(
                    R.string.phone_guidance_metric_value,
                    context.getString(R.string.phone_guidance_metric_eta),
                    DateFormat.getTimeFormat(context).format(arrival),
                )
            }
        else -> null
    }
