package com.glancemap.glancemapcompanionapp.map.storage

import android.content.Context
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDownloadDiagnostics
import com.glancemap.glancemapcompanionapp.map.controls.labelResource
import com.glancemap.glancemapcompanionapp.map.mapsforge.matches
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageMigrationJournalStore.readJournal
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageMigrationJournalStore.readManifest
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageMigrationJournalStore.writeJournal
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageMigrationJournalStore.writeManifest
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageMigrationTree.allFiles
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageMigrationTree.checkedTrees
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageMigrationTree.matches
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageMigrationTree.matchesRoot
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageMigrationTree.matchesRootLayout
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageMigrationTree.stagingCanBePromoted
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageMigrationTreeChanges.adoptFromBackup
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageMigrationTreeChanges.deleteManagedData
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageMigrationTreeChanges.deleteMigrationBackup
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageMigrationTreeChanges.deleteMigrationManifest
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageMigrationTreeChanges.pruneStaging
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageMigrationTreeChanges.writeBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private const val MIGRATION_TELEMETRY_INTERVAL_NANOS = 5_000_000_000L

private typealias FileEntry = PhoneOfflineStorageMigrationFileEntry

/**
 * Moves the shared file tree only after a verified copy is ready.
 * The complete staging tree is intentional: the inactive target can be a different Android
 * storage volume, so root-level adoption would remove the rollback copy before activation was
 * verified. Valid staged entries are reused on every retry to avoid restarting interrupted work.
 * Test-only roots and journal make the transactional boundary independently testable.
 *
 * Planning lives in `PhoneOfflineStorageMigrationPlan.kt`, crash-recovery decisions in
 * `PhoneOfflineStorageMigrationRecovery.kt`, the journal and manifest files in
 * [PhoneOfflineStorageMigrationJournalStore], and tree reads and changes in
 * [PhoneOfflineStorageMigrationTree] and [PhoneOfflineStorageMigrationTreeChanges].
 */
@Suppress(
    "LargeClass",
    "LongParameterList",
    "TooManyFunctions",
) // The migration class owns one transactional journal boundary.
internal class PhoneOfflineStorageMigration(
    private val storage: PhoneOfflineStorage?,
    private val fixedSourceRoot: File?,
    private val fixedTargetRoot: File?,
    private val fixedJournalFile: File?,
    private val fixedSourceLocation: PhoneOfflineStorageLocation?,
    private val fixedTargetLocation: PhoneOfflineStorageLocation?,
    private val reconciler: PhoneOfflineStorageReconciler,
    private val text: (Int) -> String,
    private val availableSpace: (File) -> Long = { directory -> directory.usableSpace },
) {
    private val mutex = Mutex()

    constructor(context: Context) :
        this(
            storage = PhoneOfflineStorage(context.applicationContext),
            text = context.applicationContext::getString,
            fixedSourceRoot = null,
            fixedTargetRoot = null,
            fixedJournalFile = null,
            fixedSourceLocation = null,
            fixedTargetLocation = null,
            reconciler = PhoneOfflineStorageReconciler(),
        )

    internal constructor(
        sourceRoot: File,
        targetRoot: File,
        journalFile: File,
        text: (Int) -> String,
        reconciler: PhoneOfflineStorageReconciler = PhoneOfflineStorageReconciler(),
        availableSpace: (File) -> Long = { directory -> directory.usableSpace },
    ) :
        this(
            storage = null,
            text = text,
            fixedSourceRoot = sourceRoot,
            fixedTargetRoot = targetRoot,
            fixedJournalFile = journalFile,
            fixedSourceLocation = PhoneOfflineStorageLocation.INTERNAL,
            fixedTargetLocation = PhoneOfflineStorageLocation.EXTERNAL,
            reconciler = reconciler,
            availableSpace = availableSpace,
        )

    fun pending(): PhoneOfflineStorageMigrationJournal? = readJournal(journalFile())

    /**
     * Moves the managed data to [target]. [onCheckProgress] reports the files read while existing data is
     * checked, before [onProgress] reports the copy.
     */
    suspend fun move(
        target: PhoneOfflineStorageLocation,
        onCheckProgress: suspend (PhoneOfflineStorageCheckProgress) -> Unit = {},
        onProgress: suspend (PhoneOfflineStorageMigrationProgress) -> Unit = {},
    ): PhoneOfflineStorageMigrationResult =
        mutex.withLock {
            withContext(Dispatchers.IO) {
                var lastTelemetryAt = 0L
                var lastPhase: PhoneOfflineStorageMigrationPhase? = null
                moveLocked(target, onCheckProgress) { progress ->
                    val now = System.nanoTime()
                    if (progress.phase != lastPhase || now - lastTelemetryAt >= MIGRATION_TELEMETRY_INTERVAL_NANOS) {
                        PhoneDownloadDiagnostics.log(
                            "StorageMigration",
                            "phase=${progress.phase.name.lowercase()} " +
                                "files=${progress.copiedFiles}/${progress.totalFiles} " +
                                "bytes=${progress.copiedBytes}/${progress.totalBytes}",
                        )
                        lastTelemetryAt = now
                        lastPhase = progress.phase
                    }
                    onProgress(progress)
                }
            }
        }

    @Suppress(
        "ComplexCondition",
        "CyclomaticComplexMethod",
        "LongMethod",
        "NestedBlockDepth",
        "ReturnCount",
        "TooGenericExceptionCaught",
    ) // The copy/verify/switch journal is one auditable transaction boundary.
    private suspend fun moveLocked(
        target: PhoneOfflineStorageLocation,
        onCheckProgress: suspend (PhoneOfflineStorageCheckProgress) -> Unit,
        onProgress: suspend (PhoneOfflineStorageMigrationProgress) -> Unit,
    ): PhoneOfflineStorageMigrationResult {
        val migrationContext = currentCoroutineContext()
        val checkActive = { migrationContext.ensureActive() }
        val targetRoot =
            (fixedTargetRoot ?: storage?.canonicalRoot(target))
                ?: return PhoneOfflineStorageMigrationResult.Failure(
                    PhoneOfflineStorageMigrationError.EXTERNAL_UNAVAILABLE,
                    text(R.string.storage_migration_the_selected_storage_is_unavailable),
                )
        val pending = readJournal(journalFile())
        if (pending != null && pending.target != target) {
            return PhoneOfflineStorageMigrationResult.Failure(
                PhoneOfflineStorageMigrationError.MIGRATION_ALREADY_PENDING,
                text(
                    R.string.storage_migration_finish_the_pending_move_to_value_first,
                ).format(text(pending.target.labelResource())),
            )
        }
        val sourceLocation = pending?.source ?: fixedSourceLocation ?: checkNotNull(storage).location()
        val sourceRoot = pending?.let(::sourceRoot) ?: fixedSourceRoot ?: checkNotNull(storage).activeRoot()
        if (sourceRoot.absoluteFile == targetRoot.absoluteFile && pending == null) {
            storage?.setLocation(target)
            return PhoneOfflineStorageMigrationResult.Success(sourceLocation, target, 0)
        }

        var journal =
            pending ?: PhoneOfflineStorageMigrationJournal(
                source = sourceLocation,
                target = target,
                sourceRootPath = sourceRoot.absolutePath,
                targetRootPath = targetRoot.absolutePath,
                stagingRootPath = File(targetRoot.parentFile, ".GlanceMap-migration-${UUID.randomUUID()}").absolutePath,
                backupRootPath = File(targetRoot.parentFile, ".GlanceMap-backup-${UUID.randomUUID()}").absolutePath,
                phase = PhoneOfflineStorageMigrationPhase.COPYING,
            )
        val stagingRoot = File(journal.stagingRootPath)
        val finalTargetRoot = File(journal.targetRootPath)
        if (journal.phase == PhoneOfflineStorageMigrationPhase.SWITCHING ||
            journal.phase == PhoneOfflineStorageMigrationPhase.CLEANUP
        ) {
            return try {
                recoverInterruptedSwitch(journal, onProgress)
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                failure(
                    journal,
                    PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                    error.message ?: text(R.string.storage_migration_the_interrupted_storage_switch_could_not_be),
                )
            }
        }
        val hashCache = mutableMapOf<String, String>()
        PhoneDownloadDiagnostics.log(
            "StorageMigration",
            "phase=checking source=${journal.source} target=${journal.target}",
        )
        val validityCache = mutableMapOf<String, Boolean>()
        val checkProgress = PhoneOfflineStorageCheckProgress.of(sourceRoot, finalTargetRoot)
        val (sourceFiles, targetFiles) =
            withPhoneOfflineStorageCheckProgress(checkProgress, onCheckProgress) {
                checkedTrees(sourceRoot, finalTargetRoot, hashCache, checkActive, checkProgress)
            }
        val reconciledFiles =
            reconcilePhoneOfflineStorageMigrationFiles(
                sourceFiles = sourceFiles.filterNot { file -> isPhoneOfflineStorageMutableDataPath(file.relativePath) },
                targetFiles = targetFiles.filterNot { file -> isPhoneOfflineStorageMutableDataPath(file.relativePath) },
                targetRoot = finalTargetRoot,
                reconciler =
                    PhoneOfflineStorageReconciler { kind, file ->
                        validityCache.getOrPut(file.absolutePath) {
                            reconciler.isValid(kind, file)
                        }
                    },
            )
        val mutableReconciliation =
            reconcilePhoneOfflineMutableData(
                sourceFiles = sourceFiles,
                targetFiles =
                    targetFiles.map { entry ->
                        PhoneOfflineStorageFile(
                            relativePath = entry.relativePath,
                            file = File(finalTargetRoot, entry.relativePath),
                            sizeBytes = entry.sizeBytes,
                            sha256 = entry.sha256,
                            modifiedMillis = entry.modifiedMillis,
                        )
                    },
                sourceLocation = journal.source,
                targetLocation = journal.target,
                migrationId = File(journal.stagingRootPath).name.removePrefix(".GlanceMap-migration-"),
            )
        logMutableReconciliation(mutableReconciliation)
        val plan = phoneOfflineStorageMigrationPlan(reconciledFiles, mutableReconciliation.files, targetFiles)
        val expectedFiles = plan.expectedFiles
        val copyPlan = plan.copyPlan
        val copyEntries = plan.copyEntries
        PhoneDownloadDiagnostics.log(
            "StorageMigration",
            "plan files=${expectedFiles.size} adopted=${plan.adoptedPaths.size} " +
                "adoptedBytes=${plan.adoptedBytes} " +
                "copy=${copyEntries.size} copyBytes=${copyEntries.sumOf(FileEntry::sizeBytes)}",
        )
        val targetParent = finalTargetRoot.parentFile
        if (targetParent == null || (!targetParent.exists() && !targetParent.mkdirs())) {
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                text(R.string.storage_migration_the_selected_storage_directory_cannot_be_created),
            )
        }
        if (!pruneStaging(File(journal.stagingRootPath), expectedFiles)) {
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.COPY_FAILED,
                text(R.string.storage_migration_obsolete_migration_staging_files_could_not_be),
            )
        }
        val stagedFiles =
            copyEntries.filter { entry -> matches(File(stagingRoot, entry.relativePath), entry, checkActive) }
        val spaceRequirement =
            phoneOfflineStorageMigrationSpaceRequirement(
                expectedFiles = copyEntries,
                stagedFiles = stagedFiles,
            )
        val availableBytes = availableSpace(targetParent)
        PhoneDownloadDiagnostics.log(
            "StorageMigration",
            "phase=${journal.phase.name.lowercase()} staged=${spaceRequirement.stagedBytes} " +
                "remaining=${spaceRequirement.remainingBytes} required=${spaceRequirement.requiredSpaceBytes} " +
                "available=$availableBytes",
        )
        if (availableBytes < spaceRequirement.requiredSpaceBytes &&
            journal.phase == PhoneOfflineStorageMigrationPhase.COPYING
        ) {
            return insufficientSpaceFailure(journal, spaceRequirement.requiredSpaceBytes, availableBytes)
        }

        return try {
            if (journal.phase == PhoneOfflineStorageMigrationPhase.VERIFYING &&
                !phoneOfflineStorageStagingHoldsCopyPlan(
                    allFiles(stagingRoot, checkActive = checkActive),
                    copyEntries,
                    expectedFiles,
                )
            ) {
                // A failed verification keeps its semantic phase in the journal, but a retry
                // must recopy entries which did not pass the manifest check.
                journal = journal.copy(phase = PhoneOfflineStorageMigrationPhase.COPYING)
                writeJournal(journalFile(), journal)
                if (availableBytes < spaceRequirement.requiredSpaceBytes) {
                    return insufficientSpaceFailure(journal, spaceRequirement.requiredSpaceBytes, availableBytes)
                }
            }
            if (journal.phase == PhoneOfflineStorageMigrationPhase.COPYING) {
                writeJournal(journalFile(), journal)
                if (!stagingRoot.exists() && !stagingRoot.mkdirs()) {
                    return failure(
                        journal,
                        PhoneOfflineStorageMigrationError.COPY_FAILED,
                        text(R.string.storage_migration_the_migration_staging_directory_cannot_be_created),
                    )
                }
                onProgress(
                    PhoneOfflineStorageMigrationProgress(
                        phase = PhoneOfflineStorageMigrationPhase.COPYING,
                        source = journal.source,
                        target = journal.target,
                        copiedFiles = stagedFiles.size,
                        totalFiles = copyEntries.size,
                        requiredSpaceBytes = spaceRequirement.requiredSpaceBytes,
                        availableSpaceBytes = availableBytes,
                        copiedBytes = spaceRequirement.stagedBytes,
                        totalBytes = spaceRequirement.totalBytes,
                    ),
                )
                var copiedFiles = stagedFiles.size
                var copiedBytes = spaceRequirement.stagedBytes
                val verifiedStagedFiles = stagedFiles.associateBy(FileEntry::relativePath).toMutableMap()
                copyPlan.forEach { plannedFile ->
                    currentCoroutineContext().ensureActive()
                    val entry = plannedFile.entry
                    val stagingFile = File(stagingRoot, entry.relativePath)
                    val wasAlreadyStaged = entry.relativePath in verifiedStagedFiles
                    if (!wasAlreadyStaged) {
                        if (plannedFile.bytes != null) {
                            writeBytes(plannedFile.bytes, stagingFile)
                        } else {
                            copyPhoneOfflineStorageFile(
                                checkNotNull(plannedFile.source).file,
                                stagingFile,
                            ) { bytes ->
                                onProgress(
                                    PhoneOfflineStorageMigrationProgress(
                                        phase = PhoneOfflineStorageMigrationPhase.COPYING,
                                        source = journal.source,
                                        target = journal.target,
                                        copiedFiles = copiedFiles,
                                        totalFiles = copyEntries.size,
                                        requiredSpaceBytes =
                                            (spaceRequirement.totalBytes - copiedBytes - bytes).coerceAtLeast(0L),
                                        availableSpaceBytes = availableBytes,
                                        copiedBytes = copiedBytes + bytes,
                                        totalBytes = spaceRequirement.totalBytes,
                                    ),
                                )
                            }
                        }
                        if (!matches(stagingFile, entry, checkActive)) {
                            return failure(
                                journal,
                                PhoneOfflineStorageMigrationError.COPY_FAILED,
                                text(
                                    R.string.storage_migration_the_copied_file_could_not_be_verified,
                                ).format(entry.relativePath),
                            )
                        }
                        copiedFiles += 1
                        copiedBytes += entry.sizeBytes
                        verifiedStagedFiles[entry.relativePath] = entry
                    } else {
                        // Left by an interrupted run, which may have ended before the file reached the disk.
                        stagingFile.syncToDisk()
                    }
                    val currentSpaceRequirement =
                        phoneOfflineStorageMigrationSpaceRequirement(
                            expectedFiles = copyEntries,
                            stagedFiles = verifiedStagedFiles.values.toList(),
                        )
                    onProgress(
                        PhoneOfflineStorageMigrationProgress(
                            phase = PhoneOfflineStorageMigrationPhase.COPYING,
                            source = journal.source,
                            target = journal.target,
                            copiedFiles = copiedFiles,
                            totalFiles = copyEntries.size,
                            requiredSpaceBytes = currentSpaceRequirement.requiredSpaceBytes,
                            availableSpaceBytes = availableSpace(targetParent),
                            copiedBytes = copiedBytes,
                            totalBytes = spaceRequirement.totalBytes,
                        ),
                    )
                }
                journal = journal.copy(phase = PhoneOfflineStorageMigrationPhase.VERIFYING)
                writeJournal(journalFile(), journal)
            }

            onProgress(
                PhoneOfflineStorageMigrationProgress(
                    phase = PhoneOfflineStorageMigrationPhase.VERIFYING,
                    source = journal.source,
                    target = journal.target,
                    copiedFiles = copyEntries.size,
                    totalFiles = copyEntries.size,
                    requiredSpaceBytes = 0L,
                    availableSpaceBytes = availableSpace(targetParent),
                    copiedBytes = spaceRequirement.totalBytes,
                    totalBytes = spaceRequirement.totalBytes,
                ),
            )
            val verified = allFiles(stagingRoot, checkActive = checkActive)
            if (!phoneOfflineStorageStagingHoldsCopyPlan(verified, copyEntries, expectedFiles)) {
                return failure(
                    journal,
                    PhoneOfflineStorageMigrationError.VERIFY_FAILED,
                    text(R.string.storage_migration_the_staged_glancemap_data_did_not_pass),
                )
            }

            if (journal.manifestPath == null) {
                journal =
                    journal.copy(
                        manifestPath =
                            File(
                                targetParent,
                                ".GlanceMap-migration-${UUID.randomUUID()}.manifest",
                            ).absolutePath,
                    )
            }
            writeManifest(File(checkNotNull(journal.manifestPath)), expectedFiles)
            writeJournal(journalFile(), journal)
            onProgress(
                PhoneOfflineStorageMigrationProgress(
                    phase = PhoneOfflineStorageMigrationPhase.SWITCHING,
                    source = journal.source,
                    target = journal.target,
                    copiedFiles = copyEntries.size,
                    totalFiles = copyEntries.size,
                    requiredSpaceBytes = 0L,
                    availableSpaceBytes = availableSpace(targetParent),
                    copiedBytes = spaceRequirement.totalBytes,
                    totalBytes = spaceRequirement.totalBytes,
                ),
            )
            checkActive()
            val switchingJournal = journal.copy(phase = PhoneOfflineStorageMigrationPhase.SWITCHING)
            writeJournal(journalFile(), switchingJournal)
            journal = switchingJournal
            val decisionCounts = plan.decisionCounts
            promoteVerifiedStaging(
                journal = switchingJournal,
                expectedFiles = expectedFiles,
                onProgress = onProgress,
                // Copied files were hashed in staging and adopted ones while checking, then only renamed.
                contentVerified = true,
                reusedFiles = decisionCounts.reusedFiles,
                copiedFiles = decisionCounts.copiedFiles,
                replacedFiles = decisionCounts.replacedFiles,
            )
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Exception) {
            failure(
                journal = journal,
                error = PhoneOfflineStorageMigrationError.COPY_FAILED,
                message = error.message ?: text(R.string.storage_migration_the_glancemap_data_move_failed),
            )
        }
    }

    @Suppress("LongMethod") // Recovery enumerates each crash-visible root combination.
    private suspend fun recoverInterruptedSwitch(
        journal: PhoneOfflineStorageMigrationJournal,
        onProgress: suspend (PhoneOfflineStorageMigrationProgress) -> Unit,
    ): PhoneOfflineStorageMigrationResult {
        val finalTargetRoot = File(journal.targetRootPath)
        val stagingRoot = File(journal.stagingRootPath)
        val backupRoot = File(journal.backupRootPath)
        val expectedFiles = journal.manifestPath?.let { readManifest(File(it)) }
        PhoneDownloadDiagnostics.log(
            "StorageMigration",
            "recover phase=${journal.phase.name.lowercase()} target=${finalTargetRoot.isDirectory} " +
                "staging=${stagingRoot.exists()} backup=${backupRoot.exists()} " +
                "manifest=${expectedFiles != null}",
        )
        if (expectedFiles == null) {
            return recoverLegacySwitch(journal)
        }

        val finalValid = matchesRoot(finalTargetRoot, expectedFiles)
        // Staging holds only copied files; the rest are adopted from the old target at promotion.
        val adoptionRoot = if (backupRoot.isDirectory) backupRoot else finalTargetRoot
        val stagingValid = stagingCanBePromoted(stagingRoot, adoptionRoot, expectedFiles)
        val action =
            phoneOfflineStorageMigrationRecoveryAction(
                roots = PhoneOfflineStorageMigrationRoots.of(finalTargetRoot, stagingRoot, backupRoot),
                targetMatchesManifest = finalValid,
                stagingCanBePromoted = stagingValid,
            )
        return when (action) {
            PhoneOfflineStorageMigrationRecoveryAction.FINISH_CLEANUP -> {
                PhoneDownloadDiagnostics.log("StorageMigration", "recovery action=finish_cleanup")
                cleanupWithManifest(journal, expectedFiles)
            }
            PhoneOfflineStorageMigrationRecoveryAction.DISCARD_VERIFIED_DUPLICATE -> {
                PhoneDownloadDiagnostics.log("StorageMigration", "recovery action=discard_verified_duplicate")
                discardStagingThenCleanup(
                    journal,
                    expectedFiles,
                    R.string.storage_migration_the_duplicate_migration_staging_directory_could_not,
                )
            }
            PhoneOfflineStorageMigrationRecoveryAction.PROMOTE_VERIFIED_STAGING -> {
                PhoneDownloadDiagnostics.log("StorageMigration", "recovery action=promote_verified_staging")
                promoteVerifiedStaging(
                    journal = journal,
                    expectedFiles = expectedFiles,
                    onProgress = onProgress,
                )
            }
            PhoneOfflineStorageMigrationRecoveryAction.FINISH_ADOPTION -> {
                PhoneDownloadDiagnostics.log("StorageMigration", "recovery action=finish_adoption")
                finishAdoption(journal, expectedFiles)
            }
            PhoneOfflineStorageMigrationRecoveryAction.RESTORE_BACKUP -> {
                PhoneDownloadDiagnostics.warn("StorageMigration", "recovery action=restore_backup")
                restoreBackupForRetry(journal, finalTargetRoot, stagingRoot, backupRoot)
            }
            PhoneOfflineStorageMigrationRecoveryAction.DISCARD_INVALID_STAGING -> {
                PhoneDownloadDiagnostics.log("StorageMigration", "recovery action=discard_invalid_staging")
                discardStagingThenCleanup(
                    journal,
                    expectedFiles,
                    R.string.storage_migration_the_invalid_migration_staging_directory_could_not,
                )
            }
            PhoneOfflineStorageMigrationRecoveryAction.STAGING_INCOMPLETE ->
                failure(
                    journal,
                    PhoneOfflineStorageMigrationError.VERIFY_FAILED,
                    text(R.string.storage_migration_the_migration_staging_data_is_incomplete_and),
                    recoveryPhase = PhoneOfflineStorageMigrationPhase.COPYING,
                )
        }
    }

    /** Deletes a staging tree the target no longer needs, then finishes cleanup from the manifest. */
    private fun discardStagingThenCleanup(
        journal: PhoneOfflineStorageMigrationJournal,
        expectedFiles: List<FileEntry>,
        deleteFailedMessage: Int,
    ): PhoneOfflineStorageMigrationResult {
        val stagingRoot = File(journal.stagingRootPath)
        return if (stagingRoot.exists() && !stagingRoot.deleteRecursively()) {
            failure(
                journal,
                PhoneOfflineStorageMigrationError.CLEANUP_FAILED,
                text(deleteFailedMessage),
            )
        } else {
            cleanupWithManifest(journal, expectedFiles)
        }
    }

    /** Records the cleanup phase, then verifies the target fully against the manifest and cleans up. */
    private fun cleanupWithManifest(
        journal: PhoneOfflineStorageMigrationJournal,
        expectedFiles: List<FileEntry>,
    ): PhoneOfflineStorageMigrationResult {
        val cleanupJournal = journal.copy(phase = PhoneOfflineStorageMigrationPhase.CLEANUP)
        writeJournal(journalFile(), cleanupJournal)
        return finishCleanup(cleanupJournal, expectedFiles.size, expectedFiles = expectedFiles)
    }

    @Suppress("LongMethod") // Legacy journals need an explicit crash-state decision table.
    private fun recoverLegacySwitch(
        journal: PhoneOfflineStorageMigrationJournal,
    ): PhoneOfflineStorageMigrationResult {
        val finalTargetRoot = File(journal.targetRootPath)
        val stagingRoot = File(journal.stagingRootPath)
        val backupRoot = File(journal.backupRootPath)
        val action =
            phoneOfflineStorageMigrationLegacyRecoveryAction(
                journalPhase = journal.phase,
                roots = PhoneOfflineStorageMigrationRoots.of(finalTargetRoot, stagingRoot, backupRoot),
            )
        return when (action) {
            PhoneOfflineStorageMigrationLegacyRecoveryAction.FINISH_CLEANUP -> {
                PhoneDownloadDiagnostics.log("StorageMigration", "legacy recovery action=finish_cleanup")
                val cleanupJournal = journal.copy(phase = PhoneOfflineStorageMigrationPhase.CLEANUP)
                writeJournal(journalFile(), cleanupJournal)
                finishCleanup(cleanupJournal, allFiles(finalTargetRoot).size)
            }
            PhoneOfflineStorageMigrationLegacyRecoveryAction.FINISH_CLEANUP_WITHOUT_MANIFEST -> {
                PhoneDownloadDiagnostics.warn(
                    "StorageMigration",
                    "legacy recovery action=finish_cleanup_without_manifest",
                )
                finishCleanup(journal, allFiles(finalTargetRoot).size)
            }
            PhoneOfflineStorageMigrationLegacyRecoveryAction.DISCARD_UNVERIFIED_STAGING -> {
                PhoneDownloadDiagnostics.warn("StorageMigration", "legacy recovery action=discard_unverified_staging")
                if (!stagingRoot.deleteRecursively()) {
                    failure(
                        journal,
                        PhoneOfflineStorageMigrationError.CLEANUP_FAILED,
                        text(R.string.storage_migration_the_unverified_migration_staging_directory_could_not),
                    )
                } else {
                    failure(
                        journal,
                        PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                        text(R.string.storage_migration_the_unverified_migration_was_kept_inactive_and),
                        recoveryPhase = PhoneOfflineStorageMigrationPhase.COPYING,
                    )
                }
            }
            PhoneOfflineStorageMigrationLegacyRecoveryAction.RESTORE_BACKUP -> {
                if (!backupRoot.renameTo(finalTargetRoot)) {
                    failure(
                        journal,
                        PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                        text(R.string.storage_migration_the_previous_target_directory_could_not_be),
                    )
                } else {
                    stagingRoot.deleteRecursively()
                    failure(
                        journal,
                        PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                        text(R.string.storage_migration_the_migration_was_restored_safely_and_can),
                        recoveryPhase = PhoneOfflineStorageMigrationPhase.COPYING,
                    )
                }
            }
            PhoneOfflineStorageMigrationLegacyRecoveryAction.RESTART_COPY -> {
                PhoneDownloadDiagnostics.warn("StorageMigration", "legacy recovery action=restart_copy")
                if (stagingRoot.exists() && !stagingRoot.deleteRecursively()) {
                    failure(
                        journal,
                        PhoneOfflineStorageMigrationError.CLEANUP_FAILED,
                        text(R.string.storage_migration_the_unverified_migration_staging_directory_could_not),
                    )
                } else {
                    failure(
                        journal,
                        PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                        text(R.string.storage_migration_the_incomplete_migration_was_kept_inactive_and),
                        recoveryPhase = PhoneOfflineStorageMigrationPhase.COPYING,
                    )
                }
            }
            PhoneOfflineStorageMigrationLegacyRecoveryAction.UNVERIFIABLE ->
                failure(
                    journal,
                    PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                    text(R.string.storage_migration_the_interrupted_storage_switch_cannot_be_verified),
                )
        }
    }

    @Suppress("ReturnCount") // Each failure preserves a distinct on-disk recovery phase.
    private fun restoreBackupForRetry(
        journal: PhoneOfflineStorageMigrationJournal,
        finalTargetRoot: File,
        stagingRoot: File,
        backupRoot: File,
    ): PhoneOfflineStorageMigrationResult.Failure {
        if (!backupRoot.renameTo(finalTargetRoot)) {
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                text(R.string.storage_migration_the_previous_target_directory_could_not_be),
            )
        }
        if (stagingRoot.exists() && !stagingRoot.deleteRecursively()) {
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.CLEANUP_FAILED,
                text(R.string.storage_migration_the_invalid_migration_staging_directory_could_not),
            )
        }
        val retryJournal = journal.copy(phase = PhoneOfflineStorageMigrationPhase.COPYING)
        writeJournal(journalFile(), retryJournal)
        return PhoneOfflineStorageMigrationResult.Failure(
            PhoneOfflineStorageMigrationError.SWITCH_FAILED,
            text(R.string.storage_migration_the_incomplete_migration_was_rolled_back_safely),
        )
    }

    @Suppress("ReturnCount") // Each switch failure leaves the rollback journal actionable.
    private suspend fun promoteVerifiedStaging(
        journal: PhoneOfflineStorageMigrationJournal,
        expectedFiles: List<FileEntry>,
        onProgress: suspend (PhoneOfflineStorageMigrationProgress) -> Unit,
        contentVerified: Boolean = false,
        reusedFiles: Int = 0,
        copiedFiles: Int = expectedFiles.size,
        replacedFiles: Int = 0,
    ): PhoneOfflineStorageMigrationResult {
        val stagingRoot = File(journal.stagingRootPath)
        val finalTargetRoot = File(journal.targetRootPath)
        val backupRoot = File(journal.backupRootPath)
        if (finalTargetRoot.exists() && !backupRoot.exists() && !finalTargetRoot.renameTo(backupRoot)) {
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                text(R.string.storage_migration_the_existing_target_directory_could_not_be),
            )
        }
        if (finalTargetRoot.exists() && backupRoot.exists()) {
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                text(R.string.storage_migration_the_existing_target_directory_could_not_be_2),
            )
        }
        if (!stagingRoot.renameTo(finalTargetRoot)) {
            if (backupRoot.exists() && !finalTargetRoot.exists()) backupRoot.renameTo(finalTargetRoot)
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                text(R.string.storage_migration_the_verified_glancemap_directory_could_not_be),
            )
        }
        if (!adoptFromBackup(finalTargetRoot, backupRoot, expectedFiles)) {
            // Every original file is still in the backup or the new tree; recovery finishes the adoption.
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                text(R.string.storage_migration_the_verified_glancemap_directory_could_not_be),
            )
        }
        val cleanupJournal = journal.copy(phase = PhoneOfflineStorageMigrationPhase.CLEANUP)
        writeJournal(journalFile(), cleanupJournal)
        onProgress(
            PhoneOfflineStorageMigrationProgress(
                phase = PhoneOfflineStorageMigrationPhase.CLEANUP,
                source = journal.source,
                target = journal.target,
                copiedFiles = expectedFiles.size,
                totalFiles = expectedFiles.size,
                requiredSpaceBytes = 0L,
                availableSpaceBytes = finalTargetRoot.parentFile?.let(availableSpace) ?: 0L,
            ),
        )
        return finishCleanup(
            journal = cleanupJournal,
            movedFiles = expectedFiles.size,
            reusedFiles = reusedFiles,
            copiedFiles = copiedFiles,
            replacedFiles = replacedFiles,
            expectedFiles = expectedFiles,
            contentVerified = contentVerified,
        )
    }

    /** Completes a switch interrupted while unchanged files were moving from the backup into place. */
    private fun finishAdoption(
        journal: PhoneOfflineStorageMigrationJournal,
        expectedFiles: List<FileEntry>,
    ): PhoneOfflineStorageMigrationResult {
        val finalTargetRoot = File(journal.targetRootPath)
        if (!adoptFromBackup(finalTargetRoot, File(journal.backupRootPath), expectedFiles) ||
            !matchesRoot(finalTargetRoot, expectedFiles)
        ) {
            // Keep the switching phase: the backup must never be re-scanned as source data or deleted here.
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.SWITCH_FAILED,
                text(R.string.storage_migration_the_verified_glancemap_directory_could_not_be),
                recoveryPhase = PhoneOfflineStorageMigrationPhase.SWITCHING,
            )
        }
        return cleanupWithManifest(journal, expectedFiles)
    }

    private fun sourceRoot(journal: PhoneOfflineStorageMigrationJournal): File = File(journal.sourceRootPath)

    private fun journalFile(): File = fixedJournalFile ?: checkNotNull(storage).migrationJournalFile()

    private fun setActiveLocation(target: PhoneOfflineStorageLocation): Boolean {
        val location = fixedTargetLocation ?: target
        return storage?.setLocation(location) ?: true
    }

    @Suppress("ReturnCount") // Cleanup failures must preserve the exact retry state.
    private fun finishCleanup(
        journal: PhoneOfflineStorageMigrationJournal,
        movedFiles: Int,
        reusedFiles: Int = 0,
        copiedFiles: Int = movedFiles,
        replacedFiles: Int = 0,
        expectedFiles: List<FileEntry>? = null,
        contentVerified: Boolean = false,
    ): PhoneOfflineStorageMigrationResult {
        val finalTargetRoot = File(journal.targetRootPath)
        val finalTreeValid =
            when {
                expectedFiles == null -> true
                // Same-volume renames keep content, so a tree hashed earlier in this run needs only its layout checked.
                contentVerified -> matchesRootLayout(finalTargetRoot, expectedFiles)
                else -> matchesRoot(finalTargetRoot, expectedFiles)
            }
        if (!finalTreeValid) {
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.VERIFY_FAILED,
                text(R.string.storage_migration_the_active_glancemap_directory_did_not_pass),
                recoveryPhase = PhoneOfflineStorageMigrationPhase.CLEANUP,
            )
        }
        // File contents were synced while copying; the renames into the new tree must be on disk as well before the
        // originals go.
        finalTargetRoot.syncDirectories()
        finalTargetRoot.parentFile?.syncDirectory()
        if (!setActiveLocation(journal.target) ||
            !deleteManagedData(sourceRoot(journal)) ||
            !deleteMigrationBackup(File(journal.backupRootPath))
        ) {
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.CLEANUP_FAILED,
                text(R.string.storage_migration_the_new_storage_is_active_but_the),
            )
        }
        if (journal.manifestPath != null && !deleteMigrationManifest(File(journal.manifestPath))) {
            return failure(
                journal,
                PhoneOfflineStorageMigrationError.CLEANUP_FAILED,
                text(R.string.storage_migration_the_migration_manifest_could_not_be_removed),
            )
        }
        journalFile().delete()
        return PhoneOfflineStorageMigrationResult.Success(
            source = journal.source,
            target = journal.target,
            movedFiles = movedFiles,
            reusedFiles = reusedFiles,
            copiedFiles = copiedFiles,
            replacedFiles = replacedFiles,
        )
    }

    private fun insufficientSpaceFailure(
        journal: PhoneOfflineStorageMigrationJournal,
        requiredSpaceBytes: Long,
        availableBytes: Long,
    ): PhoneOfflineStorageMigrationResult.Failure =
        failure(
            journal,
            PhoneOfflineStorageMigrationError.INSUFFICIENT_SPACE,
            text(
                R.string.storage_migration_not_enough_free_space_value_bytes_required,
            ).format(requiredSpaceBytes) +
                text(R.string.storage_migration_for_the_remaining_files_value_available).format(availableBytes),
        )

    private fun failure(
        journal: PhoneOfflineStorageMigrationJournal,
        error: PhoneOfflineStorageMigrationError,
        message: String,
        recoveryPhase: PhoneOfflineStorageMigrationPhase? = null,
    ): PhoneOfflineStorageMigrationResult.Failure {
        writeJournal(
            journalFile(),
            journal.copy(phase = phoneOfflineStorageMigrationFailurePhase(error, journal.phase, recoveryPhase)),
        )
        return PhoneOfflineStorageMigrationResult.Failure(error, message)
    }
}

private fun logMutableReconciliation(mutableReconciliation: PhoneOfflineStorageMutableReconciliation) {
    PhoneDownloadDiagnostics.log(
        "StorageMigration",
        "RouteLibrary sourceRouteCount=${mutableReconciliation.sourceRouteCount} " +
            "targetRouteCount=${mutableReconciliation.targetRouteCount} " +
            "mergedRouteCount=${mutableReconciliation.mergedRouteCount} " +
            "sourceWins=${mutableReconciliation.sourceWinsCount} " +
            "targetOnly=${mutableReconciliation.targetOnlyRouteCount} " +
            "orphanedDropped=${mutableReconciliation.orphanedRoutesDropped} " +
            "selected=${mutableReconciliation.selectedRouteId != null}",
    )
    PhoneDownloadDiagnostics.log(
        "StorageMigration",
        "TripPlan sourcePresent=${mutableReconciliation.tripSourcePresent} " +
            "targetPresent=${mutableReconciliation.tripTargetPresent} " +
            "identical=${mutableReconciliation.tripIdentical} " +
            "conflictPreserved=${mutableReconciliation.tripConflictPreserved} " +
            "activeSourceChosen=${mutableReconciliation.tripActiveSourceChosen}",
    )
}
