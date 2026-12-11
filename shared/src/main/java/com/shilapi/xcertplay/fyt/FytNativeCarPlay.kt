package com.shilapi.xcertplay.fyt

import android.content.Context
import com.shilapi.xcertplay.adb.PrivilegedShell

/**
 * The native CarPlay daemons (`cps`, `CarplayService`) end their iAP2 stack when CarLink's binder dies, and do not
 * register `CarplayServer` again: a re-enabled CarLink logs `CarplayServer Start!! null` until the head unit
 * reboots. Restarting their init services brings them back. Their service names are not in the firmware dump, so
 * they are matched by process command line through `init.svc_debug_pid.*`. Needs root; `setprop ctl.*` is refused
 * to the ADB shell.
 */
object FytNativeCarPlay {
    internal const val RESTART_SCRIPT =
        "getprop | sed -n 's/^\\[init\\.svc_debug_pid\\.\\([^]]*\\)\\]: \\[\\([0-9]*\\)\\]$/\\1 \\2/p' | " +
            "while read name pid; do " +
            "cmd=\$(tr '\\0' ' ' < /proc/\$pid/cmdline 2>/dev/null); " +
            "case \"\$name \$cmd\" in *[Cc]arplay*|*[Cc]ar[Pp]lay*|*cps*) setprop ctl.restart \$name;; esac; " +
            "done"

    fun restart(context: Context): Boolean = PrivilegedShell.run(context, RESTART_SCRIPT)
}
