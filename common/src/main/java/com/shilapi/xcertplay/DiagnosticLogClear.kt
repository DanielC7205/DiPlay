package com.shilapi.xcertplay

import android.content.Context
import android.content.Intent
import android.os.Process
import android.text.format.DateFormat
import java.io.File
import java.util.Date
import java.util.Locale

/** Clears on-disk session logs and the last connection problem, for a clean diagnostic report on the next test run. */
object DiagnosticLogClear {
    const val ACTION = "com.shilapi.xcertplay.action.CLEAR_DIAGNOSTIC_LOG"

    fun clear(context: Context) {
        val app = context.applicationContext
        val dir = File(app.filesDir, "logs")
        dir.mkdirs()
        for (name in SessionLogFile.REPORT_NAMES) File(dir, name).delete()
        LastConnectionProblem.clear(app)
        WheelKeyLog.reset()
        val header =
            "DiPlay log started ${DateFormat.format("yyyy-MM-dd HH:mm:ss.SSS", Date())} " +
                "pid=${Process.myPid()} path=${File(dir, "diplay.log").absolutePath} (cleared from settings)"
        File(dir, "diplay.log").writeText("$header\n")
        app.sendBroadcast(Intent(ACTION).setPackage(app.packageName))
    }
}