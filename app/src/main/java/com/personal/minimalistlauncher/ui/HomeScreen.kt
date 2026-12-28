package com.personal.minimalistlauncher.ui

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.minimalistlauncher.data.AppEntry
import com.personal.minimalistlauncher.data.ClockStyle
import com.personal.minimalistlauncher.data.FolderDef
import com.personal.minimalistlauncher.data.LauncherConfig
import com.personal.minimalistlauncher.data.TextAlignOption
import com.personal.minimalistlauncher.ui.theme.LocalStillnessPalette
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    config: LauncherConfig,
    apps: List<AppEntry>,
    screenTimeLabel: String?,
    filteredUnreadCount: Int,
    onLaunchApp: (AppEntry) -> Unit,
    onAppLongPress: (AppEntry) -> Unit,
    onOpenDrawer: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenFocus: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPhone: () -> Unit,
    onOpenCamera: () -> Unit,
    onOpenClock: () -> Unit,
    onSwipeDown: () -> Unit,
    onDoubleTapLock: () -> Unit,
    widgetContent: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    val p = LocalStillnessPalette.current

    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var batteryPct by remember { mutableIntStateOf(readBatteryPercent(context)) }
    var expandedFolderId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            batteryPct = readBatteryPercent(context)
            delay(15_000L)
        }
    }

    val clockText = remember(nowMs, config.clockStyle) {
        val pattern = if (config.clockStyle == ClockStyle.HOUR_24) "HH:mm" else "h:mm"
        SimpleDateFormat(pattern, Locale.getDefault()).format(Date(nowMs))
    }
    val dateText = remember(nowMs) {
        SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(nowMs))
    }

    val appByKey = remember(apps) { apps.associateBy { it.key } }
    val favoriteApps = remember(config.favoriteKeys, appByKey) {
        config.favoriteKeys.mapNotNull { appByKey[it] }
    }

    val alignment = when (config.textAlign) {
        TextAlignOption.LEFT -> Alignment.Start
        TextAlignOption.CENTER -> Alignment.CenterHorizontally
        TextAlignOption.RIGHT -> Alignment.End
    }

    val listState = rememberLazyListState()
    var dragAccum by remember { mutableFloatStateOf(0f) }
    var nestedAccum by remember { mutableFloatStateOf(0f) }
    var lastSwipeTriggerMs by remember { mutableLongStateOf(0L) }

    val triggerSwipeUp = {
        val now = System.currentTimeMillis()
        if (now - lastSwipeTriggerMs > 350L) {
            lastSwipeTriggerMs = now
            nestedAccum = 0f
            dragAccum = 0f
            onOpenDrawer()
        }
    }

    val triggerSwipeDown = {
        val now = System.currentTimeMillis()
        if (config.swipeDownNotifications && now - lastSwipeTriggerMs > 350L) {
            lastSwipeTriggerMs = now
            nestedAccum = 0f
            dragAccum = 0f
            onSwipeDown()
        }
    }

    // Intercept unconsumed vertical drags inside the LazyColumn (fixes swipe-up / swipe-down
    // being swallowed by the favorites list area covering most of the home screen).
    val nestedScrollConnection = remember(config.swipeDownNotifications) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (available.y < 0f && !listState.canScrollForward) {
                    nestedAccum = if (nestedAccum > 0f) available.y else nestedAccum + available.y
                    if (nestedAccum < -110f) triggerSwipeUp()
                } else if (available.y > 0f && !listState.canScrollBackward) {
                    nestedAccum = if (nestedAccum < 0f) available.y else nestedAccum + available.y
                    if (nestedAccum > 130f) triggerSwipeDown()
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (available.y < -700f && !listState.canScrollForward) {
                    triggerSwipeUp()
                } else if (available.y > 900f && !listState.canScrollBackward) {
                    triggerSwipeDown()
                }
                nestedAccum = 0f
                return Velocity.Zero
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(p.background)
            .nestedScroll(nestedScrollConnection)
            .pointerInput(config.doubleTapToLock) {
                detectTapGestures(
                    onDoubleTap = {
                        if (config.doubleTapToLock) onDoubleTapLock()
                    },
                )
            }
            .pointerInput(config.swipeDownNotifications) {
                detectVerticalDragGestures(
                    onDragStart = { dragAccum = 0f },
                    onDragEnd = {
                        if (dragAccum < -90f) {
                            triggerSwipeUp()
                        } else if (dragAccum > 100f) {
                            triggerSwipeDown()
                        }
                        dragAccum = 0f
                    },
                    onVerticalDrag = { _, dragAmount -> dragAccum += dragAmount },
                )
            }
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 28.dp, vertical = 20.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = alignment,
        ) {
            // Top minimal corner bar: Focus (upper-left) & Settings (upper-right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MinimalFocusIcon(
                    color = if (config.pomodoro.isRunning(nowMs)) p.success else p.textSecondary,
                    modifier = Modifier
                        .semantics { contentDescription = "Focus" }
                        .clickable(onClick = onOpenFocus)
                        .padding(8.dp),
                )
                MinimalSettingsIcon(
                    color = p.textSecondary,
                    modifier = Modifier
                        .semantics { contentDescription = "Settings" }
                        .clickable(onClick = onOpenSettings)
                        .padding(8.dp),
                )
            }

            Spacer(Modifier.height(14.dp))

            // Clock fixed strictly in the horizontal middle
            val metaParts = buildList {
                if (config.showDate) add(dateText)
                if (config.showBattery && batteryPct >= 0) add("$batteryPct%")
                if (config.showScreenTimeOnHome && !screenTimeLabel.isNullOrBlank()) {
                    add(screenTimeLabel)
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (config.showClockRing) {
                    val haptic = LocalHapticFeedback.current
                    val pomoRunning = config.pomodoro.isRunning(nowMs)
                    val targetFraction = when {
                        pomoRunning && config.pomodoro.durationMinutes > 0 -> {
                            val totalMs = config.pomodoro.durationMinutes * 60_000f
                            ((config.pomodoro.endEpochMs - nowMs).coerceAtLeast(0L) / totalMs).coerceIn(0.02f, 1f)
                        }
                        config.clockRingMode == com.personal.minimalistlauncher.data.ClockRingMode.DAY_PROGRESS -> {
                            val cal = java.util.Calendar.getInstance().apply { timeInMillis = nowMs }
                            val mins = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
                            val wakingStart = 7 * 60
                            val wakingEnd = 23 * 60
                            ((mins - wakingStart).toFloat() / (wakingEnd - wakingStart)).coerceIn(0.02f, 1f)
                        }
                        else -> if (batteryPct >= 0) (batteryPct / 100f).coerceIn(0.02f, 1f) else 1f
                    }
                    val arcColor = if (pomoRunning) p.success else p.textPrimary
                    val statusDotColor = when {
                        config.isDumbPhoneActive(nowMs) -> p.danger
                        pomoRunning -> p.success
                        config.hasActiveSchedule() -> p.textSecondary
                        filteredUnreadCount > 0 -> p.textMuted
                        else -> null
                    }
                    val animatedFraction by animateFloatAsState(
                        targetValue = targetFraction,
                        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
                        label = "clockRingArc",
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(188.dp)
                            .semantics { contentDescription = "Clock" }
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenClock()
                            },
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = 2.dp.toPx()
                            drawArc(
                                color = p.divider,
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round),
                            )
                            drawArc(
                                color = arcColor,
                                startAngle = -90f,
                                sweepAngle = 360f * animatedFraction,
                                useCenter = false,
                                style = Stroke(width = stroke, cap = StrokeCap.Round),
                            )
                            if (statusDotColor != null) {
                                drawCircle(
                                    color = statusDotColor,
                                    radius = 3.dp.toPx(),
                                    center = Offset(size.width / 2f, size.height - 16.dp.toPx()),
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = clockText,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = 42.sp,
                                    letterSpacing = (-1).sp,
                                    fontWeight = FontWeight.Light,
                                ),
                                color = p.textPrimary,
                            )
                            if (config.showDate) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = dateText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = p.textSecondary,
                                )
                            }
                            if (config.showScreenTimeOnHome && !screenTimeLabel.isNullOrBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = screenTimeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = p.textMuted,
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = clockText,
                        style = MaterialTheme.typography.displayLarge.copy(
                            letterSpacing = (-1.5).sp,
                            fontWeight = FontWeight.Light,
                        ),
                        color = p.textPrimary,
                        modifier = Modifier
                            .semantics { contentDescription = "Clock" }
                            .clickable(onClick = onOpenClock),
                    )
                    if (metaParts.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = metaParts.joinToString("  ·  "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = p.textSecondary,
                        )
                    }
                }

                if (config.showUnreadFilteredCount && filteredUnreadCount > 0) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "$filteredUnreadCount filtered notification${if (filteredUnreadCount == 1) "" else "s"}",
                        style = MaterialTheme.typography.labelLarge,
                        color = p.textMuted,
                        modifier = Modifier.clickable(onClick = onOpenNotifications),
                    )
                }

                if (config.pomodoro.isRunning(nowMs)) {
                    val minsLeft = ((config.pomodoro.endEpochMs - nowMs) / 60_000L).toInt() + 1
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Focus active · ${minsLeft}m left",
                        style = MaterialTheme.typography.labelLarge,
                        color = p.success,
                        modifier = Modifier.clickable(onClick = onOpenFocus),
                    )
                }
            }

            Spacer(Modifier.height(32.dp))

            // Favorite Apps & Folders
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalAlignment = alignment,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (config.showWidgetsOnHome && widgetContent != null) {
                    item(key = "home_widgets") {
                        widgetContent()
                        Spacer(Modifier.height(14.dp))
                    }
                }

                if (favoriteApps.isEmpty() && config.folders.isEmpty()) {
                    item {
                        Text(
                            text = "Swipe up or tap Apps to pin favorites",
                            style = MaterialTheme.typography.bodyMedium,
                            color = p.textMuted,
                            modifier = Modifier
                                .clickable(onClick = onOpenDrawer)
                                .padding(vertical = 12.dp),
                        )
                    }
                }

                items(favoriteApps, key = { "fav_${it.key}" }) { app ->
                    val blocked = config.activeBlockFor(app.packageName, nowMs) != null
                    val label = app.displayLabel(config.renamedApps) +
                        (if (app.isWorkProfile) " [W]" else "")
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Normal,
                        ),
                        color = if (blocked) p.textMuted else p.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .animateItem()
                            .combinedClickable(
                                onClick = { onLaunchApp(app) },
                                onLongClick = { onAppLongPress(app) },
                            )
                            .padding(vertical = 12.dp),
                    )
                }

                items(config.folders, key = { "folder_${it.id}" }) { folder: FolderDef ->
                    val isOpen = expandedFolderId == folder.id
                    Column(
                        horizontalAlignment = alignment,
                        modifier = Modifier.animateItem(),
                    ) {
                        Text(
                            text = if (isOpen) "▾ ${folder.name}" else "▸ ${folder.name}",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Normal,
                            ),
                            color = p.textSecondary,
                            modifier = Modifier
                                .clickable {
                                    expandedFolderId = if (isOpen) null else folder.id
                                }
                                .padding(vertical = 12.dp),
                        )
                        AnimatedVisibility(
                            visible = isOpen,
                            enter = expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
                            exit = shrinkVertically(tween(180, easing = FastOutSlowInEasing)) + fadeOut(tween(140)),
                        ) {
                            Column(horizontalAlignment = alignment) {
                                folder.appKeys.mapNotNull { appByKey[it] }.forEach { child ->
                                    Text(
                                        text = child.displayLabel(config.renamedApps),
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.Normal,
                                        ),
                                        color = p.textPrimary,
                                        modifier = Modifier
                                            .combinedClickable(
                                                onClick = { onLaunchApp(child) },
                                                onLongClick = { onAppLongPress(child) },
                                            )
                                            .padding(
                                                start = if (config.textAlign == TextAlignOption.LEFT) 18.dp else 0.dp,
                                                top = 8.dp,
                                                bottom = 8.dp,
                                            ),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom minimal icon row: Phone (left) · Apps (center) · Camera (right)
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (config.showCornerShortcuts) {
                    MinimalPhoneIcon(
                        color = p.textSecondary,
                        modifier = Modifier
                            .semantics { contentDescription = "Phone" }
                            .clickable(onClick = onOpenPhone)
                            .padding(8.dp),
                    )
                } else {
                    Text(
                        text = "Inbox",
                        style = MaterialTheme.typography.labelLarge,
                        color = p.textMuted,
                        modifier = Modifier
                            .clickable(onClick = onOpenNotifications)
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                    )
                }

                Text(
                    text = "Apps",
                    style = MaterialTheme.typography.labelLarge,
                    color = p.textSecondary,
                    modifier = Modifier
                        .clickable(onClick = onOpenDrawer)
                        .padding(vertical = 8.dp, horizontal = 12.dp),
                )

                if (config.showCornerShortcuts) {
                    MinimalCameraIcon(
                        color = p.textSecondary,
                        modifier = Modifier
                            .semantics { contentDescription = "Camera" }
                            .clickable(onClick = onOpenCamera)
                            .padding(8.dp),
                    )
                } else {
                    Spacer(Modifier.size(36.dp))
                }
            }
        }
    }
}

@Composable
private fun MinimalPhoneIcon(
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.28f, h * 0.14f)
            lineTo(w * 0.42f, h * 0.14f)
            lineTo(w * 0.46f, h * 0.34f)
            lineTo(w * 0.34f, h * 0.44f)
            quadraticTo(w * 0.42f, h * 0.60f, w * 0.56f, h * 0.66f)
            lineTo(w * 0.66f, h * 0.54f)
            lineTo(w * 0.86f, h * 0.58f)
            lineTo(w * 0.86f, h * 0.72f)
            quadraticTo(w * 0.84f, h * 0.86f, w * 0.68f, h * 0.86f)
            cubicTo(w * 0.36f, h * 0.84f, w * 0.16f, h * 0.62f, w * 0.14f, h * 0.30f)
            quadraticTo(w * 0.14f, h * 0.16f, w * 0.28f, h * 0.14f)
            close()
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(
                width = 1.6.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

@Composable
private fun MinimalCameraIcon(
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.08f, h * 0.26f),
            size = Size(w * 0.84f, h * 0.58f),
            cornerRadius = CornerRadius(3.dp.toPx()),
            style = stroke,
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.34f, h * 0.15f),
            size = Size(w * 0.32f, h * 0.12f),
            cornerRadius = CornerRadius(1.5.dp.toPx()),
            style = stroke,
        )
        drawCircle(
            color = color,
            radius = w * 0.17f,
            center = Offset(w * 0.5f, h * 0.55f),
            style = stroke,
        )
    }
}

@Composable
private fun MinimalFocusIcon(
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(20.dp)) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(color = color, radius = size.minDimension * 0.42f, center = c, style = stroke)
        drawCircle(color = color, radius = size.minDimension * 0.16f, center = c, style = stroke)
        drawCircle(color = color, radius = 1.6.dp.toPx(), center = c)
    }
}

@Composable
private fun MinimalSettingsIcon(
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(20.dp)) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val strokeWidth = 1.6.dp.toPx()
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        val innerR = size.minDimension * 0.16f
        val bodyR = size.minDimension * 0.31f
        val toothOuterR = size.minDimension * 0.46f
        drawCircle(color = color, radius = bodyR, center = c, style = stroke)
        drawCircle(color = color, radius = innerR, center = c, style = stroke)
        for (i in 0 until 8) {
            val angle = Math.toRadians((i * 45).toDouble())
            val start = Offset(
                x = c.x + (bodyR * cos(angle)).toFloat(),
                y = c.y + (bodyR * sin(angle)).toFloat(),
            )
            val end = Offset(
                x = c.x + (toothOuterR * cos(angle)).toFloat(),
                y = c.y + (toothOuterR * sin(angle)).toFloat(),
            )
            drawLine(
                color = color,
                start = start,
                end = end,
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round,
            )
        }
    }
}

private fun readBatteryPercent(context: android.content.Context): Int {
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        ?: return -1
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    return if (level >= 0 && scale > 0) (level * 100) / scale else -1
}
