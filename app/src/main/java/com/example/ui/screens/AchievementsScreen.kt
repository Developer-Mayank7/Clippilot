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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.ui.ClipPilotUiState
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberContainer
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioEmeraldContainer
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AchievementsScreen(uiState: ClipPilotUiState) {
    val m = uiState.metrics
    val sym = uiState.prefs.currencySymbol
    var selectedCategory by remember { mutableStateOf("All") }
    val categories = listOf("All", "Clips", "Consistency", "Earnings", "Records")

    val filtered = remember(uiState.achievements, selectedCategory) {
        if (selectedCategory == "All") uiState.achievements
        else uiState.achievements.filter { it.category == selectedCategory }
    }
    val unlockedCount = uiState.achievements.count { it.unlocked }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StudioCard(borderColor = StudioAmber.copy(alpha = 0.45f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("CREATOR LEVEL", style = MaterialTheme.typography.labelMedium, color = StudioAmber)
                        Text("Level ${m.levelNumber} • ${m.levelTitle}", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                    }
                    StatusPill(
                        text = "$unlockedCount / ${uiState.achievements.size} Unlocked",
                        textColor = StudioEmerald,
                        containerColor = StudioEmeraldContainer
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { m.levelProgress },
                    color = StudioAmber,
                    trackColor = StudioSurfaceElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${m.xpTotal} XP earned from editing, uploading, streaks, and income",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        item {
            StudioCard {
                Text("PERSONAL RECORDS", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Best Day Uploads", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text("${m.bestDayUploads}", style = MaterialTheme.typography.titleLarge, color = ElectricCyan)
                    }
                    Column {
                        Text("Best Day Income", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text("$sym${String.format("%.2f", m.bestDayEarnings)}", style = MaterialTheme.typography.titleLarge, color = StudioEmerald)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Best Streak", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text("${m.bestStreak} days", style = MaterialTheme.typography.titleLarge, color = StudioAmber)
                    }
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(categories) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat) }
                    )
                }
            }
        }

        items(filtered, key = { it.id }) { item ->
            StudioCard(
                borderColor = if (item.unlocked) StudioEmerald.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(if (item.unlocked) StudioEmeraldContainer else StudioSurfaceElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (item.unlocked) Icons.Filled.EmojiEvents else Icons.Filled.Lock,
                            contentDescription = item.title,
                            tint = if (item.unlocked) StudioEmerald else TextMuted,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(item.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            if (item.unlocked) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Unlocked",
                                    tint = StudioEmerald,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Text(item.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    StatusPill(
                        text = item.category,
                        textColor = if (item.unlocked) StudioAmber else TextMuted,
                        containerColor = if (item.unlocked) StudioAmberContainer else StudioSurfaceElevated
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { item.progressFraction },
                    color = if (item.unlocked) StudioEmerald else ElectricCyan,
                    trackColor = StudioSurfaceElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(item.progressLabel, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
        }
    }
}
