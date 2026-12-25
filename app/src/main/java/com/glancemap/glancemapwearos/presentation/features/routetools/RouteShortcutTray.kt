package com.glancemap.glancemapwearos.presentation.features.routetools

import android.content.res.Resources
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.ViewComfyAlt
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.IconButton
import androidx.wear.compose.material3.IconButtonDefaults
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.glancemap.glancemapwearos.R
import com.glancemap.glancemapwearos.presentation.ui.cappedFontScale

private val TRAY_ROW_HEIGHT = 48.dp
private const val TRAY_ROWS = 3

/** Where the time ends below the top edge, with a small gap. */
private val TIME_ROOM = 28.dp

/** How far Full moves down inside its touch area, and how far the whole tray moves down. */
internal data class ShortcutTrayTimeRoom(
    val fullDrop: Dp = 0.dp,
    val trayDrop: Dp = 0.dp,
)

/** A chip's height, and how far it is drawn below the middle of its touch area. */
private data class ShortcutChipSize(
    val height: Dp,
    val visualDrop: Dp = 0.dp,
)

/** Keeps Full clear of the time. Only watches too small for that move the grid off the side buttons' line. */
internal fun shortcutTrayTimeRoom(
    screenHeight: Dp,
    actionHeight: Dp,
): ShortcutTrayTimeRoom {
    val spareInRow = (TRAY_ROW_HEIGHT - shortcutChipHeight(actionHeight)) / 2
    val fullTop = screenHeight / 2 - TRAY_ROW_HEIGHT * 2 + spareInRow
    val missing = (TIME_ROOM - fullTop).coerceAtLeast(0.dp)
    val fullDrop = missing.coerceAtMost(spareInRow)
    return ShortcutTrayTimeRoom(fullDrop = fullDrop, trayDrop = missing - fullDrop)
}

private fun shortcutChipHeight(actionHeight: Dp): Dp = (actionHeight + 6.dp).coerceIn(32.dp, 36.dp)

// Keep the existing actions and 48 dp chip targets together in the compact tray.
@Composable
@Suppress("FunctionNaming", "LongMethod", "LongParameterList")
internal fun BoxScope.RouteShortcutTray(
    expanded: Boolean,
    timeShown: Boolean,
    mapFocusMode: Boolean,
    keepAppOpen: Boolean,
    edgePadding: Dp,
    anchorSize: Dp,
    actionHeight: Dp,
    iconSize: Dp,
    recordingActive: Boolean,
    recordingPaused: Boolean,
    recordingSaving: Boolean,
    headingReferenceTestActive: Boolean,
    onToggleExpanded: () -> Unit,
    onKeepAppOpenClick: () -> Unit,
    onGpxToolsClick: () -> Unit,
    onCreatePoiClick: () -> Unit,
    onMapFocusClick: () -> Unit,
    onRecordingClick: () -> Unit,
    onHeadingReferenceMark: (Float) -> Unit,
) {
    val resources = LocalResources.current
    var headingReferenceIndex by remember(headingReferenceTestActive) { mutableIntStateOf(0) }
    val headingReferenceDeg = headingReferenceIndex * 90f
    val chipSize = ShortcutChipSize(actionHeight)
    BoxWithConstraints(
        modifier =
            Modifier
                .align(Alignment.Center)
                .fillMaxSize(),
    ) {
        val timeRoom = if (timeShown) shortcutTrayTimeRoom(maxHeight, actionHeight) else ShortcutTrayTimeRoom()
        AnimatedVisibility(
            visible = expanded,
            modifier =
                Modifier
                    .align(Alignment.Center)
                    // Center the 2×2 grid on the side buttons, with Full one row above.
                    .offset(y = timeRoom.trayDrop - TRAY_ROW_HEIGHT / 2),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Column(
                modifier =
                    Modifier
                        .heightIn(
                            max = TRAY_ROW_HEIGHT * TRAY_ROWS,
                        ).verticalScroll(rememberScrollState(), enabled = headingReferenceTestActive),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                if (headingReferenceTestActive) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ShortcutActionChip(
                            text =
                                stringResource(
                                    R.string.gpx_ref,
                                    headingReferenceLabel(headingReferenceIndex, resources),
                                ),
                            size = chipSize,
                            onClick = { headingReferenceIndex = (headingReferenceIndex + 1) % 4 },
                        )
                        ShortcutActionChip(
                            text = stringResource(R.string.gpx_mark),
                            size = chipSize,
                            onClick = { onHeadingReferenceMark(headingReferenceDeg) },
                        )
                    }
                }
                ShortcutActionChip(
                    text =
                        stringResource(
                            if (mapFocusMode) {
                                R.string.navigation_exit_map_focus_shortcut
                            } else {
                                R.string.navigation_map_focus_shortcut
                            },
                        ),
                    size = ShortcutChipSize(actionHeight, visualDrop = timeRoom.fullDrop),
                    onClick = onMapFocusClick,
                    accessibilityLabel =
                        stringResource(
                            if (mapFocusMode) {
                                R.string.navigation_exit_map_focus
                            } else {
                                R.string.navigation_enter_map_focus
                            },
                        ),
                ) {
                    if (!mapFocusMode) {
                        Icon(
                            imageVector = Icons.Default.Fullscreen,
                            contentDescription = null,
                            modifier = Modifier.size(iconSize),
                            tint = Color.White,
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        ShortcutActionChip(
                            text = stringResource(R.string.common_poi),
                            size = chipSize,
                            onClick = onCreatePoiClick,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(iconSize),
                                tint = Color(0xFFFFD54F),
                            )
                        }
                        ShortcutActionChip(
                            text = stringResource(R.string.common_gpx),
                            size = chipSize,
                            onClick = onGpxToolsClick,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(iconSize),
                                tint = Color.White,
                            )
                        }
                    }
                    Column {
                        ShortcutActionChip(
                            text = stringResource(R.string.gpx_stay),
                            size = chipSize,
                            onClick = onKeepAppOpenClick,
                        ) {
                            Icon(
                                imageVector =
                                    if (keepAppOpen) {
                                        Icons.Default.Visibility
                                    } else {
                                        Icons.Default.VisibilityOff
                                    },
                                contentDescription = null,
                                modifier = Modifier.size(iconSize),
                                tint =
                                    if (keepAppOpen) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        Color.White
                                    },
                            )
                        }
                        ShortcutActionChip(
                            text =
                                when {
                                    recordingSaving -> stringResource(R.string.common_save)
                                    else -> stringResource(R.string.common_rec)
                                },
                            size = chipSize,
                            onClick = onRecordingClick,
                        ) {
                            RecordingShortcutIcon(
                                iconSize = iconSize,
                                recordingSaving = recordingSaving,
                                recordingPaused = recordingPaused,
                                recordingActive = recordingActive,
                            )
                        }
                    }
                }
            }
        }

        IconButton(
            onClick = onToggleExpanded,
            modifier =
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = edgePadding)
                    .size(anchorSize),
            colors =
                IconButtonDefaults.iconButtonColors(
                    containerColor = Color.Black.copy(alpha = 0.78f),
                    contentColor = Color.White,
                ),
        ) {
            if (expanded) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.gpx_close_shortcuts),
                    modifier = Modifier.size(iconSize),
                )
            } else {
                Icon(
                    imageVector = Icons.Default.ViewComfyAlt,
                    contentDescription = stringResource(R.string.gpx_open_shortcuts),
                    modifier = Modifier.size(iconSize),
                )
            }
        }
    }
}

private fun headingReferenceLabel(
    index: Int,
    resources: Resources,
): String =
    when (index) {
        0 -> resources.getString(R.string.navigate_n)
        1 -> resources.getString(R.string.navigate_e)
        2 -> resources.getString(R.string.navigate_s)
        else -> resources.getString(R.string.gpx_w)
    }

@Composable
@Suppress("FunctionNaming")
private fun ShortcutActionChip(
    text: String,
    size: ShortcutChipSize,
    onClick: () -> Unit,
    accessibilityLabel: String? = null,
    icon: (@Composable () -> Unit)? = null,
) {
    val hitTargetHeight = size.height.coerceAtLeast(TRAY_ROW_HEIGHT)
    val hitTargetWidth = 68.dp.coerceAtLeast(48.dp)
    val visualWidth = 64.dp
    val visualHeight = shortcutChipHeight(size.height)

    Box(
        modifier =
            Modifier
                .width(hitTargetWidth)
                .height(hitTargetHeight)
                .semantics {
                    if (accessibilityLabel != null) contentDescription = accessibilityLabel
                }.clickable(
                    role = Role.Button,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier =
                Modifier
                    .offset(y = size.visualDrop)
                    .width(visualWidth)
                    .height(visualHeight)
                    .background(
                        color = Color.Black.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(percent = 50),
                    ).padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            cappedFontScale(maxFontScale = 1f) {
                icon?.invoke()
                Text(
                    text = text,
                    color = Color.White,
                    fontSize = 12.sp,
                    lineHeight = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun RecordingShortcutIcon(
    iconSize: Dp,
    recordingSaving: Boolean,
    recordingPaused: Boolean,
    recordingActive: Boolean,
) {
    Box(
        modifier =
            Modifier
                .size((iconSize * 0.82f).coerceAtLeast(13.dp))
                .background(
                    color = Color.White.copy(alpha = 0.18f),
                    shape = CircleShape,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size((iconSize * 0.54f).coerceAtLeast(8.dp))
                    .background(
                        color =
                            when {
                                recordingSaving -> Color(0xFFFFD54F)
                                recordingPaused -> Color(0xFFFFB74D)
                                recordingActive -> Color(0xFFFF1744)
                                else -> Color(0xFFFF5252)
                            },
                        shape = CircleShape,
                    ),
        )
    }
}
