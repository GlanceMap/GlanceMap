package com.glancemap.glancemapcompanionapp.discovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** One trail: its main facts, or all of them while the panel is expanded, and saving it to the Library. */
@Composable
internal fun TrailDetails(
    state: OpenTrailState,
    savedRouteId: String?,
    display: FindTrailsDisplay,
    edits: TrailDetailsEdits,
    actions: FindTrailsPanelActions,
) {
    Column(Modifier.fillMaxSize().testTag("trail-details")) {
        TrailDetailsHeader(state, display.isMetric, edits.onBack)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.loading) TrailDetailsLoading()
            state.problem?.let { TrailDetailsProblem(it) }
            if (savedRouteId != null) SavedTrailActions(savedRouteId, actions)
            if (state.trail.canSave && (savedRouteId == null || display.expanded)) {
                TrailFacts(state.trail, display)
            }
        }
        TrailDetailsButtons(state, savedRouteId != null, display.expanded, edits, actions.onMoreInfo)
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
                state.trail.title,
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

/** Where a saved trail can go next; opening one leaves the Active activity as it is. */
@Composable
private fun SavedTrailActions(
    routeId: String,
    actions: FindTrailsPanelActions,
) {
    Surface(
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.trails_saved), style = MaterialTheme.typography.titleSmall)
        }
    }
    val wide = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    Button(onClick = { actions.onOpenRoute(routeId) }, modifier = wide) {
        TrailButtonLabel(Icons.Filled.Today, R.string.day_sheet_open_activity)
    }
    actions.onSendRoute?.let { send ->
        OutlinedButton(onClick = { send(routeId) }, modifier = wide) {
            TrailButtonLabel(Icons.Filled.Watch, R.string.transfer_title_send_to_watch)
        }
    }
    OutlinedButton(onClick = actions.onOpenLibrary, modifier = wide) {
        TrailButtonLabel(Icons.Filled.FolderOpen, R.string.trails_action_show)
    }
    Text(stringResource(R.string.trails_saved_note), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun TrailButtonLabel(
    icon: ImageVector,
    label: Int,
) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
    Text(stringResource(label), Modifier.padding(start = 8.dp))
}

@Composable
private fun TrailDetailsButtons(
    state: OpenTrailState,
    saved: Boolean,
    expanded: Boolean,
    edits: TrailDetailsEdits,
    onMoreInfo: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    val source = stringResource(R.string.trails_action_source) to { uriHandler.openUri(state.trail.source.url) }
    val more = stringResource(R.string.trails_action_more) to onMoreInfo
    val details = if (expanded) source else more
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
            state.problem == OpenTrailProblem.TOO_LONG -> TrailButtons(source)
            state.problem != null ->
                TrailButtons(stringResource(R.string.trails_action_retry) to edits.onRetry, source)
            saved ->
                OutlinedButton(details.second, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(details.first) }
            else ->
                TrailButtons(
                    primary = stringResource(R.string.trails_action_save) to edits.onSave,
                    secondary = details,
                    primaryEnabled = !state.saving,
                )
        }
    }
}
