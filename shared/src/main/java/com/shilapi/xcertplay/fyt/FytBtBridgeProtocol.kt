package com.shilapi.xcertplay.fyt

import java.io.InputStream

/**
 * One text line, then raw iAP2 bytes, between DiPlay and [FytRootBluetoothBridge].
 * A connection that closes without a line is only a liveness check.
 */
object FytBtBridgeProtocol {
    const val VERSION = "DIPLAY-BT1"
    const val OK = "OK"

    data class Request(val address: String, val serviceUuid: String)

    fun request(address: String, serviceUuid: String): String = "$VERSION $address $serviceUuid\n"

    fun parseRequest(line: String): Request? {
        val parts = line.trim().split(" ")
        if (parts.size != 3 || parts[0] != VERSION) return null
        if (!MAC.matches(parts[1])) return null
        return Request(parts[1], parts[2])
    }

    fun error(message: String): String =
        "ERR " + message.replace('\n', ' ').replace('\r', ' ').take(MAX_ERROR) + "\n"

    /** Reads a single line without buffering past it, so the following bytes stay in the stream. */
    fun readLine(input: InputStream, maxChars: Int = MAX_LINE): String {
        val line = StringBuilder()
        while (line.length < maxChars) {
            val next = input.read()
            if (next < 0 || next == '\n'.code) break
            if (next != '\r'.code) line.append(next.toChar())
        }
        return line.toString()
    }

    private const val MAX_LINE = 300
    private const val MAX_ERROR = 220
    private val MAC = Regex("(?i)([0-9a-f]{2}:){5}[0-9a-f]{2}")
}
