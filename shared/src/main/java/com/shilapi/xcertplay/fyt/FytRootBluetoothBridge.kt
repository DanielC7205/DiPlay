package com.shilapi.xcertplay.fyt

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothSocket
import android.util.Log
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

/**
 * Root-side Bluetooth link for wireless CarPlay on FYT UIS8581A.
 *
 * Stock CarLink opens the iPhone iAP2 socket with the normal Android call, but it runs as a system app.
 * This process is started as the system user through `su` and does the same call, then copies bytes to DiPlay
 * over the loopback socket [FytBtBridgeProtocol] describes.
 *
 * Launch: `CLASSPATH=<diplay.apk> app_process /system/bin com.shilapi.xcertplay.fyt.FytRootBluetoothBridge <port>`
 */
class FytRootBluetoothBridge {
    companion object {
        private const val TAG = "DiPlay-FYT-BtBridge"
        private const val REQUEST_TIMEOUT_MS = 5_000

        @JvmStatic
        fun main(args: Array<String>) {
            val port = args.firstOrNull()?.toIntOrNull() ?: FytWirelessPrefsReader.DEFAULT_TCP_PORT
            FytRootBluetoothBridge().serve(port)
        }
    }

    private val session = AtomicReference<Pair<Socket, BluetoothSocket>?>()

    fun serve(port: Int) {
        val server = ServerSocket()
        server.reuseAddress = true
        server.bind(InetSocketAddress("127.0.0.1", port), 2)
        Log.i(TAG, "listening on 127.0.0.1:$port uid=${android.os.Process.myUid()}")
        while (true) {
            val client = server.accept()
            Thread({ handle(client) }, "diplay-bt-client").apply { isDaemon = true }.start()
        }
    }

    private fun handle(client: Socket) {
        try {
            client.tcpNoDelay = true
            client.soTimeout = REQUEST_TIMEOUT_MS
            val line = FytBtBridgeProtocol.readLine(client.getInputStream())
            client.soTimeout = 0
            if (line.isEmpty()) {
                client.close()
                return
            }
            val request = FytBtBridgeProtocol.parseRequest(line)
            if (request == null) {
                reply(client, FytBtBridgeProtocol.error("bad request"))
                client.close()
                return
            }
            val bluetooth = openIphone(request)
            reply(client, FytBtBridgeProtocol.OK + "\n")
            replaceSession(client, bluetooth)
            pump(bluetooth.inputStream, client.getOutputStream(), client, bluetooth)
            pump(client.getInputStream(), bluetooth.outputStream, client, bluetooth)
        } catch (error: Throwable) {
            Log.w(TAG, "link failed", error)
            runCatching { reply(client, FytBtBridgeProtocol.error(error.message ?: error.javaClass.simpleName)) }
            runCatching { client.close() }
        }
    }

    private fun openIphone(request: FytBtBridgeProtocol.Request): BluetoothSocket {
        val adapter = BluetoothAdapter.getDefaultAdapter()
            ?: throw IllegalStateException("Bluetooth adapter is not available to the root helper")
        if (!adapter.isEnabled) throw IllegalStateException("Bluetooth is off")
        runCatching { adapter.cancelDiscovery() }
        val device = adapter.getRemoteDevice(request.address)
        val socket = device.createRfcommSocketToServiceRecord(UUID.fromString(request.serviceUuid))
        session.get()?.second?.let { runCatching { it.close() } }
        socket.connect()
        Log.i(TAG, "iPhone RFCOMM connected ${request.address}")
        return socket
    }

    private fun replaceSession(client: Socket, bluetooth: BluetoothSocket) {
        session.getAndSet(client to bluetooth)?.let { (oldClient, oldBluetooth) ->
            runCatching { oldBluetooth.close() }
            runCatching { oldClient.close() }
        }
    }

    private fun pump(from: InputStream, to: OutputStream, client: Socket, bluetooth: BluetoothSocket) {
        Thread({
            try {
                val buffer = ByteArray(4096)
                while (true) {
                    val count = from.read(buffer)
                    if (count < 0) break
                    to.write(buffer, 0, count)
                    to.flush()
                }
            } catch (_: Throwable) {
            } finally {
                runCatching { bluetooth.close() }
                runCatching { client.close() }
            }
        }, "diplay-bt-pump").apply { isDaemon = true }.start()
    }

    private fun reply(client: Socket, text: String) {
        client.getOutputStream().apply {
            write(text.toByteArray(Charsets.US_ASCII))
            flush()
        }
    }
}
