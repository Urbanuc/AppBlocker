package com.lockdown.app.service

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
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
import com.lockdown.app.data.UsageRepository
import com.lockdown.app.engine.BlockDecision
import com.lockdown.app.engine.BlockEngine
import com.lockdown.app.engine.BlockKind
import com.lockdown.app.engine.formatClock
import java.util.concurrent.Executors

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
    private var floatingTimer: FloatingTimer? = null

    private var foregroundPkg: String? = null
    private var foregroundClass: String? = null

    private var lastBlockPkg: String? = null
    private var lastBlockAt = 0L
    private var lastProtectCheck = 0L

    // Daily-limit tracking: usage measured from UsageStats, then counted forward live.
    private val usageExecutor = Executors.newSingleThreadExecutor()
    private var usagePkg: String? = null
    private var usageBaseMs = 0L
    private var usageBaseAt = 0L
    private var usageRequestPending = false

    /** True while the once-a-second checks are paused because there's nothing to block. */
    private var idle = false

    private val ticker = object : Runnable {
        override fun run() {
            try {
                onTick()
            } catch (t: Throwable) {
                Log.w(TAG, "tick failed", t)
            }
            if (BlockEngine.needsBackground(LockdownStore.current, System.currentTimeMillis())) {
                handler.postDelayed(this, 1000L)
            } else {
                goIdle()
            }
        }
    }

    /** Called when the saved state changes, so a new limit or session starts the checks again. */
    fun onStateChanged() {
        if (idle && BlockEngine.needsBackground(LockdownStore.current, System.currentTimeMillis())) {
            idle = false
            setEventTypes(idle = false)
            handler.removeCallbacks(ticker)
            handler.post(ticker)
        }
    }

    private fun goIdle() {
        idle = true
        floatingTimer?.hide()
        setEventTypes(idle = true)
    }

    /** While idle, only app switches are reported; the frequent content-change events are switched off. */
    private fun setEventTypes(idle: Boolean) {
        runCatching {
            val info = serviceInfo ?: return
            info.eventTypes = if (idle) {
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            } else {
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            }
            serviceInfo = info
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        appLabel = getString(R.string.app_name)
        ignored = buildIgnoredPackages()
        floatingTimer = FloatingTimer(this)
        idle = false
        handler.removeCallbacks(ticker)
        handler.post(ticker)
        LockdownService.sync(this)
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
        floatingTimer?.hide()
        handler.removeCallbacksAndMessages(null)
        usageExecutor.shutdownNow()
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

    private fun onForegroundChanged(@Suppress("UNUSED_PARAMETER") pkg: String) {
        usagePkg = null
    }

    private fun onTick() {
        LockdownStore.rolloverIfNeeded()
        updateFloatingTimer()
        val power = getSystemService(PowerManager::class.java)
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (!power.isInteractive || keyguard.isKeyguardLocked) {
            // Nobody is using an app while the screen is off or locked.
            usagePkg = null
            return
        }
        // Window events can be missed (edge panels, split screen), so double-check the active window.
        val active = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull()
        if (active != null && active !in ignored) setForeground(active, null)
        spendExtraTime()
        evaluate()
    }

    private var lastSpendAt = 0L

    /** Extra time only runs down while you're actually in an app it is letting through. */
    private fun spendExtraTime() {
        val pkg = foregroundPkg
        val state = LockdownStore.current
        val now = System.currentTimeMillis()
        val spending = pkg != null && pkg != packageName && pkg !in PROTECTED_PACKAGES &&
            BlockEngine.hasExtraTime(state) &&
            BlockEngine.decideIgnoringExtraTime(state, pkg, now) != null
        if (!spending) {
            lastSpendAt = 0L
            return
        }
        if (lastSpendAt > 0L) LockdownStore.spendExtraTime((now - lastSpendAt).coerceIn(0L, 3000L))
        lastSpendAt = now
    }

    /** Shows earned push-up time counting down (extra-time passes have no floating timer). */
    private fun updateFloatingTimer() {
        val state = LockdownStore.current
        val now = System.currentTimeMillis()
        if (BlockEngine.pushupUnlocked(state, now)) {
            floatingTimer?.show("\uD83D\uDD13 " + formatClock(state.unlockUntil - now))
        } else {
            floatingTimer?.hide()
        }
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
        trackLimitUsage(pkg, state, now)
        val decision = BlockEngine.decide(LockdownStore.current, pkg, now) ?: return
        showBlock(decision)
    }

    /** Marks the app as used up once today's time passes its limit. */
    private fun trackLimitUsage(pkg: String, state: LockdownState, now: Long) {
        val limit = BlockEngine.limitFor(state, pkg) ?: return
        if (pkg in BlockEngine.exhaustedToday(state)) return
        val fresh = usagePkg == pkg && now - usageBaseAt in 0L..60_000L
        if (!fresh) {
            if (!usageRequestPending && !usageExecutor.isShutdown) {
                usageRequestPending = true
                usageExecutor.execute {
                    val used = runCatching { UsageRepository.usedToday(this, pkg) }.getOrDefault(-1L)
                    handler.post {
                        usageRequestPending = false
                        if (used >= 0L && foregroundPkg == pkg) {
                            usagePkg = pkg
                            usageBaseMs = used
                            usageBaseAt = System.currentTimeMillis()
                            evaluate()
                        }
                    }
                }
            }
            if (usagePkg != pkg) return
        }
        val used = usageBaseMs + (now - usageBaseAt)
        if (used >= limit.minutesPerDay * 60_000L) LockdownStore.markExhausted(pkg)
    }

    private fun guardSettings(pkg: String, state: LockdownState, now: Long) {
        if (!BlockEngine.strictActive(state, now)) return
        if (now < state.settingsGraceUntil) return
        val hit = when (pkg) {
            in ACCESSIBILITY_PACKAGES -> true
            // Only the uninstall dialog: installing an update of Lockdown must keep working.
            in INSTALLER_PACKAGES -> windowMentionsLockdown(exact = false) && isUninstallWindow()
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
    /** The package installer is asking to uninstall (not install or update) an app. */
    private fun isUninstallWindow(): Boolean {
        if (foregroundClass?.contains("uninstall", ignoreCase = true) == true) return true
        val root = runCatching { rootInActiveWindow }.getOrNull() ?: return false
        // "Uninstall" in English, "Odstrani" in Slovenian.
        return listOf("uninstall", "odstran").any { word ->
            runCatching { root.findAccessibilityNodeInfosByText(word) }.getOrNull()?.isNotEmpty() == true
        }
    }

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
