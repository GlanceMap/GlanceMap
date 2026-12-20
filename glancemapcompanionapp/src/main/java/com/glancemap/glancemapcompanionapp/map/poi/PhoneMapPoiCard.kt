package com.glancemap.glancemapcompanionapp.map.poi

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapCardStyle
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapFloatingCard
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPlaceActionRow
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupAction
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupCloseButton
import com.glancemap.glancemapcompanionapp.map.popups.phoneMapPlaceCardPlacement

/**
 * A place card like the others, with the map marker's own badge instead of a generic pin, and the facts on their
 * own line instead of after the kinds on a single shortened one.
 */
@Composable
internal fun BoxScope.PhoneMapPoiPlaceCard(
    poi: PhoneMapPoi,
    texts: PhoneMapPoiCardTexts,
    onDismiss: () -> Unit,
    actions: PhoneMapPoiCardActions,
    stack: PhoneMapPoiStackPosition?,
) {
    val expansion = rememberPhoneMapPoiCardExpansion(poi)
    // Climbing and free flying notes replace the description, so only the description expands the card.
    val expandable = poi.notes == null
    val expansionModifier = if (expandable) phoneMapPoiCardModifier(expansion) else Modifier
    PhoneMapFloatingCard(
        alignment = Alignment.TopCenter,
        modifier = Modifier.phoneMapPlaceCardPlacement().then(expansionModifier).testTag("map-place-card"),
        style = PhoneMapCardStyle(verticalSpacing = 8, contentPadding = 10, cornerRadius = 14),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PhoneMapPoiCardBadge(poi.icon)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(
                    texts.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    texts.kinds,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PhoneMapPopupCloseButton(onDismiss, stringResource(R.string.common_action_close), 32)
        }
        texts.facts?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("map-poi-card-facts"))
        }
        val notes = poi.notes
        if (notes != null) {
            PhoneMapPoiNotesContent(notes)
        } else if (expansion.parts.isNotEmpty()) {
            PhoneMapPoiCardDescription(expansion)
        }
        stack?.let { PhoneMapPoiStackStepper(it) }
        PhoneMapPlaceActionRow(actions.shortcuts, actions.primary)
    }
}

/** The card's buttons: Navigate and Save shortcuts, and its primary action such as Add checkpoint. */
internal data class PhoneMapPoiCardActions(
    val shortcuts: List<PhoneMapPopupAction> = emptyList(),
    val primary: PhoneMapPopupAction? = null,
)

/** Where the shown POI sits among the POIs at the same place, and how to step to the others. */
internal data class PhoneMapPoiStackPosition(
    val index: Int,
    val count: Int,
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
)

/** "‹ 1 of 3 ›": the POIs at this place hide each other on the map, so the card steps through them. */
@Composable
internal fun PhoneMapPoiStackStepper(stack: PhoneMapPoiStackPosition) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("map-poi-stack")) {
        IconButton(onClick = stack.onPrevious, modifier = Modifier.size(STEPPER_BUTTON_SIZE)) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.map_poi_stack_previous))
        }
        Text(
            stringResource(R.string.map_poi_stack_position, stack.index + 1, stack.count),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        IconButton(onClick = stack.onNext, modifier = Modifier.size(STEPPER_BUTTON_SIZE)) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.map_poi_stack_next))
        }
    }
}

private val STEPPER_BUTTON_SIZE = 36.dp

/** The same coloured badge the map draws for this POI. */
@Composable
private fun PhoneMapPoiCardBadge(icon: PhoneMapPoiIcon) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { BADGE_SIZE.roundToPx() }
    val badge = remember(icon, sizePx) { context.phoneMapPoiBadgeBitmap(icon, sizePx).asImageBitmap() }
    Image(badge, contentDescription = null, modifier = Modifier.size(BADGE_SIZE).testTag("map-poi-card-badge"))
}

private val BADGE_SIZE = 32.dp
