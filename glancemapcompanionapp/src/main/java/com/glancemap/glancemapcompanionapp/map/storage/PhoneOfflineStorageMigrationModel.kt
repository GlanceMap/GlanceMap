package com.glancemap.glancemapcompanionapp.map.storage

internal enum class PhoneOfflineStorageMigrationPhase {
    IDLE,
    COPYING,
    VERIFYING,
    SWITCHING,
    CLEANUP,
    COMPLETE,
    FAILED,
    CANCELLED,
}

internal fun phoneOfflineStorageMigrationPercent(
    copiedFiles: Int,
    totalFiles: Int,
    copiedBytes: Long = 0L,
    totalBytes: Long = 0L,
): Int? =
    if (totalBytes > 0L) {
        (copiedBytes.toDouble() * 100.0 / totalBytes.toDouble()).toInt().coerceIn(0, 100)
    } else {
        totalFiles.takeIf { it > 0 }?.let {
            (copiedFiles.toLong().coerceAtLeast(0L) * 100L / it.toLong())
                .toInt()
                .coerceIn(0, 100)
        }
    }

internal data class PhoneOfflineStorageMigrationState(
    val phase: PhoneOfflineStorageMigrationPhase = PhoneOfflineStorageMigrationPhase.IDLE,
    val source: PhoneOfflineStorageLocation? = null,
    val target: PhoneOfflineStorageLocation? = null,
    val copiedFiles: Int = 0,
    val totalFiles: Int = 0,
    val reusedFiles: Int = 0,
    val replacedFiles: Int = 0,
    val requiredSpaceBytes: Long = 0L,
    val availableSpaceBytes: Long = 0L,
    val copiedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val canCancel: Boolean = false,
    val message: String? = null,
    /**
     * True while existing files are compared, before the copy plan exists; the copied counts are then the files
     * and bytes checked.
     */
    val checking: Boolean = false,
) {
    val percent: Int?
        get() = phoneOfflineStorageMigrationPercent(copiedFiles, totalFiles, copiedBytes, totalBytes)
}

internal data class PhoneOfflineStorageMigrationProgress(
    val phase: PhoneOfflineStorageMigrationPhase,
    val source: PhoneOfflineStorageLocation,
    val target: PhoneOfflineStorageLocation,
    val copiedFiles: Int,
    val totalFiles: Int,
    val requiredSpaceBytes: Long,
    val availableSpaceBytes: Long,
    val copiedBytes: Long = 0L,
    val totalBytes: Long = 0L,
)

/**
 * One file of a migration tree. A file the check had no reason to read (a target file the source does
 * not have at the same path and size) has an empty [sha256] and is identified by its size and
 * [modifiedMillis] instead; the move only ever renames such a file on its own volume.
 */
internal data class PhoneOfflineStorageMigrationFileEntry(
    val relativePath: String,
    val sizeBytes: Long,
    val sha256: String,
    val modifiedMillis: Long? = null,
) {
    val isHashed: Boolean
        get() = sha256.isNotEmpty()
}

internal data class PhoneOfflineStorageMigrationSpaceRequirement(
    val totalBytes: Long,
    val stagedBytes: Long,
    val remainingBytes: Long,
    val temporaryOverheadBytes: Long,
) {
    val requiredSpaceBytes: Long
        get() = remainingBytes + temporaryOverheadBytes
}

internal enum class PhoneOfflineStorageMigrationError {
    EXTERNAL_UNAVAILABLE,
    MIGRATION_ALREADY_PENDING,
    INSUFFICIENT_SPACE,
    TARGET_NOT_EMPTY,
    COPY_FAILED,
    VERIFY_FAILED,
    SWITCH_FAILED,
    CLEANUP_FAILED,
}

internal sealed interface PhoneOfflineStorageMigrationResult {
    data class Success(
        val source: PhoneOfflineStorageLocation,
        val target: PhoneOfflineStorageLocation,
        val movedFiles: Int,
        val reusedFiles: Int = 0,
        val copiedFiles: Int = movedFiles,
        val replacedFiles: Int = 0,
    ) : PhoneOfflineStorageMigrationResult

    data class Failure(
        val error: PhoneOfflineStorageMigrationError,
        val message: String,
    ) : PhoneOfflineStorageMigrationResult
}

internal data class PhoneOfflineStorageMigrationJournal(
    val source: PhoneOfflineStorageLocation,
    val target: PhoneOfflineStorageLocation,
    val sourceRootPath: String,
    val targetRootPath: String,
    val stagingRootPath: String,
    val backupRootPath: String,
    val phase: PhoneOfflineStorageMigrationPhase,
    val manifestPath: String? = null,
)
