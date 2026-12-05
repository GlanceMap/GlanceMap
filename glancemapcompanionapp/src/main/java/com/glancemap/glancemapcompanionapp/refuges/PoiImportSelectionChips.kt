package com.glancemap.glancemapcompanionapp.refuges

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.refuges.OsmPoiImportCategory
import com.glancemap.glancemapcompanionapp.refuges.OsmPoiImportCategoryPreset
import com.glancemap.glancemapcompanionapp.refuges.RefugesPointType

@Composable
internal fun RefugesTypePresetChips(
    presets: List<RefugesTypePreset>,
    selectedIds: Set<Int>,
    onPresetSelected: (Set<Int>) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        presets.forEach { preset ->
            FilterChip(
                selected = selectedIds == preset.typeIds,
                onClick = { onPresetSelected(preset.typeIds) },
                label = { Text(preset.label) },
                colors = CompanionFilterChipColors(),
            )
        }
    }
}

@Composable
internal fun RefugesTypeSelectionGroup(
    options: List<RefugesPointType>,
    selectedIds: Set<Int>,
    onCheckedChange: (typeId: Int, isChecked: Boolean) -> Unit,
) {
    options.chunked(2).forEach { row ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            row.forEach { type ->
                Row(
                    modifier =
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = type.id in selectedIds,
                        onCheckedChange = { checked ->
                            onCheckedChange(type.id, checked)
                        },
                    )
                    Text(
                        text = type.label,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (row.size == 1) {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun OsmPoiCategoryPresetChips(
    presets: List<OsmPoiImportCategoryPreset>,
    selectedIds: Set<String>,
    onPresetSelected: (Set<String>) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        presets.forEach { preset ->
            FilterChip(
                selected = selectedIds == preset.categoryIds,
                onClick = { onPresetSelected(preset.categoryIds) },
                label = { Text(stringResource(preset.labelResource)) },
                colors = CompanionFilterChipColors(),
            )
        }
    }
}

@Composable
internal fun CompanionFilterChipColors() =
    FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        containerColor = MaterialTheme.colorScheme.surface,
        labelColor = MaterialTheme.colorScheme.onSurface,
    )

@Composable
internal fun OsmPoiCategorySelectionGroup(
    options: List<OsmPoiImportCategory>,
    selectedIds: Set<String>,
    onCheckedChange: (categoryId: String, isChecked: Boolean) -> Unit,
) {
    options.chunked(2).forEach { row ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            row.forEach { category ->
                Row(
                    modifier =
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = category.id in selectedIds,
                        onCheckedChange = { checked ->
                            onCheckedChange(category.id, checked)
                        },
                    )
                    Text(
                        text = stringResource(category.labelResource),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (row.size == 1) {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}
