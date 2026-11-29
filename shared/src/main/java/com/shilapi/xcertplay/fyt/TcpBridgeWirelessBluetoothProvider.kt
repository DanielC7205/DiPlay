package com.shilapi.xcertplay.fyt

import android.content.Context
import com.shilapi.xcertplay.network.WirelessStartupException
import java.io.IOException
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

class TcpBridgeWirelessBluetoothProvider : WirelessBluetoothLinkProvider {
    @Volatile private var appContext: Context? = null

    fun attach(context: Context) {
        appContext = context.applicationContext
    }

    /** Only when a bridge is listening; otherwise wireless falls back to Android Bluetooth, as stock CarLink does. */
    override fun isAvailable(): Boolean {
        val ctx = appContext ?: return false
        return runCatching {
            Socket().use {
                it.connect(InetSocketAddress(FytWirelessPrefsReader.tcpHost(ctx), FytWirelessPrefsReader.tcpPort(ctx)), PROBE_TIMEOUT_MS)
            }
        }.isSuccess
    }

    override fun localAddress(): String? {
        val ctx = appContext ?: return null
        return FytWirelessPrefsReader.headUnitMac(ctx)
    }

    override fun bondedPhones(): List<WirelessBluetoothLinkProvider.Phone> {
        val ctx = appContext ?: return emptyList()
        val mac = FytWirelessPrefsReader.phoneMac(ctx) ?: return emptyList()
        val name = FytWirelessPrefsReader.phoneName(ctx) ?: "iPhone"
        return listOf(WirelessBluetoothLinkProvider.Phone(mac, name))
    }

    override fun openRfcomm(phone: WirelessBluetoothLinkProvider.Phone, serviceUuid: UUID): WirelessBluetoothLinkProvider.LinkStreams {
        val ctx = appContext ?: throw IOException("FYT TCP bridge is not initialized")
        val host = FytWirelessPrefsReader.tcpHost(ctx)
        val port = FytWirelessPrefsReader.tcpPort(ctx)
        val socket = Socket()
        try {
            socket.tcpNoDelay = true
            socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
        } catch (error: ConnectException) {
            runCatching { socket.close() }
            throw FytWirelessReadiness.failure("FYT TCP Bluetooth bridge is not running on $host:$port", error)
        } catch (error: IOException) {
            runCatching { socket.close() }
            throw IOException("FYT TCP bridge could not connect to $host:$port for ${phone.address}", error)
        }
        val closed = AtomicReference(false)
        fun closeOnce() {
            if (closed.compareAndSet(false, true)) {
                runCatching { socket.close() }
            }
        }
        if (FytRootBluetoothBridgeLauncher.isLoopback(host)) {
            try {
                handshake(socket, phone, serviceUuid)
            } catch (error: Throwable) {
                runCatching { socket.close() }
                throw error
            }
        }
        val input = socket.getInputStream()
        val output = socket.getOutputStream()
        return WirelessBluetoothLinkProvider.LinkStreams(input, output, ::closeOnce)
    }

    /** The built-in root helper speaks one request line, then raw iAP2. A relay on another host stays a raw pipe. */
    private fun handshake(socket: Socket, phone: WirelessBluetoothLinkProvider.Phone, serviceUuid: UUID) {
        socket.soTimeout = HANDSHAKE_TIMEOUT_MS
        try {
            socket.getOutputStream().apply {
                write(FytBtBridgeProtocol.request(phone.address, serviceUuid.toString()).toByteArray(Charsets.US_ASCII))
                flush()
            }
            val reply = FytBtBridgeProtocol.readLine(socket.getInputStream())
            if (reply == FytBtBridgeProtocol.OK) return
            val message = reply.removePrefix("ERR ").ifBlank { "FYT root Bluetooth helper closed the link" }
            throw FytWirelessReadiness.failure(message)
        } catch (error: WirelessStartupException) {
            throw error
        } catch (error: IOException) {
            throw FytWirelessReadiness.failure("FYT root Bluetooth helper did not answer", error)
        } finally {
            runCatching { socket.soTimeout = 0 }
        }
    }

    private companion object {
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val PROBE_TIMEOUT_MS = 300
        private const val HANDSHAKE_TIMEOUT_MS = 20_000
    }
}