package com.glancemap.glancemapcompanionapp.map.storage

import android.content.Context
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.util.zip.CRC32

/**
 * A small binary file that only saves work: whatever is wrong with it, the caller reads the original again. A cut,
 * changed or foreign file is noticed by its checksum. [stamp] is written first and must match on reading, so contents
 * made by another version of the app are never used.
 */
internal class PhoneRebuildableCacheFile(
    private val file: File,
    private val stamp: Long,
) {
    /** What [read] makes of the saved contents, or null when there are none it can trust. */
    fun <T : Any> load(read: (DataInputStream) -> T): T? =
        try {
            val bytes = file.takeIf(File::isFile)?.readBytes()?.takeIf { it.size > HEADER_BYTES }
            bytes?.let {
                val header = DataInputStream(ByteArrayInputStream(it))
                val isTrusted = header.readLong() == stamp && header.readLong() == checksum(it, HEADER_BYTES)
                if (isTrusted) read(header) else null
            }
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    /** Replaces the contents in one step. Failing to save only costs reading the original again next time. */
    fun save(write: (DataOutputStream) -> Unit) {
        val contents = ByteArrayOutputStream()
        write(DataOutputStream(contents))
        val bytes = contents.toByteArray()
        val temporary = File(file.parentFile, "${file.name}.part")
        try {
            file.parentFile?.mkdirs()
            DataOutputStream(temporary.outputStream()).use { output ->
                output.writeLong(stamp)
                output.writeLong(checksum(bytes, 0))
                output.write(bytes)
            }
            temporary.renameTo(file)
        } catch (_: IOException) {
            // The next start reads the original again.
        } finally {
            temporary.delete()
        }
    }

    private fun checksum(
        bytes: ByteArray,
        offset: Int,
    ): Long = CRC32().apply { update(bytes, offset, bytes.size - offset) }.value

    private companion object {
        const val HEADER_BYTES = 16
    }
}

/** Changes with every install or update, so a cache never outlives the code that filled it. */
internal fun phoneAppInstallStamp(context: Context): Long {
    val installed = context.packageManager.getPackageInfo(context.packageName, 0)
    return installed.lastUpdateTime
}

internal fun <T : Any> DataOutputStream.writeNullable(
    value: T?,
    writeValue: DataOutputStream.(T) -> Unit,
) {
    writeBoolean(value != null)
    if (value != null) writeValue(value)
}

internal fun <T : Any> DataInputStream.readNullable(readValue: DataInputStream.() -> T): T? {
    val isPresent = readBoolean()
    return if (isPresent) readValue() else null
}

/** Unlike [DataOutputStream.writeUTF], has no 64 KB limit. */
internal fun DataOutputStream.writeText(value: String) {
    val bytes = value.toByteArray(Charsets.UTF_8)
    writeInt(bytes.size)
    write(bytes)
}

internal fun DataInputStream.readText(): String {
    val size = readInt()
    require(size in 0..available())
    return ByteArray(size).also(::readFully).toString(Charsets.UTF_8)
}
