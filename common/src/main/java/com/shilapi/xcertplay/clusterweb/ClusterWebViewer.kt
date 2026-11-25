package com.shilapi.xcertplay.clusterweb

import android.content.Context
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.Image
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.shilapi.xcertplay.MapMirrors
import com.shilapi.xcertplay.backup.SettingsBackupServer
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom

/**
 * Shows CarPlay's dashboard map (stream 111) in a web browser on another device on the head unit's network.
 *
 * While a browser watches, a [MapMirrors] mirror decodes the stream into an [ImageReader]; frames are sent as
 * JPEG (MJPEG over HTTP) to `http://<head unit>:8890/c/<token>/`. With nobody watching, no mirror decoder runs.
 */
internal object ClusterWebViewer {
    private const val TAG = "DiPlay-ClusterWeb"
    private const val PREFS = "diplay_cluster_web"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_TOKEN = "token"
    const val MIRROR_KEY = "web"
    private const val PORT = 8890
    private const val FRAME_INTERVAL_MILLIS = 100L
    private const val JPEG_QUALITY = 70
    private const val STOP_DELAY_MILLIS = 5_000L

    private val main = Handler(Looper.getMainLooper())
    private val frameLock = Object()
    @Volatile private var frame: ByteArray? = null
    @Volatile private var frameSequence = 0L
    private var lastFrameAt = 0L

    private var appContext: Context? = null
    @Volatile private var server: ServerSocket? = null
    private var token = ""
    private var clients = 0
    private var reader: ImageReader? = null
    private var readerThread: HandlerThread? = null
    private val stopCapture = Runnable { stopCaptureNow() }
    private val aspectListener: () -> Unit = { if (reader != null) { stopCaptureNow(); startCapture() } }

    fun enabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
        ensure(context)
    }

    /** Starts or stops the page to match the setting. Safe to call often. */
    @Synchronized fun ensure(context: Context) {
        appContext = context.applicationContext
        if (enabled(context)) startServer(context) else stopServer()
    }

    /** The addresses another device can open, or empty when the head unit has no usable network. */
    fun urls(context: Context): List<String> {
        val port = server?.localPort ?: return emptyList()
        val path = "/c/${tokenOf(context)}/"
        return SettingsBackupServer.addressCandidates().map { "http://$it:$port$path" }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun tokenOf(context: Context): String {
        prefs(context).getString(KEY_TOKEN, null)?.let { return it }
        val bytes = ByteArray(6).also { SecureRandom().nextBytes(it) }
        val created = bytes.joinToString("") { "%02x".format(it) }
        prefs(context).edit().putString(KEY_TOKEN, created).apply()
        return created
    }

    private fun startServer(context: Context) {
        if (server != null) return
        token = tokenOf(context)
        val socket = runCatching {
            ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(PORT)) }
        }.recoverCatching { ServerSocket(0) }.getOrElse {
            Log.w(TAG, "could not open the cluster page", it)
            return
        }
        server = socket
        Thread({ acceptLoop(socket) }, "cluster-web").apply { isDaemon = true; start() }
        Log.i(TAG, "cluster page on port ${socket.localPort}")
    }

    private fun stopServer() {
        val socket = server ?: return
        server = null
        runCatching { socket.close() }
        main.post { stopCaptureNow() }
    }

    private fun acceptLoop(socket: ServerSocket) {
        while (server === socket) {
            val client = runCatching { socket.accept() }.getOrNull() ?: break
            Thread({ serve(client) }, "cluster-web-client").apply { isDaemon = true; start() }
        }
    }

    private fun serve(socket: Socket) {
        socket.use {
            runCatching {
                it.soTimeout = 10_000
                val requestLine = it.getInputStream().bufferedReader().readLine() ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2 || parts[0] != "GET") return respond(it.getOutputStream(), 405, "text/plain", "".toByteArray())
                val route = parts[1].substringBefore('?')
                val prefix = "/c/$token/"
                when {
                    route == prefix || route == prefix.trimEnd('/') ->
                        respond(it.getOutputStream(), 200, "text/html; charset=utf-8", PAGE.toByteArray())
                    route == prefix + "stream" -> stream(it)
                    route == prefix + "frame.jpg" -> {
                        clientArrived()
                        try {
                            val jpeg = awaitFrame(0L, 3_000L)
                            if (jpeg == null) respond(it.getOutputStream(), 503, "text/plain", "No dashboard stream".toByteArray())
                            else respond(it.getOutputStream(), 200, "image/jpeg", jpeg)
                        } finally { clientLeft() }
                    }
                    else -> respond(it.getOutputStream(), 404, "text/plain", "Not found".toByteArray())
                }
            }
        }
    }

    private fun respond(out: OutputStream, status: Int, type: String, body: ByteArray) {
        out.write(("HTTP/1.1 $status OK\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\n" +
            "Cache-Control: no-store\r\nConnection: close\r\n\r\n").toByteArray())
        out.write(body)
        out.flush()
    }

    private fun stream(socket: Socket) {
        val out = socket.getOutputStream()
        out.write(("HTTP/1.1 200 OK\r\nContent-Type: multipart/x-mixed-replace; boundary=frame\r\n" +
            "Cache-Control: no-store\r\nConnection: close\r\n\r\n").toByteArray())
        out.flush()
        clientArrived()
        try {
            var seen = 0L
            while (server != null && !socket.isClosed) {
                val jpeg = awaitFrame(seen, 5_000L) ?: continue
                seen = frameSequence
                out.write("--frame\r\nContent-Type: image/jpeg\r\nContent-Length: ${jpeg.size}\r\n\r\n".toByteArray())
                out.write(jpeg)
                out.write("\r\n".toByteArray())
                out.flush()
            }
        } finally {
            clientLeft()
        }
    }

    private fun awaitFrame(after: Long, timeoutMillis: Long): ByteArray? {
        val deadline = SystemClock.uptimeMillis() + timeoutMillis
        synchronized(frameLock) {
            while (frameSequence <= after || frame == null) {
                val left = deadline - SystemClock.uptimeMillis()
                if (left <= 0) return null
                frameLock.wait(left)
            }
            return frame
        }
    }

    private fun clientArrived() = main.post {
        clients++
        main.removeCallbacks(stopCapture)
        if (reader == null) startCapture()
    }

    private fun clientLeft() = main.post {
        clients = (clients - 1).coerceAtLeast(0)
        if (clients == 0) main.postDelayed(stopCapture, STOP_DELAY_MILLIS)
    }

    /** Main thread. */
    private fun startCapture() {
        if (reader != null || server == null) return
        val (width, height) = if (MapMirrors.streamAspect > 2.0) 1600 to 600 else 1280 to 720
        val thread = HandlerThread("cluster-web-frames").apply { start() }
        val created = ImageReader.newInstance(width, height, ImageFormat.YUV_420_888, 3)
        created.setOnImageAvailableListener({ onImage(it) }, Handler(thread.looper))
        reader = created
        readerThread = thread
        MapMirrors.addAspectListener(aspectListener)
        MapMirrors.set(MIRROR_KEY, created.surface)
        Log.i(TAG, "mirroring the dashboard stream at ${width}x$height")
    }

    /** Main thread. */
    private fun stopCaptureNow() {
        val current = reader ?: return
        MapMirrors.removeAspectListener(aspectListener)
        MapMirrors.set(MIRROR_KEY, null)
        reader = null
        runCatching { current.close() }
        readerThread?.quitSafely()
        readerThread = null
        Log.i(TAG, "dashboard mirror stopped")
    }

    private fun onImage(source: ImageReader) {
        val image = runCatching { source.acquireLatestImage() }.getOrNull() ?: return
        image.use {
            val now = SystemClock.uptimeMillis()
            if (now - lastFrameAt < FRAME_INTERVAL_MILLIS) return
            lastFrameAt = now
            val jpeg = runCatching { toJpeg(it) }.getOrNull() ?: return
            synchronized(frameLock) {
                frame = jpeg
                frameSequence++
                frameLock.notifyAll()
            }
        }
    }

    private fun toJpeg(image: Image): ByteArray {
        val width = image.width
        val height = image.height
        val nv21 = ByteArray(width * height * 3 / 2)
        val y = image.planes[0]
        var offset = 0
        for (row in 0 until height) {
            y.buffer.position(row * y.rowStride)
            if (y.pixelStride == 1) {
                y.buffer.get(nv21, offset, width)
                offset += width
            } else {
                for (col in 0 until width) nv21[offset++] = y.buffer.get(row * y.rowStride + col * y.pixelStride)
            }
        }
        val u = image.planes[1]
        val v = image.planes[2]
        for (row in 0 until height / 2) {
            for (col in 0 until width / 2) {
                nv21[offset++] = v.buffer.get(row * v.rowStride + col * v.pixelStride)
                nv21[offset++] = u.buffer.get(row * u.rowStride + col * u.pixelStride)
            }
        }
        val out = ByteArrayOutputStream()
        YuvImage(nv21, ImageFormat.NV21, width, height, null).compressToJpeg(Rect(0, 0, width, height), JPEG_QUALITY, out)
        return out.toByteArray()
    }

    private val PAGE = """<!DOCTYPE html>
<html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>DiPlay cluster</title>
<style>html,body{margin:0;height:100%;background:#000;color:#9aa0a6;font:15px -apple-system,Roboto,sans-serif}
img{display:block;width:100vw;height:100vh;object-fit:contain}#s{position:fixed;left:12px;bottom:10px}</style>
</head><body><img id="v" alt=""><div id="s">Waiting for the CarPlay dashboard map…</div>
<script>
var v=document.getElementById("v"),s=document.getElementById("s");
function start(){v.src="stream?t="+Date.now();}
v.onload=function(){s.style.display="none";};
v.onerror=function(){s.style.display="block";setTimeout(start,2000);};
start();
</script></body></html>"""
}
