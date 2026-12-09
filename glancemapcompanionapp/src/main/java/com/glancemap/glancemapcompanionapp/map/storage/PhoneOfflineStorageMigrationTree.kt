package com.glancemap.glancemapcompanionapp.map.storage

import com.glancemap.glancemapcompanionapp.map.mapsforge.matches
import java.io.File

/** Lists and fingerprints migration trees and checks them against a manifest. Never changes a file. */
internal object PhoneOfflineStorageMigrationTree {
    val migrationDirectoryNames =
        PHONE_OFFLINE_MANAGED_DIRECTORY_NAMES + PHONE_OFFLINE_MIGRATION_CONFLICT_DIRECTORY_NAME

    /**
     * The source's managed files, all hashed, and every file of the target tree. A target file is read only
     * when its checksum decides something: the source has a file of the same path and size, it is route
     * library or trip data, which is merged by content, or it is a recovery copy, which keeps a conflict from
     * being saved twice. Every other target file is kept as it is and is identified by its size and
     * modification time, so gigabytes of maps already on the target are not read.
     */
    fun checkedTrees(
        sourceRoot: File,
        targetRoot: File,
        hashCache: MutableMap<String, String>,
        checkActive: () -> Unit,
        progress: PhoneOfflineStorageCheckProgress?,
    ): Pair<List<PhoneOfflineStorageFile>, List<PhoneOfflineStorageMigrationFileEntry>> {
        val source = managedFiles(sourceRoot, hashCache, checkActive, progress)
        val sourceSizes = source.associate { file -> file.relativePath to file.sizeBytes }
        val target =
            allFiles(targetRoot, hashCache, checkActive, progress) { path, size ->
                sourceSizes[path] == size ||
                    isPhoneOfflineStorageMutableDataPath(path) ||
                    path.startsWith("$PHONE_OFFLINE_MIGRATION_CONFLICT_DIRECTORY_NAME/")
            }
        return source to target
    }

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

    /**
     * Every file under [root]. A file for which [shouldHash] (relative path, size) is false is not read: its
     * entry has no checksum and records its modification time instead.
     */
    fun allFiles(
        root: File,
        hashCache: MutableMap<String, String> = mutableMapOf(),
        checkActive: () -> Unit = {},
        progress: PhoneOfflineStorageCheckProgress? = null,
        shouldHash: (relativePath: String, sizeBytes: Long) -> Boolean = { _, _ -> true },
    ): List<PhoneOfflineStorageMigrationFileEntry> =
        if (!root.exists()) {
            emptyList()
        } else {
            root
                .walkTopDown()
                .filter(File::isFile)
                .map { file ->
                    val relativePath = file.relativeTo(root).invariantSeparatorsPath
                    val sizeBytes = file.length()
                    if (shouldHash(relativePath, sizeBytes)) {
                        PhoneOfflineStorageMigrationFileEntry(
                            relativePath = relativePath,
                            sizeBytes = sizeBytes,
                            sha256 = hashCache.getOrPut(file.absolutePath) { hashChecked(file, checkActive, progress) },
                        )
                    } else {
                        checkActive()
                        progress?.onFileCheckedWithoutReading(sizeBytes)
                        PhoneOfflineStorageMigrationFileEntry(relativePath, sizeBytes, "", file.lastModified())
                    }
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
            runCatching { contentMatches(file, expected, checkActive) }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                .getOrDefault(false)

    /** The tree holds exactly the manifest's paths and sizes, and each file matches its entry's content. */
    fun matchesRoot(
        root: File,
        expected: List<PhoneOfflineStorageMigrationFileEntry>,
        checkActive: () -> Unit = {},
    ): Boolean =
        matchesRootLayout(root, expected) &&
            expected.all { entry -> contentMatches(File(root, entry.relativePath), entry, checkActive) }

    /** Its checksum, or for a file the check did not read, its modification time (a rename keeps it). */
    private fun contentMatches(
        file: File,
        expected: PhoneOfflineStorageMigrationFileEntry,
        checkActive: () -> Unit,
    ): Boolean =
        if (expected.isHashed) {
            hashPhoneOfflineStorageFile(file, checkActive) == expected.sha256
        } else {
            expected.modifiedMillis != null && file.lastModified() == expected.modifiedMillis
        }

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
