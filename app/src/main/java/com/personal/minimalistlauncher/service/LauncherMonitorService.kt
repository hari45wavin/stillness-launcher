package com.personal.minimalistlauncher.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.InputMethodManager
import com.personal.minimalistlauncher.MinimalistApp
import com.personal.minimalistlauncher.ui.InterventionActivity

class LauncherMonitorService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private var currentForegroundPkg: String = ""
    private var sessionStartMs: Long = 0L
    private var lastReminderCheckMs: Long = 0L
    private var lastGrayscaleApplied: Boolean? = null
    private var pendingGrayscaleTarget: Boolean? = null
    private var lastUrlCheckMs: Long = 0L
    private var lastInterventionMs: Long = 0L
    private var cachedImePackages: Set<String> = emptySet()
    private var lastImeRefreshMs: Long = 0L

    private val applyGrayscaleRunnable = Runnable {
        val target = pendingGrayscaleTarget ?: return@Runnable
        pendingGrayscaleTarget = null
        if (!GrayscaleController.isSupported(this)) return@Runnable
        val realState = GrayscaleController.isEnabled(this)
        if (realState != target) {
            GrayscaleController.setEnabled(this, target)
        }
        lastGrayscaleApplied = target
    }

    private val sessionTick = object : Runnable {
        override fun run() {
            checkActiveSessionReminder()
            val delayMs = if (MinimalistApp.instance.store.hasActiveCommittedSession()) 5_000L else 15_000L
            handler.postDelayed(this, delayMs)
        }
    }

    private val transientSystemPackages = setOf(
        "com.android.systemui",
        "android",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.google.android.packageinstaller",
        "com.android.intentresolver",
        "com.nothing.applocker",
        "com.google.android.gms",
        "com.android.settings.intelligence",
    )

    private val browserUrlBarIds = listOf(
        "com.android.chrome:id/url_bar",
        "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
        "com.brave.browser:id/url_bar",
        "com.microsoft.emmx:id/url_bar",
        "com.opera.browser:id/url_field",
        "com.sec.android.app.sbrowser:id/location_bar_edit_text",
        "com.duckduckgo.mobile.android:id/omnibarTextInput",
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        lastGrayscaleApplied = GrayscaleController.isEnabled(this)
        refreshImePackages()
        handler.postDelayed(sessionTick, 15_000L)
    }

    override fun onDestroy() {
        handler.removeCallbacks(sessionTick)
        handler.removeCallbacks(applyGrayscaleRunnable)
        instance = null
        super.onDestroy()
    }

    override fun onInterrupt() = Unit

    private fun refreshImePackages() {
        val now = System.currentTimeMillis()
        if (now - lastImeRefreshMs < 60_000L && cachedImePackages.isNotEmpty()) return
        lastImeRefreshMs = now
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        cachedImePackages = runCatching {
            imm?.enabledInputMethodList?.map { it.packageName }?.toSet().orEmpty()
        }.getOrDefault(emptySet())
    }

    private fun scheduleGrayscale(wantsGrayscale: Boolean) {
        if (!GrayscaleController.isSupported(this)) return
        if (pendingGrayscaleTarget == wantsGrayscale) return
        if (pendingGrayscaleTarget == null && lastGrayscaleApplied == wantsGrayscale) return
        handler.removeCallbacks(applyGrayscaleRunnable)
        pendingGrayscaleTarget = wantsGrayscale
        // Debounce 350ms so transient app/window transitions never flicker or loop grayscale.
        handler.postDelayed(applyGrayscaleRunnable, 350L)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val pkg = event.packageName?.toString() ?: return
        if (pkg in transientSystemPackages) return

        refreshImePackages()
        // Ignore soft keyboards (e.g. Gboard) so opening a search bar never flaps grayscale off & on.
        if (pkg in cachedImePackages) return

        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (pkg == packageName) {
                // Returned to Stillness itself: restore manual grayscale preference cleanly.
                currentForegroundPkg = packageName
                val manual = MinimalistApp.instance.store.config.value.grayscaleManualEnabled
                scheduleGrayscale(manual)
                return
            }
            handleForegroundChange(pkg, event.isFullScreen)
        } else if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            if (pkg == packageName) return
            val now = System.currentTimeMillis()
            if (now - lastUrlCheckMs > 1200L) {
                lastUrlCheckMs = now
                checkBrowserUrlGuard(pkg)
            }
        }
    }

    private fun handleForegroundChange(pkg: String, isFullScreen: Boolean) {
        val app = MinimalistApp.instance
        val config = app.store.config.value

        // Ignore small floating dialogs/popups/toasts that don't represent an app switch.
        val isLaunchableApp = runCatching {
            packageManager.getLaunchIntentForPackage(pkg) != null
        }.getOrDefault(false)
        if (!isFullScreen && !isLaunchableApp) return

        if (pkg != currentForegroundPkg) {
            currentForegroundPkg = pkg
            sessionStartMs = System.currentTimeMillis()
            lastReminderCheckMs = sessionStartMs
        }

        // Apply debounced per-app or manual grayscale (only on real full-screen app transitions).
        val wantsGrayscale = config.grayscaleManualEnabled ||
            (config.appRules[pkg]?.grayscaleEnabled == true)
        scheduleGrayscale(wantsGrayscale)

        // 1. Check active block / schedule / Pomodoro
        val now = System.currentTimeMillis()
        val block = config.activeBlockFor(pkg, now)
        if (block != null) {
            if (now - lastInterventionMs > 800L) {
                lastInterventionMs = now
                InterventionActivity.showBlocked(
                    context = this,
                    packageName = pkg,
                    appLabel = app.appRepository.getAppLabel(pkg, config.renamedApps),
                    reason = block.reason,
                    untilEpochMs = block.blockedUntilEpochMs,
                )
            }
            return
        }

        // Skip intervention if user just passed a mindful delay or extended a session
        if (app.store.isTemporarilyAllowed(pkg, now)) return

        // 2. Check daily usage limit (reads cached snapshot — zero main-thread blocking)
        val rule = config.appRules[pkg]
        if (rule != null && rule.dailyLimitMinutes > 0 && PermissionUtils.hasUsageStats(this)) {
            val usedMs = app.appRepository.getTodayUsageCached()[pkg] ?: 0L
            if (usedMs >= rule.dailyLimitMinutes * 60_000L && now - lastInterventionMs > 1200L) {
                lastInterventionMs = now
                InterventionActivity.showReminder(
                    context = this,
                    packageName = pkg,
                    appLabel = app.appRepository.getAppLabel(pkg, config.renamedApps),
                    minutesUsed = (usedMs / 60_000L).toInt(),
                    isDailyLimit = true,
                )
                return
            }
        }

        // 3. Check mindful launch delay (works even when opened from recents/notifications)
        val delaySec = config.effectiveLaunchDelaySeconds(pkg)
        if (delaySec > 0 && now - lastInterventionMs > 1200L) {
            lastInterventionMs = now
            InterventionActivity.showLaunchDelay(
                context = this,
                packageName = pkg,
                appLabel = app.appRepository.getAppLabel(pkg, config.renamedApps),
                delaySeconds = delaySec,
                prompt = config.mindfulPromptText,
            )
        }
    }

    private fun checkActiveSessionReminder() {
        val pkg = currentForegroundPkg
        if (pkg.isBlank() || pkg == packageName) return
        val app = MinimalistApp.instance
        val config = app.store.config.value
        val now = System.currentTimeMillis()

        // 1. Check pre-committed session chosen in the mindful delay picker (e.g. 1/5/10/15 min)
        val committedDeadline = app.store.getCommittedSessionDeadline(pkg)
        if (committedDeadline != null && now >= committedDeadline) {
            app.store.clearCommittedSession(pkg)
            lastReminderCheckMs = now
            InterventionActivity.showReminder(
                context = this,
                packageName = pkg,
                appLabel = app.appRepository.getAppLabel(pkg, config.renamedApps),
                minutesUsed = ((now - sessionStartMs) / 60_000L).toInt().coerceAtLeast(1),
                isDailyLimit = false,
                isCommitted = true,
            )
            return
        }

        // 2. Otherwise check configured recurring in-app session reminder
        val rule = config.appRules[pkg] ?: return
        if (rule.sessionReminderMinutes <= 0) return
        if (app.store.isTemporarilyAllowed(pkg, now)) return

        val elapsedMin = ((now - sessionStartMs) / 60_000L).toInt()
        if (elapsedMin >= rule.sessionReminderMinutes && now - lastReminderCheckMs >= 60_000L) {
            lastReminderCheckMs = now
            InterventionActivity.showReminder(
                context = this,
                packageName = pkg,
                appLabel = app.appRepository.getAppLabel(pkg, config.renamedApps),
                minutesUsed = elapsedMin,
                isDailyLimit = false,
                isCommitted = false,
            )
        }
    }

    private fun checkBrowserUrlGuard(pkg: String) {
        val app = MinimalistApp.instance
        val config = app.store.config.value
        if (!config.shouldBlockWebsites()) return
        if (config.blockedDomains.isEmpty()) return
        if (browserUrlBarIds.none { it.startsWith("$pkg:") }) return

        val root: AccessibilityNodeInfo = rootInActiveWindow ?: return
        for (id in browserUrlBarIds) {
            if (!id.startsWith("$pkg:")) continue
            val nodes = runCatching { root.findAccessibilityNodeInfosByViewId(id) }.getOrNull()
            val text = nodes?.firstOrNull()?.text?.toString()?.lowercase() ?: continue
            val matchedDomain = config.blockedDomains.firstOrNull { raw ->
                val clean = raw.trim().lowercase().removePrefix("http://").removePrefix("https://")
                    .removePrefix("www.").substringBefore("/")
                clean.isNotBlank() && text.contains(clean)
            }
            if (matchedDomain != null) {
                InterventionActivity.showBlocked(
                    context = this,
                    packageName = pkg,
                    appLabel = matchedDomain,
                    reason = "Website blocked by Stillness",
                    untilEpochMs = 0L,
                )
                return
            }
        }
    }

    fun lockScreenNow(): Boolean = performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)

    companion object {
        @Volatile
        var instance: LauncherMonitorService? = null
            private set
    }
}
