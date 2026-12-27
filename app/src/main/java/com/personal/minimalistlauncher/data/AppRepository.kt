package com.personal.minimalistlauncher.data

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Process
import android.os.UserManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

data class AppUsageStat(
    val packageName: String,
    val label: String,
    val durationMs: Long,
)

data class UsageSnapshot(
    val totalMs: Long = 0L,
    val byPackage: Map<String, Long> = emptyMap(),
    val topUsage: List<AppUsageStat> = emptyList(),
    val updatedAtMs: Long = 0L,
)

class AppRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
    private val usageStatsManager =
        context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps.asStateFlow()

    private val ownPackage = context.packageName
    private val myUserHandle = Process.myUserHandle()
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cachedUsage = UsageSnapshot()

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String?, user: android.os.UserHandle?) {
            repoScope.launch { refreshSync() }
        }

        override fun onPackageAdded(packageName: String?, user: android.os.UserHandle?) {
            repoScope.launch { refreshSync() }
        }

        override fun onPackageChanged(packageName: String?, user: android.os.UserHandle?) {
            repoScope.launch { refreshSync() }
        }

        override fun onPackagesAvailable(
            packageNames: Array<out String>?,
            user: android.os.UserHandle?,
            replacing: Boolean,
        ) {
            repoScope.launch { refreshSync() }
        }

        override fun onPackagesUnavailable(
            packageNames: Array<out String>?,
            user: android.os.UserHandle?,
            replacing: Boolean,
        ) {
            repoScope.launch { refreshSync() }
        }
    }

    init {
        runCatching { launcherApps.registerCallback(callback) }
        // Populate asynchronously so Application.onCreate() never blocks cold start.
        repoScope.launch { refreshSync() }
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        refreshSync()
    }

    fun refreshSync() {
        val loaded = mutableListOf<AppEntry>()
        val profiles = runCatching { userManager.userProfiles }.getOrElse { listOf(myUserHandle) }

        for (profile in profiles) {
            val serial = runCatching { userManager.getSerialNumberForUser(profile) }.getOrDefault(0L)
            val isWork = profile != myUserHandle
            val activities = runCatching {
                launcherApps.getActivityList(null, profile)
            }.getOrDefault(emptyList())

            for (info in activities) {
                val pkg = info.applicationInfo.packageName
                if (pkg == ownPackage) continue
                val actName = info.name
                val label = info.label?.toString().orEmpty().ifBlank { pkg }
                val key = "$pkg|$serial"
                loaded.add(
                    AppEntry(
                        key = key,
                        packageName = pkg,
                        activityName = actName,
                        originalLabel = label,
                        userHandle = profile,
                        userSerial = serial,
                        isWorkProfile = isWork,
                    )
                )
            }
        }

        _apps.value = loaded
            .distinctBy { it.key }
            .sortedBy { it.originalLabel.lowercase() }
    }

    fun findByKey(key: String): AppEntry? = _apps.value.firstOrNull { it.key == key }

    fun findByPackage(packageName: String): AppEntry? =
        _apps.value.firstOrNull { it.packageName == packageName }

    fun getAppLabel(packageName: String, renamedApps: Map<String, String> = emptyMap()): String {
        val entry = findByPackage(packageName)
        if (entry != null) return entry.displayLabel(renamedApps)
        return runCatching {
            val appInfo = context.packageManager.getApplicationInfo(packageName, 0)
            context.packageManager.getApplicationLabel(appInfo).toString()
        }.getOrDefault(packageName)
    }

    fun launchDirect(entry: AppEntry): Boolean = runCatching {
        launcherApps.startMainActivity(entry.componentName, entry.userHandle, null, null)
        true
    }.getOrDefault(false)

    fun launchPackageDirect(packageName: String): Boolean {
        val entry = findByPackage(packageName)
        if (entry != null) return launchDirect(entry)
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openDialer(customPackage: String) {
        if (customPackage.isNotBlank() && launchPackageDirect(customPackage)) return
        val intent = Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openCamera(customPackage: String) {
        if (customPackage.isNotBlank() && launchPackageDirect(customPackage)) return
        val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openClock() {
        val alarmsIntent = Intent(AlarmClock.ACTION_SHOW_ALARMS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(alarmsIntent) }.isSuccess) return
        val fallbackPackages = listOf(
            "com.google.android.deskclock",
            "com.android.deskclock",
            "com.sec.android.app.clockpackage",
        )
        fallbackPackages.firstOrNull { launchPackageDirect(it) }
    }

    fun openAppInfo(entry: AppEntry) {
        runCatching {
            launcherApps.startAppDetailsActivity(entry.componentName, entry.userHandle, null, null)
        }.onFailure {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", entry.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    fun uninstallApp(entry: AppEntry) {
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = Uri.fromParts("package", entry.packageName, null)
            putExtra(Intent.EXTRA_USER, entry.userHandle)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun getTodayUsageByPackage(): Map<String, Long> {
        val usm = usageStatsManager ?: return emptyMap()
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        val end = System.currentTimeMillis()
        if (end <= start) return emptyMap()

        // Use exact UsageEvents since midnight rather than INTERVAL_DAILY rolling buckets
        // (which can include sessions from the previous day and overcount screen time).
        val events = runCatching { usm.queryEvents(start, end) }.getOrNull() ?: return emptyMap()
        val event = android.app.usage.UsageEvents.Event()
        val activeStart = mutableMapOf<String, Long>()
        val totals = mutableMapOf<String, Long>()

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            val ts = event.timeStamp
            when (event.eventType) {
                android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED -> {
                    activeStart[pkg] = ts
                }
                android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED,
                android.app.usage.UsageEvents.Event.ACTIVITY_STOPPED -> {
                    val began = activeStart.remove(pkg) ?: continue
                    if (ts > began && pkg != ownPackage) {
                        totals[pkg] = (totals[pkg] ?: 0L) + (ts - began)
                    }
                }
                android.app.usage.UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                android.app.usage.UsageEvents.Event.KEYGUARD_SHOWN -> {
                    // Close any open foreground sessions when screen turns off / locks
                    activeStart.forEach { (openPkg, began) ->
                        if (ts > began && openPkg != ownPackage) {
                            totals[openPkg] = (totals[openPkg] ?: 0L) + (ts - began)
                        }
                    }
                    activeStart.clear()
                }
            }
        }

        // Ignore negligible (<1s) blips and return clean per-package totals
        return totals.filterValues { it >= 1_000L }
    }

    fun getTodayUsageCached(): Map<String, Long> = cachedUsage.byPackage

    /**
     * Runs a single UsageEvents scan on Dispatchers.IO and caches total + top apps
     * so UI ticks and background guards never double-scan or block the main thread.
     */
    suspend fun refreshUsageSnapshot(
        renamedApps: Map<String, String> = emptyMap(),
        limit: Int = 8,
        force: Boolean = false,
    ): UsageSnapshot = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force && cachedUsage.updatedAtMs > 0L && now - cachedUsage.updatedAtMs < 25_000L) {
            return@withContext cachedUsage
        }
        val byPkg = getTodayUsageByPackage()
        val top = byPkg.entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { (pkg, ms) ->
                AppUsageStat(
                    packageName = pkg,
                    label = getAppLabel(pkg, renamedApps),
                    durationMs = ms,
                )
            }
        val snap = UsageSnapshot(
            totalMs = byPkg.values.sum(),
            byPackage = byPkg,
            topUsage = top,
            updatedAtMs = now,
        )
        cachedUsage = snap
        snap
    }

    fun getTodayTotalScreenTimeMs(): Long = cachedUsage.totalMs

    fun getTopUsageToday(
        limit: Int = 8,
        renamedApps: Map<String, String> = emptyMap(),
    ): List<AppUsageStat> = cachedUsage.topUsage.take(limit)

    fun formatDuration(ms: Long): String {
        val totalMinutes = (ms / 60_000L).toInt()
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
            hours > 0 -> "${hours}h"
            totalMinutes > 0 -> "${totalMinutes}m"
            else -> "<1m"
        }
    }
}
