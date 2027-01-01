package com.glancemap.glancemapwearos.data.repository.internal

import java.io.File
import java.nio.file.Files

/**
 * True when both names lead to the same stored file. App storage tells capitals apart, so `alps.map` and `Alps.map`
 * are two files there; on storage that does not, they are one, and deleting either deletes both.
 */
internal fun File.isSameStoredFileAs(other: File): Boolean {
    if (this == other) return true
    return exists() && other.exists() && Files.isSameFile(toPath(), other.toPath())
}

/** True when renaming this file to [target] would replace a different file. */
internal fun File.wouldReplaceOnRenameTo(target: File): Boolean = target.exists() && !isSameStoredFileAs(target)

/**
 * Gives the rewritten [renamed] this file's date, which is when a hike was saved: the watch sorts by it and the phone
 * shows it. Under an unchanged name the new date stays, as caches tell the two contents apart by it.
 */
internal fun File.keepDateFor(renamed: File) {
    if (renamed.name != name) renamed.setLastModified(lastModified())
}
