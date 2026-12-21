package com.glancemap.trailcore.dem

import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Marks an elevation file built from Mapterhorn. It is stored as the ZIP archive comment or the GZIP header comment,
 * so the file keeps its name and every reader keeps working, while "Check for updates" can tell the files built from
 * the current source and version from older dem3 or Skadi downloads (which carry no such comment).
 */
const val MAPTERHORN_HGT_VERSION = 1
private const val MARKER_SOURCE = "glancemap-dem source=mapterhorn"
private val CURRENT_MARKER_PREFIX = "$MARKER_SOURCE version=$MAPTERHORN_HGT_VERSION "

fun mapterhornHgtMarker(zoom: Int): String = "${CURRENT_MARKER_PREFIX}zoom=$zoom"

/** True for a file built from Mapterhorn by the current converter version. */
fun isCurrentMapterhornHgt(file: File): Boolean = readHgtMarker(file)?.startsWith(CURRENT_MARKER_PREFIX) == true

/** The comment of a `.hgt.zip` or `.hgt.gz` file, or null when it has none or cannot be read. */
fun readHgtMarker(file: File): String? =
    runCatching {
        when {
            file.name.endsWith(".zip", ignoreCase = true) -> ZipFile(file).use { it.comment }
            file.name.endsWith(".gz", ignoreCase = true) -> file.inputStream().buffered().use(::readGzipComment)
            else -> null
        }
    }.getOrNull()?.takeIf { it.isNotEmpty() }

/**
 * Opens a compressed HGT stream on [output] for [fileName] (`N45E006.hgt.zip` or `N45E006.hgt.gz`), with [comment]
 * as its marker. Closing the returned stream finishes the archive and closes [output].
 */
fun openHgtArchive(
    output: OutputStream,
    fileName: String,
    comment: String,
): OutputStream {
    val entryName = fileName.substringBefore(".hgt", fileName) + ".hgt"
    return when {
        fileName.endsWith(".hgt.zip", ignoreCase = true) ->
            ZipOutputStream(output).apply {
                setComment(comment)
                putNextEntry(ZipEntry(entryName))
            }
        fileName.endsWith(".hgt.gz", ignoreCase = true) -> GzipCommentOutputStream(output, comment)
        else -> throw IllegalArgumentException("Unsupported elevation file: $fileName")
    }
}

/** A GZIP member with an FCOMMENT header field, which `java.util.zip.GZIPOutputStream` cannot write. */
private class GzipCommentOutputStream(
    private val target: OutputStream,
    comment: String,
) : FilterOutputStream(target) {
    private val crc = CRC32()
    private val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
    private val deflating = DeflaterOutputStream(target, deflater, BUFFER_SIZE)
    private var length = 0L
    private var closed = false

    init {
        target.write(
            byteArrayOf(0x1f, 0x8b.toByte(), 8, FLAG_COMMENT, 0, 0, 0, 0, 0, OS_UNKNOWN.toByte()),
        )
        target.write(comment.toByteArray(Charsets.ISO_8859_1))
        target.write(0)
    }

    override fun write(b: Int) {
        write(byteArrayOf(b.toByte()), 0, 1)
    }

    override fun write(
        b: ByteArray,
        off: Int,
        len: Int,
    ) {
        deflating.write(b, off, len)
        crc.update(b, off, len)
        length += len
    }

    override fun close() {
        if (closed) return
        closed = true
        try {
            deflating.finish()
            writeIntLe(crc.value)
            writeIntLe(length)
        } finally {
            deflater.end()
            target.close()
        }
    }

    private fun writeIntLe(value: Long) {
        for (shift in 0 until 32 step 8) target.write((value shr shift).toInt() and 0xff)
    }
}

private fun readGzipComment(input: InputStream): String? {
    val data = DataInputStream(input)
    val header = ByteArray(GZIP_HEADER_BYTES)
    data.readFully(header)
    if (header[0] != 0x1f.toByte() || header[1] != 0x8b.toByte()) throw IOException("Not a GZIP file")
    val flags = header[3].toInt()
    if (flags and FLAG_EXTRA.toInt() != 0) {
        val extra = data.readUnsignedByte() or (data.readUnsignedByte() shl 8)
        data.skipFully(extra)
    }
    if (flags and FLAG_NAME.toInt() != 0) data.readZeroTerminated()
    return if (flags and FLAG_COMMENT.toInt() != 0) data.readZeroTerminated() else null
}

private fun DataInputStream.skipFully(count: Int) {
    var left = count
    while (left > 0) {
        val skipped = skipBytes(left)
        if (skipped <= 0) throw EOFException()
        left -= skipped
    }
}

private fun DataInputStream.readZeroTerminated(): String {
    val bytes = StringBuilder()
    while (bytes.length < MAX_HEADER_TEXT) {
        val next = readUnsignedByte()
        if (next == 0) return bytes.toString()
        bytes.append(next.toChar())
    }
    throw IOException("GZIP header text too long")
}

private const val BUFFER_SIZE = 64 * 1024
private const val GZIP_HEADER_BYTES = 10
private const val FLAG_EXTRA: Byte = 4
private const val FLAG_NAME: Byte = 8
private const val FLAG_COMMENT: Byte = 16
private const val OS_UNKNOWN = 255
private const val MAX_HEADER_TEXT = 1024
