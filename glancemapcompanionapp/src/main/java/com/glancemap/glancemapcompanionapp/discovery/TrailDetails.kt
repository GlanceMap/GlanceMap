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
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Navigation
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
import androidx.compose.material3.TextButton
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

/** One trail: its main facts, or all of them while the panel is expanded, and hiking, planning or saving it. */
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
            if (savedRouteId != null) SavedTrailNote(actions.onOpenLibrary)
            if (state.trail.canSave) {
                TrailFacts(state.trail, display)
                TrailMoreButton(state.trail, display.expanded, actions.onMoreInfo)
            }
        }
        val send = actions.onSendRoute?.let { send -> savedRouteId?.let { id -> { send(id) } } }
        TrailDetailsButtons(state, edits, send, saved = savedRouteId != null)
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

/** More of the trail, then where it was published once everything is shown. */
@Composable
private fun TrailMoreButton(
    trail: PublishedTrail,
    expanded: Boolean,
    onMoreInfo: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    TextButton(onClick = { if (expanded) uriHandler.openUri(trail.source.url) else onMoreInfo() }) {
        Text(stringResource(if (expanded) R.string.trails_action_source else R.string.trails_action_more))
    }
}

@Composable
private fun TrailDetailsButtons(
    state: OpenTrailState,
    edits: TrailDetailsEdits,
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
            state.problem == OpenTrailProblem.TOO_LONG -> TrailButtons(source)
            state.problem != null ->
                TrailButtons(stringResource(R.string.trails_action_retry) to edits.onRetry, source)
            else -> TrailHikeButtons(edits, if (saved) onSend else edits.onSave, saved, enabled = !state.saving)
        }
    }
}

/** Start hike, then Plan beside Save, or beside Send to Watch once the trail is saved. */
@Composable
private fun TrailHikeButtons(
    edits: TrailDetailsEdits,
    onKeep: (() -> Unit)?,
    saved: Boolean,
    enabled: Boolean,
) {
    val tall = Modifier.heightIn(min = 48.dp)
    Button(onClick = { edits.onHike(true) }, modifier = tall.fillMaxWidth(), enabled = enabled) {
        TrailButtonLabel(Icons.Filled.Navigation, R.string.trails_action_start)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { edits.onHike(false) }, modifier = tall.weight(1f), enabled = enabled) {
            TrailButtonLabel(Icons.Filled.Today, R.string.trails_action_plan)
        }
        onKeep?.let { keep ->
            OutlinedButton(onClick = keep, modifier = tall.weight(1f), enabled = enabled) {
                if (saved) {
                    TrailButtonLabel(Icons.Filled.Watch, R.string.transfer_title_send_to_watch)
                } else {
                    TrailButtonLabel(Icons.Filled.Bookmark, R.string.trails_action_save)
                }
            }
        }
    }
}

@Composable
private fun TrailButtonLabel(
    icon: ImageVector,
    label: Int,
) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
    Text(stringResource(label), Modifier.padding(start = 8.dp))
}
