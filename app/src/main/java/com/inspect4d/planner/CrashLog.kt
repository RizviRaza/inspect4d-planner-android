package com.inspect4d.planner

import android.content.Context
import android.os.Build
import android.os.Looper
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.util.Date

/**
 * Finds out whether the app crashed last time and builds a report with the cause:
 * Java crashes are caught directly; native crashes (common in SDKs) are found in the app's own log.
 */
object CrashLog {
    private const val FILE = "last_crash.txt"
    private const val PREFS = "inspect4d_crash"
    private const val LAST_LAUNCH = "last_launch_ms"

    /** Set by the visible activity: shows a report right away when the DJI SDK fails without closing the app. */
    @Volatile var onSdkFailure: ((String) -> Unit)? = null

    fun install(ctx: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // An error on one of the DJI SDK's background threads shouldn't close the planner:
            // turn drone features off, show the report, and keep the app running.
            if (thread.name.startsWith("DJI") && thread !== Looper.getMainLooper().thread) {
                try {
                    val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
                    val report = header() + "Where: DJI SDK thread \"${thread.name}\"\n\n" + trace
                    DroneLink.sdkFailed(error)
                    val show = onSdkFailure
                    if (show != null) show(report) else File(ctx.filesDir, FILE).writeText(report)
                } catch (_: Throwable) {
                }
                return@setDefaultUncaughtExceptionHandler
            }
            save(ctx, "thread \"${thread.name}\"", error)
            previous?.uncaughtException(thread, error)
        }
    }

    fun save(ctx: Context, where: String, error: Throwable) {
        try {
            val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
            File(ctx.filesDir, FILE).writeText("Where: $where\n\n$trace")
        } catch (_: Throwable) {
        }
    }

    fun header(): String =
        "Inspect4D Planner ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\nTime: ${Date()}\n" +
            "Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}), Android ${Build.VERSION.RELEASE} / API ${Build.VERSION.SDK_INT}\n"

    /** Call once per launch, off the main thread. Returns a report if the previous run crashed. */
    fun checkPreviousRun(ctx: Context): String? {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val since = prefs.getLong(LAST_LAUNCH, 0L)
        val now = System.currentTimeMillis()
        prefs.edit().putLong(LAST_LAUNCH, now).apply()

        val javaCrash = File(ctx.filesDir, FILE).let { f ->
            if (!f.isFile) null else try { f.readText() } catch (_: Throwable) { null } finally { f.delete() }
        }
        val log = readOwnLog()
        var crashAt = -1
        log.forEachIndexed { i, line ->
            val t = epochMs(line) ?: return@forEachIndexed
            if (t in (since + 1) until now && (line.contains("Fatal signal") || line.contains("FATAL EXCEPTION"))) crashAt = i
        }
        if (javaCrash == null && crashAt < 0) return null

        val sb = StringBuilder()
        if (javaCrash?.startsWith("Inspect4D Planner") != true) sb.append(header())
        if (javaCrash != null) sb.append("\n").append(javaCrash).append("\n")
        if (crashAt >= 0) {
            sb.append("\n--- App log around the crash ---\n")
            log.subList(maxOf(0, crashAt - 250), minOf(log.size, crashAt + 80)).forEach { sb.append(it).append('\n') }
        } else if (log.isNotEmpty()) {
            sb.append("\n--- Recent app log ---\n")
            log.takeLast(150).forEach { sb.append(it).append('\n') }
        }
        return sb.toString()
    }

    /** The app may read its own log entries, including ones from its previous run. */
    private fun readOwnLog(): List<String> = try {
        val p = ProcessBuilder("logcat", "-d", "-v", "epoch", "-t", "4000").redirectErrorStream(true).start()
        val lines = p.inputStream.bufferedReader().readLines()
        p.waitFor()
        lines
    } catch (_: Throwable) {
        emptyList()
    }

    private fun epochMs(line: String): Long? {
        val first = line.trim().substringBefore(' ')
        val secs = first.toDoubleOrNull() ?: return null
        return (secs * 1000).toLong()
    }
}
