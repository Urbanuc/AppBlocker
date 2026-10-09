package com.lockdown.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import com.lockdown.app.R
import com.lockdown.app.block.BlockActivity
import com.lockdown.app.data.LockdownState
import com.lockdown.app.data.LockdownStore
import com.lockdown.app.engine.BlockDecision
import com.lockdown.app.engine.BlockEngine
import com.lockdown.app.engine.BlockKind

/**
 * Watches which app is in front and covers blocked apps with the block screen.
 * While a block is active it also guards the settings pages that could switch Lockdown off.
 */
class BlockerAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "LockdownA11y"

        @Volatile
        var instance: BlockerAccessibilityService? = null
            private set

        private val SETTINGS_PACKAGES = setOf(
            "com.android.settings",
            "com.samsung.android.lool", // Samsung Device care (battery, "sleeping apps")
        )

        /** Samsung's accessibility settings live in their own app; blocked as a whole in strict mode. */
        private val ACCESSIBILITY_PACKAGES = setOf("com.samsung.accessibility")

        private val INSTALLER_PACKAGES = setOf(
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
            "com.samsung.android.packageinstaller",
        )

        private val PROTECTED_PACKAGES = SETTINGS_PACKAGES + ACCESSIBILITY_PACKAGES + INSTALLER_PACKAGES
    }

    private val handler = Handler(Looper.getMainLooper())
    private var ignored: Set<String> = emptySet()
    private var appLabel = "Lockdown"

    private var foregroundPkg: String? = null
    private var foregroundClass: String? = null

    private var lastBlockPkg: String? = null
    private var lastBlockAt = 0L
    private var lastProtectCheck = 0L

    private val ticker = object : Runnable {
        override fun run() {
            try {
                onTick()
            } catch (t: Throwable) {
                Log.w(TAG, "tick failed", t)
            }
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        appLabel = getString(R.string.app_name)
        ignored = buildIgnoredPackages()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
        LockdownService.start(this)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        stop()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        stop()
        super.onDestroy()
    }

    private fun stop() {
        instance = null
        handler.removeCallbacksAndMessages(null)
    }

    override fun onInterrupt() = Unit

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                if (pkg in ignored) return
                setForeground(pkg, event.className?.toString())
                evaluate()
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                // Settings pages change content without changing windows; check them a few times a second.
                if (pkg == foregroundPkg && pkg in PROTECTED_PACKAGES) {
                    val t = SystemClock.uptimeMillis()
                    if (t - lastProtectCheck > 400L) {
                        lastProtectCheck = t
                        evaluate()
                    }
                }
            }
        }
    }

    private fun setForeground(pkg: String, className: String?) {
        if (pkg != foregroundPkg) {
            foregroundPkg = pkg
            onForegroundChanged(pkg)
        }
        if (className != null) foregroundClass = className
    }

    /** Hook for limit tracking. */
    private fun onForegroundChanged(pkg: String) = Unit

    private fun onTick() {
        LockdownStore.rolloverIfNeeded()
        val power = getSystemService(PowerManager::class.java)
        if (!power.isInteractive) return
        // Window events can be missed (edge panels, split screen), so double-check the active window.
        val active = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
        if (active != null && active !in ignored) setForeground(active, null)
        evaluate()
    }

    private fun evaluate() {
        val pkg = foregroundPkg ?: return
        if (pkg == packageName) return
        val now = System.currentTimeMillis()
        val state = LockdownStore.current
        if (pkg in PROTECTED_PACKAGES) {
            guardSettings(pkg, state, now)
            return
        }
        val decision = BlockEngine.decide(state, pkg, now) ?: return
        showBlock(decision)
    }

    private fun guardSettings(pkg: String, state: LockdownState, now: Long) {
        if (!BlockEngine.strictActive(state, now)) return
        if (now < state.settingsGraceUntil) return
        val hit = when (pkg) {
            in ACCESSIBILITY_PACKAGES -> true
            in INSTALLER_PACKAGES -> windowMentionsLockdown(exact = false)
            else -> foregroundClass?.contains("ccessibility") == true || windowMentionsLockdown(exact = true)
        }
        if (!hit) return
        performGlobalAction(GLOBAL_ACTION_HOME)
        val decision = BlockDecision(
            kind = BlockKind.PROTECTED,
            packageName = pkg,
            until = BlockEngine.strictUntil(state, now),
            detail = "Accessibility, Lockdown's App info and uninstalling are locked while a block is running.",
        )
        handler.postDelayed({ showBlock(decision) }, 350L)
    }

    /** True if the screen shows "Lockdown" (exact = as a whole label, e.g. the App info title). */
    private fun windowMentionsLockdown(exact: Boolean): Boolean {
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return false
        val nodes = runCatching { root.findAccessibilityNodeInfosByText(appLabel) }.getOrNull() ?: return false
        if (!exact) return nodes.isNotEmpty()
        return nodes.any { node ->
            node.text?.toString()?.trim().equals(appLabel, ignoreCase = true) ||
                node.contentDescription?.toString()?.trim().equals(appLabel, ignoreCase = true)
        }
    }

    private fun showBlock(decision: BlockDecision) {
        val t = SystemClock.uptimeMillis()
        if (decision.packageName == lastBlockPkg) {
            if (t - lastBlockAt < 1500L) return
            // We tried a moment ago and the app is still in front: get out of it the hard way too.
            if (t - lastBlockAt < 5000L && decision.kind != BlockKind.PROTECTED) {
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
        }
        lastBlockPkg = decision.packageName
        lastBlockAt = t
        try {
            startActivity(BlockActivity.intent(this, decision))
        } catch (e: Exception) {
            Log.w(TAG, "Could not show block screen", e)
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    private fun buildIgnoredPackages(): Set<String> {
        val set = mutableSetOf("com.android.systemui", "android")
        runCatching {
            getSystemService(InputMethodManager::class.java).enabledInputMethodList.forEach { set += it.packageName }
        }
        return set
    }
}
