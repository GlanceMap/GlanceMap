package com.glancemap.glancemapcompanionapp.map.storage

import java.io.File
import java.io.FileOutputStream

/** The file writes, renames and deletions a migration makes to the staging, target and backup trees. */
internal object PhoneOfflineStorageMigrationTreeChanges {
    fun pruneStaging(
        root: File,
        expected: List<PhoneOfflineStorageMigrationFileEntry>,
    ): Boolean {
        if (!root.exists()) return true
        val expectedPaths = expected.mapTo(hashSetOf(), PhoneOfflineStorageMigrationFileEntry::relativePath)
        return root
            .walkTopDown()
            .filter(File::isFile)
            .toList()
            .filterNot { file -> file.relativeTo(root).invariantSeparatorsPath in expectedPaths }
            .all(File::delete)
    }

    /**
     * Moves manifest files missing from the promoted tree out of the old target's backup. Both
     * trees are on the same volume, so each move is a rename and keeps the content hashed earlier.
     */
    fun adoptFromBackup(
        finalTargetRoot: File,
        backupRoot: File,
        expectedFiles: List<PhoneOfflineStorageMigrationFileEntry>,
    ): Boolean =
        expectedFiles.all { entry ->
            val destination = File(finalTargetRoot, entry.relativePath)
            val original = File(backupRoot, entry.relativePath)
            when {
                destination.isFile -> true
                !original.isFile || original.length() != entry.sizeBytes -> false
                else -> {
                    destination.parentFile?.mkdirs()
                    original.renameTo(destination)
                }
            }
        }

    fun writeBytes(
        bytes: ByteArray,
        target: File,
    ) {
        target.parentFile?.mkdirs()
        val temporary = File(target.parentFile, ".${target.name}.part")
        FileOutputStream(temporary).use { output -> output.write(bytes) }
        if (target.exists()) target.delete()
        check(temporary.renameTo(target)) { "Could not promote ${target.name}." }
    }

    fun deleteManagedData(root: File): Boolean =
        PhoneOfflineStorageMigrationTree.migrationDirectoryNames.all { name ->
            val directory = File(root, name)
            !directory.exists() || directory.deleteRecursively()
        }

    fun deleteMigrationBackup(root: File): Boolean = !root.exists() || root.deleteRecursively()

    fun deleteMigrationManifest(file: File): Boolean = !file.exists() || file.delete()
}
