package com.music.bitchord

import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CrashReportEntry(
    val id: String,
    val timestampMs: Long,
    val threadName: String,
    val summary: String,
    val body: String,
    val fileName: String,
)

/**
 * Local-only uncaught crash reporter. Persists the most recent crash reports
 * under `filesDir/crash_reports` in UTF-8 without sending anything over the
 * network, so crashes (especially on launch or in the background) can be read,
 * copied, or shared from Settings -> Miscellaneous -> Crash reports.
 */
object CrashReporter {
    private const val DIR_NAME = "crash_reports"
    internal const val MAX_REPORTS = 10
    private const val MAX_BODY_CHARS = 32_768
    private const val FILE_PREFIX = "crash_"
    private const val FILE_SUFFIX = ".txt"

    private const val HEADER_TIME = "TimestampMs: "
    private const val HEADER_THREAD = "Thread: "
    private const val HEADER_SUMMARY = "Summary: "

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _reports = MutableStateFlow<List<CrashReportEntry>>(emptyList())
    val reports: StateFlow<List<CrashReportEntry>> = _reports.asStateFlow()

    @Volatile
    private var installed = false

    @Volatile
    private var previousHandler: Thread.UncaughtExceptionHandler? = null

    fun install(context: Context) {
        if (installed) return
        val appContext = context.applicationContext
        synchronized(this) {
            if (installed) return
            previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    recordCrash(appContext, thread, throwable)
                }
                previousHandler?.uncaughtException(thread, throwable)
            }
            installed = true
        }
        ioScope.launch {
            _reports.value = runCatching { readReportsFromDir(reportDir(appContext)) }.getOrDefault(emptyList())
        }
    }

    fun refresh(context: Context) {
        val appContext = context.applicationContext
        ioScope.launch {
            _reports.value = runCatching { readReportsFromDir(reportDir(appContext)) }.getOrDefault(emptyList())
        }
    }

    fun clearAll(context: Context) {
        val appContext = context.applicationContext
        runCatching { clearReportsInDir(reportDir(appContext)) }
        _reports.value = emptyList()
    }

    fun delete(context: Context, fileName: String) {
        val appContext = context.applicationContext
        val dir = reportDir(appContext)
        if (deleteReportInDir(dir, fileName)) {
            _reports.value = _reports.value.filterNot { it.fileName == fileName }
        }
    }

    private fun reportDir(context: Context): File = File(context.filesDir, DIR_NAME)

    private fun recordCrash(context: Context, thread: Thread, throwable: Throwable) {
        val dir = reportDir(context)
        val now = System.currentTimeMillis()
        val stack = Log.getStackTraceString(throwable).ifBlank {
            throwable.stackTraceToString()
        }
        val appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
        val deviceInfo = "${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})"
        val summary = buildSummary(throwable)
        writeReportToDir(
            dir = dir,
            timestampMs = now,
            threadName = thread.name,
            appVersion = appVersion,
            deviceInfo = deviceInfo,
            summary = summary,
            stackTrace = stack,
            maxReports = MAX_REPORTS,
        )
    }

    internal fun buildSummary(throwable: Throwable): String {
        val type = throwable::class.java.simpleName.ifBlank { throwable::class.java.name }
        val message = throwable.message?.lineSequence()?.firstOrNull()?.trim().orEmpty()
        return if (message.isNotEmpty()) "$type: $message" else type
    }

    internal fun writeReportToDir(
        dir: File,
        timestampMs: Long,
        threadName: String,
        appVersion: String,
        deviceInfo: String,
        summary: String,
        stackTrace: String,
        maxReports: Int = MAX_REPORTS,
    ): CrashReportEntry? = runCatching {
        if (!dir.exists()) dir.mkdirs()
        val safeTimestamp = timestampMs.coerceAtLeast(1L)
        var file = File(dir, "$FILE_PREFIX${safeTimestamp}$FILE_SUFFIX")
        var suffix = 1
        while (file.exists() && suffix < 100) {
            file = File(dir, "$FILE_PREFIX${safeTimestamp}_$suffix$FILE_SUFFIX")
            suffix++
        }
        val formattedDate = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date(safeTimestamp))
        val cleanSummary = summary.replace('\n', ' ').trim().ifEmpty { "Uncaught exception" }
        val cleanThread = threadName.replace('\n', ' ').trim().ifEmpty { "unknown" }
        val trimmedStack = if (stackTrace.length > MAX_BODY_CHARS) {
            stackTrace.take(MAX_BODY_CHARS) + "\n… (truncated)"
        } else {
            stackTrace
        }
        val body = buildString {
            appendLine("# BMCHUSIC Crash Report")
            append(HEADER_TIME).appendLine(safeTimestamp)
            appendLine("Date: $formattedDate")
            appendLine("App: $appVersion")
            appendLine("Device: $deviceInfo")
            append(HEADER_THREAD).appendLine(cleanThread)
            append(HEADER_SUMMARY).appendLine(cleanSummary)
            appendLine()
            appendLine(trimmedStack)
        }
        file.writeText(body, Charsets.UTF_8)
        pruneReportsInDir(dir, maxReports.coerceAtLeast(1))
        CrashReportEntry(
            id = file.nameWithoutExtension,
            timestampMs = safeTimestamp,
            threadName = cleanThread,
            summary = cleanSummary,
            body = body,
            fileName = file.name,
        )
    }.getOrNull()

    internal fun readReportsFromDir(dir: File): List<CrashReportEntry> {
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        val files = dir.listFiles { file ->
            file.isFile && file.name.startsWith(FILE_PREFIX) && file.name.endsWith(FILE_SUFFIX)
        }.orEmpty()
        return files.mapNotNull { file ->
            runCatching {
                val body = file.readText(Charsets.UTF_8)
                parseReport(file, body)
            }.getOrNull()
        }.sortedByDescending { it.timestampMs }
    }

    internal fun clearReportsInDir(dir: File): Int {
        if (!dir.exists() || !dir.isDirectory) return 0
        var removed = 0
        dir.listFiles { file ->
            file.isFile && file.name.startsWith(FILE_PREFIX) && file.name.endsWith(FILE_SUFFIX)
        }?.forEach { file ->
            if (runCatching { file.delete() }.getOrDefault(false)) removed++
        }
        return removed
    }

    internal fun deleteReportInDir(dir: File, fileName: String): Boolean {
        if (fileName.isBlank()) return false
        val canonicalDir = runCatching { dir.canonicalFile }.getOrNull() ?: return false
        val target = runCatching { File(canonicalDir, fileName).canonicalFile }.getOrNull() ?: return false
        if (target.parentFile != canonicalDir) return false
        return runCatching { target.delete() }.getOrDefault(false)
    }

    private fun pruneReportsInDir(dir: File, maxReports: Int) {
        val files = dir.listFiles { file ->
            file.isFile && file.name.startsWith(FILE_PREFIX) && file.name.endsWith(FILE_SUFFIX)
        }.orEmpty()
        if (files.size <= maxReports) return
        files
            .sortedByDescending { parseTimestampFromFilename(it.name) ?: it.lastModified() }
            .drop(maxReports)
            .forEach { file -> runCatching { file.delete() } }
    }

    private fun parseTimestampFromFilename(name: String): Long? {
        val core = name.removePrefix(FILE_PREFIX).removeSuffix(FILE_SUFFIX)
        return core.substringBefore('_').toLongOrNull()
    }

    private fun parseReport(file: File, body: String): CrashReportEntry {
        var timestampMs = parseTimestampFromFilename(file.name) ?: file.lastModified()
        var threadName = "unknown"
        var summary = "Unexpected termination"
        body.lineSequence().take(12).forEach { line ->
            when {
                line.startsWith(HEADER_TIME) ->
                    line.removePrefix(HEADER_TIME).trim().toLongOrNull()?.let { timestampMs = it }
                line.startsWith(HEADER_THREAD) ->
                    threadName = line.removePrefix(HEADER_THREAD).trim().ifEmpty { "unknown" }
                line.startsWith(HEADER_SUMMARY) ->
                    summary = line.removePrefix(HEADER_SUMMARY).trim().ifEmpty { summary }
            }
        }
        return CrashReportEntry(
            id = file.nameWithoutExtension,
            timestampMs = timestampMs,
            threadName = threadName,
            summary = summary,
            body = body,
            fileName = file.name,
        )
    }
}
