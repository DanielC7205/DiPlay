package com.shilapi.xcertplay.backup

import java.util.concurrent.TimeUnit

/**
 * The system log as `adb logcat` shows it. Without READ_LOGS Android returns only this app's own lines, which
 * still cover earlier DiPlay processes (a crash and the restart after it). With READ_LOGS, granted over ADB,
 * the whole device log is included.
 */
object DeviceLogcat {
    private const val MAX_LINES = 40_000
    private const val TIMEOUT_SECONDS = 20L

    fun dump(): ByteArray {
        val process = ProcessBuilder(
            "logcat", "-d", "-v", "threadtime", "-b", "main,system,crash", "-t", MAX_LINES.toString(),
        ).redirectErrorStream(true).start()
        val output = process.inputStream.use { it.readBytes() }
        if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) process.destroy()
        return output
    }
}
