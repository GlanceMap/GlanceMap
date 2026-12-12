package com.glancemap.glancemapcompanionapp.refuges

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.transfer.PoiImportProgressState

/** Status, progress bar, percentage and result message of a running or finished POI import. */
@Composable
internal fun PoiImportProgressSection(
    poiImportProgress: PoiImportProgressState,
    importCompletedSuccessfully: Boolean,
    bringIntoViewRequester: BringIntoViewRequester,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(bringIntoViewRequester),
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        val progressValue = (poiImportProgress.progressPercent / 100f).coerceIn(0f, 1f)
        val currentStatus =
            poiImportProgress.status.ifBlank {
                if (poiImportProgress.isRunning) {
                    stringResource(R.string.refuges_importing_status)
                } else {
                    stringResource(R.string.refuges_import_finished_status)
                }
            }
        PoiImportStatusRow(
            status = currentStatus,
            showBusySpinner = showsPoiImportBusySpinner(poiImportProgress.isRunning, currentStatus),
        )
        Spacer(modifier = Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { progressValue },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            "${poiImportProgress.progressPercent}%",
            style = MaterialTheme.typography.labelSmall,
        )
        if (poiImportProgress.message.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                poiImportProgress.message,
                style = MaterialTheme.typography.bodySmall,
                color =
                    if (poiImportProgress.success) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
            )
        }
        if (importCompletedSuccessfully) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                stringResource(R.string.refuges_import_complete_hint),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun PoiImportStatusRow(
    status: String,
    showBusySpinner: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (showBusySpinner) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
            )
        }
        Text(
            status,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
