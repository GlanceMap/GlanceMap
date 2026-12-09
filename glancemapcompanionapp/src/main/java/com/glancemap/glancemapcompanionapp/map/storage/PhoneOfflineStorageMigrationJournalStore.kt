package com.glancemap.glancemapcompanionapp.map.storage

import java.io.File
import java.io.FileOutputStream
import java.util.Properties

/**
 * Reads and writes the migration journal and the manifest of the final tree. Both are written to a
 * temporary file first and then renamed into place, so a crash never leaves a half-written file.
 */
internal object PhoneOfflineStorageMigrationJournalStore {
    fun writeManifest(
        file: File,
        entries: List<PhoneOfflineStorageMigrationFileEntry>,
    ) {
        file.parentFile?.mkdirs()
        val temporary = File(file.parentFile, "${file.name}.tmp")
        val properties =
            Properties().apply {
                setProperty("count", entries.size.toString())
                entries.forEachIndexed { index, entry ->
                    setProperty("entry.$index.path", entry.relativePath)
                    setProperty("entry.$index.size", entry.sizeBytes.toString())
                    setProperty("entry.$index.sha256", entry.sha256)
                    entry.modifiedMillis?.let { setProperty("entry.$index.modified", it.toString()) }
                }
            }
        FileOutputStream(temporary).use { output ->
            properties.store(output, "GlanceMap storage migration manifest")
        }
        if (file.exists()) file.delete()
        check(temporary.renameTo(file)) { "Could not persist the storage migration manifest." }
    }

    fun readManifest(file: File): List<PhoneOfflineStorageMigrationFileEntry>? =
        runCatching {
            if (!file.isFile) return@runCatching null
            val properties = Properties()
            file.inputStream().use(properties::load)
            val count = properties.getProperty("count")?.toIntOrNull() ?: return@runCatching null
            if (count < 0) return@runCatching null
            (0 until count)
                .map { index ->
                    PhoneOfflineStorageMigrationFileEntry(
                        relativePath = requireNotNull(properties.getProperty("entry.$index.path")),
                        sizeBytes = requireNotNull(properties.getProperty("entry.$index.size")).toLong(),
                        sha256 = requireNotNull(properties.getProperty("entry.$index.sha256")),
                        modifiedMillis = properties.getProperty("entry.$index.modified")?.toLong(),
                    )
                }.sortedBy(PhoneOfflineStorageMigrationFileEntry::relativePath)
        }.getOrNull()

    fun writeJournal(
        file: File,
        journal: PhoneOfflineStorageMigrationJournal,
    ) {
        file.parentFile?.mkdirs()
        val temporary = File(file.parentFile, "${file.name}.tmp")
        val properties =
            Properties().apply {
                setProperty("source", journal.source.name)
                setProperty("target", journal.target.name)
                setProperty("sourceRoot", journal.sourceRootPath)
                setProperty("targetRoot", journal.targetRootPath)
                setProperty("stagingRoot", journal.stagingRootPath)
                setProperty("backupRoot", journal.backupRootPath)
                setProperty("phase", journal.phase.name)
                journal.manifestPath?.let { path -> setProperty("manifestPath", path) }
            }
        FileOutputStream(temporary).use { output -> properties.store(output, "GlanceMap storage migration") }
        if (file.exists()) file.delete()
        check(temporary.renameTo(file)) { "Could not persist the storage migration journal." }
    }

    fun readJournal(file: File): PhoneOfflineStorageMigrationJournal? =
        runCatching {
            if (!file.isFile) return@runCatching null
            val properties = Properties()
            file.inputStream().use(properties::load)
            PhoneOfflineStorageMigrationJournal(
                source = PhoneOfflineStorageLocation.valueOf(properties.getProperty("source")),
                target = PhoneOfflineStorageLocation.valueOf(properties.getProperty("target")),
                sourceRootPath = properties.getProperty("sourceRoot"),
                targetRootPath = properties.getProperty("targetRoot"),
                stagingRootPath = properties.getProperty("stagingRoot"),
                backupRootPath = properties.getProperty("backupRoot"),
                phase = PhoneOfflineStorageMigrationPhase.valueOf(properties.getProperty("phase")),
                manifestPath = properties.getProperty("manifestPath"),
            )
        }.getOrNull()
}
