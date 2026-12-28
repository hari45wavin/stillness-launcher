package com.personal.minimalistlauncher.data

import android.content.ComponentName
import android.os.UserHandle
import java.util.Calendar
import java.util.UUID

enum class ThemePreset(val label: String) {
    OLED_BLACK("OLED Black"),
    DARK_CHARCOAL("Charcoal"),
    WARM_PAPER("Warm Paper"),
    SOFT_SLATE("Soft Slate"),
    HIGH_CONTRAST("High Contrast"),
}

enum class TextAlignOption(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right"),
}

enum class FontOption(val label: String) {
    SANS("Sans Serif"),
    SERIF("Serif"),
    MONO("Monospace"),
}

enum class ClockStyle(val label: String) {
    HOUR_24("24-hour"),
    HOUR_12("12-hour"),
}

enum class ClockRingMode(val label: String) {
    BATTERY("Battery"),
    DAY_PROGRESS("Day Progress"),
    FOCUS_TIMER("Focus"),
}

/**
 * Unique identifier for an app across Personal and Work profiles.
 */
data class AppEntry(
    val key: String, // "$packageName|$userSerial"
    val packageName: String,
    val activityName: String,
    val originalLabel: String,
    val userHandle: UserHandle,
    val userSerial: Long,
    val isWorkProfile: Boolean,
) {
    val componentName: ComponentName
        get() = ComponentName(packageName, activityName)

    fun displayLabel(renamedApps: Map<String, String>): String =
        renamedApps[key]?.takeIf { it.isNotBlank() }
            ?: renamedApps[packageName]?.takeIf { it.isNotBlank() }
            ?: originalLabel
}

data class FolderDef(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val appKeys: List<String> = emptyList(),
)

data class AppRule(
    val packageName: String,
    val launchDelaySeconds: Int = 0,     // 0 = disabled; 5..60 mindful pause
    val sessionReminderMinutes: Int = 0, // 0 = disabled; prompt after N continuous minutes
    val dailyLimitMinutes: Int = 0,      // 0 = disabled; hard/soft block after N total min today
    val grayscaleEnabled: Boolean = false,
)

data class BlockSchedule(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val enabled: Boolean = true,
    val daysOfWeek: Set<Int> = setOf(
        Calendar.MONDAY,
        Calendar.TUESDAY,
        Calendar.WEDNESDAY,
        Calendar.THURSDAY,
        Calendar.FRIDAY,
    ),
    val startHour: Int = 9,
    val startMinute: Int = 0,
    val endHour: Int = 17,
    val endMinute: Int = 0,
    val blockedPackages: Set<String> = emptySet(),
    val enforceWebsiteBlock: Boolean = false,
) {
    fun isActiveNow(now: Calendar = Calendar.getInstance()): Boolean {
        if (!enabled) return false
        val start = startHour * 60 + startMinute
        val end = endHour * 60 + endMinute
        val current = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val today = now.get(Calendar.DAY_OF_WEEK)

        return if (start <= end) {
            today in daysOfWeek && current in start until end
        } else {
            // Overnight schedule (e.g. 22:00 -> 07:00)
            val yesterday = if (today == Calendar.SUNDAY) Calendar.SATURDAY else today - 1
            (today in daysOfWeek && current >= start) || (yesterday in daysOfWeek && current < end)
        }
    }

    fun formatTimeRange(): String =
        "%02d:%02d – %02d:%02d".format(startHour, startMinute, endHour, endMinute)
}

data class ActiveAppBlock(
    val packageName: String,
    val blockedUntilEpochMs: Long,
    val reason: String = "Manual block",
    val strictLock: Boolean = false,
) {
    fun isActive(nowMs: Long = System.currentTimeMillis()): Boolean = blockedUntilEpochMs > nowMs
}

data class FilteredNotification(
    val id: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val timestampMs: Long,
)

data class PomodoroState(
    val active: Boolean = false,
    val endEpochMs: Long = 0L,
    val durationMinutes: Int = 25,
    val blockedPackages: Set<String> = emptySet(),
) {
    fun isRunning(nowMs: Long = System.currentTimeMillis()): Boolean = active && endEpochMs > nowMs
}

data class LauncherConfig(
    // Appearance & Home
    val themePreset: ThemePreset = ThemePreset.OLED_BLACK,
    val autoThemeEnabled: Boolean = false,
    val textAlign: TextAlignOption = TextAlignOption.LEFT,
    val fontOption: FontOption = FontOption.SANS,
    val fontScale: Float = 1.0f,
    val clockStyle: ClockStyle = ClockStyle.HOUR_24,
    val clockRingMode: ClockRingMode = ClockRingMode.BATTERY,
    val showDate: Boolean = true,
    val showBattery: Boolean = true,
    val showClockRing: Boolean = true,
    val showScreenTimeOnHome: Boolean = true,
    val showCornerShortcuts: Boolean = true,
    val showUnreadFilteredCount: Boolean = true,
    val showWidgetsOnHome: Boolean = false,
    val accentHex: Long = 0xFFFFFFFF,

    // Behavior & Gestures
    val autoOpenKeyboardInDrawer: Boolean = true,
    val autoLaunchSingleMatch: Boolean = true,
    val showRecentAppsInDrawer: Boolean = true,
    val hideHiddenCount: Boolean = true,
    val doubleTapToLock: Boolean = true,
    val swipeDownNotifications: Boolean = true,
    val globalLaunchDelaySeconds: Int = 0,
    val mindfulPromptText: String = "Do you really need to open this right now?",
    val strictUnlockPhrase: String = "I choose to unblock intentionally",

    // Home Apps, Hidden, Renamed, Folders
    val favoriteKeys: List<String> = emptyList(),
    val hiddenKeys: Set<String> = emptySet(),
    val renamedApps: Map<String, String> = emptyMap(),
    val folders: List<FolderDef> = emptyList(),
    val phonePackage: String = "",
    val cameraPackage: String = "",

    // Digital Detox & Blocking
    val usageGuardEnabled: Boolean = true, // UPI/bank-safe UsageStats guard (no Accessibility required)
    val dailyGoalMinutes: Int = 240,
    val dumbPhoneUntilEpochMs: Long = 0L,
    val dumbPhoneEssentialPackages: Set<String> = DEFAULT_ESSENTIAL_PACKAGES,
    val appRules: Map<String, AppRule> = emptyMap(),
    val activeBlocks: Map<String, ActiveAppBlock> = emptyMap(),
    val schedules: List<BlockSchedule> = emptyList(),
    val pomodoro: PomodoroState = PomodoroState(),

    // Notification Filter
    val notificationFilterEnabled: Boolean = false,
    val filteredNotificationPackages: Set<String> = emptySet(),
    val allowUrgentKeywords: Boolean = true,

    // Monochrome / Grayscale
    val grayscaleManualEnabled: Boolean = false,

    // Website Blocker
    val websiteBlockEnabled: Boolean = false,
    val blockedDomains: Set<String> = setOf("reddit.com", "instagram.com", "x.com", "twitter.com"),

    // Widgets
    val widgetIds: List<Int> = emptyList(),
) {
    fun effectiveThemePreset(now: Calendar = Calendar.getInstance()): ThemePreset {
        if (!autoThemeEnabled) return themePreset
        val hour = now.get(Calendar.HOUR_OF_DAY)
        return if (hour in 7..18) ThemePreset.WARM_PAPER else ThemePreset.OLED_BLACK
    }

    fun isDumbPhoneActive(nowMs: Long = System.currentTimeMillis()): Boolean =
        dumbPhoneUntilEpochMs > nowMs

    fun hasActiveSchedule(nowCal: Calendar = Calendar.getInstance()): Boolean =
        schedules.any { it.isActiveNow(nowCal) }

    fun effectiveLaunchDelaySeconds(packageName: String): Int {
        val rule = appRules[packageName]
        return when {
            rule != null && rule.launchDelaySeconds > 0 -> rule.launchDelaySeconds
            globalLaunchDelaySeconds > 0 -> globalLaunchDelaySeconds
            else -> 0
        }
    }

    fun activeBlockFor(
        packageName: String,
        nowMs: Long = System.currentTimeMillis(),
        nowCal: Calendar = Calendar.getInstance(),
    ): ActiveAppBlock? {
        activeBlocks[packageName]?.takeIf { it.isActive(nowMs) }?.let { return it }
        if (isDumbPhoneActive(nowMs) &&
            packageName !in dumbPhoneEssentialPackages &&
            packageName != phonePackage &&
            packageName != cameraPackage
        ) {
            return ActiveAppBlock(
                packageName = packageName,
                blockedUntilEpochMs = dumbPhoneUntilEpochMs,
                reason = "Dumb Phone Mode active",
                strictLock = true,
            )
        }
        if (pomodoro.isRunning(nowMs) && packageName in pomodoro.blockedPackages) {
            return ActiveAppBlock(
                packageName = packageName,
                blockedUntilEpochMs = pomodoro.endEpochMs,
                reason = "Pomodoro focus session",
                strictLock = false,
            )
        }
        schedules.firstOrNull { it.isActiveNow(nowCal) && packageName in it.blockedPackages }?.let {
            return ActiveAppBlock(
                packageName = packageName,
                blockedUntilEpochMs = nowMs + 60_000L,
                reason = "Schedule: ${it.name} (${it.formatTimeRange()})",
                strictLock = false,
            )
        }
        return null
    }

    fun shouldBlockWebsites(nowCal: Calendar = Calendar.getInstance()): Boolean =
        websiteBlockEnabled || schedules.any { it.isActiveNow(nowCal) && it.enforceWebsiteBlock }

    companion object {
        val DEFAULT_ESSENTIAL_PACKAGES: Set<String> = setOf(
            "com.google.android.dialer",
            "com.android.dialer",
            "com.google.android.apps.messaging",
            "com.android.mms",
            "com.google.android.contacts",
            "com.android.contacts",
            "com.google.android.deskclock",
            "com.android.deskclock",
            "com.google.android.apps.maps",
            "com.google.android.calendar",
            "com.android.settings",
            "com.nothing.camera",
            "com.android.camera",
            "com.google.android.GoogleCamera",
            "com.whatsapp",
        )
    }
}
