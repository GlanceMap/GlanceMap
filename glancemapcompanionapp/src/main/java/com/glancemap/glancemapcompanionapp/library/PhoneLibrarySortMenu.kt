package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** One row with the current order; tapping it swaps the list menu for the sort menu. */
@Composable
internal fun LibrarySortMenuItem(
    filter: PhoneLibraryFilter,
    browser: PhoneLibraryBrowserPresentation,
    onOpen: () -> Unit,
) {
    DropdownMenuItem(
        text = {
            Column {
                Text(stringResource(librarySortTitle(filter)))
                Text(
                    stringResource(browser.sort.label),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        leadingIcon = { Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null) },
        trailingIcon = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
        onClick = onOpen,
        modifier = Modifier.testTag("library-sort"),
    )
}

/**
 * The orders, in their own menu from the same ⋮. Expanding them inside the list menu made it taller than the room
 * under ⋮, so the whole menu jumped above it.
 */
@Composable
internal fun LibrarySortMenu(
    expanded: Boolean,
    filter: PhoneLibraryFilter,
    browser: PhoneLibraryBrowserPresentation,
    onDismiss: () -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("library-sort-menu"),
    ) {
        Text(
            stringResource(librarySortTitle(filter)),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        PhoneLibrarySort.entries.filter { filter == PhoneLibraryFilter.GPX || !it.routeStat }.forEach { sort ->
            DropdownMenuItem(
                text = { Text(stringResource(sort.label)) },
                leadingIcon = { if (sort == browser.sort) Icon(Icons.Filled.Check, contentDescription = null) },
                onClick = {
                    onDismiss()
                    browser.onSort(sort)
                },
                modifier =
                    Modifier.testTag("library-sort-${sort.name}").semantics {
                        selected = sort == browser.sort
                    },
            )
        }
    }
}

// Online maps are a fixed carousel; only the offline maps below it follow the chosen order.
private fun librarySortTitle(filter: PhoneLibraryFilter): Int =
    when (filter) {
        PhoneLibraryFilter.MAPS -> R.string.library_sort_offline_maps_by
        else -> R.string.library_sort_by
    }
