package com.glancemap.glancemapcompanionapp.refuges

import com.glancemap.glancemapcompanionapp.map.offline.bundle.deletePhoneOfflinePoiFileWithJournal
import com.glancemap.glancemapcompanionapp.map.offline.bundle.replacePhoneOfflinePoiFile
import java.io.File

/**
 * Lets [write] fill a hidden file beside [target] and moves it into place once it is complete. A failed or cancelled
 * import therefore keeps the places saved earlier under the same name, and [write] may still read them.
 */
internal inline fun <T> installPoiFile(
    target: File,
    write: (temporary: File) -> T,
): T {
    val temporary = File(target.parentFile, ".${target.name}.part")
    try {
        deletePhoneOfflinePoiFileWithJournal(temporary)
        val result = write(temporary)
        replacePhoneOfflinePoiFile(temporary, target)
        return result
    } finally {
        deletePhoneOfflinePoiFileWithJournal(temporary)
    }
}
