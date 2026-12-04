package com.lockdown.app.data

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import java.util.concurrent.ConcurrentHashMap

data class InstalledApp(val packageName: String, val label: String)

/** Labels and icons of installed apps, cached in memory. */
object AppInfoCache {
    private val labels = ConcurrentHashMap<String, String>()
    private val icons = ConcurrentHashMap<String, ImageBitmap>()

    /** Apps that must never be blockable, or you could lock yourself out of your phone. */
    private val neverBlock = setOf(
        "com.android.settings",
        "com.android.systemui",
        "com.android.phone",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.samsung.android.incallui",
        "com.android.emergency",
    )

    fun label(context: Context, packageName: String): String =
        labels[packageName] ?: run {
            val pm = context.packageManager
            val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString() }
                .getOrDefault(packageName)
            labels[packageName] = label
            label
        }

    fun cachedIcon(packageName: String): ImageBitmap? = icons[packageName]

    fun icon(context: Context, packageName: String): ImageBitmap? =
        icons[packageName] ?: runCatching {
            context.packageManager.getApplicationIcon(packageName).toBitmap(108, 108).asImageBitmap()
        }.getOrNull()?.also { icons[packageName] = it }

    /** Every app with a launcher icon, except Lockdown itself, launchers and phone/settings apps. */
    fun launchableApps(context: Context): List<InstalledApp> {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val homes = pm.queryIntentActivities(homeIntent, 0).map { it.activityInfo.packageName }.toSet()
        return pm.queryIntentActivities(launcherIntent, 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { (pkg, _) -> pkg != context.packageName && pkg !in homes && pkg !in neverBlock }
            .distinctBy { it.first }
            .map { (pkg, label) ->
                labels[pkg] = label
                InstalledApp(pkg, label)
            }
            .sortedBy { it.label.lowercase() }
    }
}
