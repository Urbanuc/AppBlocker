package com.lockdown.app.util

import android.Manifest
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.lockdown.app.service.BlockerAccessibilityService
import com.lockdown.app.service.LockdownAdminReceiver

data class PermissionStatus(
    val accessibility: Boolean,
    val usageAccess: Boolean,
    val overlay: Boolean,
    val notifications: Boolean,
    val camera: Boolean,
    val battery: Boolean,
    val deviceAdmin: Boolean,
) {
    /** The ones blocking cannot work without. */
    val essentialsGranted: Boolean
        get() = accessibility && usageAccess && overlay && battery

    val missingCount: Int
        get() = listOf(accessibility, usageAccess, overlay, notifications, camera, battery, deviceAdmin).count { !it }
}

object Perms {

    fun status(context: Context) = PermissionStatus(
        accessibility = accessibilityEnabled(context),
        usageAccess = usageAccess(context),
        overlay = Settings.canDrawOverlays(context),
        notifications = NotificationManagerCompat.from(context).areNotificationsEnabled(),
        camera = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        battery = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName),
        deviceAdmin = context.getSystemService(DevicePolicyManager::class.java).isAdminActive(adminComponent(context)),
    )

    fun adminComponent(context: Context) = ComponentName(context, LockdownAdminReceiver::class.java)

    fun accessibilityEnabled(context: Context): Boolean {
        val expected = ComponentName(context, BlockerAccessibilityService::class.java)
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == expected }
    }

    fun usageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java)
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            context.checkSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
        } else {
            mode == AppOpsManager.MODE_ALLOWED
        }
    }

    private fun packageUri(context: Context): Uri = Uri.parse("package:${context.packageName}")

    fun accessibilityIntents() = listOf(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    fun appDetailsIntents(context: Context) =
        listOf(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri(context)))

    fun usageAccessIntents(context: Context) = listOf(
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, packageUri(context)),
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
    )

    fun overlayIntents(context: Context) = listOf(
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri(context)),
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
    )

    fun notificationSettingsIntents(context: Context) = listOf(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri(context)),
    )

    @android.annotation.SuppressLint("BatteryLife")
    fun batteryIntents(context: Context) = listOf(
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri(context)),
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
    )

    fun deviceAdminIntents(context: Context) = listOf(
        Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent(context))
            .putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Makes uninstalling Lockdown take extra steps, so you can't just delete it during a block.",
            ),
    )
}

/** Starts the first intent that this phone can handle. */
fun Context.startFirst(intents: List<Intent>): Boolean {
    for (intent in intents) {
        try {
            startActivity(intent)
            return true
        } catch (_: ActivityNotFoundException) {
        } catch (_: SecurityException) {
        }
    }
    return false
}
