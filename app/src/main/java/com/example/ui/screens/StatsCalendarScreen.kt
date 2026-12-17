package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.ClipPilotUiState
import com.example.ui.components.StudioCard
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.DateUtil
import java.util.Calendar

@Composable
fun StatsCalendarScreen(
    uiState: ClipPilotUiState,
    onOpenAchievements: () -> Unit
) {
    val m = uiState.metrics
    val sym = uiState.prefs.currencySymbol
    val logMap = remember(uiState.dailyLogs) { uiState.dailyLogs.associateBy { it.dateIso } }
    val todayIso = remember { DateUtil.todayIso() }

    val nowCal = remember { Calendar.getInstance() }
    var displayYear by remember { mutableIntStateOf(nowCal.get(Calendar.YEAR)) }
    var displayMonth by remember { mutableIntStateOf(nowCal.get(Calendar.MONTH)) }
    var selectedDateIso by remember { mutableStateOf(todayIso) }

    val last14Days = remember(uiState.dailyLogs, todayIso) {
        (13 downTo 0).map { d ->
            val iso = DateUtil.daysAgoIso(d, todayIso)
            val log = logMap[iso]
            Triple(iso, log?.uploadedCount ?: 0, log?.editedCount ?: 0)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Key Performance Metrics
        item {
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("PERFORMANCE ANALYTICS", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                    TextButton(onClick = onOpenAchievements) {
                        Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = StudioAmber, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Milestones", color = StudioAmber)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StatCell("Current Streak", "${m.currentStreak}d", StudioAmber, Modifier.weight(1f))
                    StatCell("Best Streak", "${m.bestStreak}d", ElectricCyan, Modifier.weight(1f))
                    StatCell("Completion", "${m.completionRatePercent}%", StudioEmerald, Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    StatCell("7d Uploaded", "${m.weekUploaded}", TextPrimary, Modifier.weight(1f))
                    StatCell("7d Edited", "${m.weekEdited}", TextSecondary, Modifier.weight(1f))
                    StatCell("7d Income", "$sym${String.format("%.0f", m.weekEarnings)}", StudioEmerald, Modifier.weight(1f))
                }
            }
        }

        // 2. 14-Day Output Chart
        item {
            StudioCard {
                Text("14-DAY UPLOAD VELOCITY", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Dashed amber = min (${m.dailyMinTarget}) • Dashed green = ideal (${m.dailyIdealTarget})",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(14.dp))
                val maxY = maxOf(m.dailyIdealTarget + 1, last14Days.maxOfOrNull { it.second } ?: 5)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                ) {
                    val barCount = last14Days.size
                    val slotWidth = size.width / barCount
                    val barWidth = slotWidth * 0.58f
                    val chartHeight = size.height

                    // Target reference lines
                    val minY = chartHeight * (1f - (m.dailyMinTarget.toFloat() / maxY))
                    val idealY = chartHeight * (1f - (m.dailyIdealTarget.toFloat() / maxY))

                    drawLine(
                        color = StudioAmber.copy(alpha = 0.65f),
                        start = Offset(0f, minY),
                        end = Offset(size.width, minY),
                        strokeWidth = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    )
                    drawLine(
                        color = StudioEmerald.copy(alpha = 0.65f),
                        start = Offset(0f, idealY),
                        end = Offset(size.width, idealY),
                        strokeWidth = 2f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    )

                    last14Days.forEachIndexed { idx, (_, uploaded, _) ->
                        val frac = (uploaded.toFloat() / maxY).coerceIn(0f, 1f)
                        val barH = maxOf(6f, chartHeight * frac)
                        val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                        val y = chartHeight - barH
                        val color = when {
                            uploaded >= m.dailyIdealTarget -> StudioEmerald
                            uploaded >= m.dailyMinTarget -> ElectricCyan
                            uploaded > 0 -> StudioAmber
                            else -> StudioSurfaceElevated
                        }
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(x, y),
                            size = Size(barWidth, barH),
                            cornerRadius = CornerRadius(8f, 8f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(DateUtil.formatShortDay(last14Days.first().first), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    Text("Today", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                }
            }
        }

        // 3. Activity History Calendar
        item {
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        if (displayMonth == 0) {
                            displayMonth = 11
                            displayYear--
                        } else {
                            displayMonth--
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month", tint = TextPrimary)
                    }
                    Text(
                        text = DateUtil.formatMonthYear(displayYear, displayMonth),
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    IconButton(onClick = {
                        if (displayMonth == 11) {
                            displayMonth = 0
                            displayYear++
                        } else {
                            displayMonth++
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month", tint = TextPrimary)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                val weekHeaders = listOf("M", "T", "W", "T", "F", "S", "S")
                Row(modifier = Modifier.fillMaxWidth()) {
                    weekHeaders.forEach { h ->
                        Text(
                            text = h,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelMedium,
                            color = TextMuted
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))

                val daysCount = DateUtil.daysInMonth(displayYear, displayMonth)
                val offset = DateUtil.firstDayOfWeekOffset(displayYear, displayMonth)
                val totalCells = offset + daysCount
                val rows = (totalCells + 6) / 7

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (r in 0 until rows) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (c in 0 until 7) {
                                val cellIndex = r * 7 + c
                                val dayNum = cellIndex - offset + 1
                                if (dayNum in 1..daysCount) {
                                    val iso = DateUtil.formatIsoForMonthDay(displayYear, displayMonth, dayNum)
                                    val log = logMap[iso]
                                    val uploaded = log?.uploadedCount ?: 0
                                    val isSelected = iso == selectedDateIso
                                    val bgColor = when {
                                        uploaded >= m.dailyIdealTarget -> StudioEmerald.copy(alpha = 0.35f)
                                        uploaded >= m.dailyMinTarget -> ElectricCyan.copy(alpha = 0.30f)
                                        uploaded > 0 -> StudioAmber.copy(alpha = 0.28f)
                                        else -> StudioSurfaceElevated
                                    }
                                    val borderCol = if (isSelected) ElectricCyan else StudioBorder
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(bgColor)
                                            .border(if (isSelected) 2.dp else 1.dp, borderCol, RoundedCornerShape(10.dp))
                                            .clickable { selectedDateIso = iso },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = dayNum.toString(),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = TextPrimary
                                            )
                                            if (uploaded > 0) {
                                                Text(
                                                    text = "$uploaded",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (uploaded >= m.dailyIdealTarget) StudioEmerald else ElectricCyan
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                // Selected Day Detail Card
                val selectedLog = logMap[selectedDateIso]
                val dayEarnings = uiState.earnings.filter { it.dateIso == selectedDateIso }.sumOf { it.amount }
                val dayClips = uiState.clipEntries.filter { it.dateIso == selectedDateIso }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(StudioSurfaceElevated)
                        .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = DateUtil.formatDisplayDay(selectedDateIso),
                        style = MaterialTheme.typography.titleMedium,
                        color = ElectricCyan
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Edited: ${selectedLog?.editedCount ?: 0} • Uploaded: ${selectedLog?.uploadedCount ?: 0} • Earned: $sym${String.format("%.2f", dayEarnings)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                    if (dayClips.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        dayClips.forEach { clip ->
                            Text(
                                text = "• [${clip.status}] ${clip.title} (${clip.platform})",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCell(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Text(value, style = MaterialTheme.typography.headlineSmall, color = color, fontWeight = FontWeight.Bold)
    }
}
