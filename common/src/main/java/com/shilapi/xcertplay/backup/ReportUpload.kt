package com.shilapi.xcertplay.backup

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.shilapi.xcertplay.host.R
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlin.concurrent.thread

/**
 * Sends the diagnostic report to the driver's own APK Host server, so it opens on a phone from a link or QR code
 * instead of over the car's hotspot. The head unit pairs once with APK Host's QuickConnect code (the admin enters
 * the code shown here) and keeps only its device token, never the admin password.
 */
object ReportUpload {
    private const val PREFS = "diplay_report_upload"
    private const val KEY_URL = "url"
    private const val KEY_TOKEN = "token"
    private const val POLL_MILLIS = 3_000L
    private const val TIMEOUT_MILLIS = 20_000
    private const val UPLOAD_TIMEOUT_MILLIS = 120_000

    class Report(val name: String, val bytes: () -> ByteArray?)

    fun serverUrl(context: Context): String? = prefs(context).getString(KEY_URL, null)
    fun paired(context: Context): Boolean = prefs(context).getString(KEY_TOKEN, null) != null

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Adds the "APK Host · value" row and, once paired, the send button; [addButton] builds a settings row. */
    fun addControls(activity: Activity, addButton: (String, () -> Unit) -> Button, files: () -> List<Report>, rerender: () -> Unit) {
        val host = serverUrl(activity)?.takeIf { paired(activity) }?.let { runCatching { URL(it).host }.getOrNull() }
        addButton("${activity.getString(R.string.settings_report_upload_server)} · " +
            (host ?: activity.getString(R.string.settings_report_upload_not_connected))) {
            if (host == null) askServer(activity, rerender) else confirmDisconnect(activity, rerender)
        }
        if (host != null) addButton(activity.getString(R.string.settings_report_upload_send)) { send(activity, files) }
    }

    private fun askServer(activity: Activity, rerender: () -> Unit) {
        val input = EditText(activity).apply {
            hint = activity.getString(R.string.settings_report_upload_url_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setText(serverUrl(activity) ?: "https://")
        }
        AlertDialog.Builder(activity)
            .setTitle(R.string.settings_report_upload_server)
            .setView(input)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.settings_report_upload_connect) { _, _ ->
                val url = input.text.toString().trim().trimEnd('/')
                prefs(activity).edit().putString(KEY_URL, url).remove(KEY_TOKEN).apply()
                pair(activity, url, rerender)
            }
            .show()
    }

    private fun confirmDisconnect(activity: Activity, rerender: () -> Unit) {
        AlertDialog.Builder(activity)
            .setTitle(R.string.settings_report_upload_paired)
            .setMessage(serverUrl(activity))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.settings_report_upload_forget) { _, _ ->
                prefs(activity).edit().remove(KEY_TOKEN).apply()
                rerender()
            }
            .show()
    }

    private fun pair(activity: Activity, url: String, rerender: () -> Unit) {
        val main = Handler(Looper.getMainLooper())
        val status = TextView(activity).apply { setPadding(48, 24, 48, 0) }
        var cancelled = false
        val dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.settings_report_upload_server)
            .setView(status)
            .setNegativeButton(android.R.string.cancel) { _, _ -> cancelled = true }
            .setOnDismissListener { cancelled = true }
            .show()
        status.text = activity.getString(R.string.settings_report_upload_sending)
        thread(name = "report-upload-pair") {
            val result = runCatching {
                val code = JSONObject(request("$url/api/v1/quick-connect/start", "POST", null, null)).getString("code")
                main.post { status.text = activity.getString(R.string.settings_report_upload_code, code) }
                while (!cancelled) {
                    Thread.sleep(POLL_MILLIS)
                    val poll = JSONObject(request("$url/api/v1/quick-connect/poll?code=$code", "GET", null, null))
                    when (poll.optString("status")) {
                        "paired" -> return@runCatching poll.getString("token")
                        "pending" -> Unit
                        else -> throw IOException(poll.optString("status"))
                    }
                }
                null
            }
            main.post {
                val token = result.getOrNull()
                if (token != null) {
                    prefs(activity).edit().putString(KEY_TOKEN, token).apply()
                    dialog.dismiss()
                    rerender()
                } else if (!cancelled) {
                    status.text = activity.getString(R.string.settings_report_upload_failed, result.exceptionOrNull()?.message)
                }
            }
        }
    }

    private fun send(activity: Activity, files: () -> List<Report>) {
        val url = serverUrl(activity) ?: return
        val token = prefs(activity).getString(KEY_TOKEN, null) ?: return
        val main = Handler(Looper.getMainLooper())
        val status = TextView(activity).apply {
            setPadding(48, 24, 48, 0)
            setTextIsSelectable(true)
            text = activity.getString(R.string.settings_report_upload_sending)
        }
        val qr = ImageView(activity)
        val body = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(status)
            addView(qr)
        }
        AlertDialog.Builder(activity).setView(body).setPositiveButton(android.R.string.ok, null).show()
        thread(name = "report-upload-send") {
            val result = runCatching {
                val parts = files().mapNotNull { report -> report.bytes()?.let { report.name to it } }
                JSONObject(upload("$url/api/v1/reports", token, parts)).getString("url")
            }
            main.post {
                result.onSuccess { link ->
                    status.text = activity.getString(R.string.settings_report_upload_sent) + "\n" + link
                    val size = (activity.resources.displayMetrics.density * 200).toInt()
                    runCatching { qr.setImageBitmap(SettingsQrCode.encode(link, size)) }
                }.onFailure {
                    status.text = activity.getString(R.string.settings_report_upload_failed, it.message)
                }
            }
        }
    }

    private fun request(url: String, method: String, token: String?, body: ByteArray?): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            token?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
            if (body != null || method == "POST") {
                connection.doOutput = true
                connection.outputStream.use { it.write(body ?: ByteArray(0)) }
            }
            return readResponse(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun upload(url: String, token: String, parts: List<Pair<String, ByteArray>>): String {
        val boundary = "diplay-" + UUID.randomUUID()
        val body = ByteArrayOutputStream().apply {
            fun line(text: String) = write((text + "\r\n").toByteArray())
            line("--$boundary")
            line("Content-Disposition: form-data; name=\"app\"")
            line("")
            line("DiPlay")
            for ((name, bytes) in parts) {
                line("--$boundary")
                line("Content-Disposition: form-data; name=\"files\"; filename=\"$name\"")
                line("Content-Type: text/plain; charset=utf-8")
                line("")
                write(bytes)
                line("")
            }
            line("--$boundary--")
        }.toByteArray()
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = UPLOAD_TIMEOUT_MILLIS
            connection.doOutput = true
            connection.setFixedLengthStreamingMode(body.size)
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            connection.outputStream.use { it.write(body) }
            return readResponse(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun readResponse(connection: HttpURLConnection): String {
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
        if (code !in 200..299) throw IOException("HTTP $code ${text.take(200)}")
        return text
    }
}
