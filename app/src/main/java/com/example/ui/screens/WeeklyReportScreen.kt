package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.WeeklyReportEntity
import com.example.ui.WeeklyReportActionState
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCrimson
import com.example.ui.theme.StudioCrimsonContainer
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioEmeraldContainer
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun WeeklyReportScreen(
    reports: List<WeeklyReportEntity>,
    currencySymbol: String,
    actionState: WeeklyReportActionState,
    onGenerateReport: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StudioCard(borderColor = ElectricCyan.copy(alpha = 0.4f)) {
                Text("7-DAY WEEKLY AI REPORT", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Synthesizes clips edited, uploads, completion rate, earnings, best/weakest uploads, channel trends, and next week's content ideas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))
                val loading = actionState is WeeklyReportActionState.Loading
                Button(
                    onClick = onGenerateReport,
                    enabled = !loading,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = StudioObsidian),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("generate_weekly_report_btn")
                ) {
                    if (loading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = StudioObsidian)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Generating 7-Day Report...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Generate Weekly AI Report", fontWeight = FontWeight.Bold)
                    }
                }
                if (actionState is WeeklyReportActionState.Error) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(StudioCrimsonContainer)
                            .padding(10.dp)
                    ) {
                        Text(actionState.message, style = MaterialTheme.typography.bodySmall, color = StudioCrimson)
                    }
                }
            }
        }

        if (reports.isEmpty()) {
            item {
                StudioCard {
                    Text("No weekly reports generated yet", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Tap \"Generate Weekly AI Report\" above to evaluate your past 7 days and plan next week's clips.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        } else {
            items(reports, key = { it.id }) { report ->
                WeeklyReportCard(report = report, currencySymbol = currencySymbol)
            }
        }
    }
}

@Composable
private fun WeeklyReportCard(report: WeeklyReportEntity, currencySymbol: String) {
    val json = remember(report.reportJson) { runCatching { JSONObject(report.reportJson) }.getOrNull() }

    StudioCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${report.weekStartIso} → ${report.weekEndIso}", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
            StatusPill(
                text = "${report.completionRatePercent}% Completion",
                textColor = StudioEmerald,
                containerColor = StudioEmeraldContainer
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = json?.optString("headline")?.ifBlank { "Weekly Clipping Summary" } ?: "Weekly Clipping Summary",
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("Edited", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Text("${report.clipsEdited}", style = MaterialTheme.typography.titleMedium, color = ElectricCyan)
            }
            Column {
                Text("Uploaded", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Text("${report.clipsUploaded}", style = MaterialTheme.typography.titleMedium, color = StudioEmerald)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Earned", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Text("$currencySymbol${String.format("%.2f", report.totalEarnings)}", style = MaterialTheme.typography.titleMedium, color = StudioAmber)
            }
        }

        if (json != null) {
            Spacer(modifier = Modifier.height(12.dp))
            ReportTextSection("Productivity", json.optString("productivityAssessment"))
            ReportTextSection("Earnings", json.optString("earningsSummary"))
            ReportListSection("Best Performing Uploads", json.optJSONArray("bestUploads"), StudioEmerald)
            ReportListSection("Weakest / Bottlenecks", json.optJSONArray("weakestUploads"), StudioAmber)
            ReportTextSection("Channel Trends", json.optString("channelTrends"))
            ReportListSection("Suggested Improvements", json.optJSONArray("suggestedImprovements"), ElectricCyan)
            ReportListSection("Next Week Content Ideas", json.optJSONArray("nextWeekContentIdeas"), StudioEmerald)
        }
    }
}

@Composable
private fun ReportTextSection(label: String, text: String) {
    if (text.isBlank()) return
    Text(label, style = MaterialTheme.typography.labelLarge, color = ElectricCyan)
    Text(text, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
private fun ReportListSection(label: String, arr: JSONArray?, color: androidx.compose.ui.graphics.Color) {
    if (arr == null || arr.length() == 0) return
    Text(label, style = MaterialTheme.typography.labelLarge, color = color)
    for (i in 0 until arr.length()) {
        val line = arr.optString(i)
        if (line.isNotBlank()) {
            Text("• $line", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
}
