package com.glancemap.glancemapcompanionapp.diagnostics

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.VisibleForTesting
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import com.glancemap.glancemapcompanionapp.BuildConfig
import com.glancemap.glancemapcompanionapp.livetracking.liveTrackingRecoverySummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.ArrayDeque
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

data class PhoneDebugCaptureState(
    val active: Boolean = false,
    val sessionId: Long = 0L,
    val startedAtMs: Long? = null,
    val endedAtMs: Long? = null,
    val bufferedLines: Int = 0,
    val droppedLines: Int = 0,
    val totalLoggedLines: Long = 0L,
    val interrupted: Boolean = false,
    val hasPreviousCapture: Boolean = false,
)

enum class PhoneDebugCaptureSlot { CURRENT, PREVIOUS }

private data class PersistedPhoneDebugCapture(
    val state: PhoneDebugCaptureState,
    val lines: List<String>,
    val sections: Map<String, String>,
)

/**
 * Explicit user diagnostics survive a process termination without collecting background telemetry. A capture
 * whose process ended while it was active resumes when the app reopens within [RESUME_WINDOW_MS] of its last
 * write, so Android reclaiming a backgrounded app does not silently end it; an older one is kept as interrupted.
 */
@Suppress("TooManyFunctions") // Lifecycle, journal, and export ownership deliberately stay together.
object PhoneDebugCapture {
    private const val MAX_LINES = 4000
    private const val STORAGE_VERSION = 1
    private const val CURRENT_FILE = "phone-debug-capture-current.bin"
    private const val PREVIOUS_FILE = "phone-debug-capture-previous.bin"
    private const val RESUME_WINDOW_MS = 60L * 60 * 1000

    /** What a process end can lose; an uncaught exception writes at once. */
    private const val WRITE_DELAY_MS = 1_000L
    private const val RESUMED_EVENT = "event=resumed_after_process_end"

    private val enabled = AtomicBoolean(false)
    private val lock = Any()
    private val persistenceLock = Any()
    private val lines = ArrayDeque<String>()
    private val sections = linkedMapOf<String, String>()
    private val beforeStopListeners = linkedSetOf<() -> Unit>()

    /** True while [stop] runs its listeners, so one can tell the final checkpoint from a periodic one. */
    @Volatile
    var isStopping: Boolean = false
        private set
    private val stateFlow = MutableStateFlow(PhoneDebugCaptureState())
    private val persistenceScheduled = AtomicBoolean(false)
    private val persistenceWriter =
        Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "phone-debug-capture").apply { isDaemon = true }
        }
    private val tsFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS").withZone(ZoneId.systemDefault())

    private var directory: File? = null
    private var previous: PersistedPhoneDebugCapture? = null
    private var crashHandlerInstalled = false

    @Volatile private var persistenceRevision = 0L

    val state = stateFlow.asStateFlow()

    /** Must be called from the companion entry activity before user UI is shown. */
    fun initialize(context: Context) {
        synchronized(lock) {
            if (directory != null) return
            directory = File(context.applicationContext.filesDir, "diagnostics").also(File::mkdirs)
            restoreCurrentCapture()
            previous = readCapture(PREVIOUS_FILE)
            stateFlow.value = stateFlow.value.copy(hasPreviousCapture = previous != null)
            installCrashCaptureHook()
        }
    }

    fun start() {
        flushPersistedWrites()
        synchronized(lock) {
            persistenceRevision += 1L
            val current = snapshotLocked()
            if (current.state.sessionId > 0L) {
                previous = current
                writeCapture(PREVIOUS_FILE, current)
            }
            lines.clear()
            sections.clear()
            enabled.set(true)
            stateFlow.value =
                PhoneDebugCaptureState(
                    active = true,
                    sessionId = maxOf(current.state.sessionId, previous?.state?.sessionId ?: 0L) + 1L,
                    startedAtMs = System.currentTimeMillis(),
                    hasPreviousCapture = previous != null,
                )
            writeCapture(CURRENT_FILE, snapshotLocked())
        }
    }

    fun stop(): PhoneDebugCaptureState {
        isStopping = true
        try {
            checkpoint()
        } finally {
            isStopping = false
        }
        flushPersistedWrites()
        return synchronized(lock) {
            enabled.set(false)
            persistenceRevision += 1L
            stateFlow.value = stateFlow.value.copy(active = false, endedAtMs = System.currentTimeMillis())
            writeCapture(CURRENT_FILE, snapshotLocked())
            stateFlow.value
        }
    }

    /** Flush partial aggregates on their owning thread while capture remains active. */
    fun checkpoint() {
        val listeners = synchronized(lock) { if (enabled.get()) beforeStopListeners.toList() else emptyList() }
        listeners.forEach { listener ->
            runCatching(listener).onFailure { log("PhoneDebugCapture", "event=final_summary_failed") }
        }
    }

    /** Used by stop and periodic checkpoints; invoke on the owning thread and remove on disposal. */
    fun addBeforeStopListener(listener: () -> Unit): () -> Unit {
        synchronized(lock) { beforeStopListeners.add(listener) }
        return { synchronized(lock) { beforeStopListeners.remove(listener) } }
    }

    fun isActive(): Boolean = enabled.get()

    fun activeSessionId(): Long? =
        synchronized(lock) {
            stateFlow.value.sessionId.takeIf { enabled.get() && stateFlow.value.active && it > 0L }
        }

    fun sessionId(slot: PhoneDebugCaptureSlot = PhoneDebugCaptureSlot.CURRENT): Long? =
        synchronized(lock) {
            captureFor(slot)?.state?.sessionId?.takeIf { it > 0L }
        }

    @Suppress("MaxLineLength") // Keeps the trivial slot lookup as one expression.
    fun snapshot(slot: PhoneDebugCaptureSlot = PhoneDebugCaptureSlot.CURRENT): List<String> = synchronized(lock) { captureFor(slot)?.lines.orEmpty() }

    @Suppress("MaxLineLength") // Keeps the trivial slot lookup as one expression.
    fun hasCapture(slot: PhoneDebugCaptureSlot): Boolean = synchronized(lock) { captureFor(slot)?.state?.sessionId?.let { it > 0L } == true }

    fun updateSection(
        key: String,
        reportText: String,
        expectedSessionId: Long? = null,
    ) {
        if (!enabled.get() || reportText.isBlank()) return
        synchronized(lock) {
            val current = stateFlow.value
            if (!current.active || expectedSessionId != null && current.sessionId != expectedSessionId) return
            sections[key] = reportText.trimEnd()
            persistCurrentLocked()
        }
    }

    fun log(
        tag: String,
        message: String,
        expectedSessionId: Long? = null,
    ): Boolean {
        if (!enabled.get()) return false
        return synchronized(lock) {
            val current = stateFlow.value
            if (!current.active || expectedSessionId != null && current.sessionId != expectedSessionId) {
                false
            } else {
                lines.addLast("${tsFormatter.format(Instant.now())} [$tag] $message")
                var dropped = current.droppedLines
                while (lines.size > MAX_LINES) {
                    lines.removeFirst()
                    dropped += 1
                }
                stateFlow.value =
                    current.copy(
                        bufferedLines = lines.size,
                        droppedLines = dropped,
                        totalLoggedLines = current.totalLoggedLines + 1L,
                    )
                persistCurrentLocked()
                true
            }
        }
    }

    @Suppress("LongMethod") // Keeps the existing branch order unchanged.
    fun buildReport(
        context: Context,
        additionalSections: List<String> = emptyList(),
        slot: PhoneDebugCaptureSlot = PhoneDebugCaptureSlot.CURRENT,
    ): String {
        val capture =
            synchronized(lock) { captureFor(slot) }
                ?: PersistedPhoneDebugCapture(PhoneDebugCaptureState(), emptyList(), emptyMap())
        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val reportSections = phoneDebugReportSections(capture.sections, additionalSections)
        val fineLocationGranted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        val coarseLocationGranted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        val generatedAt = Instant.now()
        val timestampFormatter =
            DateTimeFormatter
                .ofPattern("yyyy-MM-dd HH:mm:ss z")
                .withZone(ZoneId.systemDefault())

        return buildString {
            appendLine("GlanceMap Companion Diagnostics")
            appendLine("Generated: ${timestampFormatter.format(generatedAt)}")
            appendLine()
            appendLine("App")
            appendLine("Package: ${context.packageName}")
            appendLine("VersionName: ${packageInfo.versionName}")
            appendLine("VersionCode: ${PackageInfoCompat.getLongVersionCode(packageInfo)}")
            appendLine("BuildType: ${BuildConfig.BUILD_TYPE}")
            appendLine("GitSha: ${BuildConfig.GIT_SHA}")
            appendLine("GitBranch: ${BuildConfig.GIT_BRANCH}")
            appendLine("GitDirty: ${BuildConfig.GIT_DIRTY}")
            appendLine()
            appendLine("Device")
            appendLine("Manufacturer: ${Build.MANUFACTURER}")
            appendLine("Model: ${Build.MODEL}")
            appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine()
            appendLine("Location Permissions At Export")
            appendLine("FineLocationGranted: $fineLocationGranted")
            appendLine("CoarseLocationGranted: $coarseLocationGranted")
            appendLine()
            appendLine("Capture")
            appendLine("Slot: $slot")
            appendLine("SessionId: ${capture.state.sessionId}")
            appendLine("ActiveAtExport: ${capture.state.active}")
            appendLine("Interrupted: ${capture.state.interrupted}")
            if (capture.state.interrupted) appendLine(phoneDebugTermination(capture.lines.any { RESUMED_EVENT in it }))
            appendLine("StartedAt: ${formatTime(capture.state.startedAtMs)}")
            appendLine("EndedAt: ${formatTime(capture.state.endedAtMs)}")
            appendLine("BufferedLines: ${capture.state.bufferedLines}")
            appendLine("DroppedLines: ${capture.state.droppedLines}")
            appendLine("TotalLoggedLines: ${capture.state.totalLoggedLines}")
            reportSections.forEach { section ->
                appendLine()
                appendLine(section.trimEnd())
            }
            appendLine()
            appendLine("Persisted Live Tracking Recovery")
            liveTrackingRecoverySummary(context).forEach { appendLine(it) }
            appendLine()
            appendLine("Logs")
            if (capture.lines.isEmpty()) {
                appendLine("No logs captured. Start recording and reproduce the issue.")
            } else {
                capture.lines.forEach(::appendLine)
            }
        }
    }

    private fun restoreCurrentCapture(nowMs: Long = System.currentTimeMillis()) {
        val restored = readCapture(CURRENT_FILE) ?: return
        val lastWriteMs = directory?.let { File(it, CURRENT_FILE).lastModified() } ?: 0L
        val gapMs = nowMs - lastWriteMs
        val resume = restored.state.active && gapMs in 0L..RESUME_WINDOW_MS
        val recovered =
            when {
                resume -> restored.copy(state = restored.state.copy(interrupted = true))
                restored.state.active ->
                    restored
                        .copy(state = restored.state.copy(active = false, interrupted = true, endedAtMs = null))
                        .also { writeCapture(CURRENT_FILE, it) }
                else -> restored
            }
        lines.clear()
        lines.addAll(recovered.lines.takeLast(MAX_LINES))
        sections.clear()
        sections.putAll(recovered.sections)
        enabled.set(resume)
        stateFlow.value = recovered.state.copy(bufferedLines = lines.size)
        if (resume) log("PhoneDebugCapture", "$RESUMED_EVENT gap_ms=$gapMs")
    }

    private fun captureFor(slot: PhoneDebugCaptureSlot): PersistedPhoneDebugCapture? =
        when (slot) {
            PhoneDebugCaptureSlot.CURRENT -> snapshotLocked().takeIf { it.state.sessionId > 0L }
            PhoneDebugCaptureSlot.PREVIOUS -> previous
        }

    private fun snapshotLocked() = PersistedPhoneDebugCapture(stateFlow.value, lines.toList(), sections.toMap())

    private fun persistCurrentLocked() {
        if (directory == null) return
        persistenceRevision += 1L
        if (!persistenceScheduled.compareAndSet(false, true)) return
        persistenceWriter.schedule(::writeScheduledCapture, WRITE_DELAY_MS, TimeUnit.MILLISECONDS)
    }

    /** On the writer thread. Every write rewrites the whole file, so lines logged close together share one. */
    private fun writeScheduledCapture() {
        if (!persistenceScheduled.compareAndSet(true, false)) return
        val storageDirectory = directory ?: return
        val (capture, revision) = synchronized(lock) { snapshotLocked() to persistenceRevision }
        writeCapture(storageDirectory, CURRENT_FILE, capture, expectedRevision = revision)
    }

    private fun readCapture(fileName: String): PersistedPhoneDebugCapture? {
        return directory?.let { storageDirectory ->
            runCatching {
                DataInputStream(FileInputStream(File(storageDirectory, fileName))).use { input ->
                    if (input.readInt() != STORAGE_VERSION) return@use null
                    val state =
                        PhoneDebugCaptureState(
                            active = input.readBoolean(),
                            sessionId = input.readLong(),
                            startedAtMs = input.readLong().takeIf { it >= 0L },
                            endedAtMs = input.readLong().takeIf { it >= 0L },
                            bufferedLines = input.readInt(),
                            droppedLines = input.readInt(),
                            totalLoggedLines = input.readLong(),
                            interrupted = input.readBoolean(),
                        )
                    val persistedLines = List(input.readInt()) { input.readUTF() }
                    val persistedSections =
                        buildMap { repeat(input.readInt()) { put(input.readUTF(), input.readUTF()) } }
                    PersistedPhoneDebugCapture(state, persistedLines, persistedSections)
                }
            }.getOrNull()
        }
    }

    private fun writeCapture(
        fileName: String,
        capture: PersistedPhoneDebugCapture,
    ) {
        directory?.let { writeCapture(it, fileName, capture) }
    }

    private fun writeCapture(
        storageDirectory: File,
        fileName: String,
        capture: PersistedPhoneDebugCapture,
        expectedRevision: Long? = null,
    ) {
        // A crash checkpoint must not race with, or be overwritten by, an older queued snapshot.
        synchronized(persistenceLock) {
            if (expectedRevision != null && expectedRevision != persistenceRevision) return
            writeCaptureAtomically(storageDirectory, fileName, capture)
        }
    }

    private fun writeCaptureAtomically(
        storageDirectory: File,
        fileName: String,
        capture: PersistedPhoneDebugCapture,
    ) {
        storageDirectory.mkdirs()
        val target = File(storageDirectory, fileName)
        val temporary = File(storageDirectory, "$fileName.tmp")
        runCatching {
            FileOutputStream(temporary).use { stream ->
                val output = DataOutputStream(stream)
                output.writeInt(STORAGE_VERSION)
                output.writeBoolean(capture.state.active)
                output.writeLong(capture.state.sessionId)
                output.writeLong(capture.state.startedAtMs ?: -1L)
                output.writeLong(capture.state.endedAtMs ?: -1L)
                output.writeInt(capture.state.bufferedLines)
                output.writeInt(capture.state.droppedLines)
                output.writeLong(capture.state.totalLoggedLines)
                output.writeBoolean(capture.state.interrupted)
                output.writeInt(capture.lines.size)
                capture.lines.forEach(output::writeUTF)
                output.writeInt(capture.sections.size)
                capture.sections.forEach { (key, value) ->
                    output.writeUTF(key)
                    output.writeUTF(value)
                }
                output.flush()
                stream.fd.sync()
            }
            Files.move(
                temporary.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
        temporary.delete()
    }

    private fun installCrashCaptureHook() {
        if (crashHandlerInstalled) return
        crashHandlerInstalled = true
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            if (enabled.get()) {
                log(
                    "UncaughtException",
                    "class=${error.javaClass.name} errno=${captureErrno(error) ?: "na"} " +
                        "thread=${thread.name} stack=${error.stackTrace.take(24).joinToString(" | ")}",
                )
                persistCrashSnapshot()
            }
            if (previousHandler != null) previousHandler.uncaughtException(thread, error) else throw error
        }
    }

    @VisibleForTesting
    internal fun persistCrashSnapshot() {
        synchronized(lock) { writeCapture(CURRENT_FILE, snapshotLocked()) }
    }

    @VisibleForTesting
    internal fun useTestStorage(storageDirectory: File) {
        flushForTest()
        synchronized(lock) {
            directory = storageDirectory.also(File::mkdirs)
            lines.clear()
            sections.clear()
            previous = null
            enabled.set(false)
            stateFlow.value = PhoneDebugCaptureState()
        }
    }

    /** Defaults to a reload long after the last write, as when the app reopens after the resume window. */
    @VisibleForTesting
    internal fun reloadFromStorageForTest(nowMs: Long = System.currentTimeMillis() + 2 * RESUME_WINDOW_MS) {
        flushForTest()
        synchronized(lock) {
            lines.clear()
            sections.clear()
            previous = null
            enabled.set(false)
            stateFlow.value = PhoneDebugCaptureState()
            restoreCurrentCapture(nowMs)
            previous = readCapture(PREVIOUS_FILE)
            stateFlow.value = stateFlow.value.copy(hasPreviousCapture = previous != null)
        }
    }

    @VisibleForTesting
    internal fun sectionForTest(
        slot: PhoneDebugCaptureSlot,
        key: String,
    ): String? = synchronized(lock) { captureFor(slot)?.sections?.get(key) }

    @VisibleForTesting
    internal fun flushForTest() {
        flushPersistedWrites()
    }

    private fun flushPersistedWrites() {
        persistenceWriter.submit(::writeScheduledCapture).get()
    }

    @Suppress("MaxLineLength") // One direct timestamp conversion is clearer than another formatting helper.
    private fun formatTime(epochMs: Long?): String = epochMs?.let { tsFormatter.format(Instant.ofEpochMilli(it)) } ?: "na"
}

internal fun phoneDebugTermination(resumed: Boolean): String =
    if (resumed) {
        "Termination: process ended during capture; logging resumed when the app reopened"
    } else {
        "Termination: process ended before capture stopped"
    }

internal fun phoneDebugReportSections(
    capturedSections: Map<String, String>,
    additionalSections: List<String>,
): List<String> {
    val captured = capturedSections.filterKeys { key -> key != "offline_map_runtime" }.values.toList()
    val capturedHeaders = captured.mapNotNull { it.lineSequence().firstOrNull()?.takeIf(String::isNotBlank) }.toSet()
    return captured +
        additionalSections.filter { section ->
            val header = section.lineSequence().firstOrNull()?.takeIf(String::isNotBlank)
            section.isNotBlank() && section !in captured && header !in capturedHeaders
        }
}
