package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.ChannelProfileEntity
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberContainer
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioEmeraldContainer
import com.example.ui.theme.StudioViolet
import com.example.ui.theme.StudioVioletContainer
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AiHubScreen(
    channelProfile: ChannelProfileEntity?,
    weeklyReportCount: Int,
    unlockedAchievements: Int,
    totalAchievements: Int,
    onOpenChannelAnalyst: () -> Unit,
    onOpenAiAssistant: () -> Unit,
    onOpenWeeklyReport: () -> Unit,
    onOpenAchievements: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text("AI STRATEGY & INSIGHTS", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                Spacer(modifier = Modifier.height(2.dp))
                Text("ClipPilot Intelligence Hub", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                Text(
                    "Grounded in your real local logs and connected YouTube channel metrics.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        item {
            HubFeatureCard(
                title = "YouTube Channel Analyst",
                subtitle = if (channelProfile != null) {
                    "Connected: ${channelProfile.title} • Analyze velocity, hooks & get next upload ideas"
                } else {
                    "Connect your YouTube channel to analyze videos & generate next upload ideas"
                },
                badgeText = "PRIORITY AI",
                accent = StudioViolet,
                container = StudioVioletContainer.copy(alpha = 0.45f),
                icon = Icons.Filled.PlayCircle,
                tag = "hub_channel_analyst",
                onClick = onOpenChannelAnalyst
            )
        }

        item {
            HubFeatureCard(
                title = "ClipPilot AI Assistant",
                subtitle = "Ask questions about your week, daily pace, workflow bottlenecks, and income targets.",
                badgeText = "LIVE DATA",
                accent = ElectricCyan,
                container = ElectricCyanContainer.copy(alpha = 0.45f),
                icon = Icons.Filled.SmartToy,
                tag = "hub_ai_assistant",
                onClick = onOpenAiAssistant
            )
        }

        item {
            HubFeatureCard(
                title = "Weekly AI Reports",
                subtitle = "$weeklyReportCount saved 7-day report(s) with best/weakest uploads and next-week ideas.",
                badgeText = "7-DAY CYCLE",
                accent = StudioEmerald,
                container = StudioEmeraldContainer.copy(alpha = 0.45f),
                icon = Icons.Filled.AutoAwesome,
                tag = "hub_weekly_reports",
                onClick = onOpenWeeklyReport
            )
        }

        item {
            HubFeatureCard(
                title = "Achievements & Records",
                subtitle = "$unlockedAchievements of $totalAchievements milestones unlocked across clips, streaks & earnings.",
                badgeText = "MILESTONES",
                accent = StudioAmber,
                container = StudioAmberContainer.copy(alpha = 0.45f),
                icon = Icons.Filled.EmojiEvents,
                tag = "hub_achievements",
                onClick = onOpenAchievements
            )
        }
    }
}

@Composable
private fun HubFeatureCard(
    title: String,
    subtitle: String,
    badgeText: String,
    accent: Color,
    container: Color,
    icon: ImageVector,
    tag: String,
    onClick: () -> Unit
) {
    StudioCard(
        modifier = Modifier.testTag(tag),
        containerColor = container,
        borderColor = accent.copy(alpha = 0.45f),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(24.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(title, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    StatusPill(text = badgeText, textColor = accent, containerColor = accent.copy(alpha = 0.16f))
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = TextMuted)
        }
    }
}
