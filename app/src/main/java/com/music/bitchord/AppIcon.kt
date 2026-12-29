package com.music.bitchord

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/** The app's one home-screen entry. */
object AppIcon {
    /**
     * Switches the entry back on if it is off. Older versions had other icons to
     * choose from, and choosing one turned this one off; updating from there
     * would otherwise leave the app with nothing to open it by.
     */
    fun ensureDefaultEnabled(context: Context) {
        val entry = ComponentName(context.packageName, "com.music.bitchord.LauncherDefault")
        val pm = context.packageManager
        val state = pm.getComponentEnabledSetting(entry)
        if (state != PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && state != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
            pm.setComponentEnabledSetting(entry, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        }
    }
}
