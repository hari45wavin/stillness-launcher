package com.personal.minimalistlauncher.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.personal.minimalistlauncher.data.AppEntry
import com.personal.minimalistlauncher.data.AppRule
import com.personal.minimalistlauncher.data.LauncherConfig
import com.personal.minimalistlauncher.ui.components.MinimalRow
import com.personal.minimalistlauncher.ui.components.SubtleDivider
import com.personal.minimalistlauncher.ui.components.TextInputDialog
import com.personal.minimalistlauncher.ui.theme.LocalStillnessPalette
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppDrawerSheet(
    config: LauncherConfig,
    apps: List<AppEntry>,
    recentAppKeys: List<String> = emptyList(),
    onLaunchApp: (AppEntry) -> Unit,
    onClose: () -> Unit,
    onAppLongPress: (AppEntry) -> Unit,
    isActive: Boolean = true,
) {
    val p = LocalStillnessPalette.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var query by remember { mutableStateOf("") }
    var showHiddenOnly by remember { mutableStateOf(false) }

    LaunchedEffect(isActive, config.autoOpenKeyboardInDrawer) {
        if (isActive && config.autoOpenKeyboardInDrawer) {
            kotlinx.coroutines.delay(180L)
            runCatching { focusRequester.requestFocus() }
        } else if (!isActive) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    val visibleApps = remember(apps, config.hiddenKeys, config.renamedApps, query, showHiddenOnly) {
        val base = if (showHiddenOnly) {
            apps.filter { it.key in config.hiddenKeys }
        } else {
            apps.filterNot { it.key in config.hiddenKeys }
        }
        if (query.isBlank()) {
            base.sortedBy { it.displayLabel(config.renamedApps).lowercase() }
        } else {
            base.filter {
                com.personal.minimalistlauncher.data.SearchUtils.matchesApp(
                    it.displayLabel(config.renamedApps),
                    query,
                ) ||
                    it.originalLabel.contains(query, ignoreCase = true) ||
                    it.packageName.contains(query, ignoreCase = true)
            }.sortedWith(
                compareBy<AppEntry> {
                    com.personal.minimalistlauncher.data.SearchUtils.matchScore(
                        it.displayLabel(config.renamedApps),
                        query,
                    )
                }.thenBy { it.displayLabel(config.renamedApps).lowercase() }
            )
        }
    }

    val recentApps = remember(recentAppKeys, apps, config.hiddenKeys) {
        val byKey = apps.associateBy { it.key }
        recentAppKeys.mapNotNull { byKey[it] }.filterNot { it.key in config.hiddenKeys }.take(4)
    }

    // Auto-launch when search narrows to a single match
    LaunchedEffect(visibleApps, query) {
        if (config.autoLaunchSingleMatch && query.length >= 2 && visibleApps.size == 1) {
            onLaunchApp(visibleApps.first())
            query = ""
        }
    }

    val letters = remember(visibleApps, config.renamedApps) {
        visibleApps.mapNotNull {
            it.displayLabel(config.renamedApps).firstOrNull()?.uppercaseChar()
        }.distinct()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(p.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
        ) {
            // Top Header (double-tap "All Apps" to toggle Hidden Vault quietly)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (showHiddenOnly) "Hidden Apps" else "All Apps",
                    style = MaterialTheme.typography.titleLarge,
                    color = p.textPrimary,
                    modifier = Modifier.combinedClickable(
                        onClick = {},
                        onDoubleClick = { showHiddenOnly = !showHiddenOnly },
                    ),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (showHiddenOnly || !config.hideHiddenCount) {
                        Text(
                            text = if (showHiddenOnly) "Show All" else "Hidden (${config.hiddenKeys.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = p.textMuted,
                            modifier = Modifier.clickable { showHiddenOnly = !showHiddenOnly },
                        )
                    }
                    Text(
                        text = "Close",
                        style = MaterialTheme.typography.labelLarge,
                        color = p.textSecondary,
                        modifier = Modifier.clickable(onClick = onClose),
                    )
                }
            }

            // Minimal underline search bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = "Search apps...",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Light),
                        color = p.textMuted,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.headlineMedium.copy(
                        color = p.textPrimary,
                        fontWeight = FontWeight.Light,
                    ),
                    cursorBrush = SolidColor(p.textPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )
            }
            SubtleDivider()

            // Quiet recent apps shortcut strip (only when searching is idle & not in hidden vault)
            if (config.showRecentAppsInDrawer && !showHiddenOnly && query.isEmpty() && recentApps.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    recentApps.forEach { recent ->
                        Text(
                            text = recent.displayLabel(config.renamedApps),
                            style = MaterialTheme.typography.labelLarge,
                            color = p.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clickable { onLaunchApp(recent) }
                                .padding(vertical = 4.dp),
                        )
                    }
                }
                SubtleDivider()
            }

            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    if (visibleApps.isEmpty()) {
                        item {
                            Text(
                                text = if (showHiddenOnly) "No hidden apps." else "No matching apps.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = p.textMuted,
                                modifier = Modifier.padding(vertical = 24.dp),
                            )
                        }
                    }
                    items(visibleApps, key = { it.key }) { app ->
                        val isBlocked = config.activeBlockFor(app.packageName) != null
                        val hasRule = config.appRules[app.packageName]?.let {
                            it.launchDelaySeconds > 0 || it.sessionReminderMinutes > 0 ||
                                it.dailyLimitMinutes > 0 || it.grayscaleEnabled
                        } == true
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem()
                                .combinedClickable(
                                    onClick = { onLaunchApp(app) },
                                    onLongClick = { onAppLongPress(app) },
                                )
                                .padding(vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = app.displayLabel(config.renamedApps),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Normal,
                                ),
                                color = if (isBlocked) p.textMuted else p.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            val tag = buildList {
                                if (app.isWorkProfile) add("W")
                                if (isBlocked) add("BLOCKED")
                                else if (hasRule) add("RULE")
                            }.joinToString(" · ")
                            if (tag.isNotEmpty()) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
                                    color = if (isBlocked) p.danger else p.textMuted,
                                )
                            }
                        }
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                }

                // Right-edge A-Z fast scroll strip
                if (letters.size > 3 && query.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(start = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.SpaceEvenly,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        letters.forEach { ch ->
                            Text(
                                text = ch.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = p.textMuted,
                                modifier = Modifier
                                    .clickable {
                                        val idx = visibleApps.indexOfFirst {
                                            it.displayLabel(config.renamedApps)
                                                .firstOrNull()?.uppercaseChar() == ch
                                        }
                                        if (idx >= 0) {
                                            scope.launch { listState.scrollToItem(idx) }
                                        }
                                    }
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppActionDialog(
    app: AppEntry,
    config: LauncherConfig,
    onDismiss: () -> Unit,
    onLaunch: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMoveFavorite: (Int) -> Unit = {},
    onRename: (String) -> Unit,
    onToggleHidden: () -> Unit,
    onAssignFolder: (String) -> Unit,
    onUpdateRule: (AppRule) -> Unit,
    onBlockForMinutes: (Long, Boolean) -> Unit,
    onUnblock: () -> Unit,
    onAppInfo: () -> Unit,
    onUninstall: () -> Unit,
) {
    val p = LocalStillnessPalette.current
    val isFav = app.key in config.favoriteKeys
    val isHidden = app.key in config.hiddenKeys
    val activeBlock = config.activeBlockFor(app.packageName)
    val rule = config.appRules[app.packageName] ?: AppRule(packageName = app.packageName)

    var showRenameDialog by remember { mutableStateOf(false) }
    var showFolderDialog by remember { mutableStateOf(false) }
    var showBlockPicker by remember { mutableStateOf(false) }
    var showRuleDialog by remember { mutableStateOf(false) }

    if (showRenameDialog) {
        TextInputDialog(
            title = "Rename ${app.originalLabel}",
            initialValue = app.displayLabel(config.renamedApps),
            placeholder = app.originalLabel,
            onDismiss = { showRenameDialog = false },
            onConfirm = {
                onRename(it)
                showRenameDialog = false
                onDismiss()
            },
        )
        return
    }

    if (showFolderDialog) {
        AlertDialog(
            onDismissRequest = { showFolderDialog = false },
            containerColor = p.surface,
            title = { Text("Add to Folder", color = p.textPrimary) },
            text = {
                Column {
                    if (config.folders.isEmpty()) {
                        Text(
                            "No folders yet. Create one in Settings → Folders.",
                            color = p.textMuted,
                        )
                    } else {
                        config.folders.forEach { folder ->
                            val inFolder = app.key in folder.appKeys
                            MinimalRow(
                                title = folder.name,
                                trailingText = if (inFolder) "REMOVE" else "ADD",
                                onClick = {
                                    onAssignFolder(folder.id)
                                    showFolderDialog = false
                                    onDismiss()
                                },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFolderDialog = false }) {
                    Text("Done", color = p.textPrimary)
                }
            },
        )
        return
    }

    if (showBlockPicker) {
        SlideToBlockDialog(
            appLabel = app.displayLabel(config.renamedApps),
            onDismiss = { showBlockPicker = false },
            onConfirmBlock = { mins, strict ->
                onBlockForMinutes(mins, strict)
                showBlockPicker = false
                onDismiss()
            },
        )
        return
    }

    if (showRuleDialog) {
        var delaySec by remember { mutableStateOf(rule.launchDelaySeconds) }
        var sessionMin by remember { mutableStateOf(rule.sessionReminderMinutes) }
        var dailyMin by remember { mutableStateOf(rule.dailyLimitMinutes) }
        var gray by remember { mutableStateOf(rule.grayscaleEnabled) }

        AlertDialog(
            onDismissRequest = { showRuleDialog = false },
            containerColor = p.surface,
            title = { Text("Mindful Rules", color = p.textPrimary) },
            text = {
                Column {
                    MinimalRow(
                        title = "Launch delay",
                        trailingText = if (delaySec == 0) "Off" else "${delaySec}s",
                        onClick = {
                            delaySec = when (delaySec) {
                                0 -> 5; 5 -> 10; 10 -> 15; 15 -> 30; else -> 0
                            }
                        },
                    )
                    MinimalRow(
                        title = "In-app time reminder",
                        trailingText = if (sessionMin == 0) "Off" else "${sessionMin}m",
                        onClick = {
                            sessionMin = when (sessionMin) {
                                0 -> 5; 5 -> 10; 10 -> 15; 15 -> 30; else -> 0
                            }
                        },
                    )
                    MinimalRow(
                        title = "Daily limit",
                        trailingText = if (dailyMin == 0) "Off" else "${dailyMin}m",
                        onClick = {
                            dailyMin = when (dailyMin) {
                                0 -> 15; 15 -> 30; 30 -> 60; 60 -> 120; else -> 0
                            }
                        },
                    )
                    MinimalRow(
                        title = "Monochrome in app",
                        trailingText = if (gray) "ON" else "OFF",
                        onClick = { gray = !gray },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateRule(
                        rule.copy(
                            launchDelaySeconds = delaySec,
                            sessionReminderMinutes = sessionMin,
                            dailyLimitMinutes = dailyMin,
                            grayscaleEnabled = gray,
                        )
                    )
                    showRuleDialog = false
                    onDismiss()
                }) {
                    Text("Save", color = p.textPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRuleDialog = false }) {
                    Text("Cancel", color = p.textMuted)
                }
            },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        title = { Text(app.displayLabel(config.renamedApps), color = p.textPrimary) },
        text = {
            Column {
                MinimalRow(title = "Open", onClick = { onLaunch(); onDismiss() })
                MinimalRow(
                    title = if (isFav) "Remove from Home" else "Pin to Home",
                    onClick = { onToggleFavorite(); onDismiss() },
                )
                if (isFav && config.favoriteKeys.size > 1) {
                    val idx = config.favoriteKeys.indexOf(app.key)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (idx > 0) {
                            Text(
                                text = "↑ Move up",
                                style = MaterialTheme.typography.labelLarge,
                                color = p.textSecondary,
                                modifier = Modifier
                                    .clickable { onMoveFavorite(-1); onDismiss() }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                            )
                        }
                        if (idx in 0 until config.favoriteKeys.lastIndex) {
                            Text(
                                text = "↓ Move down",
                                style = MaterialTheme.typography.labelLarge,
                                color = p.textSecondary,
                                modifier = Modifier
                                    .clickable { onMoveFavorite(1); onDismiss() }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                            )
                        }
                    }
                }
                MinimalRow(title = "Rename", onClick = { showRenameDialog = true })
                MinimalRow(title = "Add / Remove Folder", onClick = { showFolderDialog = true })
                MinimalRow(
                    title = if (isHidden) "Unhide app" else "Hide app",
                    onClick = { onToggleHidden(); onDismiss() },
                )
                MinimalRow(
                    title = "Mindful rules (delay, timer, grayscale)",
                    onClick = { showRuleDialog = true },
                )
                if (activeBlock != null) {
                    MinimalRow(
                        title = "Unblock app",
                        subtitle = activeBlock.reason,
                        onClick = { onUnblock(); onDismiss() },
                    )
                } else {
                    MinimalRow(title = "Block now…", onClick = { showBlockPicker = true })
                }
                SubtleDivider()
                MinimalRow(title = "App info", onClick = { onAppInfo(); onDismiss() })
                MinimalRow(title = "Uninstall", onClick = { onUninstall(); onDismiss() })
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = p.textMuted)
            }
        },
    )
}

/**
 * Tactile "Block [app] for" card with dotted duration selector (4h · · · · · 30d)
 * and a draggable "Slide to block" pill that confirms into "Blocked".
 */
@Composable
fun SlideToBlockDialog(
    appLabel: String,
    onDismiss: () -> Unit,
    onConfirmBlock: (Long, Boolean) -> Unit,
) {
    val p = LocalStillnessPalette.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val stops = remember {
        listOf(
            "15m" to 15L,
            "1h" to 60L,
            "4h" to 240L,
            "8h" to 480L,
            "24h" to 1440L,
            "3d" to 4320L,
            "7d" to 10_080L,
            "14d" to 20_160L,
            "30d" to 43_200L,
        )
    }
    var selectedIndex by remember { mutableIntStateOf(2) } // default 4h
    var slideOffsetPx by remember { mutableFloatStateOf(0f) }
    var confirmed by remember { mutableStateOf(false) }

    val (selectedLabel, selectedMinutes) = stops[selectedIndex]
    val isStrict = selectedMinutes >= 43_200L

    LaunchedEffect(confirmed) {
        if (confirmed) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            kotlinx.coroutines.delay(500L)
            onConfirmBlock(selectedMinutes, isStrict)
        }
    }

    AlertDialog(
        onDismissRequest = { if (!confirmed) onDismiss() },
        containerColor = p.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Block $appLabel for $selectedLabel",
                    style = MaterialTheme.typography.titleLarge,
                    color = p.textPrimary,
                )
                if (isStrict) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "30-day detox · strict unlock phrase enabled",
                        style = MaterialTheme.typography.labelSmall,
                        color = p.danger,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Dotted duration selector (15m · · · · · · · 30d)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("15m", style = MaterialTheme.typography.labelSmall, color = p.textSecondary)
                    stops.forEachIndexed { idx, _ ->
                        val active = idx == selectedIndex
                        val passed = idx < selectedIndex
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clickable(enabled = !confirmed) { selectedIndex = idx },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (active) 12.dp else 6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            active -> p.textPrimary
                                            passed -> p.textSecondary
                                            else -> p.divider
                                        }
                                    ),
                            )
                        }
                    }
                    Text("30d", style = MaterialTheme.typography.labelSmall, color = p.textSecondary)
                }

                Spacer(Modifier.height(18.dp))

                // Tactile "Slide to block" track
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(27.dp))
                        .background(if (confirmed) p.textPrimary else p.surfaceElevated)
                        .border(1.dp, if (confirmed) p.textPrimary else p.divider, RoundedCornerShape(27.dp))
                        .padding(4.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    val thumbSize = 46.dp
                    val maxDragPx = with(density) { (maxWidth - thumbSize).toPx() }.coerceAtLeast(1f)

                    Text(
                        text = if (confirmed) "Blocked ✓" else "Slide to block",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (confirmed) p.background else p.textSecondary,
                        modifier = Modifier.align(Alignment.Center),
                    )

                    Box(
                        modifier = Modifier
                            .offset { IntOffset(if (confirmed) maxDragPx.roundToInt() else slideOffsetPx.roundToInt(), 0) }
                            .size(thumbSize)
                            .clip(CircleShape)
                            .background(if (confirmed) p.background else p.textPrimary)
                            .pointerInput(confirmed, maxDragPx) {
                                if (confirmed) return@pointerInput
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        if (slideOffsetPx >= maxDragPx * 0.80f) {
                                            slideOffsetPx = maxDragPx
                                            confirmed = true
                                        } else {
                                            slideOffsetPx = 0f
                                        }
                                    },
                                    onDragCancel = { slideOffsetPx = 0f },
                                    onHorizontalDrag = { _, dragAmount ->
                                        slideOffsetPx = (slideOffsetPx + dragAmount).coerceIn(0f, maxDragPx)
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (confirmed) "✓" else "→",
                            color = if (confirmed) p.textPrimary else p.background,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (!confirmed) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = p.textMuted)
                }
            }
        },
    )
}
