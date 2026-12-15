package com.glancemap.glancemapcompanionapp.map.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class PhoneOfflineStorageMigrationJournalStoreTest {
    @Test
    fun journalRoundTripsWithAndWithoutManifestAndLeavesNoTemporaryFile() {
        withTempDirectory { root ->
            val file = File(root, "GlanceMap-storage-migration.properties")
            val journal =
                PhoneOfflineStorageMigrationJournal(
                    source = PhoneOfflineStorageLocation.INTERNAL,
                    target = PhoneOfflineStorageLocation.EXTERNAL,
                    sourceRootPath = "/internal/GlanceMap",
                    targetRootPath = "/external/GlanceMap",
                    stagingRootPath = "/external/.GlanceMap-migration-1",
                    backupRootPath = "/external/.GlanceMap-backup-1",
                    phase = PhoneOfflineStorageMigrationPhase.VERIFYING,
                )

            PhoneOfflineStorageMigrationJournalStore.writeJournal(file, journal)
            assertEquals(journal, PhoneOfflineStorageMigrationJournalStore.readJournal(file))

            val switching =
                journal.copy(
                    phase = PhoneOfflineStorageMigrationPhase.SWITCHING,
                    manifestPath = "/external/.GlanceMap-migration-1.manifest",
                )
            PhoneOfflineStorageMigrationJournalStore.writeJournal(file, switching)
            assertEquals(switching, PhoneOfflineStorageMigrationJournalStore.readJournal(file))
            assertFalse(File(root, "${file.name}.tmp").exists())
        }
    }

    @Test
    fun unreadableJournalIsTreatedAsNoPendingMove() {
        withTempDirectory { root ->
            val file = File(root, "journal.properties")
            assertNull(PhoneOfflineStorageMigrationJournalStore.readJournal(file))

            file.writeText("source=INTERNAL\ntarget=NOWHERE\n")
            assertNull(PhoneOfflineStorageMigrationJournalStore.readJournal(file))
        }
    }

    @Test
    fun manifestRoundTripsSortedByPath() {
        withTempDirectory { root ->
            val file = File(root, "migration.manifest")
            val entries =
                listOf(
                    PhoneOfflineStorageMigrationFileEntry("maps/b.map", 2L, "bb"),
                    PhoneOfflineStorageMigrationFileEntry("elevation/a.hgt", 1L, "aa"),
                )

            PhoneOfflineStorageMigrationJournalStore.writeManifest(file, entries)

            assertEquals(
                entries.sortedBy(PhoneOfflineStorageMigrationFileEntry::relativePath),
                PhoneOfflineStorageMigrationJournalStore.readManifest(file),
            )
            assertFalse(File(root, "${file.name}.tmp").exists())
        }
    }

    @Test
    fun incompleteOrNegativeManifestIsRejected() {
        withTempDirectory { root ->
            val file = File(root, "migration.manifest")
            assertNull(PhoneOfflineStorageMigrationJournalStore.readManifest(file))

            file.writeText("count=-1\n")
            assertNull(PhoneOfflineStorageMigrationJournalStore.readManifest(file))

            file.writeText("count=1\nentry.0.path=maps/a.map\nentry.0.sha256=aa\n")
            assertNull(PhoneOfflineStorageMigrationJournalStore.readManifest(file))
        }
    }

    private fun withTempDirectory(block: (File) -> Unit) {
        val root = createTempDirectory(prefix = "phone-storage-journal-").toFile()
        try {
            block(root)
        } finally {
            root.deleteRecursively()
        }
    }
}
