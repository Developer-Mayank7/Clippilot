package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.ClipPilotUiState
import com.example.ui.components.AddClipDialog
import com.example.ui.components.DualMilestoneProgressBar
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberContainer
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioEmeraldContainer
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioViolet
import com.example.ui.theme.StudioVioletContainer
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.DateUtil

@Composable
fun DashboardScreen(
    uiState: ClipPilotUiState,
    onAdjustEdited: (Int) -> Unit,
    onAdjustUploaded: (Int) -> Unit,
    onAddClipEntry: (String, String, String, String, Int?, String) -> Unit,
    onRefreshMotivation: () -> Unit,
    onOpenAiAssistant: () -> Unit,
    onOpenChannelAnalyst: () -> Unit,
    onOpenTrackClips: () -> Unit,
    onOpenEarnings: () -> Unit,
    onOpenWeeklyReport: () -> Unit
) {
    var showAddClipDialog by remember { mutableStateOf(false) }
    val m = uiState.metrics
    val sym = uiState.prefs.currencySymbol
    val todayDisplay = remember { DateUtil.formatDisplayDay(DateUtil.todayIso()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Studio Hero Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .border(1.dp, StudioBorder, RoundedCornerShape(22.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_studio_banner),
                    contentDescription = "ClipPilot studio workspace banner",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    StudioObsidian.copy(alpha = 0.55f),
                                    StudioObsidian.copy(alpha = 0.90f)
                                )
                            )
                        )
                )
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "CLIPPILOT STUDIO",
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan
                            )
                            Text(
                                text = todayDisplay,
                                style = MaterialTheme.typography.headlineSmall,
                                color = TextPrimary
                            )
                        }
                        StatusPill(
                            text = "LVL ${m.levelNumber} • ${m.levelTitle}",
                            textColor = StudioAmber,
                            containerColor = StudioAmberContainer
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(StudioSurface.copy(alpha = 0.85f))
                                .border(1.dp, StudioAmber.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocalFireDepartment,
                                contentDescription = "Current streak",
                                tint = StudioAmber,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${m.currentStreak}d streak",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(StudioSurface.copy(alpha = 0.85f))
                                .border(1.dp, ElectricCyan.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Upload,
                                contentDescription = "Lifetime uploads",
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${m.lifetimeUploaded} lifetime",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // 2. Today's Clip Pipeline Card
        item {
            StudioCard(borderColor = ElectricCyan.copy(alpha = 0.45f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "TODAY'S CLIP TARGET",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "${m.todayUploaded}",
                                style = MaterialTheme.typography.displaySmall,
                                color = TextPrimary
                            )
                            Text(
                                text = " / ${m.dailyIdealTarget} uploaded",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextSecondary,
                                modifier = Modifier.padding(bottom = 5.dp)
                            )
                        }
                    }
                    val statusBadge = when {
                        m.todayUploaded >= m.dailyIdealTarget -> "Ideal Goal Hit" to StudioEmerald
                        m.todayUploaded >= m.dailyMinTarget -> "Min Secured" to ElectricCyan
                        else -> "In Progress" to StudioAmber
                    }
                    StatusPill(
                        text = statusBadge.first,
                        textColor = statusBadge.second,
                        containerColor = statusBadge.second.copy(alpha = 0.16f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                DualMilestoneProgressBar(
                    current = m.todayUploaded,
                    minTarget = m.dailyMinTarget,
                    idealTarget = m.dailyIdealTarget
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Interactive + / - controls for Edited & Uploaded separately
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CounterControlTile(
                        label = "Edited",
                        count = m.todayEdited,
                        accent = ElectricCyan,
                        icon = Icons.Filled.ContentCut,
                        onDecrement = { onAdjustEdited(-1) },
                        onIncrement = { onAdjustEdited(1) },
                        minusTag = "dash_edited_minus",
                        plusTag = "dash_edited_plus",
                        modifier = Modifier.weight(1f)
                    )
                    CounterControlTile(
                        label = "Uploaded",
                        count = m.todayUploaded,
                        accent = StudioEmerald,
                        icon = Icons.Filled.Upload,
                        onDecrement = { onAdjustUploaded(-1) },
                        onIncrement = { onAdjustUploaded(1) },
                        minusTag = "dash_uploaded_minus",
                        plusTag = "dash_uploaded_plus",
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { showAddClipDialog = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = StudioObsidian
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("dash_log_named_clip_btn")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Log Named Clip", fontWeight = FontWeight.Bold)
                    }
                    TextButton(
                        onClick = onOpenTrackClips,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("History", color = ElectricCyan)
                    }
                }
            }
        }

        // 3. Today & Monthly Earnings Card
        item {
            StudioCard(onClick = onOpenEarnings) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "EARNINGS OVERVIEW",
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioEmerald
                    )
                    Text(
                        text = "Manage →",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Today", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text(
                            text = "$sym${String.format("%.2f", m.todayEarnings)}",
                            style = MaterialTheme.typography.headlineSmall,
                            color = TextPrimary
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("This Month", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text(
                            text = "$sym${String.format("%.2f", m.monthEarnings)}",
                            style = MaterialTheme.typography.headlineSmall,
                            color = StudioEmerald
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                val goalProgress = (m.monthEarnings / m.monthlyIncomeTarget.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { goalProgress },
                    color = StudioEmerald,
                    trackColor = StudioSurfaceElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${(goalProgress * 100).toInt()}% of $sym${String.format("%.0f", m.monthlyIncomeTarget)} monthly goal",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Text(
                        text = "Pending: $sym${String.format("%.0f", m.pendingEarnings)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioAmber
                    )
                }
            }
        }

        // 4. Quick Access: ClipPilot AI & Channel Analyst
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StudioCard(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_ai_assistant_card"),
                    containerColor = ElectricCyanContainer.copy(alpha = 0.55f),
                    borderColor = ElectricCyan.copy(alpha = 0.4f),
                    onClick = onOpenAiAssistant
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ElectricCyan.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SmartToy,
                            contentDescription = "ClipPilot AI Assistant",
                            tint = ElectricCyan
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("ClipPilot AI", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        "Ask about your week, pace & earnings",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                StudioCard(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_channel_analyst_card"),
                    containerColor = StudioVioletContainer.copy(alpha = 0.65f),
                    borderColor = StudioViolet.copy(alpha = 0.45f),
                    onClick = onOpenChannelAnalyst
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(StudioViolet.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayCircle,
                            contentDescription = "YouTube Channel Analyst",
                            tint = StudioViolet
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Channel Analyst", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        "Analyze videos & get next upload ideas",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 5. Daily Motivation & Weekly Report Quick Strip
        item {
            StudioCard(
                containerColor = StudioSurfaceElevated,
                borderColor = StudioAmber.copy(alpha = 0.35f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = "Daily motivation",
                            tint = StudioAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "DAILY FOCUS",
                            style = MaterialTheme.typography.labelMedium,
                            color = StudioAmber
                        )
                    }
                    IconButton(onClick = onRefreshMotivation) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh motivational message with AI",
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Text(
                    text = uiState.motivationText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    onClick = onOpenWeeklyReport,
                    shape = RoundedCornerShape(12.dp),
                    color = StudioSurface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, StudioBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Weekly AI Report & Next-Week Plan",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    if (showAddClipDialog) {
        AddClipDialog(
            onDismiss = { showAddClipDialog = false },
            onSave = { dateIso, title, platform, status, dur, notes ->
                onAddClipEntry(dateIso, title, platform, status, dur, notes)
                showAddClipDialog = false
            }
        )
    }
}

@Composable
private fun CounterControlTile(
    label: String,
    count: Int,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    minusTag: String,
    plusTag: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(StudioSurfaceElevated)
            .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(5.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = TextSecondary)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalIconButton(
                onClick = onDecrement,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = StudioSurface,
                    contentColor = TextSecondary
                ),
                modifier = Modifier.testTag(minusTag)
            ) {
                Icon(Icons.Filled.Remove, contentDescription = "Decrease $label")
            }
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.headlineMedium,
                color = accent,
                fontWeight = FontWeight.Bold
            )
            FilledTonalIconButton(
                onClick = onIncrement,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = accent.copy(alpha = 0.2f),
                    contentColor = accent
                ),
                modifier = Modifier.testTag(plusTag)
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Increase $label")
            }
        }
    }
}
