package com.shilapi.xcertplay.fyt

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import com.shilapi.xcertplay.adb.AdbKeys
import com.shilapi.xcertplay.adb.LocalAdb

/**
 * Stops stock and modded CarLink (`com.syu.carlink`) so DiPlay can own USB and wireless CarPlay.
 * Uses root shell, local ADB, then [ActivityManager.killBackgroundProcesses] as fallbacks.
 */
object FytCarLinkQuiesce {
    private const val TAG = "DiPlay-FYT-CarLink"
    private const val PREFS = "diplay_fyt_wireless"
    private const val KEY_QUIESCE = "fyt_carlink_quiesce"
    private const val KEY_DISABLED = "fyt_carlink_disabled_packages"

    /** Stock and typical mod builds keep package [PRIMARY_CARLINK_PACKAGE] (see user carlink-mod APK). */
    const val PRIMARY_CARLINK_PACKAGE = "com.syu.carlink"

    val defaultTargets = listOf(PRIMARY_CARLINK_PACKAGE)

    fun quiesceEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_QUIESCE, false)

    fun saveQuiesceEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_QUIESCE, enabled).apply()
        if (!enabled) restore(context)
    }

    fun extraPackages(context: Context): List<String> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_EXTRA, null).orEmpty()
        return raw.split(',', ';', ' ').map { it.trim() }.filter { it.contains('.') }
    }

    fun saveExtraPackages(context: Context, csv: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_EXTRA, csv?.trim()?.ifEmpty { null })
            .apply()
    }

    fun targets(context: Context): List<String> =
        (defaultTargets + extraPackages(context)).distinct().filter { packagePresent(context, it) }

    fun quiesce(context: Context, log: (String) -> Unit = { Log.i(TAG, it) }): QuiesceOutcome {
        if (!FytPlatform.isFytUis8581a() || !quiesceEnabled(context)) return QuiesceOutcome.SKIPPED
        val pkgs = targets(context).ifEmpty { defaultTargets }
        val disabled = mutableListOf<String>()
        var anySuccess = false
        for (pkg in pkgs) {
            val stop = runShell(context, "am force-stop $pkg")
            val disable = runShell(context, "pm disable-user --user 0 $pkg")
            val killed = killBackground(context, pkg)
            log("carlink quiesce pkg=$pkg forceStop=$stop disable=$disable killBackground=$killed")
            if (stop || disable || killed) {
                anySuccess = true
                if (disable) disabled.add(pkg)
            }
        }
        if (disabled.isNotEmpty()) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putStringSet(KEY_DISABLED, disabled.toSet())
                .apply()
        }
        return if (anySuccess) QuiesceOutcome.APPLIED else QuiesceOutcome.FAILED
    }

    fun restore(context: Context, log: (String) -> Unit = { Log.i(TAG, it) }) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val disabled = prefs.getStringSet(KEY_DISABLED, emptySet()).orEmpty()
        val toEnable = if (disabled.isNotEmpty()) disabled.toList() else defaultTargets
        for (pkg in toEnable) {
            val enable = runShell(context, "pm enable $pkg")
            log("carlink restore pkg=$pkg enable=$enable")
        }
        prefs.edit().remove(KEY_DISABLED).apply()
    }

    private fun packagePresent(context: Context, pkg: String): Boolean =
        runCatching {
            context.packageManager.getApplicationInfo(pkg, 0)
            true
        }.getOrDefault(false)

    private fun killBackground(context: Context, pkg: String): Boolean {
        val am = context.getSystemService(ActivityManager::class.java) ?: return false
        return runCatching {
            am.killBackgroundProcesses(pkg)
            true
        }.getOrDefault(false)
    }

    private fun runShell(context: Context, command: String): Boolean {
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

    enum class QuiesceOutcome { SKIPPED, APPLIED, FAILED }

    private const val KEY_EXTRA = "fyt_carlink_extra_packages"
}