package com.glancemap.glancemapcompanionapp.map.storage

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

private const val CHECK_PROGRESS_INTERVAL_MS = 500L

/**
 * Counts the files and bytes a move reads while it checks existing data, so the check can show progress.
 * Hashing runs on one thread and reporting on another, hence the atomic counters.
 */
internal class PhoneOfflineStorageCheckProgress(
    val totalFiles: Int,
    val totalBytes: Long,
) {
    private val files = AtomicInteger()
    private val bytes = AtomicLong()

    val checkedFiles: Int
        get() = files.get()

    val checkedBytes: Long
        get() = bytes.get()

    fun onBytesRead(count: Int) {
        bytes.addAndGet(count.toLong())
    }

    fun onFileChecked() {
        files.incrementAndGet()
    }

    /** A file the check identifies by size and time without reading it still counts as checked. */
    fun onFileCheckedWithoutReading(sizeBytes: Long) {
        bytes.addAndGet(sizeBytes)
        files.incrementAndGet()
    }

    companion object {
        /** The files the check will go through: the source's managed folders and the whole target tree. */
        fun of(
            sourceRoot: File,
            targetRoot: File,
        ): PhoneOfflineStorageCheckProgress {
            val sourceFiles =
                PhoneOfflineStorageMigrationTree.migrationDirectoryNames
                    .asSequence()
                    .flatMap { name -> File(sourceRoot, name).walkTopDown().filter(File::isFile) }
            val targetFiles =
                if (targetRoot.exists()) targetRoot.walkTopDown().filter(File::isFile) else emptySequence()
            var count = 0
            var size = 0L
            (sourceFiles + targetFiles).forEach { file ->
                count += 1
                size += file.length()
            }
            return PhoneOfflineStorageCheckProgress(count, size)
        }
    }
}

/**
 * Runs the blocking [check] while [report] publishes the counts: once before it starts, every half second, and
 * once with the final counts. All reports finish before this returns, so none can arrive after the copy has
 * started reporting.
 */
internal suspend fun <T> withPhoneOfflineStorageCheckProgress(
    progress: PhoneOfflineStorageCheckProgress,
    report: suspend (PhoneOfflineStorageCheckProgress) -> Unit,
    check: () -> T,
): T {
    report(progress)
    val result =
        coroutineScope {
            val reporter =
                launch {
                    while (true) {
                        delay(CHECK_PROGRESS_INTERVAL_MS)
                        report(progress)
                    }
                }
            try {
                check()
            } finally {
                reporter.cancel()
            }
        }
    report(progress)
    return result
}
