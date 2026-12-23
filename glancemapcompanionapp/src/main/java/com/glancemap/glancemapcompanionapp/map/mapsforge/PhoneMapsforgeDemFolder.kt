package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.terrain.isCompressedPhoneDem
import com.glancemap.glancemapcompanionapp.map.terrain.phoneDemTileCandidates
import com.glancemap.glancemapcompanionapp.map.terrain.phoneUnpackedDemFile
import org.mapsforge.map.layer.hills.DemFile
import org.mapsforge.map.layer.hills.DemFileFS
import org.mapsforge.map.layer.hills.DemFolder
import org.mapsforge.map.layer.hills.HgtFileInfo
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.ZipFile
import kotlin.math.min

private const val PHONE_HILLSHADE_MAX_INPUT_AXIS = 1800
private const val PHONE_GZIP_FOOTER_BYTES = 4

/** Mapsforge adapter for the same .hgt/.hgt.gz/.hgt.zip files used by the watch. */
internal class PhoneMapsforgeDemFolder(
    private val roots: List<File>,
    requiredTileIds: Set<String>? = null,
    private val unpackedDirectory: File? = null,
) : DemFolder {
    private val required = requiredTileIds?.mapTo(linkedSetOf()) { it.uppercase(Locale.ROOT) }

    override fun files(): Iterable<DemFile> {
        val candidates =
            required?.asSequence()?.flatMap { id ->
                roots.asSequence().flatMap { root -> phoneDemTileCandidates(root, id) }
            } ?: roots.asSequence().flatMap { root ->
                if (root.isDirectory) root.walkTopDown().filter { it.isFile } else emptySequence()
            }
        return candidates
            .filter { it.isFile && it.length() > 0L }
            .mapNotNull { file -> phoneMapsforgeDemFile(file, unpackedDirectory) }
            .distinctBy { it.name.uppercase(Locale.ROOT) }
            .toList()
    }

    override fun subs(): Iterable<DemFolder> = emptyList()
}

private fun phoneMapsforgeDemFile(
    file: File,
    unpackedDirectory: File?,
): DemFile? {
    val lower = file.name.lowercase(Locale.ROOT)
    val source =
        when {
            lower.endsWith(".hgt") -> DemFileFS(file)
            lower.endsWith(".hgt.gz") -> PhoneGzipDemFile(file)
            lower.endsWith(".hgt.zip") -> PhoneZipDemFile(file)
            else -> return null
        }
    val cached =
        if (unpackedDirectory != null && file.isCompressedPhoneDem()) {
            PhoneCachedDemFile(file, source, unpackedDirectory)
        } else {
            source
        }
    return limitPhoneHillshadeDemFileInput(cached)
}

private class PhoneCachedDemFile(
    private val file: File,
    private val source: DemFile,
    private val directory: File,
) : DemFile by source {
    override fun openInputStream(bufferSize: Int): InputStream {
        val tileId = source.name.substringBeforeLast('.').uppercase(Locale.ROOT)
        return runCatching {
            phoneUnpackedDemFile(file, tileId, directory)?.inputStream()?.buffered(bufferSize)
        }.getOrNull() ?: source.openInputStream(bufferSize)
    }

    override fun asStream(): InputStream = openInputStream(DemFile.BufferSizeDefault)

    override fun asRawStream(): InputStream = openInputStream(DemFile.BufferSizeRaw)
}

internal fun limitPhoneHillshadeDemFileInput(
    source: DemFile,
    maxAxisLength: Int = PHONE_HILLSHADE_MAX_INPUT_AXIS,
): DemFile {
    val sourceAxis = HgtFileInfo.computeAxisLen(source.size)
    val stride = phoneHillshadeDownsamplingStride(sourceAxis, maxAxisLength)
    return if (stride == 1) source else PhoneDownsampledDemFile(source, sourceAxis, stride)
}

internal fun phoneHillshadeDownsamplingStride(
    sourceAxisLength: Int,
    maxAxisLength: Int = PHONE_HILLSHADE_MAX_INPUT_AXIS,
): Int {
    if (sourceAxisLength <= 0 || sourceAxisLength <= maxAxisLength) return 1
    var stride = ((sourceAxisLength + maxAxisLength - 1) / maxAxisLength).coerceAtLeast(1)
    while (sourceAxisLength % stride != 0) stride += 1
    return stride
}

private class PhoneGzipDemFile(
    private val file: File,
) : DemFile {
    @Volatile private var cachedSize: Long? = null

    override fun getName(): String = file.name.removeSuffix(".gz")

    override fun getSize(): Long = cachedSize ?: readGzipSize(file).also { cachedSize = it }

    override fun openInputStream(bufferSize: Int): InputStream =
        GZIPInputStream(
            BufferedInputStream(FileInputStream(file), bufferSize),
        )

    override fun asStream(): InputStream = openInputStream(DemFile.BufferSizeDefault)

    override fun asRawStream(): InputStream = openInputStream(DemFile.BufferSizeRaw)
}

private class PhoneZipDemFile(
    private val file: File,
) : DemFile {
    override fun getName(): String = file.name.removeSuffix(".zip")

    override fun getSize(): Long =
        ZipFile(file).use { zip ->
            val entry = zip.firstPhoneHgtEntry() ?: return 0L
            entry.size.takeIf { it > 0L } ?: zip.getInputStream(entry).use { it.readBytes().size.toLong() }
        }

    override fun openInputStream(bufferSize: Int): InputStream {
        val zip = ZipFile(file)
        val entry =
            zip.firstPhoneHgtEntry() ?: run {
                zip.close()
                error("No HGT entry in ${file.name}")
            }
        return object : FilterInputStream(BufferedInputStream(zip.getInputStream(entry), bufferSize)) {
            override fun close() {
                runCatching { super.close() }
                zip.close()
            }
        }
    }

    override fun asStream(): InputStream = openInputStream(DemFile.BufferSizeDefault)

    override fun asRawStream(): InputStream = openInputStream(DemFile.BufferSizeRaw)
}

private fun ZipFile.firstPhoneHgtEntry() =
    entries().asSequence().firstOrNull { entry ->
        !entry.isDirectory && entry.name.endsWith(".hgt", ignoreCase = true)
    }

private fun readGzipSize(file: File): Long {
    if (file.length() < PHONE_GZIP_FOOTER_BYTES) return 0L
    RandomAccessFile(file, "r").use { randomAccessFile ->
        randomAccessFile.seek(file.length() - PHONE_GZIP_FOOTER_BYTES)
        var size = 0L
        repeat(PHONE_GZIP_FOOTER_BYTES) { index ->
            size = size or ((randomAccessFile.readUnsignedByte().toLong() and 0xffL) shl (index * 8))
        }
        return size
    }
}

private class PhoneDownsampledDemFile(
    private val source: DemFile,
    sourceAxisLength: Int,
    private val stride: Int,
) : DemFile {
    private val sourceRowLength = sourceAxisLength + 1
    private val outputRowLength = sourceAxisLength / stride + 1

    override fun getName(): String = source.name

    override fun getSize(): Long = outputRowLength.toLong() * outputRowLength * 2L

    override fun openInputStream(bufferSize: Int): InputStream =
        PhoneDownsamplingInputStream(
            source.openInputStream(bufferSize),
            sourceRowLength,
            outputRowLength,
            stride,
        )

    override fun asStream(): InputStream = openInputStream(DemFile.BufferSizeDefault)

    override fun asRawStream(): InputStream = openInputStream(DemFile.BufferSizeRaw)
}

private class PhoneDownsamplingInputStream(
    private val source: InputStream,
    private val sourceRowLength: Int,
    private val outputRowLength: Int,
    private val stride: Int,
) : InputStream() {
    private val sourceRow = ByteArray(sourceRowLength * 2)
    private val outputRow = ByteArray(outputRowLength * 2)
    private var outputOffset = outputRow.size
    private var row = 0

    override fun read(): Int {
        if (!ensureRow()) return -1
        return outputRow[outputOffset++].toInt() and 0xff
    }

    override fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        require(offset >= 0 && length >= 0 && offset <= buffer.size - length)
        if (length == 0) return 0
        var written = 0
        while (written < length && ensureRow()) {
            val count = min(length - written, outputRow.size - outputOffset)
            outputRow.copyInto(buffer, offset + written, outputOffset, outputOffset + count)
            outputOffset += count
            written += count
        }
        return written.takeIf { it > 0 } ?: -1
    }

    override fun close() = source.close()

    @Suppress("ReturnCount") // Stream exhaustion and row reuse are explicit fast paths.
    private fun ensureRow(): Boolean {
        if (outputOffset < outputRow.size) return true
        if (row >= outputRowLength) return false
        // Rows are skipped between output rows only, so the first and last source rows are both kept.
        if (row > 0) repeat(stride - 1) { readFully(sourceRow) }
        readFully(sourceRow)
        var sourceOffset = 0
        var outputOffset = 0
        repeat(outputRowLength) {
            outputRow[outputOffset++] = sourceRow[sourceOffset]
            outputRow[outputOffset++] = sourceRow[sourceOffset + 1]
            sourceOffset += stride * 2
        }
        row += 1
        this.outputOffset = 0
        return true
    }

    private fun readFully(buffer: ByteArray) {
        var offset = 0
        while (offset < buffer.size) {
            val count = source.read(buffer, offset, buffer.size - offset)
            if (count <= 0) error("Incomplete HGT input")
            offset += count
        }
    }
}
