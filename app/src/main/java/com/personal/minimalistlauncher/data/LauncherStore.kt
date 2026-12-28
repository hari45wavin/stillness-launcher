package com.personal.minimalistlauncher.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

class LauncherStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<LauncherConfig> = _config.asStateFlow()

    private val _notifications = MutableStateFlow(loadNotifications())
    val notifications: StateFlow<List<FilteredNotification>> = _notifications.asStateFlow()

    // In-memory grace passes so users who complete a launch delay or extend a timer aren't re-interrupted immediately.
    @Volatile
    private var temporaryAllows: MutableMap<String, Long> = mutableMapOf()

    // Per-app pre-committed session deadlines chosen from the mindful delay picker (1m / 5m / 10m / 15m).
    @Volatile
    private var committedDeadlines: MutableMap<String, Long> = mutableMapOf()

    fun allowTemporarily(packageName: String, durationMs: Long) {
        temporaryAllows[packageName] = System.currentTimeMillis() + durationMs
    }

    fun isTemporarilyAllowed(packageName: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val until = temporaryAllows[packageName] ?: return false
        if (until <= nowMs) {
            temporaryAllows.remove(packageName)
            return false
        }
        return true
    }

    fun setCommittedSession(packageName: String, minutes: Int) {
        val durationMs = minutes * 60_000L
        val deadline = System.currentTimeMillis() + durationMs
        committedDeadlines[packageName] = deadline
        // Keep the launch-delay suppressed while the committed session is running
        temporaryAllows[packageName] = deadline
    }

    fun getCommittedSessionDeadline(packageName: String): Long? = committedDeadlines[packageName]

    fun clearCommittedSession(packageName: String) {
        committedDeadlines.remove(packageName)
        temporaryAllows.remove(packageName)
    }

    fun hasActiveCommittedSession(): Boolean = committedDeadlines.isNotEmpty()

    private fun todayKey(): String {
        val cal = java.util.Calendar.getInstance()
        return "%04d-%02d-%02d".format(
            cal.get(java.util.Calendar.YEAR),
            cal.get(java.util.Calendar.MONTH) + 1,
            cal.get(java.util.Calendar.DAY_OF_MONTH),
        )
    }

    /** Records an app launch for today's "Opened Nx today" mindful delay counter. */
    fun recordAppLaunch(packageName: String) {
        val today = todayKey()
        val storedDate = prefs.getString(KEY_LAUNCH_DATE, null)
        val obj = if (storedDate == today) {
            runCatching { JSONObject(prefs.getString(KEY_LAUNCH_COUNTS, "{}") ?: "{}") }
                .getOrElse { JSONObject() }
        } else {
            JSONObject()
        }
        obj.put(packageName, obj.optInt(packageName, 0) + 1)
        prefs.edit()
            .putString(KEY_LAUNCH_DATE, today)
            .putString(KEY_LAUNCH_COUNTS, obj.toString())
            .apply()
    }

    fun getTodayLaunchCount(packageName: String): Int {
        if (prefs.getString(KEY_LAUNCH_DATE, null) != todayKey()) return 0
        val raw = prefs.getString(KEY_LAUNCH_COUNTS, null) ?: return 0
        return runCatching { JSONObject(raw).optInt(packageName, 0) }.getOrDefault(0)
    }

    /** Tracks the most recently launched app keys for the quiet drawer shortcut row. */
    fun recordRecentAppKey(appKey: String) {
        val current = getRecentAppKeys(12).toMutableList()
        current.remove(appKey)
        current.add(0, appKey)
        val trimmed = current.take(8)
        prefs.edit().putString(KEY_RECENT_KEYS, JSONArray(trimmed).toString()).apply()
    }

    fun getRecentAppKeys(limit: Int = 4): List<String> {
        val raw = prefs.getString(KEY_RECENT_KEYS, null) ?: return emptyList()
        return runCatching { JSONArray(raw).toStringList().take(limit) }.getOrDefault(emptyList())
    }

    /**
     * Tracks quiet days under the user's daily screen-time goal.
     * On a new day, if the previous tracked day ended under goal, increments streak; otherwise resets.
     */
    fun updateQuietStreak(todayTotalMs: Long, goalMinutes: Int): Int {
        val today = todayKey()
        val lastDate = prefs.getString(KEY_STREAK_DATE, null)
        var streak = prefs.getInt(KEY_STREAK_COUNT, 0)
        val prevUnderGoal = prefs.getBoolean(KEY_STREAK_LAST_UNDER_GOAL, false)

        if (lastDate != null && lastDate != today) {
            streak = if (prevUnderGoal) streak + 1 else 0
            prefs.edit().putInt(KEY_STREAK_COUNT, streak).apply()
        }
        val underGoalToday = todayTotalMs <= goalMinutes * 60_000L
        prefs.edit()
            .putString(KEY_STREAK_DATE, today)
            .putBoolean(KEY_STREAK_LAST_UNDER_GOAL, underGoalToday)
            .apply()
        return streak
    }

    fun getQuietDayStreak(): Int = prefs.getInt(KEY_STREAK_COUNT, 0)

    fun update(transform: (LauncherConfig) -> LauncherConfig) {
        val next = transform(_config.value)
        _config.value = next
        saveConfig(next)
    }

    fun addFilteredNotification(item: FilteredNotification) {
        val current = _notifications.value.toMutableList()
        current.add(0, item)
        val trimmed = current.take(MAX_NOTIFICATIONS)
        _notifications.value = trimmed
        saveNotifications(trimmed)
    }

    fun removeNotification(id: String) {
        val next = _notifications.value.filterNot { it.id == id }
        _notifications.value = next
        saveNotifications(next)
    }

    fun clearNotificationsForPackage(packageName: String) {
        val next = _notifications.value.filterNot { it.packageName == packageName }
        _notifications.value = next
        saveNotifications(next)
    }

    fun clearAllNotifications() {
        _notifications.value = emptyList()
        saveNotifications(emptyList())
    }

    fun exportConfigJson(): String = serializeConfig(_config.value).toString(2)

    fun importConfigJson(rawJson: String): Result<Unit> = runCatching {
        val obj = JSONObject(rawJson)
        val parsed = deserializeConfig(obj)
        _config.value = parsed
        saveConfig(parsed)
    }

    private fun loadConfig(): LauncherConfig {
        val raw = prefs.getString(KEY_CONFIG, null) ?: return defaultConfig()
        return runCatching { deserializeConfig(JSONObject(raw)) }.getOrElse { defaultConfig() }
    }

    private fun saveConfig(config: LauncherConfig) {
        prefs.edit().putString(KEY_CONFIG, serializeConfig(config).toString()).apply()
    }

    private fun loadNotifications(): List<FilteredNotification> {
        val raw = prefs.getString(KEY_NOTIFICATIONS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        FilteredNotification(
                            id = o.optString("id"),
                            packageName = o.optString("packageName"),
                            appLabel = o.optString("appLabel"),
                            title = o.optString("title"),
                            text = o.optString("text"),
                            timestampMs = o.optLong("timestampMs"),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveNotifications(list: List<FilteredNotification>) {
        val arr = JSONArray()
        list.forEach { n ->
            arr.put(
                JSONObject().apply {
                    put("id", n.id)
                    put("packageName", n.packageName)
                    put("appLabel", n.appLabel)
                    put("title", n.title)
                    put("text", n.text)
                    put("timestampMs", n.timestampMs)
                }
            )
        }
        prefs.edit().putString(KEY_NOTIFICATIONS, arr.toString()).apply()
    }

    private fun defaultConfig(): LauncherConfig = LauncherConfig(
        schedules = listOf(
            BlockSchedule(
                id = "default_sleep",
                name = "Wind Down",
                enabled = false,
                daysOfWeek = setOf(1, 2, 3, 4, 5, 6, 7),
                startHour = 22,
                startMinute = 30,
                endHour = 7,
                endMinute = 0,
            ),
            BlockSchedule(
                id = "default_work",
                name = "Deep Work",
                enabled = false,
                daysOfWeek = setOf(2, 3, 4, 5, 6),
                startHour = 9,
                startMinute = 0,
                endHour = 12,
                endMinute = 30,
            ),
        ),
    )

    private fun serializeConfig(c: LauncherConfig): JSONObject = JSONObject().apply {
        put("themePreset", c.themePreset.name)
        put("autoThemeEnabled", c.autoThemeEnabled)
        put("textAlign", c.textAlign.name)
        put("fontOption", c.fontOption.name)
        put("fontScale", c.fontScale.toDouble())
        put("clockStyle", c.clockStyle.name)
        put("clockRingMode", c.clockRingMode.name)
        put("showDate", c.showDate)
        put("showBattery", c.showBattery)
        put("showClockRing", c.showClockRing)
        put("showScreenTimeOnHome", c.showScreenTimeOnHome)
        put("showCornerShortcuts", c.showCornerShortcuts)
        put("showUnreadFilteredCount", c.showUnreadFilteredCount)
        put("showWidgetsOnHome", c.showWidgetsOnHome)
        put("accentHex", c.accentHex)

        put("autoOpenKeyboardInDrawer", c.autoOpenKeyboardInDrawer)
        put("autoLaunchSingleMatch", c.autoLaunchSingleMatch)
        put("showRecentAppsInDrawer", c.showRecentAppsInDrawer)
        put("hideHiddenCount", c.hideHiddenCount)
        put("doubleTapToLock", c.doubleTapToLock)
        put("swipeDownNotifications", c.swipeDownNotifications)
        put("globalLaunchDelaySeconds", c.globalLaunchDelaySeconds)
        put("mindfulPromptText", c.mindfulPromptText)
        put("strictUnlockPhrase", c.strictUnlockPhrase)

        put("favoriteKeys", JSONArray(c.favoriteKeys))
        put("hiddenKeys", JSONArray(c.hiddenKeys.toList()))
        put("renamedApps", JSONObject().apply { c.renamedApps.forEach { (k, v) -> put(k, v) } })
        put("phonePackage", c.phonePackage)
        put("cameraPackage", c.cameraPackage)

        put("folders", JSONArray().apply {
            c.folders.forEach { f ->
                put(JSONObject().apply {
                    put("id", f.id)
                    put("name", f.name)
                    put("appKeys", JSONArray(f.appKeys))
                })
            }
        })

        put("usageGuardEnabled", c.usageGuardEnabled)
        put("dailyGoalMinutes", c.dailyGoalMinutes)
        put("dumbPhoneUntilEpochMs", c.dumbPhoneUntilEpochMs)
        put("dumbPhoneEssentialPackages", JSONArray(c.dumbPhoneEssentialPackages.toList()))
        put("appRules", JSONObject().apply {
            c.appRules.forEach { (pkg, rule) ->
                put(pkg, JSONObject().apply {
                    put("packageName", rule.packageName)
                    put("launchDelaySeconds", rule.launchDelaySeconds)
                    put("sessionReminderMinutes", rule.sessionReminderMinutes)
                    put("dailyLimitMinutes", rule.dailyLimitMinutes)
                    put("grayscaleEnabled", rule.grayscaleEnabled)
                })
            }
        })

        put("activeBlocks", JSONObject().apply {
            c.activeBlocks.forEach { (pkg, b) ->
                put(pkg, JSONObject().apply {
                    put("packageName", b.packageName)
                    put("blockedUntilEpochMs", b.blockedUntilEpochMs)
                    put("reason", b.reason)
                    put("strictLock", b.strictLock)
                })
            }
        })

        put("schedules", JSONArray().apply {
            c.schedules.forEach { s ->
                put(JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("enabled", s.enabled)
                    put("daysOfWeek", JSONArray(s.daysOfWeek.toList()))
                    put("startHour", s.startHour)
                    put("startMinute", s.startMinute)
                    put("endHour", s.endHour)
                    put("endMinute", s.endMinute)
                    put("blockedPackages", JSONArray(s.blockedPackages.toList()))
                    put("enforceWebsiteBlock", s.enforceWebsiteBlock)
                })
            }
        })

        put("pomodoro", JSONObject().apply {
            put("active", c.pomodoro.active)
            put("endEpochMs", c.pomodoro.endEpochMs)
            put("durationMinutes", c.pomodoro.durationMinutes)
            put("blockedPackages", JSONArray(c.pomodoro.blockedPackages.toList()))
        })

        put("notificationFilterEnabled", c.notificationFilterEnabled)
        put("filteredNotificationPackages", JSONArray(c.filteredNotificationPackages.toList()))
        put("allowUrgentKeywords", c.allowUrgentKeywords)

        put("grayscaleManualEnabled", c.grayscaleManualEnabled)
        put("websiteBlockEnabled", c.websiteBlockEnabled)
        put("blockedDomains", JSONArray(c.blockedDomains.toList()))
        put("widgetIds", JSONArray(c.widgetIds))
    }

    private fun deserializeConfig(o: JSONObject): LauncherConfig {
        val favorites = o.optJSONArray("favoriteKeys")?.toStringList() ?: emptyList()
        val hidden = o.optJSONArray("hiddenKeys")?.toStringList()?.toSet() ?: emptySet()
        val renamed = buildMap {
            o.optJSONObject("renamedApps")?.let { map ->
                val keys = map.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    put(k, map.optString(k))
                }
            }
        }
        val folders = buildList {
            o.optJSONArray("folders")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val f = arr.getJSONObject(i)
                    add(
                        FolderDef(
                            id = f.optString("id"),
                            name = f.optString("name"),
                            appKeys = f.optJSONArray("appKeys")?.toStringList() ?: emptyList(),
                        )
                    )
                }
            }
        }
        val rules = buildMap {
            o.optJSONObject("appRules")?.let { map ->
                val keys = map.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val r = map.getJSONObject(k)
                    put(
                        k,
                        AppRule(
                            packageName = r.optString("packageName", k),
                            launchDelaySeconds = r.optInt("launchDelaySeconds", 0),
                            sessionReminderMinutes = r.optInt("sessionReminderMinutes", 0),
                            dailyLimitMinutes = r.optInt("dailyLimitMinutes", 0),
                            grayscaleEnabled = r.optBoolean("grayscaleEnabled", false),
                        )
                    )
                }
            }
        }
        val blocks = buildMap {
            o.optJSONObject("activeBlocks")?.let { map ->
                val keys = map.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val b = map.getJSONObject(k)
                    val block = ActiveAppBlock(
                        packageName = b.optString("packageName", k),
                        blockedUntilEpochMs = b.optLong("blockedUntilEpochMs", 0L),
                        reason = b.optString("reason", "Manual block"),
                        strictLock = b.optBoolean("strictLock", false),
                    )
                    if (block.isActive()) put(k, block)
                }
            }
        }
        val schedules = buildList {
            o.optJSONArray("schedules")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val s = arr.getJSONObject(i)
                    add(
                        BlockSchedule(
                            id = s.optString("id"),
                            name = s.optString("name"),
                            enabled = s.optBoolean("enabled", true),
                            daysOfWeek = s.optJSONArray("daysOfWeek")?.toIntList()?.toSet()
                                ?: setOf(2, 3, 4, 5, 6),
                            startHour = s.optInt("startHour", 9),
                            startMinute = s.optInt("startMinute", 0),
                            endHour = s.optInt("endHour", 17),
                            endMinute = s.optInt("endMinute", 0),
                            blockedPackages = s.optJSONArray("blockedPackages")?.toStringList()
                                ?.toSet() ?: emptySet(),
                            enforceWebsiteBlock = s.optBoolean("enforceWebsiteBlock", false),
                        )
                    )
                }
            }
        }
        val pomoObj = o.optJSONObject("pomodoro")
        val pomo = if (pomoObj != null) {
            PomodoroState(
                active = pomoObj.optBoolean("active", false),
                endEpochMs = pomoObj.optLong("endEpochMs", 0L),
                durationMinutes = pomoObj.optInt("durationMinutes", 25),
                blockedPackages = pomoObj.optJSONArray("blockedPackages")?.toStringList()?.toSet()
                    ?: emptySet(),
            )
        } else {
            PomodoroState()
        }

        return LauncherConfig(
            themePreset = enumOrDefault(o.optString("themePreset"), ThemePreset.OLED_BLACK),
            autoThemeEnabled = o.optBoolean("autoThemeEnabled", false),
            textAlign = enumOrDefault(o.optString("textAlign"), TextAlignOption.LEFT),
            fontOption = enumOrDefault(o.optString("fontOption"), FontOption.SANS),
            fontScale = o.optDouble("fontScale", 1.0).toFloat().coerceIn(0.8f, 1.4f),
            clockStyle = enumOrDefault(o.optString("clockStyle"), ClockStyle.HOUR_24),
            clockRingMode = enumOrDefault(o.optString("clockRingMode"), ClockRingMode.BATTERY),
            showDate = o.optBoolean("showDate", true),
            showBattery = o.optBoolean("showBattery", true),
            showClockRing = o.optBoolean("showClockRing", true),
            showScreenTimeOnHome = o.optBoolean("showScreenTimeOnHome", true),
            showCornerShortcuts = o.optBoolean("showCornerShortcuts", true),
            showUnreadFilteredCount = o.optBoolean("showUnreadFilteredCount", true),
            showWidgetsOnHome = o.optBoolean("showWidgetsOnHome", false),
            accentHex = o.optLong("accentHex", 0xFFFFFFFF),
            autoOpenKeyboardInDrawer = o.optBoolean("autoOpenKeyboardInDrawer", true),
            autoLaunchSingleMatch = o.optBoolean("autoLaunchSingleMatch", true),
            showRecentAppsInDrawer = o.optBoolean("showRecentAppsInDrawer", true),
            hideHiddenCount = o.optBoolean("hideHiddenCount", true),
            doubleTapToLock = o.optBoolean("doubleTapToLock", true),
            swipeDownNotifications = o.optBoolean("swipeDownNotifications", true),
            globalLaunchDelaySeconds = o.optInt("globalLaunchDelaySeconds", 0),
            mindfulPromptText = o.optString(
                "mindfulPromptText",
                "Do you really need to open this right now?",
            ),
            strictUnlockPhrase = o.optString(
                "strictUnlockPhrase",
                "I choose to unblock intentionally",
            ),
            favoriteKeys = favorites,
            hiddenKeys = hidden,
            renamedApps = renamed,
            folders = folders,
            phonePackage = o.optString("phonePackage", ""),
            cameraPackage = o.optString("cameraPackage", ""),
            usageGuardEnabled = o.optBoolean("usageGuardEnabled", true),
            dailyGoalMinutes = o.optInt("dailyGoalMinutes", 240).coerceIn(30, 720),
            dumbPhoneUntilEpochMs = o.optLong("dumbPhoneUntilEpochMs", 0L),
            dumbPhoneEssentialPackages = o.optJSONArray("dumbPhoneEssentialPackages")
                ?.toStringList()?.toSet() ?: LauncherConfig.DEFAULT_ESSENTIAL_PACKAGES,
            appRules = rules,
            activeBlocks = blocks,
            schedules = schedules,
            pomodoro = pomo,
            notificationFilterEnabled = o.optBoolean("notificationFilterEnabled", false),
            filteredNotificationPackages = o.optJSONArray("filteredNotificationPackages")
                ?.toStringList()?.toSet() ?: emptySet(),
            allowUrgentKeywords = o.optBoolean("allowUrgentKeywords", true),
            grayscaleManualEnabled = o.optBoolean("grayscaleManualEnabled", false),
            websiteBlockEnabled = o.optBoolean("websiteBlockEnabled", false),
            blockedDomains = o.optJSONArray("blockedDomains")?.toStringList()?.toSet()
                ?: setOf("reddit.com", "instagram.com", "x.com", "twitter.com"),
            widgetIds = o.optJSONArray("widgetIds")?.toIntList() ?: emptyList(),
        )
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String, fallback: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: fallback

    private fun JSONArray.toStringList(): List<String> = buildList {
        for (i in 0 until length()) add(optString(i))
    }

    private fun JSONArray.toIntList(): List<Int> = buildList {
        for (i in 0 until length()) add(optInt(i))
    }

    companion object {
        private const val PREFS_NAME = "stillness_launcher_prefs"
        private const val KEY_CONFIG = "launcher_config_v1"
        private const val KEY_NOTIFICATIONS = "filtered_notifications_v1"
        private const val KEY_LAUNCH_DATE = "launch_counts_date_v1"
        private const val KEY_LAUNCH_COUNTS = "launch_counts_map_v1"
        private const val KEY_RECENT_KEYS = "recent_app_keys_v1"
        private const val KEY_STREAK_DATE = "quiet_streak_date_v1"
        private const val KEY_STREAK_COUNT = "quiet_streak_count_v1"
        private const val KEY_STREAK_LAST_UNDER_GOAL = "quiet_streak_last_under_v1"
        private const val MAX_NOTIFICATIONS = 150
    }
}
