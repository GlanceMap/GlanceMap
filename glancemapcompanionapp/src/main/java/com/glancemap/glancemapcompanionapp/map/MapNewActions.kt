package com.glancemap.glancemapcompanionapp.map

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Signpost
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingSessionStore
import com.glancemap.glancemapcompanionapp.map.recording.phoneRecordingActiveColor
import com.glancemap.glancemapcompanionapp.map.recording.phoneRecordingPausedColor
import com.glancemap.glancemapcompanionapp.map.recording.phoneRecordingPausedContentColor
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelMode
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelState
import com.glancemap.glancemapcompanionapp.map.tools.MapToolScaffoldActions
import com.glancemap.glancemapcompanionapp.map.tools.icon
import com.glancemap.trailcore.recording.RecordingSessionLifecycleState
import com.glancemap.trailcore.recording.RecordingSessionPhase

// The toolbar's New button and the strip of actions it opens. Unlike its neighbours it opens no panel of its own.

/** A button, not a tab: always filled, never selected, and its plus turns into a cross while the strip is open. */
@Composable
internal fun MapNewBarItem(
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier,
    showLabel: Boolean = true,
) {
    val label = stringResource(R.string.map_tool_launcher_label)
    val colors = MaterialTheme.colorScheme
    val rotation by animateFloatAsState(if (expanded) CROSS_ROTATION_DEGREES else 0f, label = "mapNewIcon")
    Column(
        modifier =
            modifier
                .clickable(onClick = onToggle, role = Role.Button, interactionSource = null, indication = null)
                .semantics {
                    val toggle = {
                        onToggle()
                        true
                    }
                    if (expanded) collapse(action = toggle) else expand(action = toggle)
                    if (!showLabel) contentDescription = label
                }.testTag("map-new-button"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(width = 56.dp, height = 28.dp).background(colors.primary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Add,
                contentDescription = null,
                tint = colors.onPrimary,
                modifier = Modifier.size(22.dp).rotate(rotation),
            )
        }
        if (!showLabel) return@Column
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Equal tiles stacked on the New button's side: record, add a POI, build a route, find trails. Each one closes the
 * strip.
 */
@Composable
internal fun MapNewActionStrip(
    panel: MapToolPanelState,
    actions: MapToolScaffoldActions,
    startRecording: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val recording by PhoneRecordingSessionStore.state.collectAsStateWithLifecycle()
    val choose: (() -> Unit) -> Unit = { action ->
        actions.onToggleLauncher()
        action()
    }
    Surface(
        modifier = modifier.padding(8.dp).width(MAP_NEW_STRIP_WIDTH).testTag("map-new-strip"),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 3.dp,
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MapNewTileCard(recordingTile(recording.session)) {
                choose {
                    when {
                        recording.session.phase == RecordingSessionPhase.IDLE ->
                            if (actions.recordingStart != null) actions.onOpenRecordingStart() else startRecording()
                        // Opening REC again would close it.
                        panel.activeTool != MapTool.REC || panel.mode == MapToolPanelMode.CLOSED ->
                            actions.onOpenRecording()
                    }
                }
            }
            MapNewTileCard(MapNewTile(R.string.map_tool_shortcut_poi, Icons.Filled.Place)) {
                choose(actions.onAddPoi)
            }
            MapNewTileCard(MapNewTile(R.string.map_tool_shortcut_route, Icons.Filled.Route)) {
                choose(actions.onOpenGpxTools)
            }
            MapNewTileCard(MapNewTile(R.string.trails_title, Icons.Filled.Signpost)) {
                choose(actions.onOpenTrails)
            }
        }
    }
}

/** Covers the map and panels while the strip is open, so a touch there only closes it. */
@Composable
internal fun MapNewDismissArea(onDismiss: () -> Unit) {
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    Box(
        Modifier
            .fillMaxSize()
            .testTag("map-new-dismiss")
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    currentOnDismiss()
                }
            },
    )
}

/** What a tile shows; unspecified colours use the plain tile look. */
private data class MapNewTile(
    @StringRes val label: Int,
    val icon: ImageVector,
    val containerColor: Color = Color.Unspecified,
    val contentColor: Color = Color.Unspecified,
    val iconColor: Color = contentColor,
)

/** Starts a recording when idle; otherwise shows the recording's state, in its usual colours. */
private fun recordingTile(session: RecordingSessionLifecycleState): MapNewTile {
    val icon = Icons.Filled.FiberManualRecord
    return when (session.phase) {
        RecordingSessionPhase.IDLE ->
            MapNewTile(R.string.map_tool_shortcut_rec, icon, iconColor = phoneRecordingActiveColor)
        RecordingSessionPhase.PAUSED ->
            MapNewTile(
                if (session.autoPaused) R.string.phone_rec_status_auto_paused else R.string.phone_rec_status_paused,
                icon,
                phoneRecordingPausedColor,
                phoneRecordingPausedContentColor,
            )
        RecordingSessionPhase.RECORDING ->
            MapNewTile(R.string.phone_rec_status_recording, icon, phoneRecordingActiveColor, Color.White)
        RecordingSessionPhase.SAVING ->
            MapNewTile(R.string.phone_rec_status_saving, icon, phoneRecordingActiveColor, Color.White)
    }
}

@Composable
private fun MapNewTileCard(
    tile: MapNewTile,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = tile.containerColor.orElse(colors.surfaceContainerHighest),
        contentColor = tile.contentColor.orElse(colors.onSurface),
    ) {
        Column(
            modifier = Modifier.heightIn(min = 52.dp).padding(horizontal = 2.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                tile.icon,
                contentDescription = null,
                tint = tile.iconColor.orElse(colors.primary),
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                stringResource(tile.label),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun Color.orElse(fallback: Color): Color = if (this == Color.Unspecified) fallback else this

private const val CROSS_ROTATION_DEGREES = 45f

private val MAP_NEW_STRIP_WIDTH = 92.dp

/** Room the strip needs above the bar; with less it opens below. Four 52dp tiles, their gaps and the padding. */
internal val mapNewStripHeight = 258.dp
