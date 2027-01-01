package com.glancemap.glancemapwearos.presentation.features.navigate.screen

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.glancemap.glancemapwearos.presentation.features.navigate.LocationPermissionState
import com.glancemap.glancemapwearos.presentation.features.navigate.NotificationPermissionState
import com.glancemap.glancemapwearos.presentation.features.navigate.StayNotificationAction
import com.glancemap.glancemapwearos.presentation.features.navigate.rememberLocationPermissionState
import com.glancemap.glancemapwearos.presentation.features.navigate.rememberNotificationPermissionState
import com.glancemap.glancemapwearos.presentation.features.navigate.stayNotificationAction
import com.glancemap.glancemapwearos.presentation.features.navigate.stayShownAsOn
import com.glancemap.glancemapwearos.presentation.features.settings.SettingsViewModel

/**
 * Saved progress of the Stay (keep-app-open) flow: a pending enable request and the two
 * explanation dialogs. Saved with [rememberSaveable] so it survives configuration changes and
 * process death like the separate saveable values it replaces.
 */
@Stable
internal class NavigateStayPromptState(
    pendingKeepAppOpen: Boolean = false,
    stayJustExplained: Boolean = false,
    showKeepAppOpenInfoDialog: Boolean = false,
    showNotificationPermissionDialog: Boolean = false,
) {
    var pendingKeepAppOpen by mutableStateOf(pendingKeepAppOpen)
    var stayJustExplained by mutableStateOf(stayJustExplained)
    var showKeepAppOpenInfoDialog by mutableStateOf(showKeepAppOpenInfoDialog)
    var showNotificationPermissionDialog by mutableStateOf(showNotificationPermissionDialog)

    fun requestStayNotificationPermission(launchPermissionRequest: () -> Unit) {
        when (stayNotificationAction(stayJustExplained)) {
            StayNotificationAction.REQUEST_PERMISSION -> {
                stayJustExplained = false
                launchPermissionRequest()
            }
            StayNotificationAction.SHOW_EXPLANATION -> showNotificationPermissionDialog = true
        }
    }

    companion object {
        val Saver =
            listSaver<NavigateStayPromptState, Boolean>(
                save = {
                    listOf(
                        it.pendingKeepAppOpen,
                        it.stayJustExplained,
                        it.showKeepAppOpenInfoDialog,
                        it.showNotificationPermissionDialog,
                    )
                },
                restore = { NavigateStayPromptState(it[0], it[1], it[2], it[3]) },
            )
    }
}

/**
 * Owner of the Stay (keep-app-open) flow on the navigate screen: the persisted setting, the
 * location and notification permission requests it can trigger, and its two explanation dialogs.
 *
 * Created before the ambient early return in `NavigateScreen`, so a pending flow survives ambient.
 * The toggle itself stays in `rememberNavigateScreenActions`, which calls back into this owner.
 */
internal class NavigateStayFlowState(
    /** Whether Stay works now, not only whether it is saved as on. */
    val keepAppOpen: Boolean,
    val keepAppOpenTipShown: Boolean,
    val locationPermissionState: LocationPermissionState,
    private val notificationPermissionState: NotificationPermissionState,
    private val prompt: NavigateStayPromptState,
) {
    /** Notification permission state whose launch goes through the Stay explanation first. */
    val notificationPermissionPromptState: NotificationPermissionState =
        notificationPermissionState.copy(
            launchPermissionRequest = {
                prompt.requestStayNotificationPermission(notificationPermissionState.launchPermissionRequest)
            },
        )

    val showKeepAppOpenInfoDialog: Boolean
        get() = prompt.showKeepAppOpenInfoDialog

    val showNotificationPermissionDialog: Boolean
        get() = prompt.showNotificationPermissionDialog

    fun setPendingKeepAppOpen(pending: Boolean) {
        prompt.pendingKeepAppOpen = pending
    }

    fun setShowKeepAppOpenInfoDialog(show: Boolean) {
        prompt.showKeepAppOpenInfoDialog = show
    }

    fun onContinueKeepAppOpen(continueKeepAppOpenEnableFlow: () -> Unit) {
        prompt.showKeepAppOpenInfoDialog = false
        prompt.stayJustExplained = true
        continueKeepAppOpenEnableFlow()
        if (!prompt.pendingKeepAppOpen) prompt.stayJustExplained = false
    }

    fun onDismissKeepAppOpen() {
        prompt.showKeepAppOpenInfoDialog = false
        prompt.pendingKeepAppOpen = false
        prompt.stayJustExplained = false
    }

    fun onContinueNotificationPermission() {
        prompt.showNotificationPermissionDialog = false
        notificationPermissionState.launchPermissionRequest()
    }

    fun onDismissNotificationPermission() {
        prompt.showNotificationPermissionDialog = false
        prompt.pendingKeepAppOpen = false
    }
}

@Composable
internal fun rememberNavigateStayFlowState(
    context: Context,
    settingsViewModel: SettingsViewModel,
    firstRunSetupActive: Boolean,
): NavigateStayFlowState {
    val keepAppOpen by settingsViewModel.keepAppOpen.collectAsState()
    val keepAppOpenTipShown by settingsViewModel.keepAppOpenTipShown.collectAsState()
    val prompt = rememberSaveable(saver = NavigateStayPromptState.Saver) { NavigateStayPromptState() }

    val systemNotificationState =
        rememberNotificationPermissionState(context, refreshKey = firstRunSetupActive) { granted ->
            prompt.stayJustExplained = false
            if (granted && prompt.pendingKeepAppOpen) {
                settingsViewModel.setKeepAppOpen(true)
                prompt.pendingKeepAppOpen = false
            } else if (!granted) {
                prompt.pendingKeepAppOpen = false
            }
        }

    // Stay saved as on but not allowed is saved as off once the system is asked, as in first-run setup:
    // a refusal leaves it off, and allowing it is then a real change that posts the notification.
    val notificationPermissionState =
        systemNotificationState.copy(
            launchPermissionRequest = {
                settingsViewModel.setKeepAppOpen(false)
                systemNotificationState.launchPermissionRequest()
            },
        )

    val locationPermissionState =
        rememberLocationPermissionState(context, refreshKey = firstRunSetupActive) { granted ->
            if (granted && prompt.pendingKeepAppOpen) {
                if (!notificationPermissionState.notificationsAllowed) {
                    prompt.requestStayNotificationPermission(notificationPermissionState.launchPermissionRequest)
                } else {
                    settingsViewModel.setKeepAppOpen(true)
                    prompt.pendingKeepAppOpen = false
                    prompt.stayJustExplained = false
                }
            } else if (!granted) {
                prompt.pendingKeepAppOpen = false
                prompt.stayJustExplained = false
            }
        }

    return NavigateStayFlowState(
        keepAppOpen = stayShownAsOn(keepAppOpen, notificationPermissionState.notificationsAllowed),
        keepAppOpenTipShown = keepAppOpenTipShown,
        locationPermissionState = locationPermissionState,
        notificationPermissionState = notificationPermissionState,
        prompt = prompt,
    )
}
