package com.shilapi.xcertplay.fyt

import android.content.Context
import com.shilapi.xcertplay.host.R

/**
 * Upstream's update check reads `shihabal3amri/DiPlay` releases, which lack this fork's FYT code.
 * The `mobile` app turns it off (`diplay_update_checks`); APK Host on the head unit installs updates.
 */
internal object FytUpdates {
    fun enabled(context: Context): Boolean = context.resources.getBoolean(R.bool.diplay_update_checks)
}
