package com.glancemap.glancemapcompanionapp.hike

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Signpost
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/**
 * The Activity panel with nothing open. The header already says so; this offers the ways to get an activity, as four
 * tiles in two rows that fit the panel's opening height.
 */
@Composable
internal fun PhoneHikeEmptyState(
    actions: PhoneHikeEmptyActions,
    onFindTrails: () -> Unit,
) {
    val tiles =
        listOf(
            Triple(R.string.hike_empty_open_route, Icons.Filled.FolderOpen, actions.onOpenRoute),
            Triple(R.string.hike_empty_create_route, Icons.Filled.Route, actions.onCreateRoute),
            Triple(R.string.menu_trip_plan, Icons.Filled.EditCalendar, actions.onTripPlan),
            Triple(R.string.trails_title, Icons.Filled.Signpost, onFindTrails),
        )
    Column(
        Modifier.padding(top = 8.dp).testTag("hike-empty-actions"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tiles.chunked(2).forEach { row ->
            // Both tiles of a row are as high as the one with the longer text.
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (label, icon, onClick) ->
                    PhoneHikeEmptyTile(label, icon, Modifier.weight(1f).fillMaxHeight(), onClick)
                }
            }
        }
    }
}

/** A round icon above its text, which may take two lines in a longer language. */
@Composable
private fun PhoneHikeEmptyTile(
    @StringRes label: Int,
    icon: ImageVector,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.semantics { role = Role.Button },
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceContainerLow,
        contentColor = colors.onSurface,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(
            Modifier.heightIn(min = TILE_HEIGHT).padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            Box(
                Modifier.size(28.dp).background(colors.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
            }
            Text(
                stringResource(label),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Room for the icon and two lines. Two rows need 160 dp; a Galaxy S8's panel opens with 168 dp under its header. */
private val TILE_HEIGHT = 72.dp
