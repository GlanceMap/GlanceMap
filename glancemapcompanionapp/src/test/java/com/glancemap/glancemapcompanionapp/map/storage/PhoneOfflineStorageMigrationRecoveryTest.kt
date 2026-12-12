package com.glancemap.glancemapcompanionapp.map.storage

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class PhoneOfflineStorageMigrationRecoveryTest {
    private val promotedWithBackup = roots(target = true, staging = false, backup = true)
    private val stagingBesideTarget = roots(target = true, staging = true, backup = false)
    private val backupOnly = roots(target = false, staging = true, backup = true)
    private val nothing = roots(target = false, staging = false, backup = false)

    @Test
    fun manifestRecoveryPrefersAVerifiedTargetThenVerifiedStaging() {
        assertEquals(
            PhoneOfflineStorageMigrationRecoveryAction.FINISH_CLEANUP,
            phoneOfflineStorageMigrationRecoveryAction(promotedWithBackup, true, stagingCanBePromoted = true),
        )
        assertEquals(
            PhoneOfflineStorageMigrationRecoveryAction.DISCARD_VERIFIED_DUPLICATE,
            phoneOfflineStorageMigrationRecoveryAction(stagingBesideTarget, true, stagingCanBePromoted = true),
        )
        assertEquals(
            PhoneOfflineStorageMigrationRecoveryAction.PROMOTE_VERIFIED_STAGING,
            phoneOfflineStorageMigrationRecoveryAction(stagingBesideTarget, false, stagingCanBePromoted = true),
        )
        assertEquals(
            PhoneOfflineStorageMigrationRecoveryAction.DISCARD_INVALID_STAGING,
            phoneOfflineStorageMigrationRecoveryAction(stagingBesideTarget, true, stagingCanBePromoted = false),
        )
    }

    @Test
    fun manifestRecoveryFinishesAdoptionOrRestoresTheBackupWhenNothingVerifies() {
        assertEquals(
            PhoneOfflineStorageMigrationRecoveryAction.FINISH_ADOPTION,
            phoneOfflineStorageMigrationRecoveryAction(promotedWithBackup, false, stagingCanBePromoted = false),
        )
        assertEquals(
            PhoneOfflineStorageMigrationRecoveryAction.RESTORE_BACKUP,
            phoneOfflineStorageMigrationRecoveryAction(backupOnly, false, stagingCanBePromoted = false),
        )
        assertEquals(
            PhoneOfflineStorageMigrationRecoveryAction.STAGING_INCOMPLETE,
            phoneOfflineStorageMigrationRecoveryAction(stagingBesideTarget, false, stagingCanBePromoted = false),
        )
        assertEquals(
            PhoneOfflineStorageMigrationRecoveryAction.STAGING_INCOMPLETE,
            phoneOfflineStorageMigrationRecoveryAction(nothing, false, stagingCanBePromoted = false),
        )
    }

    @Test
    fun legacyRecoveryCoversEachCrashVisibleRootCombination() {
        val switching = PhoneOfflineStorageMigrationPhase.SWITCHING
        assertEquals(
            PhoneOfflineStorageMigrationLegacyRecoveryAction.FINISH_CLEANUP,
            legacyAction(switching, promotedWithBackup),
        )
        val targetOnly = roots(target = true, staging = false, backup = false)
        assertEquals(
            PhoneOfflineStorageMigrationLegacyRecoveryAction.FINISH_CLEANUP_WITHOUT_MANIFEST,
            legacyAction(PhoneOfflineStorageMigrationPhase.CLEANUP, targetOnly),
        )
        assertEquals(
            PhoneOfflineStorageMigrationLegacyRecoveryAction.UNVERIFIABLE,
            legacyAction(switching, targetOnly),
        )
        assertEquals(
            PhoneOfflineStorageMigrationLegacyRecoveryAction.DISCARD_UNVERIFIED_STAGING,
            legacyAction(switching, stagingBesideTarget),
        )
        assertEquals(
            PhoneOfflineStorageMigrationLegacyRecoveryAction.RESTORE_BACKUP,
            legacyAction(switching, backupOnly),
        )
        assertEquals(
            PhoneOfflineStorageMigrationLegacyRecoveryAction.RESTART_COPY,
            legacyAction(switching, nothing),
        )
    }

    @Test
    fun failurePhaseKeepsTheJournalInASafeResumablePhase() {
        val copying = PhoneOfflineStorageMigrationPhase.COPYING
        val verifying = PhoneOfflineStorageMigrationPhase.VERIFYING
        val switching = PhoneOfflineStorageMigrationPhase.SWITCHING
        val cleanup = PhoneOfflineStorageMigrationPhase.CLEANUP

        assertEquals(copying, failurePhase(PhoneOfflineStorageMigrationError.SWITCH_FAILED, switching, copying))
        assertEquals(cleanup, failurePhase(PhoneOfflineStorageMigrationError.CLEANUP_FAILED, copying))
        assertEquals(copying, failurePhase(PhoneOfflineStorageMigrationError.VERIFY_FAILED, copying))
        assertEquals(verifying, failurePhase(PhoneOfflineStorageMigrationError.VERIFY_FAILED, verifying))
        assertEquals(verifying, failurePhase(PhoneOfflineStorageMigrationError.VERIFY_FAILED, switching))
        assertEquals(switching, failurePhase(PhoneOfflineStorageMigrationError.SWITCH_FAILED, copying))
        assertEquals(copying, failurePhase(PhoneOfflineStorageMigrationError.COPY_FAILED, verifying))
        assertEquals(switching, failurePhase(PhoneOfflineStorageMigrationError.COPY_FAILED, switching))
        assertEquals(cleanup, failurePhase(PhoneOfflineStorageMigrationError.INSUFFICIENT_SPACE, cleanup))
    }

    @Test
    fun rootsSnapshotReadsWhatIsOnDisk() {
        val root = createTempDirectory(prefix = "phone-storage-roots-").toFile()
        try {
            val target = File(root, "GlanceMap").apply { mkdirs() }
            val staging = File(root, ".GlanceMap-migration-1").apply { writeText("not a directory") }
            val backup = File(root, ".GlanceMap-backup-1")

            assertEquals(
                PhoneOfflineStorageMigrationRoots(
                    targetIsDirectory = true,
                    targetExists = true,
                    stagingExists = true,
                    backupIsDirectory = false,
                    backupExists = false,
                ),
                PhoneOfflineStorageMigrationRoots.of(target, staging, backup),
            )
        } finally {
            root.deleteRecursively()
        }
    }

    private fun legacyAction(
        phase: PhoneOfflineStorageMigrationPhase,
        roots: PhoneOfflineStorageMigrationRoots,
    ): PhoneOfflineStorageMigrationLegacyRecoveryAction = phoneOfflineStorageMigrationLegacyRecoveryAction(phase, roots)

    private fun failurePhase(
        error: PhoneOfflineStorageMigrationError,
        journalPhase: PhoneOfflineStorageMigrationPhase,
        recoveryPhase: PhoneOfflineStorageMigrationPhase? = null,
    ): PhoneOfflineStorageMigrationPhase = phoneOfflineStorageMigrationFailurePhase(error, journalPhase, recoveryPhase)

    private fun roots(
        target: Boolean,
        staging: Boolean,
        backup: Boolean,
    ): PhoneOfflineStorageMigrationRoots =
        PhoneOfflineStorageMigrationRoots(
            targetIsDirectory = target,
            targetExists = target,
            stagingExists = staging,
            backupIsDirectory = backup,
            backupExists = backup,
        )
}
