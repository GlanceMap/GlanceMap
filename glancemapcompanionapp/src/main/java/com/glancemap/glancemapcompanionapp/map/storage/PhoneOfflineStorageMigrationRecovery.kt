package com.glancemap.glancemapcompanionapp.map.storage

import java.io.File

/** Which of the target, staging and backup roots of an interrupted switch are on disk. */
internal data class PhoneOfflineStorageMigrationRoots(
    val targetIsDirectory: Boolean,
    val targetExists: Boolean,
    val stagingExists: Boolean,
    val backupIsDirectory: Boolean,
    val backupExists: Boolean,
) {
    companion object {
        fun of(
            targetRoot: File,
            stagingRoot: File,
            backupRoot: File,
        ): PhoneOfflineStorageMigrationRoots =
            PhoneOfflineStorageMigrationRoots(
                targetIsDirectory = targetRoot.isDirectory,
                targetExists = targetRoot.exists(),
                stagingExists = stagingRoot.exists(),
                backupIsDirectory = backupRoot.isDirectory,
                backupExists = backupRoot.exists(),
            )
    }
}

/** How a switch interrupted after its manifest was written is resumed. */
internal enum class PhoneOfflineStorageMigrationRecoveryAction {
    FINISH_CLEANUP,
    DISCARD_VERIFIED_DUPLICATE,
    PROMOTE_VERIFIED_STAGING,
    FINISH_ADOPTION,
    RESTORE_BACKUP,
    DISCARD_INVALID_STAGING,
    STAGING_INCOMPLETE,
}

/** How a switch interrupted with a journal that has no manifest is resumed. */
internal enum class PhoneOfflineStorageMigrationLegacyRecoveryAction {
    FINISH_CLEANUP,
    FINISH_CLEANUP_WITHOUT_MANIFEST,
    DISCARD_UNVERIFIED_STAGING,
    RESTORE_BACKUP,
    RESTART_COPY,
    UNVERIFIABLE,
}

/**
 * Decision table for a journal with a manifest. [targetMatchesManifest] means the target tree
 * matches the manifest; [stagingCanBePromoted] means staging plus the files still in the old target
 * (or its backup) make up the manifest. The first matching row wins.
 */
internal fun phoneOfflineStorageMigrationRecoveryAction(
    roots: PhoneOfflineStorageMigrationRoots,
    targetMatchesManifest: Boolean,
    stagingCanBePromoted: Boolean,
): PhoneOfflineStorageMigrationRecoveryAction =
    when {
        targetMatchesManifest && !roots.stagingExists ->
            PhoneOfflineStorageMigrationRecoveryAction.FINISH_CLEANUP
        targetMatchesManifest && stagingCanBePromoted ->
            PhoneOfflineStorageMigrationRecoveryAction.DISCARD_VERIFIED_DUPLICATE
        stagingCanBePromoted -> PhoneOfflineStorageMigrationRecoveryAction.PROMOTE_VERIFIED_STAGING
        roots.targetIsDirectory && !roots.stagingExists && roots.backupIsDirectory ->
            PhoneOfflineStorageMigrationRecoveryAction.FINISH_ADOPTION
        !roots.targetExists && roots.backupExists -> PhoneOfflineStorageMigrationRecoveryAction.RESTORE_BACKUP
        targetMatchesManifest -> PhoneOfflineStorageMigrationRecoveryAction.DISCARD_INVALID_STAGING
        else -> PhoneOfflineStorageMigrationRecoveryAction.STAGING_INCOMPLETE
    }

/** Decision table for a journal without a manifest. The first matching row wins. */
@Suppress("CyclomaticComplexMethod") // Legacy journals need an explicit crash-state decision table.
internal fun phoneOfflineStorageMigrationLegacyRecoveryAction(
    journalPhase: PhoneOfflineStorageMigrationPhase,
    roots: PhoneOfflineStorageMigrationRoots,
): PhoneOfflineStorageMigrationLegacyRecoveryAction =
    when {
        roots.targetIsDirectory && !roots.stagingExists && roots.backupIsDirectory ->
            PhoneOfflineStorageMigrationLegacyRecoveryAction.FINISH_CLEANUP
        journalPhase == PhoneOfflineStorageMigrationPhase.CLEANUP &&
            roots.targetIsDirectory &&
            !roots.stagingExists &&
            !roots.backupExists ->
            PhoneOfflineStorageMigrationLegacyRecoveryAction.FINISH_CLEANUP_WITHOUT_MANIFEST
        roots.targetIsDirectory && roots.stagingExists && !roots.backupExists ->
            PhoneOfflineStorageMigrationLegacyRecoveryAction.DISCARD_UNVERIFIED_STAGING
        !roots.targetExists && roots.backupExists -> PhoneOfflineStorageMigrationLegacyRecoveryAction.RESTORE_BACKUP
        !roots.targetExists && !roots.backupExists -> PhoneOfflineStorageMigrationLegacyRecoveryAction.RESTART_COPY
        else -> PhoneOfflineStorageMigrationLegacyRecoveryAction.UNVERIFIABLE
    }

/**
 * The phase a failed move leaves in its journal, so the next attempt resumes from a state that is
 * safe on disk. An explicit [recoveryPhase] wins.
 */
internal fun phoneOfflineStorageMigrationFailurePhase(
    error: PhoneOfflineStorageMigrationError,
    journalPhase: PhoneOfflineStorageMigrationPhase,
    recoveryPhase: PhoneOfflineStorageMigrationPhase? = null,
): PhoneOfflineStorageMigrationPhase =
    recoveryPhase
        ?: when (error) {
            PhoneOfflineStorageMigrationError.CLEANUP_FAILED -> PhoneOfflineStorageMigrationPhase.CLEANUP
            PhoneOfflineStorageMigrationError.VERIFY_FAILED ->
                if (journalPhase == PhoneOfflineStorageMigrationPhase.COPYING) {
                    PhoneOfflineStorageMigrationPhase.COPYING
                } else {
                    PhoneOfflineStorageMigrationPhase.VERIFYING
                }
            PhoneOfflineStorageMigrationError.SWITCH_FAILED -> PhoneOfflineStorageMigrationPhase.SWITCHING
            else ->
                when (journalPhase) {
                    PhoneOfflineStorageMigrationPhase.SWITCHING -> PhoneOfflineStorageMigrationPhase.SWITCHING
                    PhoneOfflineStorageMigrationPhase.CLEANUP -> PhoneOfflineStorageMigrationPhase.CLEANUP
                    else -> PhoneOfflineStorageMigrationPhase.COPYING
                }
        }
