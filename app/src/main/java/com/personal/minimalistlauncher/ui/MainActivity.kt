package com.personal.minimalistlauncher.ui

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.absoluteValue
import com.personal.minimalistlauncher.MinimalistApp
import com.personal.minimalistlauncher.data.ActiveAppBlock
import com.personal.minimalistlauncher.data.AppEntry
import com.personal.minimalistlauncher.data.AppUsageStat
import com.personal.minimalistlauncher.service.GrayscaleController
import com.personal.minimalistlauncher.service.LauncherMonitorService
import com.personal.minimalistlauncher.service.PermissionUtils
import com.personal.minimalistlauncher.service.UsageGuardService
import com.personal.minimalistlauncher.service.WebsiteFilterVpnService
import com.personal.minimalistlauncher.ui.theme.StillnessTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var appWidgetHost: AppWidgetHost
    private lateinit var appWidgetManager: AppWidgetManager
    private var pendingWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    private val pickWidgetLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val widgetId = result.data?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            pendingWidgetId,
        ) ?: pendingWidgetId
        if (result.resultCode == Activity.RESULT_OK && widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val info = appWidgetManager.getAppWidgetInfo(widgetId)
            if (info?.configure != null) {
                val cfgIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
                    component = info.configure
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                }
                configureWidgetLauncher.launch(cfgIntent)
            } else {
                saveWidgetId(widgetId)
            }
        } else if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            appWidgetHost.deleteAppWidgetId(widgetId)
        }
        pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    }

    private val configureWidgetLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val widgetId = result.data?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            pendingWidgetId,
        ) ?: pendingWidgetId
        if (result.resultCode == Activity.RESULT_OK && widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            saveWidgetId(widgetId)
        } else if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            appWidgetHost.deleteAppWidgetId(widgetId)
        }
        pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    }

    private fun saveWidgetId(widgetId: Int) {
        MinimalistApp.instance.store.update { cfg ->
            if (widgetId in cfg.widgetIds) cfg else cfg.copy(widgetIds = cfg.widgetIds + widgetId)
        }
    }

    private fun startAddWidgetFlow() {
        val id = appWidgetHost.allocateAppWidgetId()
        pendingWidgetId = id
        val pickIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_PICK).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        }
        pickWidgetLauncher.launch(pickIntent)
    }

    private fun removeWidget(widgetId: Int) {
        appWidgetHost.deleteAppWidgetId(widgetId)
        MinimalistApp.instance.store.update { cfg ->
            cfg.copy(widgetIds = cfg.widgetIds.filterNot { it == widgetId })
        }
    }

    override fun onStart() {
        super.onStart()
        runCatching { appWidgetHost.startListening() }
        // Keep UPI-safe UsageStats guard running when enabled and Accessibility is off.
        val cfg = MinimalistApp.instance.store.config.value
        if (cfg.usageGuardEnabled && PermissionUtils.hasUsageStats(this) &&
            !PermissionUtils.isAccessibilityEnabled(this)
        ) {
            UsageGuardService.start(this)
        }
    }

    override fun onStop() {
        runCatching { appWidgetHost.stopListening() }
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        appWidgetManager = AppWidgetManager.getInstance(this)
        appWidgetHost = AppWidgetHost(this, WIDGET_HOST_ID)

        val app = MinimalistApp.instance

        setContent {
            val config by app.store.config.collectAsState()
            val apps by app.appRepository.apps.collectAsState()
            val notifications by app.store.notifications.collectAsState()

            val vpnPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode == Activity.RESULT_OK) {
                    WebsiteFilterVpnService.start(this)
                    app.store.update { it.copy(websiteBlockEnabled = true) }
                } else {
                    app.store.update { it.copy(websiteBlockEnabled = false) }
                    Toast.makeText(this, "VPN permission declined", Toast.LENGTH_SHORT).show()
                }
            }

            StillnessTheme(
                preset = config.effectiveThemePreset(),
                fontOption = config.fontOption,
                fontScale = config.fontScale,
            ) {
                LauncherRoot(
                    app = app,
                    appWidgetHost = appWidgetHost,
                    appWidgetManager = appWidgetManager,
                    config = config,
                    apps = apps,
                    notificationsCount = notifications.size,
                    notifications = notifications,
                    onToggleWebsiteBlock = { enable ->
                        if (enable) {
                            val prep = VpnService.prepare(this)
                            if (prep != null) {
                                vpnPermissionLauncher.launch(prep)
                            } else {
                                WebsiteFilterVpnService.start(this)
                                app.store.update { it.copy(websiteBlockEnabled = true) }
                            }
                        } else {
                            WebsiteFilterVpnService.stop(this)
                            app.store.update { it.copy(websiteBlockEnabled = false) }
                        }
                    },
                    onAddWidget = { startAddWidgetFlow() },
                    onRemoveWidget = { removeWidget(it) },
                    onDoubleTapLock = {
                        // Prefer Device Admin lock (UPI-safe, no Accessibility needed), falling back to Accessibility.
                        val locked = PermissionUtils.lockScreenViaAdmin(this) ||
                            LauncherMonitorService.instance?.lockScreenNow() == true
                        if (!locked) {
                            Toast.makeText(
                                this,
                                "Enable Double-tap Lock (Device Admin) in Settings → Permissions Hub",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                )
            }
        }
    }

    companion object {
        private const val WIDGET_HOST_ID = 1042
    }
}

@Composable
private fun LauncherRoot(
    app: MinimalistApp,
    appWidgetHost: AppWidgetHost,
    appWidgetManager: AppWidgetManager,
    config: com.personal.minimalistlauncher.data.LauncherConfig,
    apps: List<AppEntry>,
    notificationsCount: Int,
    notifications: List<com.personal.minimalistlauncher.data.FilteredNotification>,
    onToggleWebsiteBlock: (Boolean) -> Unit,
    onAddWidget: () -> Unit,
    onRemoveWidget: (Int) -> Unit,
    onDoubleTapLock: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    // Pages: 0 = Notification Inbox, 1 = Home, 2 = All Apps
    val pagerState = rememberPagerState(initialPage = 1, pageCount = { 3 })

    var showFocus by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showWidgets by remember { mutableStateOf(false) }
    var actionApp by remember { mutableStateOf<AppEntry?>(null) }

    var totalScreenTimeMs by remember { mutableStateOf(0L) }
    var topUsage by remember { mutableStateOf<List<AppUsageStat>>(emptyList()) }
    var quietDayStreak by remember { mutableStateOf(app.store.getQuietDayStreak()) }
    var recentAppKeys by remember { mutableStateOf(app.store.getRecentAppKeys(4)) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    LaunchedEffect(pagerState.settledPage) {
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
    }

    LaunchedEffect(config.renamedApps, config.dailyGoalMinutes) {
        while (true) {
            if (PermissionUtils.hasUsageStats(context)) {
                val snap = app.appRepository.refreshUsageSnapshot(config.renamedApps)
                totalScreenTimeMs = snap.totalMs
                topUsage = snap.topUsage
                quietDayStreak = app.store.updateQuietStreak(snap.totalMs, config.dailyGoalMinutes)
            }
            delay(30_000L)
        }
    }

    val screenTimeLabel = if (totalScreenTimeMs > 0L) {
        app.appRepository.formatDuration(totalScreenTimeMs)
    } else null

    val launchWithRules: (AppEntry) -> Unit = { entry ->
        val cfg = app.store.config.value
        val label = entry.displayLabel(cfg.renamedApps)
        val block = cfg.activeBlockFor(entry.packageName)
        when {
            block != null -> {
                InterventionActivity.showBlocked(
                    context = context,
                    packageName = entry.packageName,
                    appLabel = label,
                    reason = block.reason,
                    untilEpochMs = block.blockedUntilEpochMs,
                )
            }
            !app.store.isTemporarilyAllowed(entry.packageName) &&
                cfg.effectiveLaunchDelaySeconds(entry.packageName) > 0 -> {
                InterventionActivity.showLaunchDelay(
                    context = context,
                    packageName = entry.packageName,
                    appLabel = label,
                    delaySeconds = cfg.effectiveLaunchDelaySeconds(entry.packageName),
                    prompt = cfg.mindfulPromptText,
                )
            }
            else -> {
                app.store.recordAppLaunch(entry.packageName)
                app.store.recordRecentAppKey(entry.key)
                recentAppKeys = app.store.getRecentAppKeys(4)
                app.appRepository.launchDirect(entry)
                if (pagerState.currentPage == 2) {
                    scope.launch { pagerState.animateScrollToPage(1) }
                }
            }
        }
    }

    BackHandler(enabled = showFocus || showSettings || showWidgets || pagerState.currentPage != 1) {
        when {
            showWidgets -> showWidgets = false
            showSettings -> showSettings = false
            showFocus -> showFocus = false
            pagerState.currentPage != 1 -> scope.launch { pagerState.animateScrollToPage(1) }
        }
    }

    HorizontalPager(
        state = pagerState,
        beyondViewportPageCount = 1,
        modifier = Modifier.fillMaxSize(),
    ) { page ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // Read pager offset strictly inside graphicsLayer so swipes update on GPU
                    // without recomposing the entire page on every frame.
                    val signedOffset = (page - pagerState.currentPage) - pagerState.currentPageOffsetFraction
                    val pageOffset = signedOffset.absoluteValue.coerceIn(0f, 1f)
                    val scale = 0.94f + (1f - pageOffset) * 0.06f
                    scaleX = scale
                    scaleY = scale
                    alpha = 0.45f + (1f - pageOffset) * 0.55f
                    translationX = size.width * 0.08f * signedOffset
                },
        ) {
            when (page) {
            0 -> NotificationInboxScreen(
                config = config,
                apps = apps,
                notifications = notifications,
                onToggleFilterEnabled = { enabled ->
                    app.store.update { it.copy(notificationFilterEnabled = enabled) }
                },
                onToggleUrgentKeywords = { enabled ->
                    app.store.update { it.copy(allowUrgentKeywords = enabled) }
                },
                onUpdateFilteredPackages = { pkgs ->
                    app.store.update { it.copy(filteredNotificationPackages = pkgs) }
                },
                onOpenAppPackage = { pkg ->
                    val entry = app.appRepository.findByPackage(pkg)
                    if (entry != null) launchWithRules(entry)
                    else app.appRepository.launchPackageDirect(pkg)
                },
                onDismissNotification = { app.store.removeNotification(it) },
                onClearAll = { app.store.clearAllNotifications() },
                onBack = { scope.launch { pagerState.animateScrollToPage(1) } },
            )
            1 -> HomeScreen(
                config = config,
                apps = apps,
                screenTimeLabel = screenTimeLabel,
                filteredUnreadCount = notificationsCount,
                onLaunchApp = launchWithRules,
                onAppLongPress = { actionApp = it },
                onOpenDrawer = { scope.launch { pagerState.animateScrollToPage(2) } },
                onOpenNotifications = { scope.launch { pagerState.animateScrollToPage(0) } },
                onOpenFocus = { showFocus = true },
                onOpenSettings = { showSettings = true },
                onOpenPhone = { app.appRepository.openDialer(config.phonePackage) },
                onOpenCamera = { app.appRepository.openCamera(config.cameraPackage) },
                onOpenClock = { app.appRepository.openClock() },
                onSwipeDown = { PermissionUtils.expandNotificationShade(context) },
                onDoubleTapLock = onDoubleTapLock,
                widgetContent = if (config.widgetIds.isNotEmpty()) {
                    {
                        HostedWidgetsList(
                            widgetIds = config.widgetIds,
                            appWidgetHost = appWidgetHost,
                            appWidgetManager = appWidgetManager,
                        )
                    }
                } else null,
            )
            2 -> AppDrawerSheet(
                config = config,
                apps = apps,
                recentAppKeys = recentAppKeys,
                onLaunchApp = launchWithRules,
                onClose = { scope.launch { pagerState.animateScrollToPage(1) } },
                onAppLongPress = { actionApp = it },
                isActive = pagerState.currentPage == 2 && !pagerState.isScrollInProgress && !showFocus && !showSettings && !showWidgets,
            )
        }
        }
    }

    AnimatedVisibility(
        visible = showFocus,
        enter = slideInHorizontally(
            initialOffsetX = { -it / 3 },
            animationSpec = tween(240, easing = FastOutSlowInEasing),
        ) + fadeIn(tween(220)),
        exit = slideOutHorizontally(
            targetOffsetX = { -it / 3 },
            animationSpec = tween(200, easing = FastOutSlowInEasing),
        ) + fadeOut(tween(180)),
    ) {
        FocusDashboardScreen(
            config = config,
            apps = apps,
            totalScreenTimeLabel = screenTimeLabel ?: "0m",
            topUsage = topUsage,
            quietDayStreak = quietDayStreak,
            formatDuration = { app.appRepository.formatDuration(it) },
            onStartDumbPhone = { mins ->
                app.store.update {
                    it.copy(dumbPhoneUntilEpochMs = System.currentTimeMillis() + mins * 60_000L)
                }
            },
            onStopDumbPhone = {
                app.store.update { it.copy(dumbPhoneUntilEpochMs = 0L) }
            },
            onUpdateEssentials = { essentials ->
                app.store.update { it.copy(dumbPhoneEssentialPackages = essentials) }
            },
            onStartPomodoro = { mins, pkgs ->
                app.store.update {
                    it.copy(
                        pomodoro = it.pomodoro.copy(
                            active = true,
                            durationMinutes = mins,
                            endEpochMs = System.currentTimeMillis() + mins * 60_000L,
                            blockedPackages = pkgs,
                        )
                    )
                }
            },
            onStopPomodoro = {
                app.store.update { it.copy(pomodoro = it.pomodoro.copy(active = false, endEpochMs = 0L)) }
            },
            onAddBlock = { pkgs, mins, strict ->
                val until = System.currentTimeMillis() + mins * 60_000L
                app.store.update { cfg ->
                    val next = cfg.activeBlocks.toMutableMap()
                    pkgs.forEach { pkg ->
                        next[pkg] = ActiveAppBlock(
                            packageName = pkg,
                            blockedUntilEpochMs = until,
                            reason = if (strict) "30-day digital detox" else "Blocked by Stillness",
                            strictLock = strict,
                        )
                    }
                    cfg.copy(activeBlocks = next)
                }
            },
            onRemoveBlock = { pkg ->
                app.store.update { cfg -> cfg.copy(activeBlocks = cfg.activeBlocks - pkg) }
            },
            onSaveSchedule = { sched ->
                app.store.update { cfg ->
                    val exists = cfg.schedules.any { it.id == sched.id }
                    val list = if (exists) {
                        cfg.schedules.map { if (it.id == sched.id) sched else it }
                    } else {
                        cfg.schedules + sched
                    }
                    cfg.copy(schedules = list)
                }
            },
            onDeleteSchedule = { id ->
                app.store.update { cfg ->
                    cfg.copy(schedules = cfg.schedules.filterNot { it.id == id })
                }
            },
            onToggleGrayscale = { enabled ->
                app.store.update { it.copy(grayscaleManualEnabled = enabled) }
                if (!GrayscaleController.setEnabled(context, enabled) && enabled) {
                    Toast.makeText(
                        context,
                        "Grant WRITE_SECURE_SETTINGS via ADB to toggle system grayscale",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            },
            onToggleWebsiteBlock = onToggleWebsiteBlock,
            onAddDomain = { raw ->
                val clean = raw.trim().lowercase()
                    .removePrefix("http://").removePrefix("https://")
                    .removePrefix("www.").substringBefore("/")
                if (clean.isNotBlank()) {
                    app.store.update { it.copy(blockedDomains = it.blockedDomains + clean) }
                }
            },
            onRemoveDomain = { domain ->
                app.store.update { it.copy(blockedDomains = it.blockedDomains - domain) }
            },
            onBack = { showFocus = false },
        )
    }

    AnimatedVisibility(
        visible = showSettings,
        enter = slideInHorizontally(
            initialOffsetX = { it / 3 },
            animationSpec = tween(240, easing = FastOutSlowInEasing),
        ) + fadeIn(tween(220)),
        exit = slideOutHorizontally(
            targetOffsetX = { it / 3 },
            animationSpec = tween(200, easing = FastOutSlowInEasing),
        ) + fadeOut(tween(180)),
    ) {
        SettingsScreen(
            config = config,
            apps = apps,
            onUpdateConfig = { app.store.update(it) },
            onOpenWidgets = { showWidgets = true },
            onExportJson = { app.store.exportConfigJson() },
            onImportJson = { app.store.importConfigJson(it) },
            onBack = { showSettings = false },
        )
    }

    AnimatedVisibility(
        visible = showWidgets,
        enter = slideInVertically(
            initialOffsetY = { it / 4 },
            animationSpec = tween(240, easing = FastOutSlowInEasing),
        ) + fadeIn(tween(220)),
        exit = slideOutVertically(
            targetOffsetY = { it / 4 },
            animationSpec = tween(200, easing = FastOutSlowInEasing),
        ) + fadeOut(tween(180)),
    ) {
        WidgetsScreen(
            widgetIds = config.widgetIds,
            appWidgetHost = appWidgetHost,
            appWidgetManager = appWidgetManager,
            onAddWidget = onAddWidget,
            onRemoveWidget = onRemoveWidget,
            onBack = { showWidgets = false },
        )
    }

    actionApp?.let { target ->
        AppActionDialog(
            app = target,
            config = config,
            onDismiss = { actionApp = null },
            onLaunch = { launchWithRules(target) },
            onToggleFavorite = {
                app.store.update { cfg ->
                    val list = if (target.key in cfg.favoriteKeys) {
                        cfg.favoriteKeys - target.key
                    } else {
                        cfg.favoriteKeys + target.key
                    }
                    cfg.copy(favoriteKeys = list)
                }
            },
            onMoveFavorite = { delta ->
                app.store.update { cfg ->
                    val list = cfg.favoriteKeys.toMutableList()
                    val idx = list.indexOf(target.key)
                    val next = idx + delta
                    if (idx in list.indices && next in list.indices) {
                        val item = list.removeAt(idx)
                        list.add(next, item)
                    }
                    cfg.copy(favoriteKeys = list)
                }
            },
            onRename = { newName ->
                app.store.update { cfg ->
                    val map = cfg.renamedApps.toMutableMap()
                    if (newName.isBlank() || newName == target.originalLabel) {
                        map.remove(target.key)
                    } else {
                        map[target.key] = newName
                    }
                    cfg.copy(renamedApps = map)
                }
            },
            onToggleHidden = {
                app.store.update { cfg ->
                    val set = if (target.key in cfg.hiddenKeys) {
                        cfg.hiddenKeys - target.key
                    } else {
                        cfg.hiddenKeys + target.key
                    }
                    cfg.copy(hiddenKeys = set, favoriteKeys = cfg.favoriteKeys - target.key)
                }
            },
            onAssignFolder = { folderId ->
                app.store.update { cfg ->
                    cfg.copy(
                        folders = cfg.folders.map { f ->
                            if (f.id != folderId) f
                            else {
                                val next = if (target.key in f.appKeys) f.appKeys - target.key
                                else f.appKeys + target.key
                                f.copy(appKeys = next)
                            }
                        }
                    )
                }
            },
            onUpdateRule = { rule ->
                app.store.update { cfg ->
                    cfg.copy(appRules = cfg.appRules + (target.packageName to rule))
                }
            },
            onBlockForMinutes = { mins, strict ->
                val until = System.currentTimeMillis() + mins * 60_000L
                app.store.update { cfg ->
                    cfg.copy(
                        activeBlocks = cfg.activeBlocks + (
                            target.packageName to ActiveAppBlock(
                                packageName = target.packageName,
                                blockedUntilEpochMs = until,
                                reason = if (strict) "30-day digital detox" else "Blocked by Stillness",
                                strictLock = strict,
                            )
                        )
                    )
                }
            },
            onUnblock = {
                app.store.update { cfg ->
                    cfg.copy(activeBlocks = cfg.activeBlocks - target.packageName)
                }
            },
            onAppInfo = { app.appRepository.openAppInfo(target) },
            onUninstall = { app.appRepository.uninstallApp(target) },
        )
    }
}
