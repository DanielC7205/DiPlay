package com.shilapi.xcertplay.fyt

import android.content.Context
import android.util.Log
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

/**
 * Starts [FytRootBluetoothBridge] through Magisk `su` when nothing is listening on the loopback port yet.
 * The bridge runs as the system user, which is the account stock CarLink uses for this Bluetooth socket.
 */
object FytRootBluetoothBridgeLauncher {
    private const val TAG = "DiPlay-FYT-BtBridge"
    private const val LOG_FILE = "/data/local/tmp/diplay-bt-bridge.log"
    private const val STAMP_FILE = "/data/local/tmp/diplay-bt-bridge.apk"

    @Volatile var status: String = "not-started"
        private set

    fun ensure(context: Context, port: Int) {
        val apk = context.applicationInfo.sourceDir
        if (apk.isNullOrBlank() || '\'' in apk) {
            status = "could not locate the DiPlay APK"
            return
        }
        if (portAccepts(port) && stamp() == apk) {
            status = "listening 127.0.0.1:$port"
            return
        }
        if (portAccepts(port)) {
            su("su -c 'for d in /proc/[0-9]*; do tr \"\\0\" \" \" < \$d/cmdline 2>/dev/null | grep -q FytRootBluetoothBridge && kill \${d##*/}; done'", START_TIMEOUT_MS)
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(WAIT_MS)
            while (portAccepts(port) && System.nanoTime() < deadline) Thread.sleep(150)
        }
        su("su -c 'touch $LOG_FILE; chmod 666 $LOG_FILE'", START_TIMEOUT_MS)
        val command = "CLASSPATH='$apk' /system/bin/setsid /system/bin/app_process /system/bin " +
            "${FytRootBluetoothBridge::class.java.name} $port >>$LOG_FILE 2>&1 </dev/null &"
        if (!su("su 1000 -c ${shellQuote(command)}", START_TIMEOUT_MS) || !waitUntilListening(port)) {
            if (!portAccepts(port)) su("su -c ${shellQuote(command)}", START_TIMEOUT_MS)
        }
        val listening = portAccepts(port) || waitUntilListening(port)
        if (listening) su("su -c ${shellQuote("printf %s ${shellQuote(apk)} > $STAMP_FILE")}", START_TIMEOUT_MS)
        status = if (listening) "started 127.0.0.1:$port" else "helper exited (${logTail()})"
        Log.i(TAG, status)
    }

    private fun stamp(): String? = suCapture("su -c 'cat $STAMP_FILE'", 2_000)?.trim()?.ifEmpty { null }

    fun isLoopback(host: String): Boolean =
        host.equals("localhost", ignoreCase = true) || host == "127.0.0.1" || host == "::1" || host == "[::1]"

    fun portAccepts(port: Int): Boolean =
        runCatching {
            Socket().use {
                it.connect(InetSocketAddress("127.0.0.1", port), PROBE_MS)
            }
        }.isSuccess

    private fun waitUntilListening(port: Int): Boolean {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(WAIT_MS)
        while (System.nanoTime() < deadline) {
            if (portAccepts(port)) return true
            Thread.sleep(150)
        }
        return portAccepts(port)
    }

    private fun logTail(): String {
        val text = suCapture("su -c 'tail -c 180 $LOG_FILE'", 2_000) ?: return "no log"
        return text.replace('\n', ' ').trim().take(180).ifEmpty { "no log" }
    }

    private fun su(command: String, timeoutMs: Long): Boolean =
        runCatching {
            val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", command))
            process.outputStream.close()
            if (!process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
                process.destroy()
                return false
            }
            process.exitValue() == 0
        }.getOrDefault(false)

    /** Runs [command] with `sh -c`. Empty output is success; a timeout or a missing `su` is a failure. */
    private fun suCapture(command: String, timeoutMs: Long): String? =
        runCatching {
            val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", command))
            val finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroy()
                return null
            }
            val text = process.inputStream.bufferedReader().readText() +
                process.errorStream.bufferedReader().readText()
            if (process.exitValue() != 0) text.ifEmpty { "exit ${process.exitValue()}" } else text
        }.getOrNull()

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    private const val PROBE_MS = 200
    private const val START_TIMEOUT_MS = 4_000L
    private const val WAIT_MS = 3_000L
}
