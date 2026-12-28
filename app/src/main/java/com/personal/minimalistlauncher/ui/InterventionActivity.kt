package com.personal.minimalistlauncher.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.minimalistlauncher.MinimalistApp
import com.personal.minimalistlauncher.service.PermissionUtils
import com.personal.minimalistlauncher.ui.theme.LocalStillnessPalette
import com.personal.minimalistlauncher.ui.theme.StillnessTheme
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class InterventionActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_BLOCKED
        val pkg = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
        val label = intent.getStringExtra(EXTRA_LABEL).orEmpty()
        val reason = intent.getStringExtra(EXTRA_REASON).orEmpty()
        val delaySec = intent.getIntExtra(EXTRA_DELAY_SEC, 10)
        val minutesUsed = intent.getIntExtra(EXTRA_MINUTES_USED, 0)
        val isDailyLimit = intent.getBooleanExtra(EXTRA_IS_DAILY_LIMIT, false)
        val isCommitted = intent.getBooleanExtra(EXTRA_IS_COMMITTED, false)
        val untilEpoch = intent.getLongExtra(EXTRA_UNTIL_MS, 0L)
        val prompt = intent.getStringExtra(EXTRA_PROMPT).orEmpty()

        val app = MinimalistApp.instance
        val opensToday = app.store.getTodayLaunchCount(pkg)

        setContent {
            val config by app.store.config.collectAsState()
            StillnessTheme(
                preset = config.effectiveThemePreset(),
                fontOption = config.fontOption,
                fontScale = config.fontScale,
            ) {
                when (mode) {
                    MODE_DELAY -> DelayScreen(
                        appLabel = label,
                        delaySeconds = delaySec,
                        prompt = prompt.ifBlank { config.mindfulPromptText },
                        opensToday = opensToday,
                        onCancel = {
                            goHome()
                            finish()
                        },
                        onCommitAndOpen = { chosenMinutes ->
                            app.store.recordAppLaunch(pkg)
                            app.store.setCommittedSession(pkg, chosenMinutes)
                            app.appRepository.launchPackageDirect(pkg)
                            finish()
                        },
                    )
                    MODE_REMINDER -> ReminderScreen(
                        appLabel = label,
                        minutesUsed = minutesUsed,
                        isDailyLimit = isDailyLimit,
                        isCommitted = isCommitted,
                        onLeave = {
                            app.store.clearCommittedSession(pkg)
                            goHome()
                            finish()
                        },
                        onExtend = { extraMin ->
                            app.store.setCommittedSession(pkg, extraMin)
                            finish()
                        },
                    )
                    else -> BlockedScreen(
                        appLabel = label,
                        reason = reason,
                        untilEpochMs = untilEpoch,
                        onGoHome = {
                            goHome()
                            finish()
                        },
                    )
                }
            }
        }
    }

    private fun goHome() {
        val target = if (PermissionUtils.isDefaultLauncher(this)) {
            Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        } else {
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        }
        startActivity(target)
    }

    companion object {
        private const val EXTRA_MODE = "mode"
        private const val EXTRA_PACKAGE = "pkg"
        private const val EXTRA_LABEL = "label"
        private const val EXTRA_REASON = "reason"
        private const val EXTRA_DELAY_SEC = "delay_sec"
        private const val EXTRA_MINUTES_USED = "minutes_used"
        private const val EXTRA_IS_DAILY_LIMIT = "is_daily_limit"
        private const val EXTRA_IS_COMMITTED = "is_committed"
        private const val EXTRA_UNTIL_MS = "until_ms"
        private const val EXTRA_PROMPT = "prompt"

        private const val MODE_DELAY = "delay"
        private const val MODE_REMINDER = "reminder"
        private const val MODE_BLOCKED = "blocked"

        fun showLaunchDelay(
            context: Context,
            packageName: String,
            appLabel: String,
            delaySeconds: Int,
            prompt: String,
        ) {
            val intent = Intent(context, InterventionActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(EXTRA_MODE, MODE_DELAY)
                putExtra(EXTRA_PACKAGE, packageName)
                putExtra(EXTRA_LABEL, appLabel)
                putExtra(EXTRA_DELAY_SEC, delaySeconds)
                putExtra(EXTRA_PROMPT, prompt)
            }
            context.startActivity(intent)
        }

        fun showReminder(
            context: Context,
            packageName: String,
            appLabel: String,
            minutesUsed: Int,
            isDailyLimit: Boolean,
            isCommitted: Boolean = false,
        ) {
            val intent = Intent(context, InterventionActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(EXTRA_MODE, MODE_REMINDER)
                putExtra(EXTRA_PACKAGE, packageName)
                putExtra(EXTRA_LABEL, appLabel)
                putExtra(EXTRA_MINUTES_USED, minutesUsed)
                putExtra(EXTRA_IS_DAILY_LIMIT, isDailyLimit)
                putExtra(EXTRA_IS_COMMITTED, isCommitted)
            }
            context.startActivity(intent)
        }

        fun showBlocked(
            context: Context,
            packageName: String,
            appLabel: String,
            reason: String,
            untilEpochMs: Long,
        ) {
            val intent = Intent(context, InterventionActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(EXTRA_MODE, MODE_BLOCKED)
                putExtra(EXTRA_PACKAGE, packageName)
                putExtra(EXTRA_LABEL, appLabel)
                putExtra(EXTRA_REASON, reason)
                putExtra(EXTRA_UNTIL_MS, untilEpochMs)
            }
            context.startActivity(intent)
        }
    }
}

@Composable
private fun DelayScreen(
    appLabel: String,
    delaySeconds: Int,
    prompt: String,
    opensToday: Int = 0,
    onCancel: () -> Unit,
    onCommitAndOpen: (Int) -> Unit,
) {
    val p = LocalStillnessPalette.current
    var remaining by remember { mutableIntStateOf(delaySeconds.coerceAtLeast(1)) }
    LaunchedEffect(Unit) {
        while (remaining > 0) {
            delay(1000L)
            remaining -= 1
        }
    }
    val progress by animateFloatAsState(
        targetValue = 1f - (remaining.toFloat() / delaySeconds.coerceAtLeast(1)),
        animationSpec = tween(durationMillis = 900, easing = LinearEasing),
        label = "delayProgress",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(p.background)
            .padding(horizontal = 30.dp, vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = remaining > 0,
            transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(250)) },
            label = "delayToCommit",
        ) { countingDown ->
            if (countingDown) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(182.dp)) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawArc(
                                color = p.divider,
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                            )
                            drawArc(
                                color = p.textPrimary,
                                startAngle = -90f,
                                sweepAngle = 360f * progress,
                                useCenter = false,
                                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                            )
                        }
                        Text(
                            text = "$remaining",
                            fontSize = 46.sp,
                            fontWeight = FontWeight.Light,
                            color = p.textPrimary,
                        )
                    }
                    Spacer(Modifier.height(34.dp))
                    Text(
                        text = "Pause before $appLabel",
                        style = MaterialTheme.typography.headlineMedium,
                        color = p.textPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.bodyLarge,
                        color = p.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                    if (opensToday > 0) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Opened ${opensToday}× today",
                            style = MaterialTheme.typography.labelLarge,
                            color = p.textMuted,
                        )
                    }
                    Spacer(Modifier.height(42.dp))
                    Button(
                        onClick = onCancel,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = p.textPrimary,
                            contentColor = p.background,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                    ) {
                        Text("Leave $appLabel")
                    }
                }
            } else {
                // Pre-launch intentional time commitment picker (1m / 5m / 10m / 15m)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(p.surface)
                        .border(1.dp, p.divider, RoundedCornerShape(24.dp))
                        .padding(horizontal = 24.dp, vertical = 30.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "Are you sure you want to open $appLabel?",
                        style = MaterialTheme.typography.titleLarge,
                        color = p.textPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Choose how long you'll spend",
                        style = MaterialTheme.typography.bodyMedium,
                        color = p.textMuted,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(26.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        DurationChoiceCard("1 min", modifier = Modifier.weight(1f)) {
                            onCommitAndOpen(1)
                        }
                        DurationChoiceCard("5 min", modifier = Modifier.weight(1f)) {
                            onCommitAndOpen(5)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        DurationChoiceCard("10 min", modifier = Modifier.weight(1f)) {
                            onCommitAndOpen(10)
                        }
                        DurationChoiceCard("15 min", modifier = Modifier.weight(1f)) {
                            onCommitAndOpen(15)
                        }
                    }
                    Spacer(Modifier.height(22.dp))
                    Button(
                        onClick = onCancel,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = p.surfaceElevated,
                            contentColor = p.textPrimary,
                        ),
                        shape = RoundedCornerShape(28.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Text(
                            text = "CLOSE",
                            style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.6.sp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DurationChoiceCard(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val p = LocalStillnessPalette.current
    Box(
        modifier = modifier
            .height(58.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(p.surfaceElevated)
            .border(1.dp, p.divider, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = p.textPrimary,
        )
    }
}

@Composable
private fun ReminderScreen(
    appLabel: String,
    minutesUsed: Int,
    isDailyLimit: Boolean,
    isCommitted: Boolean,
    onLeave: () -> Unit,
    onExtend: (Int) -> Unit,
) {
    val p = LocalStillnessPalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(p.background)
            .padding(horizontal = 28.dp, vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(p.surface)
                .border(1.dp, p.divider, RoundedCornerShape(26.dp))
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = when {
                    isDailyLimit -> "DAILY LIMIT REACHED"
                    isCommitted -> "TIME'S UP"
                    else -> "IN-APP TIME REMINDER"
                },
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.sp),
                color = p.textMuted,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = when {
                    isDailyLimit -> "You've reached your daily limit on $appLabel (${minutesUsed}m)."
                    isCommitted -> "The time you have decided to spend on $appLabel has run out."
                    else -> "You've spent $minutesUsed min in $appLabel this session."
                },
                style = MaterialTheme.typography.titleMedium,
                color = p.textPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))
            Button(
                onClick = onLeave,
                colors = ButtonDefaults.buttonColors(
                    containerColor = p.textPrimary,
                    contentColor = p.background,
                ),
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Text(
                    text = "TAKE ME OUT",
                    style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.2.sp),
                )
            }
            Spacer(Modifier.height(22.dp))
            Text(
                text = "More time",
                style = MaterialTheme.typography.bodyMedium,
                color = p.textSecondary,
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { onExtend(15) },
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("15 min", color = p.textSecondary, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { onExtend(1) },
                    shape = RoundedCornerShape(24.dp),
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, p.textPrimary),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("1 min", color = p.textPrimary, maxLines = 1)
                }
                OutlinedButton(
                    onClick = { onExtend(5) },
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("5 min", color = p.textSecondary, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun BlockedScreen(
    appLabel: String,
    reason: String,
    untilEpochMs: Long,
    onGoHome: () -> Unit,
) {
    val p = LocalStillnessPalette.current
    val untilLabel = remember(untilEpochMs) {
        if (untilEpochMs > System.currentTimeMillis() + 120_000L) {
            val fmt = SimpleDateFormat("EEE, MMM d · HH:mm", Locale.getDefault())
            "Blocked until ${fmt.format(Date(untilEpochMs))}"
        } else null
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(p.background)
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "BLOCKED",
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.4.sp),
            color = p.danger,
        )
        Spacer(Modifier.height(18.dp))
        Text(
            text = appLabel,
            style = MaterialTheme.typography.headlineMedium,
            color = p.textPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        if (reason.isNotBlank()) {
            Text(
                text = reason,
                style = MaterialTheme.typography.bodyLarge,
                color = p.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
        if (untilLabel != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = untilLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = p.textMuted,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(44.dp))
        Button(
            onClick = onGoHome,
            colors = ButtonDefaults.buttonColors(
                containerColor = p.textPrimary,
                contentColor = p.background,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
        ) {
            Text("Back to Stillness")
        }
    }
}
