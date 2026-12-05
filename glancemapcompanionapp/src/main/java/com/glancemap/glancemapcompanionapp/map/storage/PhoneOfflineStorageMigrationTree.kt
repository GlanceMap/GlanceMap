package com.glancemap.glancemapcompanionapp.map.storage

import com.glancemap.glancemapcompanionapp.map.mapsforge.matches
import java.io.File

/** Lists and fingerprints migration trees and checks them against a manifest. Never changes a file. */
internal object PhoneOfflineStorageMigrationTree {
    val migrationDirectoryNames =
        PHONE_OFFLINE_MANAGED_DIRECTORY_NAMES + PHONE_OFFLINE_MIGRATION_CONFLICT_DIRECTORY_NAME

    fun managedFiles(
        root: File,
        hashCache: MutableMap<String, String> = mutableMapOf(),
        checkActive: () -> Unit = {},
        progress: PhoneOfflineStorageCheckProgress? = null,
    ): List<PhoneOfflineStorageFile> =
        migrationDirectoryNames
            .asSequence()
            .map { name -> File(root, name) }
            .flatMap { directory -> directory.walkTopDown().filter(File::isFile) }
            .map { file ->
                PhoneOfflineStorageFile(
                    relativePath = file.relativeTo(root).invariantSeparatorsPath,
                    file = file,
                    sizeBytes = file.length(),
                    sha256 = hashCache.getOrPut(file.absolutePath) { hashChecked(file, checkActive, progress) },
                )
            }.sortedBy(PhoneOfflineStorageFile::relativePath)
            .toList()

    fun allFiles(
        root: File,
        hashCache: MutableMap<String, String> = mutableMapOf(),
        checkActive: () -> Unit = {},
        progress: PhoneOfflineStorageCheckProgress? = null,
    ): List<PhoneOfflineStorageMigrationFileEntry> =
        if (!root.exists()) {
            emptyList()
        } else {
            root
                .walkTopDown()
                .filter(File::isFile)
                .map { file ->
                    PhoneOfflineStorageMigrationFileEntry(
                        relativePath = file.relativeTo(root).invariantSeparatorsPath,
                        sizeBytes = file.length(),
                        sha256 = hashCache.getOrPut(file.absolutePath) { hashChecked(file, checkActive, progress) },
                    )
                }.sortedBy(PhoneOfflineStorageMigrationFileEntry::relativePath)
                .toList()
        }

    fun matches(
        file: File,
        expected: PhoneOfflineStorageMigrationFileEntry,
        checkActive: () -> Unit = {},
    ): Boolean =
        file.isFile &&
            file.length() == expected.sizeBytes &&
            runCatching { hashPhoneOfflineStorageFile(file, checkActive) == expected.sha256 }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                .getOrDefault(false)

    fun matchesRoot(
        root: File,
        expected: List<PhoneOfflineStorageMigrationFileEntry>,
        checkActive: () -> Unit = {},
    ): Boolean = root.isDirectory && allFiles(root, checkActive = checkActive) == expected

    /** The tree holds exactly the manifest's paths, each with its recorded size. */
    fun matchesRootLayout(
        root: File,
        expected: List<PhoneOfflineStorageMigrationFileEntry>,
    ): Boolean =
        root.isDirectory &&
            root
                .walkTopDown()
                .filter(File::isFile)
                .map { file -> file.relativeTo(root).invariantSeparatorsPath to file.length() }
                .sortedBy { (path, _) -> path }
                .toList() ==
            expected.map { entry -> entry.relativePath to entry.sizeBytes }.sortedBy { (path, _) -> path }

    /** Every manifest file is either staged or still present, unchanged, in [adoptionRoot]. */
    @Suppress("ReturnCount") // Keeps the existing early exits unchanged.
    fun stagingCanBePromoted(
        stagingRoot: File,
        adoptionRoot: File,
        expectedFiles: List<PhoneOfflineStorageMigrationFileEntry>,
    ): Boolean {
        if (!stagingRoot.isDirectory) return false
        val staged = allFiles(stagingRoot)
        val expected = expectedFiles.toHashSet()
        if (!staged.all { entry -> entry in expected }) return false
        val stagedPaths = staged.mapTo(hashSetOf(), PhoneOfflineStorageMigrationFileEntry::relativePath)
        return expectedFiles
            .filterNot { entry -> entry.relativePath in stagedPaths }
            .all { entry -> matches(File(adoptionRoot, entry.relativePath), entry) }
    }

    private fun hashChecked(
        file: File,
        checkActive: () -> Unit,
        progress: PhoneOfflineStorageCheckProgress?,
    ): String =
        hashPhoneOfflineStorageFile(file, checkActive) { count -> progress?.onBytesRead(count) }
            .also { progress?.onFileChecked() }
}
