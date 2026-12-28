package com.personal.minimalistlauncher.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.personal.minimalistlauncher.data.AppEntry
import com.personal.minimalistlauncher.data.ClockStyle
import com.personal.minimalistlauncher.data.FolderDef
import com.personal.minimalistlauncher.data.FontOption
import com.personal.minimalistlauncher.data.LauncherConfig
import com.personal.minimalistlauncher.data.TextAlignOption
import com.personal.minimalistlauncher.data.ThemePreset
import com.personal.minimalistlauncher.service.PermissionUtils
import com.personal.minimalistlauncher.ui.components.MinimalRow
import com.personal.minimalistlauncher.ui.components.MinimalToggleRow
import com.personal.minimalistlauncher.ui.components.MultiAppPickerDialog
import com.personal.minimalistlauncher.ui.components.PillButton
import com.personal.minimalistlauncher.ui.components.SectionHeader
import com.personal.minimalistlauncher.ui.components.SubtleDivider
import com.personal.minimalistlauncher.ui.components.TextInputDialog
import com.personal.minimalistlauncher.ui.theme.LocalStillnessPalette

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    config: LauncherConfig,
    apps: List<AppEntry>,
    onUpdateConfig: ((LauncherConfig) -> LauncherConfig) -> Unit,
    onOpenWidgets: () -> Unit,
    onExportJson: () -> String,
    onImportJson: (String) -> Result<Unit>,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val p = LocalStillnessPalette.current

    var showCreateFolder by remember { mutableStateOf(false) }
    var editingFolder by remember { mutableStateOf<FolderDef?>(null) }
    var showPromptEditor by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }

    if (showCreateFolder) {
        TextInputDialog(
            title = "Create Folder",
            placeholder = "e.g. Work, Finance, Transit",
            confirmLabel = "Create",
            onDismiss = { showCreateFolder = false },
            onConfirm = { name ->
                if (name.isNotBlank()) {
                    val folder = FolderDef(name = name)
                    onUpdateConfig { it.copy(folders = it.folders + folder) }
                    editingFolder = folder
                }
                showCreateFolder = false
            },
        )
    }

    editingFolder?.let { folder ->
        MultiAppPickerDialog(
            title = "Apps in ${folder.name}",
            apps = apps,
            renamedApps = config.renamedApps,
            initiallySelected = folder.appKeys.toSet(),
            useKeysInsteadOfPackages = true,
            onDismiss = { editingFolder = null },
            onConfirm = { selected ->
                onUpdateConfig { cfg ->
                    cfg.copy(
                        folders = cfg.folders.map {
                            if (it.id == folder.id) it.copy(appKeys = selected.toList()) else it
                        }
                    )
                }
                editingFolder = null
            },
        )
    }

    if (showPromptEditor) {
        TextInputDialog(
            title = "Mindful Pause Prompt",
            initialValue = config.mindfulPromptText,
            placeholder = "Do you really need to open this?",
            onDismiss = { showPromptEditor = false },
            onConfirm = { text ->
                if (text.isNotBlank()) {
                    onUpdateConfig { it.copy(mindfulPromptText = text) }
                }
                showPromptEditor = false
            },
        )
    }

    if (showImportDialog) {
        TextInputDialog(
            title = "Import Backup JSON",
            placeholder = "Paste exported JSON here",
            confirmLabel = "Restore",
            onDismiss = { showImportDialog = false },
            onConfirm = { raw ->
                val res = onImportJson(raw)
                val msg = if (res.isSuccess) "Backup restored" else "Invalid JSON backup"
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                showImportDialog = false
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Settings", style = MaterialTheme.typography.titleLarge, color = p.textPrimary)
            Text(
                text = "Home",
                style = MaterialTheme.typography.labelLarge,
                color = p.textSecondary,
                modifier = Modifier.clickable(onClick = onBack),
            )
        }

        LazyColumn(modifier = Modifier.weight(1f)) {
            // Permissions Hub
            item {
                SectionHeader("Permissions & Setup Hub")
                MinimalRow(
                    title = "Default Home Launcher",
                    subtitle = "Replace your standard colorful grid",
                    trailingText = if (PermissionUtils.isDefaultLauncher(context)) "SET" else "SETUP",
                    onClick = { PermissionUtils.openHomeSettings(context) },
                )
                MinimalRow(
                    title = "UPI-Safe Focus Guard (Usage Access)",
                    subtitle = "Blocking, delays, reminders & per-app grayscale — NO Accessibility, keeps UPI/banks working",
                    trailingText = when {
                        !PermissionUtils.hasUsageStats(context) -> "SETUP"
                        config.usageGuardEnabled -> "ON"
                        else -> "OFF"
                    },
                    onClick = {
                        if (!PermissionUtils.hasUsageStats(context)) {
                            PermissionUtils.openUsageAccessSettings(context)
                        } else {
                            val next = !config.usageGuardEnabled
                            onUpdateConfig { it.copy(usageGuardEnabled = next) }
                            if (next) {
                                com.personal.minimalistlauncher.service.UsageGuardService.start(context)
                            } else {
                                com.personal.minimalistlauncher.service.UsageGuardService.stop(context)
                            }
                        }
                    },
                )
                MinimalRow(
                    title = "Double-tap Lock (Device Admin)",
                    subtitle = "Locks screen on double-tap without Accessibility (UPI/bank safe)",
                    trailingText = if (PermissionUtils.isDeviceAdminEnabled(context)) "ON" else "SETUP",
                    onClick = { PermissionUtils.openDeviceAdminSettings(context) },
                )
                MinimalRow(
                    title = "Accessibility Guard (Optional)",
                    subtitle = "Only needed for browser URL guard — some UPI & bank apps block Accessibility",
                    trailingText = if (PermissionUtils.isAccessibilityEnabled(context)) "ON" else "OPTIONAL",
                    onClick = { PermissionUtils.openAccessibilitySettings(context) },
                )
                MinimalRow(
                    title = "Notification Filter Access",
                    subtitle = "Silence distracting notifications into the quiet inbox",
                    trailingText = if (PermissionUtils.isNotificationListenerEnabled(context)) "ON" else "SETUP",
                    onClick = { PermissionUtils.openNotificationListenerSettings(context) },
                )
                MinimalRow(
                    title = "Grayscale Secure Setting",
                    subtitle = if (PermissionUtils.hasWriteSecureSettings(context)) {
                        "Granted via ADB · Quick Settings tiles available (Grayscale & Dumb Phone)"
                    } else {
                        "Tap to copy: ${PermissionUtils.adbGrantGrayscaleCommand(context)}"
                    },
                    trailingText = if (PermissionUtils.hasWriteSecureSettings(context)) "ON" else "COPY",
                    onClick = {
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText("adb", PermissionUtils.adbGrantGrayscaleCommand(context)))
                        Toast.makeText(context, "Copied ADB command", Toast.LENGTH_SHORT).show()
                    },
                )
                SubtleDivider()
            }

            // Appearance & Theme
            item {
                SectionHeader("Theme & Typography")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemePreset.entries.forEach { preset ->
                        PillButton(
                            text = preset.label,
                            selected = config.themePreset == preset,
                            onClick = { onUpdateConfig { it.copy(themePreset = preset) } },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FontOption.entries.forEach { font ->
                        PillButton(
                            text = font.label,
                            selected = config.fontOption == font,
                            onClick = { onUpdateConfig { it.copy(fontOption = font) } },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextAlignOption.entries.forEach { align ->
                        PillButton(
                            text = align.label,
                            selected = config.textAlign == align,
                            onClick = { onUpdateConfig { it.copy(textAlign = align) } },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.9f to "Small", 1.0f to "Normal", 1.15f to "Large", 1.3f to "XL").forEach { (s, label) ->
                        PillButton(
                            text = label,
                            selected = kotlin.math.abs(config.fontScale - s) < 0.04f,
                            onClick = { onUpdateConfig { it.copy(fontScale = s) } },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ClockStyle.entries.forEach { style ->
                        PillButton(
                            text = style.label,
                            selected = config.clockStyle == style,
                            onClick = { onUpdateConfig { it.copy(clockStyle = style) } },
                        )
                    }
                }
                SubtleDivider()
            }

            // Home Display & Widgets
            item {
                SectionHeader("Home Screen")
                MinimalToggleRow("Show date", checked = config.showDate, onCheckedChange = { v ->
                    onUpdateConfig { it.copy(showDate = v) }
                })
                MinimalToggleRow("Show circular clock ring", checked = config.showClockRing, onCheckedChange = { v ->
                    onUpdateConfig { it.copy(showClockRing = v) }
                })
                if (config.showClockRing) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.personal.minimalistlauncher.data.ClockRingMode.entries.forEach { mode ->
                            PillButton(
                                text = mode.label,
                                selected = config.clockRingMode == mode,
                                onClick = { onUpdateConfig { it.copy(clockRingMode = mode) } },
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                MinimalToggleRow(
                    "Auto day/night theme",
                    subtitle = "Warm Paper 07:00–19:00 · OLED Black at night",
                    checked = config.autoThemeEnabled,
                    onCheckedChange = { v -> onUpdateConfig { it.copy(autoThemeEnabled = v) } },
                )
                MinimalToggleRow("Show battery %", checked = config.showBattery, onCheckedChange = { v ->
                    onUpdateConfig { it.copy(showBattery = v) }
                })
                MinimalToggleRow("Show screen time", checked = config.showScreenTimeOnHome, onCheckedChange = { v ->
                    onUpdateConfig { it.copy(showScreenTimeOnHome = v) }
                })
                MinimalToggleRow("Show corner Phone & Camera", checked = config.showCornerShortcuts, onCheckedChange = { v ->
                    onUpdateConfig { it.copy(showCornerShortcuts = v) }
                })
                MinimalToggleRow("Show filtered notification count", checked = config.showUnreadFilteredCount, onCheckedChange = { v ->
                    onUpdateConfig { it.copy(showUnreadFilteredCount = v) }
                })
                MinimalToggleRow("Show widgets on Home", checked = config.showWidgetsOnHome, onCheckedChange = { v ->
                    onUpdateConfig { it.copy(showWidgetsOnHome = v) }
                })
                MinimalRow(
                    title = "Manage Widgets",
                    subtitle = "${config.widgetIds.size} embedded",
                    trailingText = "OPEN",
                    onClick = onOpenWidgets,
                )
                SubtleDivider()
            }

            // Gestures & Mindful Delay
            item {
                SectionHeader("Behavior & Gestures")
                MinimalToggleRow("Auto-open keyboard in drawer", checked = config.autoOpenKeyboardInDrawer, onCheckedChange = { v ->
                    onUpdateConfig { it.copy(autoOpenKeyboardInDrawer = v) }
                })
                MinimalToggleRow("Auto-launch single search match", checked = config.autoLaunchSingleMatch, onCheckedChange = { v ->
                    onUpdateConfig { it.copy(autoLaunchSingleMatch = v) }
                })
                MinimalToggleRow("Show recent apps in drawer", checked = config.showRecentAppsInDrawer, onCheckedChange = { v ->
                    onUpdateConfig { it.copy(showRecentAppsInDrawer = v) }
                })
                MinimalToggleRow(
                    "Hide Hidden Apps count",
                    subtitle = "Double-tap \"All Apps\" header to open the Hidden Vault",
                    checked = config.hideHiddenCount,
                    onCheckedChange = { v -> onUpdateConfig { it.copy(hideHiddenCount = v) } },
                )
                MinimalToggleRow("Double-tap Home to lock screen", subtitle = "Uses Device Admin (UPI/bank safe) or Accessibility", checked = config.doubleTapToLock, onCheckedChange = { v ->
                    onUpdateConfig { it.copy(doubleTapToLock = v) }
                })
                MinimalRow(
                    title = "Daily screen-time goal",
                    subtitle = "Used for your Quiet Streak on Focus & Detox",
                    trailingText = "${config.dailyGoalMinutes / 60}h",
                    onClick = {
                        val next = when (config.dailyGoalMinutes) {
                            120 -> 180; 180 -> 240; 240 -> 300; 300 -> 360; else -> 120
                        }
                        onUpdateConfig { it.copy(dailyGoalMinutes = next) }
                    },
                )
                MinimalToggleRow("Swipe down for notifications", checked = config.swipeDownNotifications, onCheckedChange = { v ->
                    onUpdateConfig { it.copy(swipeDownNotifications = v) }
                })
                MinimalRow(
                    title = "Global launch delay",
                    subtitle = "Applies to apps without a custom delay",
                    trailingText = if (config.globalLaunchDelaySeconds == 0) "Off" else "${config.globalLaunchDelaySeconds}s",
                    onClick = {
                        val next = when (config.globalLaunchDelaySeconds) {
                            0 -> 5; 5 -> 10; 10 -> 15; 15 -> 20; 20 -> 30; else -> 0
                        }
                        onUpdateConfig { it.copy(globalLaunchDelaySeconds = next) }
                    },
                )
                MinimalRow(
                    title = "Mindful prompt text",
                    subtitle = config.mindfulPromptText,
                    trailingText = "EDIT",
                    onClick = { showPromptEditor = true },
                )
                SubtleDivider()
            }

            // Folders
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 20.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionHeader(
                        "Folders",
                        modifier = Modifier.weight(1f),
                        topPadding = 0.dp,
                        bottomPadding = 0.dp,
                    )
                    PillButton("+ Folder", onClick = { showCreateFolder = true })
                }
            }
            items(config.folders, key = { it.id }) { folder ->
                MinimalRow(
                    title = folder.name,
                    subtitle = "${folder.appKeys.size} apps · tap to edit",
                    trailingText = "EDIT",
                    onClick = { editingFolder = folder },
                )
                Text(
                    text = "Remove ${folder.name}",
                    style = MaterialTheme.typography.labelSmall,
                    color = p.danger,
                    modifier = Modifier
                        .clickable {
                            onUpdateConfig { cfg ->
                                cfg.copy(folders = cfg.folders.filterNot { it.id == folder.id })
                            }
                        }
                        .padding(bottom = 10.dp),
                )
            }

            // Backup & Restore
            item {
                SubtleDivider()
                SectionHeader("Backup & Restore (Local JSON)")
                MinimalRow(
                    title = "Export settings & rules",
                    subtitle = "Copies complete JSON config to clipboard",
                    trailingText = "COPY",
                    onClick = {
                        val json = onExportJson()
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText("stillness_backup", json))
                        Toast.makeText(context, "Backup JSON copied", Toast.LENGTH_SHORT).show()
                    },
                )
                MinimalRow(
                    title = "Restore from JSON",
                    subtitle = "Paste a previously exported backup",
                    trailingText = "IMPORT",
                    onClick = { showImportDialog = true },
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Stillness v1.1 · 100% local, zero tracking, zero ads.",
                    style = MaterialTheme.typography.labelSmall,
                    color = p.textMuted,
                    modifier = Modifier.padding(vertical = 18.dp),
                )
            }
        }
    }
}
