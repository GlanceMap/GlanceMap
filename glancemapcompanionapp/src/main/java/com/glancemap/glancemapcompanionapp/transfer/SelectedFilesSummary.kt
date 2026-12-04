package com.glancemap.glancemapcompanionapp.transfer

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.filepicker.PageScrollbar
import com.glancemap.shared.transfer.MapsforgeThemePackage

/** The first selected file, and a button listing the others in a dialog. */
@Composable
internal fun SelectedFilesCompactSummary(
    fileNames: List<String>,
    modifier: Modifier = Modifier,
) {
    var showAllFiles by remember { mutableStateOf(false) }

    if (fileNames.isEmpty()) {
        Text(
            text = stringResource(R.string.transfer_no_file_selected),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
        return
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = themeTransferDisplayLabel(fileNames.first()),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (fileNames.size > 1) {
            TextButton(
                onClick = { showAllFiles = true },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    pluralStringResource(
                        R.plurals.transfer_additional_files,
                        fileNames.size - 1,
                        fileNames.size - 1,
                    ),
                )
            }
        }
    }

    if (showAllFiles) {
        SelectedFilesDialog(fileNames, onDismiss = { showAllFiles = false })
    }
}

@Composable
private fun SelectedFilesDialog(
    fileNames: List<String>,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                pluralStringResource(
                    R.plurals.transfer_selected_files_title,
                    fileNames.size,
                    fileNames.size,
                ),
            )
        },
        text = { SelectedFilesList(fileNames) },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_action_close))
            }
        },
    )
}

@Composable
private fun SelectedFilesList(fileNames: List<String>) {
    val scrollState = rememberScrollState()
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            fileNames.forEachIndexed { index, fileName ->
                Text(
                    text =
                        stringResource(
                            R.string.transfer_selected_file_row,
                            index + 1,
                            themeTransferDisplayLabel(fileName),
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (scrollState.maxValue > 0) {
            PageScrollbar(
                scrollState = scrollState,
                modifier =
                    Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight(),
            )
        }
    }
}

private fun themeTransferDisplayLabel(name: String): String =
    if (MapsforgeThemePackage.isTransferName(name)) {
        "Mapsforge theme · ${name.dropLast(MapsforgeThemePackage.TRANSFER_SUFFIX.length)}.zip"
    } else {
        name
    }
