package com.personal.minimalistlauncher.ui

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.view.ViewGroup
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.personal.minimalistlauncher.ui.components.PillButton
import com.personal.minimalistlauncher.ui.components.SubtleDivider
import com.personal.minimalistlauncher.ui.theme.LocalStillnessPalette

@Composable
fun HostedWidgetsList(
    widgetIds: List<Int>,
    appWidgetHost: AppWidgetHost,
    appWidgetManager: AppWidgetManager,
    onRemoveWidget: ((Int) -> Unit)? = null,
) {
    val context = LocalContext.current
    val p = LocalStillnessPalette.current

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        widgetIds.forEach { widgetId ->
            val info = appWidgetManager.getAppWidgetInfo(widgetId) ?: return@forEach
            val heightDp = (info.minHeight.coerceIn(72, 260)).dp
            Column(modifier = Modifier.fillMaxWidth()) {
                if (onRemoveWidget != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = info.loadLabel(context.packageManager) ?: "Widget",
                            style = MaterialTheme.typography.labelLarge,
                            color = p.textSecondary,
                        )
                        Text(
                            text = "Remove",
                            style = MaterialTheme.typography.labelSmall,
                            color = p.danger,
                            modifier = Modifier.clickable { onRemoveWidget(widgetId) },
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }
                AndroidView(
                    factory = { ctx ->
                        appWidgetHost.createView(ctx, widgetId, info).apply {
                            setAppWidget(widgetId, info)
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(heightDp),
                )
            }
        }
    }
}

@Composable
fun WidgetsScreen(
    widgetIds: List<Int>,
    appWidgetHost: AppWidgetHost,
    appWidgetManager: AppWidgetManager,
    onAddWidget: () -> Unit,
    onRemoveWidget: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val p = LocalStillnessPalette.current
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
            Text("Widgets", style = MaterialTheme.typography.titleLarge, color = p.textPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                PillButton("+ Add", onClick = onAddWidget)
                Text(
                    text = "Back",
                    style = MaterialTheme.typography.labelLarge,
                    color = p.textSecondary,
                    modifier = Modifier.clickable(onClick = onBack),
                )
            }
        }
        SubtleDivider()
        LazyColumn(modifier = Modifier.weight(1f)) {
            if (widgetIds.isEmpty()) {
                item {
                    Text(
                        text = "No widgets added yet. Tap + Add to embed any Android widget cleanly on your minimalist home screen or here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = p.textMuted,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            } else {
                item {
                    Spacer(Modifier.height(14.dp))
                    HostedWidgetsList(
                        widgetIds = widgetIds,
                        appWidgetHost = appWidgetHost,
                        appWidgetManager = appWidgetManager,
                        onRemoveWidget = onRemoveWidget,
                    )
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
