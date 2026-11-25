package com.shilapi.xcertplay.backup

import android.content.Context
import android.content.pm.PackageManager
import java.util.concurrent.TimeUnit

/**
 * The system log as `adb logcat` shows it. Without READ_LOGS Android returns only this app's own lines, which
 * still cover earlier DiPlay processes (a crash and the restart after it). With READ_LOGS, granted over root or
 * ADB, the whole device log is included.
 */
object DeviceLogcat {
    const val READ_LOGS = "android.permission.READ_LOGS"
    private const val MAX_LINES = 40_000
    private const val TIMEOUT_SECONDS = 20L

    fun fullAccess(context: Context): Boolean =
        context.checkSelfPermission(READ_LOGS) == PackageManager.PERMISSION_GRANTED

    /** "full" or "app", for the phone page. */
    fun scope(context: Context): String = if (fullAccess(context)) "full" else "app"

    fun dump(context: Context): ByteArray {
        val header = if (fullAccess(context)) {
            "# DiPlay logcat: full device log (READ_LOGS granted)\n"
        } else {
            "# DiPlay logcat: DiPlay's own lines only (READ_LOGS not granted; use Allow full device log in Diagnostics)\n"
        }
        val process = ProcessBuilder(
            "logcat", "-d", "-v", "threadtime", "-b", "main,system,crash", "-t", MAX_LINES.toString(),
        ).redirectErrorStream(true).start()
        val output = process.inputStream.use { it.readBytes() }
        if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) process.destroy()
        return header.toByteArray(Charsets.UTF_8) + output
    }
}
