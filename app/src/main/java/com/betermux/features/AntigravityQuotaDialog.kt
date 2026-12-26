package com.betermux.features

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.betermux.theme.LocalWarpPalette
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private fun formatPct(fraction: Double): String {
    val safe = if (fraction.isFinite()) fraction.coerceIn(0.0, 1.0) else 0.0
    return String.format(Locale.US, "%.2f%%", safe * 100.0)
}

private fun formatLastUpdated(lastUpdatedMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    val ageMs = (nowMs - lastUpdatedMs).coerceAtLeast(0L)
    val ageMin = ageMs / 60_000L
    return when {
        ageMs < 60_000L -> "Updated just now"
        ageMin < 60L -> "Updated ${ageMin}m ago"
        ageMin < 24L * 60L -> "Updated ${ageMin / 60L}h ago"
        else -> "Updated ${ageMin / (24L * 60L)}d ago"
    }
}

@Composable
fun AntigravityQuotaDialog(
    onDismiss: () -> Unit,
    onRunLoginInTerminal: () -> Unit,
) {
    val context = LocalContext.current
    val palette = LocalWarpPalette.current
    val accent = MaterialTheme.colorScheme.primary
    val scope = rememberCoroutineScope()
    val state by AntigravityQuotaManager.state.collectAsState()

    LaunchedEffect(Unit) {
        AntigravityQuotaManager.refresh(context)
    }

    val cardShape = RoundedCornerShape(10.dp)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Antigravity Quota",
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (state.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = accent
                    )
                } else {
                    IconButton(
                        onClick = { scope.launch { AntigravityQuotaManager.refresh(context) } },
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("agy_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh quota",
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Account card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surfaceElevated, cardShape)
                        .border(1.dp, palette.borderSubtle, cardShape)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when {
                                !state.isCliInstalled -> "agy CLI not installed"
                                state.isLoggedIn -> "Signed in to Antigravity"
                                else -> "Not signed in"
                            },
                            color = when {
                                !state.isCliInstalled -> palette.error
                                state.isLoggedIn -> palette.success
                                else -> palette.warning
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        state.lastUpdatedMs?.let { updatedMs ->
                            val isStale = (System.currentTimeMillis() - updatedMs) >= 10L * 60_000L
                            Text(
                                text = formatLastUpdated(updatedMs),
                                color = if (isStale) palette.warning else palette.textMuted,
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    state.errorMessage?.let { err ->
                        Text(
                            text = err,
                            color = palette.textSecondary,
                            fontSize = 11.5.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!state.isLoggedIn) {
                            Button(
                                onClick = {
                                    onDismiss()
                                    onRunLoginInTerminal()
                                },
                                enabled = state.isCliInstalled,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("agy_login_button")
                            ) {
                                Text("Sign in (agy login)")
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    onDismiss()
                                    onRunLoginInTerminal()
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Switch Account")
                            }
                            OutlinedButton(
                                onClick = { scope.launch { AntigravityQuotaManager.logout(context) } },
                                modifier = Modifier.testTag("agy_logout_button")
                            ) {
                                Text("Sign Out")
                            }
                        }
                    }
                }

                // Multi-day planner card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surfaceElevated, cardShape)
                        .border(1.dp, palette.borderSubtle, cardShape)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Multi-Day Quota Plan",
                        color = palette.textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    // Days stepper (1..7)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Divide quota across ${state.targetDays} ${if (state.targetDays == 1) "day" else "days"}",
                                color = palette.textPrimary,
                                fontSize = 13.sp
                            )
                            val dailyPct = formatPct(1.0 / state.targetDays)
                            Text(
                                text = "Daily allowance: ~$dailyPct of weekly quota",
                                color = palette.textSecondary,
                                fontSize = 11.5.sp
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    AntigravityQuotaManager.setTargetDays(context, state.targetDays - 1)
                                },
                                enabled = state.targetDays > 1,
                                modifier = Modifier.testTag("agy_days_minus")
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease days")
                            }
                            Text(
                                text = "${state.targetDays}d",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            IconButton(
                                onClick = {
                                    AntigravityQuotaManager.setTargetDays(context, state.targetDays + 1)
                                },
                                enabled = state.targetDays < 7,
                                modifier = Modifier.testTag("agy_days_plus")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Increase days")
                            }
                        }
                    }

                    // Model group selector
                    val weeklyOptions = state.groups.mapNotNull { group ->
                        val weekly = group.buckets.firstOrNull { it.window == "weekly" }
                        if (weekly != null) group.name to weekly.id else null
                    }
                    if (weeklyOptions.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            weeklyOptions.forEach { (groupName, bucketId) ->
                                val selected = state.selectedBucketId == bucketId
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (selected) accent.copy(alpha = 0.18f) else palette.surface,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .border(
                                            1.dp,
                                            if (selected) accent else palette.borderSubtle,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable {
                                            AntigravityQuotaManager.setSelectedBucketId(context, bucketId)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = groupName.removeSuffix(" Models").removeSuffix(" models"),
                                        color = if (selected) accent else palette.textSecondary,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Daily budget progress
                    state.budget?.let { budget ->
                        val usedPct = formatPct(budget.usedTodayFraction)
                        val leftPct = formatPct(budget.remainingTodayFraction)
                        val dailyPct = formatPct(budget.dailyBudgetFraction)
                        val progress = if (budget.dailyBudgetFraction > 0.0) {
                            (budget.usedTodayFraction / budget.dailyBudgetFraction).toFloat().coerceIn(0f, 1f)
                        } else 1f

                        HorizontalDivider(color = palette.borderSubtle)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Today (${budget.groupName})",
                                color = palette.textSecondary,
                                fontSize = 12.sp
                            )
                            Text(
                                text = if (budget.isDailyLimitReached) {
                                    "Daily limit reached ($usedPct / $dailyPct)"
                                } else {
                                    "$leftPct left today ($usedPct / $dailyPct used)"
                                },
                                color = if (budget.isDailyLimitReached) palette.error else palette.success,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = if (budget.isDailyLimitReached) palette.error else accent,
                            trackColor = palette.surface
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = { AntigravityQuotaManager.resetTodayBaseline(context) }
                            ) {
                                Text("Reset Today's Baseline", fontSize = 12.sp)
                            }
                        }
                    }

                    // Notification toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Notify when daily limit reached",
                            color = palette.textPrimary,
                            fontSize = 12.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = state.notificationsEnabled,
                            onCheckedChange = {
                                AntigravityQuotaManager.setNotificationsEnabled(context, it)
                            }
                        )
                    }
                }

                // Detailed quota buckets
                if (state.groups.isNotEmpty()) {
                    state.groups.forEach { group ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(palette.surfaceElevated, cardShape)
                                .border(1.dp, palette.borderSubtle, cardShape)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = group.name,
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            group.buckets.forEach { bucket ->
                                val pct = (bucket.remainingFraction * 100.0).roundToInt()
                                val pctLabel = formatPct(bucket.remainingFraction)
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = bucket.name,
                                            color = palette.textSecondary,
                                            fontSize = 12.sp,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (bucket.disabled) "disabled" else "$pctLabel left",
                                            color = when {
                                                bucket.disabled -> palette.textMuted
                                                pct <= 15 -> palette.error
                                                pct <= 35 -> palette.warning
                                                else -> palette.success
                                            },
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                    if (!bucket.disabled) {
                                        LinearProgressIndicator(
                                            progress = { bucket.remainingFraction.toFloat().coerceIn(0f, 1f) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(2.dp)),
                                            color = when {
                                                pct <= 15 -> palette.error
                                                pct <= 35 -> palette.warning
                                                else -> accent
                                            },
                                            trackColor = palette.surface
                                        )
                                    }
                                    bucket.resetTimeIso?.let { resetIso ->
                                        Text(
                                            text = "Resets: $resetIso",
                                            color = palette.textMuted,
                                            fontSize = 10.5.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
