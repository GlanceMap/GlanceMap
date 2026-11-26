package com.glancemap.glancemapcompanionapp.map

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.trailcore.guidance.TrailGuidanceCommand
import com.glancemap.trailcore.guidance.TrailGuidanceMode
import com.glancemap.trailcore.guidance.TrailGuidanceState
import com.glancemap.trailcore.guidance.message

@Composable
@Suppress("FunctionNaming") // Compose UI functions use uppercase names.
internal fun PhoneGuidancePanel() {
    val context = LocalContext.current
    val ui by PhoneGuidanceSessionStore.state.collectAsState()
    val metric = remember(context) { PhoneGeneralSettingsPreferences(context).load().isMetric }
    val locationPermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            if (PhoneMapLocationContext.hasPermission(context)) {
                PhoneRecordingService.request(context, PhoneRecordingService.ACTION_GUIDANCE_RETRY)
            }
        }
    val retryLocation = {
        if (PhoneMapLocationContext.hasPermission(context)) {
            PhoneRecordingService.request(context, PhoneRecordingService.ACTION_GUIDANCE_RETRY)
        } else {
            locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        }
    }
    val guidance = ui.guidance
    if (ui.message == PhoneGuidanceMessage.IDLE && ui.session == null && ui.pendingDecision == null) return
    Card(Modifier.fillMaxWidth().testTag("phone-guidance-panel")) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(stringResource(R.string.phone_guidance_title), style = MaterialTheme.typography.titleSmall)
            when {
                ui.message == PhoneGuidanceMessage.LOADING -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.phone_guidance_loading))
                    }
                }
                ui.message == PhoneGuidanceMessage.FAILED ->
                    Text(
                        stringResource(R.string.phone_guidance_start_failed),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                ui.message == PhoneGuidanceMessage.GPS_UNAVAILABLE ||
                    ui.message == PhoneGuidanceMessage.PERMISSION_REQUIRED ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            stringResource(
                                if (ui.message == PhoneGuidanceMessage.PERMISSION_REQUIRED) {
                                    R.string.phone_guidance_permission_required
                                } else {
                                    R.string.phone_guidance_gps_unavailable
                                },
                            ),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        OutlinedButton(onClick = retryLocation) {
                            Text(stringResource(R.string.phone_guidance_retry_location))
                        }
                    }
                guidance == null -> Unit
                else -> GuidanceSummary(context, guidance, metric, ui.activityProfile)
            }
            if (ui.session != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            PhoneRecordingService.request(
                                context,
                                if (ui.paused) PhoneRecordingService.ACTION_GUIDANCE_RESUME else PhoneRecordingService.ACTION_GUIDANCE_PAUSE,
                            )
                        },
                    ) {
                        Text(
                            stringResource(
                                if (ui.paused) R.string.common_action_resume else R.string.common_action_pause,
                            ),
                        )
                    }
                    OutlinedButton(onClick = {
                        PhoneRecordingService.request(context, PhoneRecordingService.ACTION_GUIDANCE_STOP)
                    }) {
                        Text(stringResource(R.string.phone_guidance_stop))
                    }
                }
            }
        }
    }
    ui.pendingDecision?.let { decision ->
        val reverse = decision == PhoneGuidanceDecision.REVERSE_ROUTE
        val titleResource =
            if (reverse) R.string.phone_guidance_reverse_title else R.string.phone_guidance_start_here_title
        val messageResource =
            if (reverse) R.string.phone_guidance_reverse_message else R.string.phone_guidance_start_here_message
        val acceptAction =
            if (reverse) {
                PhoneRecordingService.ACTION_GUIDANCE_ACCEPT_REVERSE
            } else {
                PhoneRecordingService.ACTION_GUIDANCE_ACCEPT_START_HERE
            }
        val actionResource =
            if (reverse) R.string.phone_guidance_reverse_action else R.string.phone_guidance_start_here_action
        AlertDialog(
            onDismissRequest = {
                PhoneRecordingService.request(context, PhoneRecordingService.ACTION_GUIDANCE_DISMISS_DECISION)
            },
            title = {
                Text(
                    stringResource(titleResource),
                )
            },
            text = {
                Text(
                    stringResource(messageResource),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    PhoneRecordingService.request(
                        context,
                        acceptAction,
                    )
                }) {
                    Text(
                        stringResource(actionResource),
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    PhoneRecordingService.request(context, PhoneRecordingService.ACTION_GUIDANCE_DISMISS_DECISION)
                }) { Text(stringResource(R.string.common_action_cancel)) }
            },
        )
    }
}

@Composable
@Suppress("FunctionNaming", "LongMethod") // Compose naming; the rows follow the watch's order.
internal fun PhoneHikeSettingsPanel() {
    val context = LocalContext.current
    val preferences = remember(context) { PhoneGuidanceFeedbackPreferences(context) }
    var settings by remember(context) { mutableStateOf(preferences.load()) }
    var dashboard by remember { mutableStateOf(false) }
    val onChange: (PhoneGuidanceFeedbackSettings) -> Unit = {
        settings = it
        preferences.save(it)
    }
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (dashboard) {
            OutlinedButton(onClick = { dashboard = false }) { Text(stringResource(R.string.common_action_back)) }
            phoneGuidanceDashboardSettings()
            return@Column
        }
        mapToolsMapsToggle(
            label = stringResource(R.string.phone_guidance_compact_popup),
            checked = settings.compactPopupEnabled,
            onCheckedChange = { onChange(settings.copy(compactPopupEnabled = it)) },
        )
        mapToolsMapsToggle(
            label = stringResource(R.string.phone_guidance_map_progress),
            checked = settings.mapProgressEnabled,
            onCheckedChange = { onChange(settings.copy(mapProgressEnabled = it)) },
        )
        mapToolsMapsToggle(
            label = stringResource(R.string.phone_guidance_off_route_alerts),
            checked = settings.offRouteAlertsEnabled,
            onCheckedChange = { onChange(settings.copy(offRouteAlertsEnabled = it)) },
        )
        mapToolsMapsToggle(
            label = stringResource(R.string.phone_guidance_haptics),
            checked = settings.hapticsEnabled,
            onCheckedChange = { onChange(settings.copy(hapticsEnabled = it)) },
        )
        mapToolsMapsToggle(
            label = stringResource(R.string.phone_guidance_voice),
            checked = settings.voiceEnabled,
            onCheckedChange = { onChange(settings.copy(voiceEnabled = it)) },
        )
        mapToolsSettingsSection(
            title = stringResource(R.string.phone_rec_dashboard),
            summary = stringResource(R.string.phone_rec_dashboard_summary),
            onClick = { dashboard = true },
        )
        Text(stringResource(R.string.phone_settings_advanced))
        PhoneGuidanceOptions(settings, onChange)
        mapToolsMapsToggle(
            label = stringResource(R.string.phone_guidance_screen_off_saver),
            checked = settings.screenOffSaverEnabled,
            onCheckedChange = { onChange(settings.copy(screenOffSaverEnabled = it)) },
        )
        mapToolsMapsToggle(
            label = stringResource(R.string.phone_guidance_elevation_progress),
            checked = settings.elevationProgressEnabled,
            onCheckedChange = { onChange(settings.copy(elevationProgressEnabled = it)) },
        )
    }
}

@Composable
@Suppress("FunctionNaming") // Compose UI functions use uppercase names.
private fun PhoneGuidanceOptions(
    settings: PhoneGuidanceFeedbackSettings,
    onChange: (PhoneGuidanceFeedbackSettings) -> Unit,
) {
    val startOptions =
        listOf(
            "GO_TO_START" to stringResource(R.string.phone_guidance_route_start_beginning),
            "NEAREST_POINT" to stringResource(R.string.phone_guidance_route_start_nearest),
            "ASK" to stringResource(R.string.phone_guidance_route_start_ask),
        )
    mapToolsMapSettingPicker(
        label = stringResource(R.string.phone_guidance_route_start),
        selectedLabel = startOptions.first { it.first == settings.routeStartBehavior }.second,
        options = startOptions,
        onSelect = { value ->
            onChange(settings.copy(routeStartBehavior = value))
        },
    )
    val reverseOptions =
        listOf(
            "ASK" to stringResource(R.string.phone_guidance_reverse_near_end),
            "NEVER" to stringResource(R.string.phone_guidance_reverse_never),
        )
    mapToolsMapSettingPicker(
        label = stringResource(R.string.phone_guidance_reverse_suggestion),
        selectedLabel = reverseOptions.first { it.first == settings.reverseSuggestionMode }.second,
        options = reverseOptions,
        onSelect = { value ->
            onChange(settings.copy(reverseSuggestionMode = value))
        },
    )
    val turnOptions =
        listOf(
            "ALL" to stringResource(R.string.phone_guidance_turn_alerts_all),
            "IMPORTANT" to stringResource(R.string.phone_guidance_turn_alerts_important),
            "OFF" to stringResource(R.string.phone_guidance_turn_alerts_off),
        )
    mapToolsMapSettingPicker(
        label = stringResource(R.string.phone_guidance_turn_alerts),
        selectedLabel = turnOptions.first { it.first == settings.turnAlertsMode }.second,
        options = turnOptions,
        onSelect = { value ->
            onChange(settings.copy(turnAlertsMode = value))
        },
    )
    PhoneOffRouteOptions(settings, onChange)
}

@Composable
@Suppress("FunctionNaming") // Compose UI functions use uppercase names.
private fun PhoneOffRouteOptions(
    settings: PhoneGuidanceFeedbackSettings,
    onChange: (PhoneGuidanceFeedbackSettings) -> Unit,
) {
    mapToolsMapSettingPicker(
        label = stringResource(R.string.phone_guidance_off_route_distance),
        selectedLabel = stringResource(R.string.phone_guidance_distance_meters, settings.offRouteThresholdMeters),
        options =
            PHONE_OFF_ROUTE_DISTANCES.map { it to stringResource(R.string.phone_guidance_distance_meters, it) },
        onSelect = { value ->
            onChange(settings.copy(offRouteThresholdMeters = value))
        },
    )
    mapToolsMapSettingPicker(
        label = stringResource(R.string.phone_guidance_off_route_repeat),
        selectedLabel = stringResource(R.string.phone_guidance_interval_seconds, settings.offRouteRepeatSeconds),
        options =
            PHONE_OFF_ROUTE_REPEATS.map { it to stringResource(R.string.phone_guidance_interval_seconds, it) },
        onSelect = { value ->
            onChange(settings.copy(offRouteRepeatSeconds = value))
        },
    )
}

@Composable
@Suppress("FunctionNaming") // Compose UI functions use uppercase names.
internal fun PhoneGuidanceQuickControl(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val ui by PhoneGuidanceSessionStore.state.collectAsState()
    val metric = remember(context) { PhoneGeneralSettingsPreferences(context).load().isMetric }
    val visible = ui.session != null
    val guidance = ui.guidance

    LaunchedEffect(visible) {
        if (!visible) onExpandedChange(false)
    }
    if (!visible) return
    val revision by PhoneGuidanceFeedbackChanges.revision.collectAsState()
    val settings = remember(context, revision) { PhoneGuidanceFeedbackPreferences(context).load() }
    if (!phoneGuidancePopupVisible(settings, ui)) {
        if (settings.mapProgressEnabled) PhoneGuidanceMapProgress(ui, metric)
        return
    }

    val paused = ui.paused
    val background = if (paused) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer
    val foreground = if (paused) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimaryContainer
    val instruction = guidance?.nextInstruction
    val command = instruction?.command
    val instructionLabel =
        when {
            ui.message == PhoneGuidanceMessage.GPS_UNAVAILABLE ->
                stringResource(
                    R.string.phone_guidance_waiting_location,
                )
            ui.message == PhoneGuidanceMessage.PERMISSION_REQUIRED ->
                stringResource(
                    R.string.phone_guidance_permission_required,
                )
            guidance == null -> stringResource(R.string.phone_guidance_loading)
            guidance.mode == TrailGuidanceMode.TO_START -> stringResource(R.string.phone_guidance_to_start)
            guidance.mode == TrailGuidanceMode.WAITING_FOR_LOCATION ->
                stringResource(
                    R.string.phone_guidance_waiting_location,
                )
            guidance.mode == TrailGuidanceMode.FINISHED -> stringResource(R.string.phone_guidance_arrived)
            else -> {
                val hintedMessage = instruction?.message?.takeIf { it != command?.message }
                hintedMessage ?: stringResource(command.resource())
            }
        }
    val instructionDistance =
        guidance?.let {
            if (it.mode == TrailGuidanceMode.TO_START) it.distanceToStartMeters else it.distanceToInstructionMeters
        }
    val arrow = guidance?.let(::guidanceArrow) ?: "↑"

    val distanceLabel =
        instructionDistance
            ?.takeIf { guidance.mode != TrailGuidanceMode.FINISHED }
            ?.let { formatGuidanceDistance(context, it, metric) }
    // The distance leads when there is one; the instruction becomes the second line.
    val headline = distanceLabel ?: instructionLabel
    val detail =
        when {
            paused -> stringResource(R.string.phone_guidance_paused_short)
            distanceLabel != null -> instructionLabel
            else -> null
        }

    Surface(
        modifier = Modifier.testTag("phone-guidance-quick-control"),
        shape = RoundedCornerShape(20.dp),
        color = background,
        contentColor = foreground,
        shadowElevation = 6.dp,
    ) {
        // Scrolls instead of being cut off when the tool panel leaves little map height.
        Column(
            modifier =
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier =
                    Modifier
                        .clickable(role = Role.Button) { onExpandedChange(!expanded) }
                        .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(arrow, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        headline,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = if (expanded) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    detail?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = if (expanded) 3 else 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription =
                        stringResource(
                            if (expanded) {
                                R.string.phone_guidance_collapse_controls
                            } else {
                                R.string.phone_guidance_expand_controls
                            },
                        ),
                    modifier = Modifier.size(20.dp),
                )
            }
            if (!expanded && settings.mapProgressEnabled) PhoneGuidanceQuickDetails(ui, metric)
            if (expanded) {
                PhoneGuidanceQuickDetails(ui, metric)
                if (settings.elevationProgressEnabled) PhoneGuidanceElevationProgress(ui, metric)
                PhoneGuidanceQuickActions(paused, onDone = { onExpandedChange(false) })
            }
        }
    }
}

@Composable
@Suppress("FunctionNaming") // Compose UI functions use uppercase names.
private fun GuidanceSummary(
    context: Context,
    guidance: TrailGuidanceState,
    isMetric: Boolean,
    profile: PhoneActivityProfile,
) {
    val instruction = guidance.nextInstruction
    val command = instruction?.command
    val arrow = guidanceArrow(guidance)
    val instructionText =
        when (guidance.mode) {
            TrailGuidanceMode.TO_START -> stringResource(R.string.phone_guidance_to_start)
            TrailGuidanceMode.WAITING_FOR_LOCATION -> stringResource(R.string.phone_guidance_waiting_location)
            TrailGuidanceMode.FINISHED -> stringResource(R.string.phone_guidance_arrived)
            else -> {
                val hintedMessage = instruction?.message?.takeIf { message -> message != command?.message }
                if (hintedMessage != null) hintedMessage else stringResource(command.resource())
            }
        }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(54.dp).height(48.dp), contentAlignment = Alignment.Center) {
            Text(arrow, fontSize = 40.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                instructionText,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val turnDistance =
                if (guidance.mode ==
                    TrailGuidanceMode.TO_START
                ) {
                    guidance.distanceToStartMeters
                } else {
                    guidance.distanceToInstructionMeters
                }
            turnDistance?.let {
                Text(
                    stringResource(R.string.phone_guidance_in_distance, formatGuidanceDistance(context, it, isMetric)),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (guidance.offRoute) {
                Text(
                    stringResource(R.string.phone_guidance_off_route),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
    phoneGuidanceDashboardDisplay(context, guidance, isMetric, profile)
}

private fun guidanceArrow(guidance: TrailGuidanceState): String =
    when (guidance.mode) {
        TrailGuidanceMode.TO_START,
        TrailGuidanceMode.WAITING_FOR_LOCATION,
        -> "↑"
        TrailGuidanceMode.FINISHED -> "⚑"
        else ->
            when (guidance.nextInstruction?.command) {
                TrailGuidanceCommand.SLIGHT_LEFT -> "↖"
                TrailGuidanceCommand.LEFT -> "←"
                TrailGuidanceCommand.SHARP_LEFT -> "↰"
                TrailGuidanceCommand.SLIGHT_RIGHT -> "↗"
                TrailGuidanceCommand.RIGHT -> "→"
                TrailGuidanceCommand.SHARP_RIGHT -> "↱"
                TrailGuidanceCommand.FINISH -> "⚑"
                else -> "↑"
            }
    }

private fun TrailGuidanceCommand?.resource(): Int =
    when (this) {
        TrailGuidanceCommand.SLIGHT_LEFT -> R.string.phone_guidance_slight_left
        TrailGuidanceCommand.LEFT -> R.string.phone_guidance_left
        TrailGuidanceCommand.SHARP_LEFT -> R.string.phone_guidance_sharp_left
        TrailGuidanceCommand.SLIGHT_RIGHT -> R.string.phone_guidance_slight_right
        TrailGuidanceCommand.RIGHT -> R.string.phone_guidance_right
        TrailGuidanceCommand.SHARP_RIGHT -> R.string.phone_guidance_sharp_right
        TrailGuidanceCommand.FINISH -> R.string.phone_guidance_arrived
        else -> R.string.phone_guidance_continue
    }

internal fun formatGuidanceDistance(
    context: Context,
    meters: Double?,
    isMetric: Boolean,
): String {
    if (meters == null || !meters.isFinite()) return context.getString(R.string.phone_guidance_unavailable)
    return if (isMetric) {
        if (meters < 1_000.0) {
            context.getString(R.string.phone_guidance_meters, meters.toInt())
        } else {
            context.getString(R.string.phone_guidance_kilometers, meters / 1_000.0)
        }
    } else {
        val miles = meters / 1_609.344
        if (miles < 0.1) {
            context.getString(R.string.phone_guidance_feet, (meters * 3.28084).toInt())
        } else {
            context.getString(R.string.phone_guidance_miles, miles)
        }
    }
}

internal fun formatGuidanceDuration(
    context: Context,
    seconds: Long,
): String {
    val minutes = seconds.coerceAtLeast(0L) / 60L
    val hours = minutes / 60L
    return if (hours > 0L) {
        context.getString(R.string.phone_guidance_duration_hours, hours, minutes % 60L)
    } else {
        context.getString(R.string.phone_guidance_duration_minutes, minutes)
    }
}
