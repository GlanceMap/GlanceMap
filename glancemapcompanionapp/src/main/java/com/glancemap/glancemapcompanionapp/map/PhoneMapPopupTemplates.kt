package com.glancemap.glancemapcompanionapp.map

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R

/** Shared modal shell with the same top-right dismiss action as map overlay cards. */
@Composable
@Suppress(
    "FunctionNaming",
    "LongParameterList",
) // The slots mirror AlertDialog while adding the shared close affordance.
internal fun PhoneMapPopupDialog(
    title: String,
    onDismiss: () -> Unit,
    dismissEnabled: Boolean = true,
    titleAction: (@Composable () -> Unit)? = null,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = { if (dismissEnabled) onDismiss() },
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = title, modifier = Modifier.weight(1f))
                titleAction?.invoke()
                IconButton(onClick = onDismiss, enabled = dismissEnabled) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.common_action_close),
                    )
                }
            }
        },
        text = text,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
    )
}
