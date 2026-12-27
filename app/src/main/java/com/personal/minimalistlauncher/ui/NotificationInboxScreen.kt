package com.personal.minimalistlauncher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.personal.minimalistlauncher.data.AppEntry
import com.personal.minimalistlauncher.data.FilteredNotification
import com.personal.minimalistlauncher.data.LauncherConfig
import com.personal.minimalistlauncher.service.PermissionUtils
import com.personal.minimalistlauncher.ui.components.MinimalRow
import com.personal.minimalistlauncher.ui.components.MinimalToggleRow
import com.personal.minimalistlauncher.ui.components.MultiAppPickerDialog
import com.personal.minimalistlauncher.ui.components.PillButton
import com.personal.minimalistlauncher.ui.components.SectionHeader
import com.personal.minimalistlauncher.ui.components.SubtleDivider
import com.personal.minimalistlauncher.ui.theme.LocalStillnessPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NotificationInboxScreen(
    config: LauncherConfig,
    apps: List<AppEntry>,
    notifications: List<FilteredNotification>,
    onToggleFilterEnabled: (Boolean) -> Unit,
    onToggleUrgentKeywords: (Boolean) -> Unit,
    onUpdateFilteredPackages: (Set<String>) -> Unit,
    onOpenAppPackage: (String) -> Unit,
    onDismissNotification: (String) -> Unit,
    onClearAll: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val p = LocalStillnessPalette.current
    val hasAccess = PermissionUtils.isNotificationListenerEnabled(context)
    var showAppPicker by remember { mutableStateOf(false) }

    if (showAppPicker) {
        MultiAppPickerDialog(
            title = "Filter notifications from",
            apps = apps,
            renamedApps = config.renamedApps,
            initiallySelected = config.filteredNotificationPackages,
            useKeysInsteadOfPackages = false,
            onDismiss = { showAppPicker = false },
            onConfirm = {
                onUpdateFilteredPackages(it)
                showAppPicker = false
            },
        )
    }

    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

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
                .padding(top = 14.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Notification Filter",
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
            if (!hasAccess) {
                item {
                    MinimalRow(
                        title = "Enable Notification Access",
                        subtitle = "Required to silence and collect distracting notifications here.",
                        trailingText = "SETUP",
                        onClick = { PermissionUtils.openNotificationListenerSettings(context) },
                    )
                    SubtleDivider()
                }
            }

            item {
                MinimalToggleRow(
                    title = "Filter active",
                    subtitle = "Hide chosen app notifications from your status bar",
                    checked = config.notificationFilterEnabled,
                    onCheckedChange = onToggleFilterEnabled,
                )
                MinimalToggleRow(
                    title = "Allow urgent keywords",
                    subtitle = "Let OTP, code, call & emergency alerts through",
                    checked = config.allowUrgentKeywords,
                    onCheckedChange = onToggleUrgentKeywords,
                )
                MinimalRow(
                    title = "Filtered apps",
                    subtitle = "${config.filteredNotificationPackages.size} selected",
                    trailingText = "EDIT",
                    onClick = { showAppPicker = true },
                )
                SubtleDivider()
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 20.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionHeader(
                        title = "Quiet Inbox (${notifications.size})",
                        modifier = Modifier.weight(1f),
                        topPadding = 0.dp,
                        bottomPadding = 0.dp,
                    )
                    if (notifications.isNotEmpty()) {
                        PillButton(text = "Clear all", onClick = onClearAll)
                    }
                }
            }

            if (notifications.isEmpty()) {
                item {
                    Text(
                        text = "All quiet. Filtered notifications will appear here so you can check them on your terms.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = p.textMuted,
                        modifier = Modifier.padding(vertical = 20.dp),
                    )
                }
            } else {
                items(notifications, key = { it.id }) { n ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem()
                            .clickable { onOpenAppPackage(n.packageName) }
                            .padding(vertical = 12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = n.appLabel.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = p.textMuted,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    text = timeFmt.format(Date(n.timestampMs)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = p.textMuted,
                                )
                                Text(
                                    text = "×",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = p.textSecondary,
                                    modifier = Modifier.clickable { onDismissNotification(n.id) },
                                )
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = n.title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = p.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (n.text.isNotBlank()) {
                            Text(
                                text = n.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = p.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    SubtleDivider()
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
