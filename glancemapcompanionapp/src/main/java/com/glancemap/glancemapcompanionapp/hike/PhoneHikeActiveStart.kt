package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceStart
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceUiState

/**
 * The Activity's Start. While phone guidance follows another route it asks "Stop phone guidance?" first; once
 * confirmed and the old session has ended, guidance starts on the chosen activity, which then becomes Active.
 */
@Composable
internal fun rememberPhoneHikeStart(
    controller: PhoneHikeViewModel,
    guidanceStart: PhoneGuidanceStart,
    guidance: PhoneGuidanceUiState,
): PhoneHikeStartAction {
    val ui by controller.state.collectAsStateWithLifecycle()
    val launch = { route: PhoneHikeRoute ->
        guidanceStart.launch(route.trackId, { phoneHikeGuidanceDraft(route) }) {}
    }
    val request = ui.guidanceStartRequest
    val model = ui.model
    LaunchedEffect(request, guidance.session, model) {
        val route = model?.route
        if (request != null && guidance.session == null && route?.id == request) {
            controller.consumeGuidanceStart()
            launch(route)
        }
    }
    return PhoneHikeStartAction(guidanceStart.startingKey) { route ->
        if (guidance.session != null) controller.requestActivate(startGuidance = true) else launch(route)
    }
}

/**
 * "Stop phone guidance?" before another activity becomes Active. Shown by the app shell, so a trip day sent to the
 * watch from the Trip screen asks there too.
 */
@Composable
internal fun PhoneHikeActivationDialog(controller: PhoneHikeViewModel) {
    val ui by controller.state.collectAsStateWithLifecycle()
    if (ui.pendingActive == null) return
    AlertDialog(
        onDismissRequest = controller::dismissActivation,
        title = { Text(stringResource(R.string.hike_switch_active_title)) },
        text = { Text(stringResource(R.string.hike_switch_active_message)) },
        confirmButton = {
            TextButton(
                onClick = { controller.confirmActivation() },
                modifier = Modifier.testTag("hike-confirm-switch-active"),
            ) { Text(stringResource(R.string.hike_switch_active)) }
        },
        dismissButton = {
            TextButton(onClick = controller::dismissActivation) { Text(stringResource(R.string.common_action_cancel)) }
        },
    )
}
