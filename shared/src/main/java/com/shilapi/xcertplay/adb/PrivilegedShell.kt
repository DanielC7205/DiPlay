package com.shilapi.xcertplay.adb

import android.content.Context

/** Runs a shell command as root (`su`, e.g. Magisk), falling back to DiPlay's local ADB connection. */
object PrivilegedShell {
    /** Blocks; call off the main thread. True when either route ran [command] successfully. */
    fun run(context: Context, command: String): Boolean {
        if (runSu(command)) return true
        return runCatching {
            LocalAdb(AdbKeys.load(context)).use { adb ->
                if (adb.connect(mayAsk = false) != LocalAdb.Access.READY) return@runCatching false
                adb.shell(command) != null
            }
        }.getOrDefault(false)
    }

    private fun runSu(command: String): Boolean =
        runCatching {
            val process = Runtime.getRuntime().exec(arrayOf("su", "-c", command))
            process.waitFor()
            process.exitValue() == 0
        }.getOrDefault(false)
}
