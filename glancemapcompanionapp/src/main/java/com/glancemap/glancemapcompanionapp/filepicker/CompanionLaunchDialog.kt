package com.glancemap.glancemapcompanionapp.filepicker

internal enum class CompanionLaunchDialog {
    WELCOME,
    WHATS_NEW,
}

internal fun companionLaunchDialog(
    firstInstallTime: Long,
    lastUpdateTime: Long,
    welcomePending: Boolean,
    lastHandledVersionCode: Long,
    currentVersionCode: Long,
): CompanionLaunchDialog? =
    when {
        firstInstallTime <= 0L || lastUpdateTime < firstInstallTime -> null
        lastUpdateTime == firstInstallTime -> CompanionLaunchDialog.WELCOME.takeIf { welcomePending }
        lastHandledVersionCode < currentVersionCode -> CompanionLaunchDialog.WHATS_NEW
        else -> null
    }
