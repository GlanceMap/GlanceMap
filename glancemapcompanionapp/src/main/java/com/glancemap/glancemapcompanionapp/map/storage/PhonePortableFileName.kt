package com.glancemap.glancemapcompanionapp.map.storage

/** Characters FAT and exFAT volumes (most SD cards) refuse in a file name, plus control characters. */
private val NON_PORTABLE_FILE_NAME_CHARS = Regex("[\\u0000-\\u001F\\\\/:*?\"<>|]")

/**
 * A file name every phone volume accepts. The data folder may sit on an SD card, whose file system
 * rejects characters such as ':' with EINVAL, so each one becomes '-'. Trailing dots and spaces are
 * dropped for the same reason; a name left blank becomes [fallback].
 */
internal fun portablePhoneFileName(
    name: String,
    fallback: String,
): String =
    name
        .replace(NON_PORTABLE_FILE_NAME_CHARS, "-")
        .trim()
        .trimEnd('.', ' ')
        .ifBlank { fallback }
