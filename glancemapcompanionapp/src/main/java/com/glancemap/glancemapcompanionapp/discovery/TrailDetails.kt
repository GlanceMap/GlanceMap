package com.glancemap.glancemapcompanionapp.discovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.hike.PhoneHikePlanTripDialog
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeTripRoute
import java.time.LocalDate

/** One trail: its main facts, or all of them while the panel is expanded, and hiking, planning or saving it. */
@Composable
internal fun TrailDetails(
    state: OpenTrailState,
    savedRouteId: String?,
    display: FindTrailsDisplay,
    edits: TrailDetailsEdits,
    actions: FindTrailsPanelActions,
) {
    val scroll = rememberScrollState()
    // The short view starts at its top again, not somewhere the longer one was scrolled to.
    LaunchedEffect(display.expanded) { if (!display.expanded) scroll.scrollTo(0) }
    Column(Modifier.fillMaxSize().testTag("trail-details")) {
        TrailDetailsHeader(state, display.isMetric, edits.onBack)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.loading) TrailDetailsLoading()
            state.problem?.let { TrailDetailsProblem(it) }
            if (savedRouteId != null) SavedTrailNote(actions.onOpenLibrary)
            if (state.trail.canSave) {
                TrailFacts(state.trail, display.isMetric)
                TrailMoreButton(display.expanded, actions.onMoreInfo)
                if (display.expanded) {
                    TrailMoreFacts(state.trail, display.isMetric)
                    TrailSourceButton(state.trail)
                }
            }
        }
        val send = actions.onSendRoute?.let { send -> savedRouteId?.let { id -> { send(id) } } }
        TrailDetailsButtons(state, edits, display.isMetric, send, saved = savedRouteId != null)
    }
}

@Composable
private fun TrailDetailsHeader(
    state: OpenTrailState,
    isMetric: Boolean,
    onBack: () -> Unit,
) {
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_action_back))
        }
        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(
                trailTitle(state.trail),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val facts =
                listOfNotNull(
                    state.trail.difficulty?.let { stringResource(it.nameResource) },
                    state.metersAway?.let { trailDistanceAway(it, isMetric) },
                )
            if (facts.isNotEmpty()) {
                Text(
                    facts.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        TrailSignBadge(state.trail.sign)
    }
}

@Composable
private fun TrailDetailsLoading() {
    LinearProgressIndicator(Modifier.fillMaxWidth())
    Text(
        stringResource(R.string.trails_detail_loading),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun TrailDetailsProblem(problem: OpenTrailProblem) {
    val message =
        when (problem) {
            OpenTrailProblem.OFFLINE -> R.string.trails_detail_offline
            OpenTrailProblem.SERVICE -> R.string.trails_detail_failed
            OpenTrailProblem.TOO_LONG -> R.string.trails_detail_too_long
        }
    Text(stringResource(message), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable
private fun SavedTrailNote(onOpenLibrary: () -> Unit) {
    Surface(
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(
            Modifier.padding(start = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(
                stringResource(R.string.trails_saved),
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
            )
            TextButton(onOpenLibrary) { Text(stringResource(R.string.trails_action_show)) }
        }
    }
}

/** Opens the rest of the trail's facts and closes them again, always in the same place. */
@Composable
private fun TrailMoreButton(
    expanded: Boolean,
    onChange: (more: Boolean) -> Unit,
) {
    val state =
        stringResource(if (expanded) R.string.settings_section_expanded else R.string.settings_section_collapsed)
    TextButton(
        onClick = { onChange(!expanded) },
        modifier = Modifier.testTag("trail-more").semantics { stateDescription = state },
    ) {
        Text(stringResource(if (expanded) R.string.trails_action_less else R.string.trails_action_more))
        Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null)
    }
}

/** Where the trail was published. */
@Composable
private fun TrailSourceButton(trail: PublishedTrail) {
    val uriHandler = LocalUriHandler.current
    TextButton(onClick = { uriHandler.openUri(trail.source.url) }) {
        Text(stringResource(R.string.trails_action_source))
    }
}

@Composable
private fun TrailDetailsButtons(
    state: OpenTrailState,
    edits: TrailDetailsEdits,
    metric: Boolean,
    /** Set for a saved trail when the hiker uses a watch. */
    onSend: (() -> Unit)?,
    saved: Boolean,
) {
    val uriHandler = LocalUriHandler.current
    val source = stringResource(R.string.trails_action_source) to { uriHandler.openUri(state.trail.source.url) }
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.saveFailed) {
            Text(
                stringResource(R.string.trails_save_failed),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error,
            )
        }
        when {
            state.loading -> Unit
            state.problem == OpenTrailProblem.TOO_LONG -> TrailButtons(listOf(source))
            state.problem != null ->
                TrailButtons(listOf(stringResource(R.string.trails_action_retry) to edits.onRetry, source))
            else -> TrailHikeButtons(state, edits, metric, if (saved) onSend else edits.onSave, saved)
        }
    }
}

/** Open in Activity, Trip Plan, then Save, which becomes Send to Watch once the trail is saved. */
@Composable
private fun TrailHikeButtons(
    state: OpenTrailState,
    edits: TrailDetailsEdits,
    metric: Boolean,
    onKeep: (() -> Unit)?,
    saved: Boolean,
) {
    val enabled = !state.saving
    var planning by rememberSaveable(state.trail.id) { mutableStateOf(false) }
    // In a longer language the row wraps instead of cutting a label.
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Button(onClick = { edits.onHike(null) }, enabled = enabled, contentPadding = ButtonPadding) {
            TrailButtonLabel(Icons.Filled.Today, R.string.library_open_in_activity)
        }
        OutlinedButton(onClick = { planning = true }, enabled = enabled, contentPadding = ButtonPadding) {
            TrailButtonLabel(Icons.Filled.EditCalendar, R.string.menu_trip_plan)
        }
        onKeep?.let { keep ->
            OutlinedIconButton(onClick = keep, enabled = enabled) {
                Icon(
                    if (saved) Icons.Filled.Watch else Icons.Filled.Save,
                    stringResource(if (saved) R.string.transfer_title_send_to_watch else R.string.trails_action_save),
                    Modifier.size(20.dp),
                )
            }
        }
    }
    state.trail.profile?.takeIf { planning }?.let { profile ->
        val route =
            PhoneHikeTripRoute(
                title = state.trail.title,
                distanceMeters = profile.totalDistanceMeters,
                walkingSeconds = profile.estimatedDurationSeconds,
                startDate = LocalDate.now(),
                metric = metric,
            )
        PhoneHikePlanTripDialog(route, onDismiss = { planning = false }) {
            planning = false
            edits.onHike(it)
        }
    }
}

@Composable
private fun TrailButtonLabel(
    icon: ImageVector,
    label: Int,
) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
    Text(stringResource(label), Modifier.padding(start = 6.dp), maxLines = 1)
}

private val ButtonPadding = PaddingValues(horizontal = 14.dp)
