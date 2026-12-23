package com.glancemap.glancemapcompanionapp.diagnostics

import android.content.Context
import com.glancemap.glancemapcompanionapp.BuildConfig
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val MAX_FRAMES = 60
private const val MAX_CAUSES = 4

/**
 * Keeps the last crash on the phone, also when no capture was running, and adds it to the next exported report.
 * Nothing is sent by itself. Like a capture line it holds no exception message, which can carry a path or a name.
 */
internal object PhoneCrashStore {
    private const val FILE_NAME = "phone-last-crash.txt"
    private var installed = false

    /** Called first thing when the process starts, so a crash during start-up is kept too. */
    fun install(context: Context) {
        if (installed) return
        installed = true
        val directory = directory(context)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            save(directory, phoneCrashReport(error, thread.name, Instant.now()))
            if (previous != null) previous.uncaughtException(thread, error) else throw error
        }
    }

    /** The report section of the last crash, or none if the app never crashed since it was installed. */
    fun reportSections(context: Context): List<String> = listOfNotNull(read(directory(context)))

    /** Never throws: the crash itself still has to reach the system. */
    fun save(
        directory: File,
        report: String,
    ) {
        runCatching {
            directory.mkdirs()
            File(directory, FILE_NAME).writeText(report)
        }
    }

    fun read(directory: File): String? {
        val report = runCatching { File(directory, FILE_NAME).readText() }.getOrNull()
        return report?.ifBlank { null }
    }

    private fun directory(context: Context) = File(context.filesDir, "diagnostics")
}

/** The build is part of it: a release stack is only readable with the `mapping.txt` of that same build. */
internal fun phoneCrashReport(
    error: Throwable,
    threadName: String,
    at: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
): String =
    buildString {
        appendLine("Last Crash")
        appendLine("CrashedAt: ${DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z").withZone(zone).format(at)}")
        appendLine("CrashedVersion: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("CrashedBuild: ${BuildConfig.BUILD_TYPE} ${BuildConfig.GIT_SHA} dirty=${BuildConfig.GIT_DIRTY}")
        appendLine("Thread: $threadName")
        generateSequence(error) { it.cause }.take(MAX_CAUSES + 1).forEachIndexed { index, item ->
            val label = if (index == 0) "Exception" else "Caused by"
            appendLine("$label: ${item.javaClass.name} errno=${captureErrno(item) ?: "na"}")
            item.stackTrace.take(MAX_FRAMES).forEach { appendLine("    at $it") }
        }
    }.trimEnd()
