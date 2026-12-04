package com.lockdown.app.service

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

/** Being a device admin means Android won't uninstall Lockdown until this is switched off first. */
class LockdownAdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "Turning this off makes it possible to uninstall Lockdown. Are you sure you want to give up?"
}
