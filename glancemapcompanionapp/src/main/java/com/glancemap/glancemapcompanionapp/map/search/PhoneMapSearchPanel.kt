package com.glancemap.glancemapcompanionapp.map.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.formatPhoneMapMeasuredDistance
import com.glancemap.glancemapcompanionapp.map.measure.phoneMapDistanceMeters
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapIconTile
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupCloseButton
import com.glancemap.glancemapcompanionapp.map.tools.icon

@Composable
internal fun PhoneMapSearchPanel(
    state: PhoneMapSearchUiState,
    actions: PhoneMapSearchActions,
    modifier: Modifier = Modifier,
    center: PhoneMapCoordinate? = null,
    isMetric: Boolean = true,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val uriHandler = LocalUriHandler.current
    // The map popup card shell: white, 20 dp corners and a soft shadow.
    Surface(
        modifier = modifier.padding(top = 8.dp).widthIn(max = 560.dp).fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
            PhoneMapSearchHeader(state, actions.onOnlineChanged) {
                keyboard?.hide()
                actions.onDismiss()
            }
            PhoneMapSearchResults(state.reply.results, center, isMetric) { result ->
                keyboard?.hide()
                actions.onResultSelected(result)
            }
            if (state.online) {
                val frenchAddress = state.reply.results.any { it.id.startsWith("ban:") }
                val sourceUrl =
                    if (frenchAddress) {
                        "https://adresse.data.gouv.fr/outils/api-doc/adresse"
                    } else {
                        "https://www.openstreetmap.org/copyright"
                    }
                val credit = if (frenchAddress) R.string.map_search_ban_attribution else R.string.map_search_attribution
                Text(
                    stringResource(credit),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { uriHandler.openUri(sourceUrl) }
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
        }
    }
}

/** The Online chip, the search status beside it and the round close button. */
@Composable
private fun PhoneMapSearchHeader(
    state: PhoneMapSearchUiState,
    onOnlineChanged: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PhoneMapOnlineSearchChip(state.online, onOnlineChanged)
        Box(modifier = Modifier.weight(1f)) { PhoneMapSearchStatus(state) }
        PhoneMapPopupCloseButton(onDismiss, stringResource(R.string.common_action_close), size = 32)
    }
}

@Composable
private fun PhoneMapOnlineSearchChip(
    online: Boolean,
    onOnlineChanged: (Boolean) -> Unit,
) {
    val onlineLabel = stringResource(R.string.map_search_online_enabled)
    val colors = MaterialTheme.colorScheme
    val container = if (online) colors.primaryContainer else colors.surfaceVariant
    val content = if (online) colors.onPrimaryContainer else colors.onSurfaceVariant
    Row(
        modifier =
            Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(container)
                .toggleable(value = online, role = Role.Switch, onValueChange = onOnlineChanged)
                .semantics { contentDescription = onlineLabel }
                .heightIn(min = 32.dp)
                .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            if (online) Icons.Filled.Public else Icons.Filled.CloudOff,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(16.dp),
        )
        Text(
            stringResource(if (online) R.string.map_search_online_chip else R.string.map_search_offline_chip),
            style = MaterialTheme.typography.labelLarge,
            color = content,
        )
    }
}

@Composable
private fun PhoneMapSearchResults(
    results: List<PhoneMapSearchResult>,
    center: PhoneMapCoordinate?,
    isMetric: Boolean,
    onSelected: (PhoneMapSearchResult) -> Unit,
) {
    if (results.isEmpty()) return
    LazyColumn(modifier = Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(max = 280.dp)) {
        itemsIndexed(results, key = { _, result -> result.id }) { index, result ->
            if (index > 0) HorizontalDivider(modifier = Modifier.padding(start = 60.dp, end = 16.dp))
            PhoneMapSearchResultRow(result, center, isMetric) { onSelected(result) }
        }
    }
}

@Composable
private fun PhoneMapSearchResultRow(
    result: PhoneMapSearchResult,
    center: PhoneMapCoordinate?,
    isMetric: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    // Your downloaded POIs and online places get different tiles, so the source shows at a glance.
    val local = result.id.startsWith("local:")
    val distance =
        center
            ?.takeIf { it.isValidSearchPoint() }
            ?.let { formatPhoneMapMeasuredDistance(phoneMapDistanceMeters(it, result.point), isMetric) }
    val detail = listOfNotNull(result.detail.takeIf(String::isNotBlank), distance).joinToString(" · ")
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PhoneMapIconTile(
            icon = if (local) Icons.Filled.Star else Icons.Filled.Place,
            container = if (local) colors.tertiaryContainer else colors.secondaryContainer,
            content = if (local) colors.onTertiaryContainer else colors.onSecondaryContainer,
            size = 36,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                result.label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (detail.isNotEmpty()) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PhoneMapSearchStatus(state: PhoneMapSearchUiState) {
    val message =
        when {
            state.loading -> R.string.map_search_loading
            state.reply.onlineFailed -> R.string.map_search_online_failed
            state.reply.localFailed -> R.string.map_search_local_failed
            state.searched && state.reply.results.isEmpty() -> R.string.map_search_empty
            !state.online -> R.string.map_search_offline_scope
            else -> null
        }
    message?.let {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.loading) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Text(
                stringResource(it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
