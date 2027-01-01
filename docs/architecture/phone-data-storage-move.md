# Phone data storage move

Settings › Advanced › Data storage moves the phone's managed data (maps, POI, elevation,
routing, BRouter profiles, route library, trip plan, weather, watch GPX exports) between
"Internal storage / GlanceMap" (`filesDir/GlanceMap`) and "SD card / GlanceMap" (the app's
folder on the removable volume). `PhoneOfflineStorageMigration` runs the move as one
journaled transaction (`GlanceMap-storage-migration.properties` in `filesDir`). Bavaria's
downloaded trails (about 5 MB in `filesDir/bavaria-trails`, see [Find trails](route-discovery.md)) always stay in the
app's internal storage.

## Phases

1. **Checking** — every managed source file is fingerprinted (size and SHA-256). A target
   file is read and hashed only when its checksum decides something: the source has a file at
   the same path with the same size, it is route library or trip plan data (merged by
   content), or it lies under `migration-conflicts/` (recovery copies are deduplicated by
   checksum). Every other target file — a file the source does not have, or has with a
   different size — is kept as it is, so it is recorded by size and modification time
   (`PhoneOfflineStorageMigrationTree.checkedTrees`) instead of being read; maps already on the
   target no longer cost a full read (75 s for 5.8 GB on a Galaxy S8 Active).
   Immutable data is reconciled file by file (keep target, copy source, replace an invalid
   target, preserve a conflict); the route library and trip plan are merged
   semantically, with recovery copies under `migration-conflicts/`. Release builds before
   24 December 2026 could not read the Library index here and set every GPX aside; opening the
   Library moves those files back (`restoreRoutesSetAsideByStorageMove`).
   The check reports its own progress (`onCheckProgress`): files and bytes of the
   source's managed folders plus the whole target tree, a file identified without reading
   counting as checked, at the start, every half second and
   at the end. Settings shows it as "Checking existing data…" with files and bytes checked.
   The copy progress (`onProgress`) starts only after the last check report.
2. **Copying** — only files whose final content is not already at the same path on the
   target are written to a staging folder (`.GlanceMap-migration-<id>` next to the target
   root). Files the target already holds unchanged are *adopted*: they stay where they are
   and are neither copied nor counted in the space check or the progress totals. Moving onto
   a target that already has the data (for example after a reinstall) therefore copies only
   what the source adds. Valid staged files are reused if the move is resumed.
3. **Verifying** — the staging folder must hold the whole copy plan and nothing outside the
   manifest.
4. **Switching** — the manifest of the final tree is written, the old target root is
   renamed to `.GlanceMap-backup-<id>`, staging is renamed into place, and each adopted file
   is moved (renamed, same volume) from the backup into the new tree.
5. **Cleanup** — the new tree must match the manifest exactly. Only then is the location
   switched, and the source data, backup and manifest deleted. In an uninterrupted move every
   file was already checked in this run (copied files hashed in staging, adopted files hashed
   or recorded by size and modification time while checking) and has since only been renamed
   on the same volume, so cleanup checks the tree's layout
   (exactly the manifest's paths, each with its recorded size) instead of hashing it again. A
   move resumed from a journal still checks the whole tree's content before cleanup: by
   checksum, or for a file the check did not read, by its recorded modification time (a
   rename on the same volume keeps it; the manifest stores it as `entry.N.modified` with an
   empty `sha256`).

## Map during a move

While a move runs, the map stays visible only on the online base map, and only for viewing:
camera gestures, location and the overlays already loaded keep working, but map taps and long
presses do nothing and no POIs are queried, because map tools read or write the data being
moved. An offline base map is swapped for the online one when the move starts and restored
after it; an offline comparison layer is hidden and comes back once the move ends.

`PhoneMapStorageMoveState` (`PhoneMapStorageMove.kt`) runs this on the map side. Before the
files move it cancels map data downloads, transfers, POI imports and routing downloads, and
waits up to 5 s for them to stop; if they do not, the move fails without touching any file.
After a successful move it reloads the folders, offline maps and elevation data and selects the
offline map that was open again, by name. A cancelled move selects it again too.

## Safety

Until cleanup has verified the new tree, every original target file exists either in the
backup or in the new tree, and the source is untouched. The target root itself is not
modified before the switch, so cancelling or crashing during checking, copying or verifying
leaves both storage trees as they were.

A phone that shuts down must not lose data either. Every copied file, the journal and the manifest are
forced to disk before they get their final name (a file reused from an interrupted run is synced again),
and the journal is replaced in one step. Right before the originals are deleted, the folders of the new
tree are synced, so its renames are on disk, and the new location is saved synchronously. If saving the
location fails, nothing is deleted and the move stays in cleanup. Syncing a folder is best effort: not
every SD card file system supports it.

A journal in the switching phase is recovered from the manifest:

- staging that holds the copy plan, with the rest still present in the old target or its
  backup, is promoted and the adoption completed;
- a promoted tree with a backup and no staging finishes the adoption from the backup. If a
  backup file no longer matches the manifest, the move fails and stays in the switching
  phase, so the backup is never re-scanned as source data or deleted;
- a missing target with a backup is restored from the backup for a retry.

## File names on an SD card

FAT and exFAT SD cards refuse `: * ? " < > | \` and control characters in a file name
(EINVAL). Every name the phone creates in the data folder goes through
`portablePhoneFileName`, which turns those characters into `-`: received watch GPX files,
imported and renamed offline maps (`Alps 14:30` is stored as `Alps 14-30.map`) and imported
DEM tiles. Maps already stored under their original name on internal storage keep it; a
folder sync looks for both the portable and the original name before copying, so it skips
those maps instead of storing a second copy.

Two names can map to the same portable name (`a:b.gpx` and `a-b.gpx`). A received watch GPX is
therefore imported into the route library straight from its private per-transfer `.part` file;
only a file kept for manual import (when the import fails) gets a visible portable name, chosen
and renamed one receive at a time.

## Code layout

All in `glancemapcompanionapp/.../map`:

- `PhoneOfflineStorageMigration.kt` — the transaction: checking, copying, verifying, switching,
  cleanup and the recovery steps, in that order, holding the journal mutex.
- `PhoneOfflineStorageMigrationPlan.kt` — pure planning: file-by-file reconciliation of immutable
  data, the final tree with its adopted and copied files, the space requirement, the staging check
  and the reused/copied/replaced counts.
- `PhoneOfflineStorageMigrationRecovery.kt` — the crash-recovery decision tables (with and without
  a manifest) and the phase a failure leaves in the journal.
- `PhoneOfflineStorageMigrationJournalStore.kt` — reading and atomically writing the journal and
  manifest.
- `PhoneOfflineStorageMigrationTree.kt` (lists, hashes and verifies trees, never writes) and
  `PhoneOfflineStorageMigrationTreeChanges.kt` (prunes staging, adopts from the backup, writes
  staged bytes, deletes the source data, backup and manifest).
- `PhoneOfflineStorageMigrationModel.kt` — phases, progress, state, results and the journal type.

Semantic merging of the route library and trip plan stays in
`PhoneOfflineStorageMutableReconciliation.kt`, and per-file source/target rules in
`PhoneOfflineStorageReconciliation.kt`.

## Diagnostics

Debug capture lines are tagged `[PhoneDownload] [StorageMigration]`: one
`decisions files=N <decision>=<count>…` summary of the file-by-file reconciliation, a
`decision=… file=…` line per file only for decisions other than `keep_target_only` and
`reuse_target_identical` (copies, replacements and conflicts), the route library and trip plan
merge counts, `plan files=… adopted=… adoptedBytes=… copy=… copyBytes=…`, phase progress
(`files`/`bytes` count the copy plan only) and the recovery action taken.
