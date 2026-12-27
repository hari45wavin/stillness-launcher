package com.personal.minimalistlauncher.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.view.inputmethod.InputMethodManager
import com.personal.minimalistlauncher.MinimalistApp
import com.personal.minimalistlauncher.ui.InterventionActivity
import com.personal.minimalistlauncher.ui.MainActivity

/**
 * UPI- and banking-safe foreground monitor powered strictly by UsageStatsManager.
 * Enforces app blocking, schedules, Pomodoro, launch delays, committed session reminders,
 * daily usage limits, and debounced per-app grayscale WITHOUT enabling AccessibilityService.
 */
class UsageGuardService : Service() {
    private var workerThread: HandlerThread? = null
    private var workerHandler: Handler? = null
    private var usageStatsManager: UsageStatsManager? = null
    private var powerManager: PowerManager? = null

    private var currentForegroundPkg: String = ""
    private var sessionStartMs: Long = 0L
    private var lastReminderCheckMs: Long = 0L
    private var lastInterventionMs: Long = 0L
    private var lastGrayscaleApplied: Boolean? = null
    private var pendingGrayscaleTarget: Boolean? = null
    private var lastImeRefreshMs: Long = 0L
    private var cachedImePackages: Set<String> = emptySet()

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

    private val applyGrayscaleRunnable = Runnable {
        val target = pendingGrayscaleTarget ?: return@Runnable
        pendingGrayscaleTarget = null
        if (!GrayscaleController.isSupported(this)) return@Runnable
        if (GrayscaleController.isEnabled(this) != target) {
            GrayscaleController.setEnabled(this, target)
        }
        lastGrayscaleApplied = target
    }

    private val pollRunnable = object : Runnable {
        override fun run() {
            val interactive = powerManager?.isInteractive != false
            if (interactive && PermissionUtils.hasUsageStats(this@UsageGuardService)) {
                runCatching { tickForeground() }
                workerHandler?.postDelayed(this, POLL_ACTIVE_MS)
            } else {
                // Sleep lightly when screen is off to save battery
                workerHandler?.postDelayed(this, POLL_IDLE_MS)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
        powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        lastGrayscaleApplied = GrayscaleController.isEnabled(this)
        refreshImePackages()

        workerThread = HandlerThread("StillnessUsageGuard").apply { start() }
        workerHandler = Handler(workerThread!!.looper)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForegroundNotification()
        isRunning = true
        workerHandler?.removeCallbacks(pollRunnable)
        workerHandler?.post(pollRunnable)
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        workerHandler?.removeCallbacksAndMessages(null)
        workerThread?.quitSafely()
        workerThread = null
        workerHandler = null
        super.onDestroy()
    }

    private fun startForegroundNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "UPI-Safe Focus Guard",
                NotificationManager.IMPORTANCE_MIN,
            )
        )
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Stillness Focus Guard active")
            .setContentText("Using Usage Access (no Accessibility — UPI/bank safe)")
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()
        startForeground(NOTIF_ID, notification)
    }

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
        workerHandler?.removeCallbacks(applyGrayscaleRunnable)
        pendingGrayscaleTarget = wantsGrayscale
        workerHandler?.postDelayed(applyGrayscaleRunnable, 350L)
    }

    private fun detectForegroundPackage(now: Long): String? {
        val usm = usageStatsManager ?: return null
        val events = runCatching { usm.queryEvents(now - 10_000L, now) }.getOrNull() ?: return null
        val ev = UsageEvents.Event()
        var latestPkg: String? = null
        var latestTs = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(ev)
            if (ev.eventType == UsageEvents.Event.ACTIVITY_RESUMED && ev.timeStamp >= latestTs) {
                val p = ev.packageName ?: continue
                if (p in transientSystemPackages) continue
                latestPkg = p
                latestTs = ev.timeStamp
            }
        }
        return latestPkg
    }

    private fun tickForeground() {
        // Avoid double-firing if AccessibilityService is also actively enabled.
        if (LauncherMonitorService.instance != null) return

        val app = MinimalistApp.instance
        val config = app.store.config.value
        val now = System.currentTimeMillis()
        refreshImePackages()

        val detected = detectForegroundPackage(now)
        if (detected != null && detected !in cachedImePackages) {
            if (detected == packageName) {
                currentForegroundPkg = packageName
                scheduleGrayscale(config.grayscaleManualEnabled)
                return
            }
            if (detected != currentForegroundPkg) {
                currentForegroundPkg = detected
                sessionStartMs = now
                lastReminderCheckMs = now
                onAppEntered(detected, now)
            }
        }

        val activePkg = currentForegroundPkg
        if (activePkg.isBlank() || activePkg == packageName) return

        // Committed session deadline check (1m / 5m / 10m / 15m from launch delay picker)
        val committedDeadline = app.store.getCommittedSessionDeadline(activePkg)
        if (committedDeadline != null && now >= committedDeadline) {
            app.store.clearCommittedSession(activePkg)
            lastReminderCheckMs = now
            InterventionActivity.showReminder(
                context = this,
                packageName = activePkg,
                appLabel = app.appRepository.getAppLabel(activePkg, config.renamedApps),
                minutesUsed = ((now - sessionStartMs) / 60_000L).toInt().coerceAtLeast(1),
                isDailyLimit = false,
                isCommitted = true,
            )
            return
        }

        // Configured recurring in-app session reminder
        val rule = config.appRules[activePkg] ?: return
        if (rule.sessionReminderMinutes > 0 && !app.store.isTemporarilyAllowed(activePkg, now)) {
            val elapsedMin = ((now - sessionStartMs) / 60_000L).toInt()
            if (elapsedMin >= rule.sessionReminderMinutes && now - lastReminderCheckMs >= 60_000L) {
                lastReminderCheckMs = now
                InterventionActivity.showReminder(
                    context = this,
                    packageName = activePkg,
                    appLabel = app.appRepository.getAppLabel(activePkg, config.renamedApps),
                    minutesUsed = elapsedMin,
                    isDailyLimit = false,
                    isCommitted = false,
                )
            }
        }
    }

    private fun onAppEntered(pkg: String, now: Long) {
        val app = MinimalistApp.instance
        val config = app.store.config.value

        val wantsGrayscale = config.grayscaleManualEnabled ||
            (config.appRules[pkg]?.grayscaleEnabled == true)
        scheduleGrayscale(wantsGrayscale)

        // 1. Active block / schedule / Pomodoro
        val block = config.activeBlockFor(pkg, now)
        if (block != null && now - lastInterventionMs > 800L) {
            lastInterventionMs = now
            InterventionActivity.showBlocked(
                context = this,
                packageName = pkg,
                appLabel = app.appRepository.getAppLabel(pkg, config.renamedApps),
                reason = block.reason,
                untilEpochMs = block.blockedUntilEpochMs,
            )
            return
        }

        if (app.store.isTemporarilyAllowed(pkg, now)) return

        // 2. Daily limit (reads cached snapshot — zero main-thread blocking)
        val rule = config.appRules[pkg]
        if (rule != null && rule.dailyLimitMinutes > 0) {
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

        // 3. Mindful launch delay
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

    companion object {
        const val ACTION_START = "com.personal.minimalistlauncher.guard.START"
        const val ACTION_STOP = "com.personal.minimalistlauncher.guard.STOP"
        private const val CHANNEL_ID = "stillness_usage_guard_channel"
        private const val NOTIF_ID = 4202
        private const val POLL_ACTIVE_MS = 1_000L
        private const val POLL_IDLE_MS = 5_000L

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            if (!PermissionUtils.hasUsageStats(context)) return
            val intent = Intent(context, UsageGuardService::class.java).apply {
                action = ACTION_START
            }
            runCatching { context.startForegroundService(intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, UsageGuardService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
