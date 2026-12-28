package com.personal.minimalistlauncher.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.personal.minimalistlauncher.data.ActiveAppBlock
import com.personal.minimalistlauncher.data.AppEntry
import com.personal.minimalistlauncher.data.AppUsageStat
import com.personal.minimalistlauncher.data.BlockSchedule
import com.personal.minimalistlauncher.data.LauncherConfig
import com.personal.minimalistlauncher.service.GrayscaleController
import com.personal.minimalistlauncher.service.PermissionUtils
import com.personal.minimalistlauncher.service.WebsiteFilterVpnService
import com.personal.minimalistlauncher.ui.components.MinimalRow
import com.personal.minimalistlauncher.ui.components.MinimalToggleRow
import com.personal.minimalistlauncher.ui.components.MultiAppPickerDialog
import com.personal.minimalistlauncher.ui.components.PillButton
import com.personal.minimalistlauncher.ui.components.SectionHeader
import com.personal.minimalistlauncher.ui.components.SubtleDivider
import com.personal.minimalistlauncher.ui.components.TextInputDialog
import com.personal.minimalistlauncher.ui.theme.LocalStillnessPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FocusDashboardScreen(
    config: LauncherConfig,
    apps: List<AppEntry>,
    totalScreenTimeLabel: String,
    topUsage: List<AppUsageStat>,
    quietDayStreak: Int = 0,
    formatDuration: (Long) -> String,
    onStartDumbPhone: (Int) -> Unit = {},
    onStopDumbPhone: () -> Unit = {},
    onUpdateEssentials: (Set<String>) -> Unit = {},
    onStartPomodoro: (Int, Set<String>) -> Unit,
    onStopPomodoro: () -> Unit,
    onAddBlock: (Set<String>, Long, Boolean) -> Unit,
    onRemoveBlock: (String) -> Unit,
    onSaveSchedule: (BlockSchedule) -> Unit,
    onDeleteSchedule: (String) -> Unit,
    onToggleGrayscale: (Boolean) -> Unit,
    onToggleWebsiteBlock: (Boolean) -> Unit,
    onAddDomain: (String) -> Unit,
    onRemoveDomain: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val p = LocalStillnessPalette.current
    val nowMs = System.currentTimeMillis()
    val hasUsage = PermissionUtils.hasUsageStats(context)
    val grayscaleSupported = GrayscaleController.isSupported(context)

    var showPomoPicker by remember { mutableStateOf(false) }
    var pendingPomoMins by remember { mutableStateOf(25) }
    var showBlockPicker by remember { mutableStateOf(false) }
    var pendingBlockPackages by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingBlockMins by remember { mutableStateOf(60L) }
    var pendingBlockStrict by remember { mutableStateOf(false) }
    var strictUnlockTarget by remember { mutableStateOf<ActiveAppBlock?>(null) }
    var showAddDomain by remember { mutableStateOf(false) }
    var showVpnDisclaimer by remember { mutableStateOf(false) }
    var showAddSchedule by remember { mutableStateOf(false) }
    var showEssentialsPicker by remember { mutableStateOf(false) }
    var editingScheduleApps by remember { mutableStateOf<BlockSchedule?>(null) }
    var cooldownScheduleAction by remember { mutableStateOf<Pair<BlockSchedule, Boolean>?>(null) } // (schedule, isDelete)

    if (showEssentialsPicker) {
        MultiAppPickerDialog(
            title = "Essential apps (allowed in Dumb Phone Mode)",
            apps = apps,
            renamedApps = config.renamedApps,
            initiallySelected = config.dumbPhoneEssentialPackages,
            onDismiss = { showEssentialsPicker = false },
            onConfirm = {
                onUpdateEssentials(it)
                showEssentialsPicker = false
            },
        )
    }

    if (showPomoPicker) {
        MultiAppPickerDialog(
            title = "Block during ${pendingPomoMins}m focus",
            apps = apps,
            renamedApps = config.renamedApps,
            initiallySelected = config.pomodoro.blockedPackages,
            onDismiss = { showPomoPicker = false },
            onConfirm = {
                onStartPomodoro(pendingPomoMins, it)
                showPomoPicker = false
            },
        )
    }

    if (showBlockPicker) {
        MultiAppPickerDialog(
            title = "Select apps to block",
            apps = apps,
            renamedApps = config.renamedApps,
            initiallySelected = emptySet(),
            onDismiss = { showBlockPicker = false },
            onConfirm = { picked ->
                showBlockPicker = false
                if (picked.isNotEmpty()) {
                    if (pendingBlockMins > 0L) {
                        onAddBlock(picked, pendingBlockMins, pendingBlockStrict)
                    } else {
                        pendingBlockPackages = picked
                    }
                }
            },
        )
    }

    if (pendingBlockPackages.isNotEmpty()) {
        val label = if (pendingBlockPackages.size == 1) {
            val pkg = pendingBlockPackages.first()
            apps.firstOrNull { it.packageName == pkg }?.displayLabel(config.renamedApps) ?: pkg
        } else {
            "${pendingBlockPackages.size} apps"
        }
        SlideToBlockDialog(
            appLabel = label,
            onDismiss = { pendingBlockPackages = emptySet() },
            onConfirmBlock = { mins, strict ->
                onAddBlock(pendingBlockPackages, mins, strict)
                pendingBlockPackages = emptySet()
            },
        )
    }

    strictUnlockTarget?.let { block ->
        TextInputDialog(
            title = "Strict Unlock",
            placeholder = "Type: ${config.strictUnlockPhrase}",
            confirmLabel = "Unlock",
            onDismiss = { strictUnlockTarget = null },
            onConfirm = { typed ->
                if (typed.equals(config.strictUnlockPhrase, ignoreCase = true)) {
                    onRemoveBlock(block.packageName)
                    strictUnlockTarget = null
                } else {
                    Toast.makeText(
                        context,
                        "Type exactly: \"${config.strictUnlockPhrase}\"",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            },
        )
    }

    if (showVpnDisclaimer) {
        AlertDialog(
            onDismissRequest = { showVpnDisclaimer = false },
            containerColor = p.surface,
            title = { Text("Before enabling Website Blocker", color = p.textPrimary) },
            text = {
                Text(
                    text = "Android only allows one active VPN at a time. Turning on Stillness's local DNS sinkhole will disconnect any existing VPN (e.g. Proton, Mullvad, WireGuard).\n\n" +
                        "Note on bypasses: the DNS sinkhole only filters plain UDP/53 queries — browser DNS-over-HTTPS (DoH) bypasses it. " +
                        "The Accessibility URL guard handles supported browsers' address bars separately.\n\n" +
                        "If you decline or cancel, every other launcher feature keeps working normally.",
                    color = p.textSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showVpnDisclaimer = false
                    onToggleWebsiteBlock(true)
                }) {
                    Text("Continue", color = p.textPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showVpnDisclaimer = false }) {
                    Text("Cancel", color = p.textMuted)
                }
            },
        )
    }

    if (showAddDomain) {
        TextInputDialog(
            title = "Block Website Domain",
            placeholder = "e.g. youtube.com",
            confirmLabel = "Block",
            onDismiss = { showAddDomain = false },
            onConfirm = { domain ->
                if (domain.isNotBlank()) onAddDomain(domain)
                showAddDomain = false
            },
        )
    }

    if (showAddSchedule) {
        TextInputDialog(
            title = "New Schedule Name",
            placeholder = "e.g. Study Hours",
            confirmLabel = "Create",
            onDismiss = { showAddSchedule = false },
            onConfirm = { name ->
                if (name.isNotBlank()) {
                    val created = BlockSchedule(name = name, enabled = true)
                    onSaveSchedule(created)
                    editingScheduleApps = created
                }
                showAddSchedule = false
            },
        )
    }

    editingScheduleApps?.let { sched ->
        MultiAppPickerDialog(
            title = "Apps in ${sched.name}",
            apps = apps,
            renamedApps = config.renamedApps,
            initiallySelected = sched.blockedPackages,
            onDismiss = { editingScheduleApps = null },
            onConfirm = { pkgs ->
                onSaveSchedule(sched.copy(blockedPackages = pkgs))
                editingScheduleApps = null
            },
        )
    }

    cooldownScheduleAction?.let { (sched, isDelete) ->
        var secondsLeft by remember(sched.id, isDelete) { mutableIntStateOf(15) }
        LaunchedEffect(sched.id, isDelete) {
            while (secondsLeft > 0) {
                kotlinx.coroutines.delay(1000L)
                secondsLeft--
            }
        }
        AlertDialog(
            onDismissRequest = { cooldownScheduleAction = null },
            containerColor = p.surface,
            title = {
                Text(
                    text = if (isDelete) "Delete active schedule?" else "Pause active schedule?",
                    color = p.textPrimary,
                )
            },
            text = {
                Text(
                    text = if (secondsLeft > 0) {
                        "\"${sched.name}\" is active right now (${sched.formatTimeRange()}). " +
                            "Take a breath — you can confirm in ${secondsLeft}s."
                    } else {
                        "Cooldown complete. You can now ${if (isDelete) "delete" else "disable"} \"${sched.name}\"."
                    },
                    color = p.textSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    enabled = secondsLeft == 0,
                    onClick = {
                        if (isDelete) {
                            onDeleteSchedule(sched.id)
                        } else {
                            onSaveSchedule(sched.copy(enabled = false))
                        }
                        cooldownScheduleAction = null
                    },
                ) {
                    Text(
                        text = when {
                            secondsLeft > 0 -> "Wait ${secondsLeft}s"
                            isDelete -> "Delete"
                            else -> "Disable"
                        },
                        color = if (secondsLeft == 0) p.danger else p.textMuted,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { cooldownScheduleAction = null }) {
                    Text("Keep On", color = p.textPrimary)
                }
            },
        )
    }

    val activeBlocks = remember(config.activeBlocks, nowMs) {
        config.activeBlocks.values.filter { it.isActive(nowMs) }
    }
    val dateFmt = remember { SimpleDateFormat("MMM d · HH:mm", Locale.getDefault()) }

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
            Text(
                text = "Focus & Detox",
                style = MaterialTheme.typography.titleLarge,
                color = p.textPrimary,
            )
            Text(
                text = "Home",
                style = MaterialTheme.typography.labelLarge,
                color = p.textSecondary,
                modifier = Modifier.clickable(onClick = onBack),
            )
        }

        LazyColumn(modifier = Modifier.weight(1f)) {
            // Screen Time Summary
            item {
                SectionHeader("Today's Screen Time")
                if (!hasUsage) {
                    MinimalRow(
                        title = "Enable Usage Access",
                        subtitle = "Needed for screen time stats & daily limits",
                        trailingText = "SETUP",
                        onClick = { PermissionUtils.openUsageAccessSettings(context) },
                    )
                } else {
                    Text(
                        text = totalScreenTimeLabel,
                        style = MaterialTheme.typography.displayLarge,
                        color = p.textPrimary,
                    )
                    val goalHours = config.dailyGoalMinutes / 60
                    val streakText = if (quietDayStreak > 0) {
                        "Quiet streak · $quietDayStreak day${if (quietDayStreak == 1) "" else "s"} under ${goalHours}h"
                    } else {
                        "Daily goal: under ${goalHours}h (change in Settings)"
                    }
                    Text(
                        text = streakText,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (quietDayStreak > 0) p.success else p.textMuted,
                    )
                    Spacer(Modifier.height(10.dp))
                    val maxMs = topUsage.maxOfOrNull { it.durationMs }?.coerceAtLeast(1L) ?: 1L
                    topUsage.forEach { stat ->
                        Column(modifier = Modifier.padding(vertical = 5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(stat.label, color = p.textPrimary, style = MaterialTheme.typography.bodyMedium)
                                Text(formatDuration(stat.durationMs), color = p.textMuted, style = MaterialTheme.typography.bodyMedium)
                            }
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(p.surfaceElevated),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth((stat.durationMs.toFloat() / maxMs).coerceIn(0.03f, 1f))
                                        .height(3.dp)
                                        .background(p.textSecondary),
                                )
                            }
                        }
                    }
                }
                SubtleDivider()
            }

            // One-tap Dumb Phone Mode
            item {
                SectionHeader("Dumb Phone Mode")
                if (config.isDumbPhoneActive(nowMs)) {
                    val minsLeft = ((config.dumbPhoneUntilEpochMs - nowMs) / 60_000L).toInt() + 1
                    MinimalRow(
                        title = "Active · ${minsLeft}m left",
                        subtitle = "Only essential apps allowed (also toggleable via Quick Settings tile)",
                        trailingText = "STOP",
                        onClick = onStopDumbPhone,
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillButton("2h", onClick = { onStartDumbPhone(120) })
                        PillButton("8h", onClick = { onStartDumbPhone(480) })
                        PillButton("12h", onClick = { onStartDumbPhone(720) })
                        PillButton("Essentials", onClick = { showEssentialsPicker = true })
                    }
                }
                Spacer(Modifier.height(6.dp))
                SubtleDivider()
            }

            // Pomodoro Focus Timer
            item {
                SectionHeader("Pomodoro Focus Session")
                if (config.pomodoro.isRunning(nowMs)) {
                    val left = ((config.pomodoro.endEpochMs - nowMs) / 60_000L).toInt() + 1
                    MinimalRow(
                        title = "Focus running · ${left}m left",
                        subtitle = "Blocking ${config.pomodoro.blockedPackages.size} apps",
                        trailingText = "STOP",
                        onClick = onStopPomodoro,
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(25, 45, 60, 90).forEach { min ->
                            PillButton(
                                text = "${min}m",
                                onClick = {
                                    pendingPomoMins = min
                                    showPomoPicker = true
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                SubtleDivider()
            }

            // Monochrome / Grayscale
            item {
                SectionHeader("Monochrome Mode")
                MinimalToggleRow(
                    title = "Global grayscale filter",
                    subtitle = if (grayscaleSupported) {
                        "Turns screen black & white to reduce visual dopamine"
                    } else {
                        "Tap below to copy the one-time ADB permission command"
                    },
                    checked = config.grayscaleManualEnabled,
                    onCheckedChange = onToggleGrayscale,
                )
                if (!grayscaleSupported) {
                    val cmd = PermissionUtils.adbGrantGrayscaleCommand(context)
                    MinimalRow(
                        title = "Copy ADB grant command",
                        subtitle = cmd,
                        trailingText = "COPY",
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText("adb", cmd))
                            Toast.makeText(context, "Copied ADB command", Toast.LENGTH_SHORT).show()
                        },
                    )
                }
                SubtleDivider()
            }

            // App Blocker & 30-day Detox
            item {
                SectionHeader("App Blocker & Digital Detox")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton("Slide to block", selected = true, onClick = { pendingBlockMins = 0L; pendingBlockStrict = false; showBlockPicker = true })
                    PillButton("1h", onClick = { pendingBlockMins = 60L; pendingBlockStrict = false; showBlockPicker = true })
                    PillButton("24h", onClick = { pendingBlockMins = 1440L; pendingBlockStrict = false; showBlockPicker = true })
                    PillButton("30d", onClick = { pendingBlockMins = 43_200L; pendingBlockStrict = true; showBlockPicker = true })
                }
                Spacer(Modifier.height(6.dp))
            }
            items(activeBlocks, key = { "blk_${it.packageName}" }) { blk ->
                val appLabel = apps.firstOrNull { it.packageName == blk.packageName }
                    ?.displayLabel(config.renamedApps) ?: blk.packageName
                MinimalRow(
                    title = appLabel,
                    subtitle = "Until ${dateFmt.format(Date(blk.blockedUntilEpochMs))}" +
                        if (blk.strictLock) " · strict" else "",
                    trailingText = "UNBLOCK",
                    onClick = {
                        if (blk.strictLock) {
                            strictUnlockTarget = blk
                        } else {
                            onRemoveBlock(blk.packageName)
                        }
                    },
                )
            }

            // Blocking Schedules
            item {
                SubtleDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 20.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionHeader(
                        "Blocking Schedules",
                        modifier = Modifier.weight(1f),
                        topPadding = 0.dp,
                        bottomPadding = 0.dp,
                    )
                    PillButton("+ New", onClick = { showAddSchedule = true })
                }
            }
            items(config.schedules, key = { it.id }) { sched ->
                Column {
                    MinimalToggleRow(
                        title = sched.name,
                        subtitle = "${sched.formatTimeRange()} · ${sched.blockedPackages.size} apps" +
                            if (sched.enforceWebsiteBlock) " · Web" else "",
                        checked = sched.enabled,
                        onCheckedChange = { enable ->
                            if (!enable && sched.isActiveNow()) {
                                cooldownScheduleAction = sched to false
                            } else {
                                onSaveSchedule(sched.copy(enabled = enable))
                            }
                        },
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 8.dp),
                    ) {
                        PillButton("Apps", onClick = { editingScheduleApps = sched })
                        PillButton(
                            text = if (sched.enforceWebsiteBlock) "Web: ON" else "Web: OFF",
                            selected = sched.enforceWebsiteBlock,
                            onClick = { onSaveSchedule(sched.copy(enforceWebsiteBlock = !sched.enforceWebsiteBlock)) },
                        )
                        PillButton("Shift +1h", onClick = {
                            onSaveSchedule(
                                sched.copy(
                                    startHour = (sched.startHour + 1) % 24,
                                    endHour = (sched.endHour + 1) % 24,
                                )
                            )
                        })
                        PillButton("Delete", onClick = {
                            if (sched.isActiveNow()) {
                                cooldownScheduleAction = sched to true
                            } else {
                                onDeleteSchedule(sched.id)
                            }
                        })
                    }
                }
            }

            // Website Blocker
            item {
                SubtleDivider()
                SectionHeader("Website Blocker")
                MinimalToggleRow(
                    title = "Block websites",
                    subtitle = if (WebsiteFilterVpnService.isVpnRunning) {
                        "Local DNS filter active (UDP/53) + browser URL guard"
                    } else {
                        "Local DNS sinkhole (replaces any active VPN; DoH needs URL guard)"
                    },
                    checked = config.websiteBlockEnabled,
                    onCheckedChange = { enable ->
                        if (enable) {
                            showVpnDisclaimer = true
                        } else {
                            onToggleWebsiteBlock(false)
                        }
                    },
                )
                PillButton("+ Add domain", onClick = { showAddDomain = true })
                Spacer(Modifier.height(6.dp))
            }
            items(config.blockedDomains.toList().sorted(), key = { "dom_$it" }) { domain ->
                MinimalRow(
                    title = domain,
                    trailingText = "REMOVE",
                    onClick = { onRemoveDomain(domain) },
                )
            }

            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}
