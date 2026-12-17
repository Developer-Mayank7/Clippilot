package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.ChannelAnalysisEntity
import com.example.data.local.ChannelProfileEntity
import com.example.data.local.ChannelVideoEntity
import com.example.ui.AnalystActionState
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberContainer
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCrimson
import com.example.ui.theme.StudioCrimsonContainer
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioEmeraldContainer
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioViolet
import com.example.ui.theme.StudioVioletContainer
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import org.json.JSONArray
import org.json.JSONObject

private data class NextVideoRecommendation(
    val videoIdea: String,
    val recommendedFormat: String,
    val suggestedTitle: String,
    val suggestedHook: String,
    val topicCategory: String,
    val reasonAndEvidence: String
)

private data class ParsedChannelAnalysis(
    val overallChannelHealth: String,
    val bestPerforming: List<String>,
    val weakestPerforming: List<String>,
    val winningTopicsAndFormats: List<String>,
    val performanceTrend: String,
    val unavailableDataNotice: String,
    val recommendations: List<NextVideoRecommendation>,
    val epistemicCaveat: String
)

@Composable
fun ChannelAnalystScreen(
    consentGranted: Boolean,
    savedApiKey: String,
    channelProfile: ChannelProfileEntity?,
    videos: List<ChannelVideoEntity>,
    latestAnalysis: ChannelAnalysisEntity?,
    actionState: AnalystActionState,
    onToggleConsent: (Boolean) -> Unit,
    onSaveApiKey: (String) -> Unit,
    onSyncAndAnalyze: (String) -> Unit,
    onReanalyze: () -> Unit,
    onDisconnect: () -> Unit
) {
    var channelInput by remember(channelProfile?.channelUrl) {
        mutableStateOf(channelProfile?.handle?.ifBlank { channelProfile.channelUrl } ?: "")
    }
    var showApiKeyField by remember { mutableStateOf(false) }
    var apiKeyDraft by remember(savedApiKey) { mutableStateOf(savedApiKey) }

    val parsed = remember(latestAnalysis?.summaryJson) {
        latestAnalysis?.summaryJson?.let { parseChannelAnalysisJson(it) }
    }
    val hasNewUploadsSinceAnalysis = channelProfile != null &&
        videos.isNotEmpty() &&
        videos.size != channelProfile.lastAnalyzedVideoCount

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Connection & Explicit Permission Card
        item {
            StudioCard(borderColor = StudioViolet.copy(alpha = 0.45f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.PlayCircle, contentDescription = null, tint = StudioViolet, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("YOUTUBE CHANNEL ANALYST", style = MaterialTheme.typography.labelMedium, color = StudioViolet)
                    }
                    if (channelProfile != null) {
                        IconButton(onClick = onDisconnect) {
                            Icon(Icons.Filled.LinkOff, contentDescription = "Disconnect channel", tint = TextMuted)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Explicit consent switch before connecting
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(StudioSurfaceElevated)
                        .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = if (consentGranted) StudioEmerald else TextMuted)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("Permission to Fetch Channel Data", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(
                                "Explicit consent required before fetching videos & passing public metadata to AI.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    Switch(
                        checked = consentGranted,
                        onCheckedChange = onToggleConsent,
                        modifier = Modifier.testTag("youtube_consent_switch")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = channelInput,
                    onValueChange = { channelInput = it },
                    label = { Text("YouTube Channel URL, @handle, or UC... ID") },
                    placeholder = { Text("e.g. https://youtube.com/@YourHandle") },
                    singleLine = true,
                    enabled = consentGranted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("youtube_channel_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { showApiKeyField = !showApiKeyField }) {
                        Text(
                            if (showApiKeyField) "Hide API Key Options"
                            else if (savedApiKey.isNotBlank()) "YouTube API Key: Configured"
                            else "Optional: Add Free YouTube Data API v3 Key",
                            style = MaterialTheme.typography.bodySmall,
                            color = ElectricCyan
                        )
                    }
                }

                if (showApiKeyField) {
                    OutlinedTextField(
                        value = apiKeyDraft,
                        onValueChange = { apiKeyDraft = it },
                        label = { Text("YouTube Data API v3 Key (Optional)") },
                        placeholder = { Text("Leave blank for zero-cost public RSS mode") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { onSaveApiKey(apiKeyDraft) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save API Key Locally")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                val isLoading = actionState is AnalystActionState.Loading
                Button(
                    onClick = { onSyncAndAnalyze(channelInput) },
                    enabled = consentGranted && channelInput.isNotBlank() && !isLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioViolet, contentColor = StudioObsidian),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("sync_analyze_channel_btn")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = StudioObsidian)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text((actionState as AnalystActionState.Loading).status, fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sync Channel & Analyze Next Videos", fontWeight = FontWeight.Bold)
                    }
                }

                if (actionState is AnalystActionState.Success) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(actionState.message, style = MaterialTheme.typography.bodySmall, color = StudioEmerald)
                }
                if (actionState is AnalystActionState.Error) {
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

        // 2. Connected Channel Summary + Continuous Learning Banner
        if (channelProfile != null) {
            item {
                StudioCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!channelProfile.thumbnailUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = channelProfile.thumbnailUrl,
                                contentDescription = "Channel avatar",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(channelProfile.title, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                            Text(
                                "${videos.size} videos synced • ${channelProfile.subscriberCount?.let { "$it subs" } ?: "Subs unavailable in public feed"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        IconButton(onClick = onReanalyze, enabled = actionState !is AnalystActionState.Loading) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Re-run AI analysis", tint = ElectricCyan)
                        }
                    }

                    if (hasNewUploadsSinceAnalysis) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(StudioAmberContainer)
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Channel data updated. Re-analyze to incorporate latest upload performance.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioAmber,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onReanalyze) {
                                Text("Update AI", color = StudioAmber, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // 3. Next Video Recommendations (Main Purpose)
        if (parsed != null) {
            item {
                Text(
                    text = "NEXT VIDEO RECOMMENDATIONS",
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioEmerald,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            items(parsed.recommendations) { rec ->
                StudioCard(borderColor = StudioEmerald.copy(alpha = 0.45f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = rec.recommendedFormat,
                            textColor = StudioEmerald,
                            containerColor = StudioEmeraldContainer
                        )
                        StatusPill(
                            text = rec.topicCategory,
                            textColor = ElectricCyan,
                            containerColor = ElectricCyan.copy(alpha = 0.14f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(rec.videoIdea, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Suggested Title", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    Text("\"${rec.suggestedTitle}\"", style = MaterialTheme.typography.bodyMedium, color = ElectricCyan, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Opening Hook (0–5s)", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    Text("\"${rec.suggestedHook}\"", style = MaterialTheme.typography.bodyMedium, color = StudioAmber)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Why & Supporting Evidence", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    Text(rec.reasonAndEvidence, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }

            // 4. Performance Analysis Breakdown
            item {
                StudioCard {
                    Text("CHANNEL PERFORMANCE INSIGHTS", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(parsed.overallChannelHealth, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                    Spacer(modifier = Modifier.height(10.dp))

                    AnalysisSection("Best Performing (Velocity-Adjusted)", parsed.bestPerforming, StudioEmerald)
                    AnalysisSection("Weakest Performing", parsed.weakestPerforming, StudioAmber)
                    AnalysisSection("Winning Topics, Formats & Hook Patterns", parsed.winningTopicsAndFormats, ElectricCyan)

                    Text("Trend Over Time", style = MaterialTheme.typography.labelLarge, color = StudioViolet)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(parsed.performanceTrend, style = MaterialTheme.typography.bodySmall, color = TextSecondary)

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(StudioSurfaceElevated)
                            .padding(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(Icons.Filled.Info, contentDescription = null, tint = TextMuted, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(parsed.unavailableDataNotice, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(parsed.epistemicCaveat, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                    }
                }
            }
        }

        // 5. Synced Videos List (Showing Raw Views + Exposure-Normalized Velocity)
        if (videos.isNotEmpty()) {
            item {
                Text(
                    text = "SYNCED VIDEOS (${videos.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(videos, key = { it.videoId }) { v ->
                StudioCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AsyncImage(
                            model = v.thumbnailUrl,
                            contentDescription = "Thumbnail for ${v.title}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(width = 112.dp, height = 64.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(StudioSurfaceElevated)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = v.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${v.format} • ${v.publishedAtIso} (${String.format("%.0f", v.uploadAgeDays)}d ago)",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${v.views} views • ${String.format("%.1f", v.viewsPerDay)} views/day" +
                                    (v.likes?.let { " • $it likes" } ?: ""),
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalysisSection(title: String, items: List<String>, color: androidx.compose.ui.graphics.Color) {
    if (items.isEmpty()) return
    Text(title, style = MaterialTheme.typography.labelLarge, color = color)
    Spacer(modifier = Modifier.height(4.dp))
    items.forEach { line ->
        Text("• $line", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    }
    Spacer(modifier = Modifier.height(10.dp))
}

private fun parseChannelAnalysisJson(raw: String): ParsedChannelAnalysis? {
    return runCatching {
        val obj = JSONObject(raw)
        fun arrToList(key: String): List<String> {
            val a = obj.optJSONArray(key) ?: JSONArray()
            return (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() }
        }
        val recsArr = obj.optJSONArray("recommendations") ?: JSONArray()
        val recs = (0 until recsArr.length()).map { i ->
            val r = recsArr.getJSONObject(i)
            NextVideoRecommendation(
                videoIdea = r.optString("videoIdea"),
                recommendedFormat = r.optString("recommendedFormat"),
                suggestedTitle = r.optString("suggestedTitle"),
                suggestedHook = r.optString("suggestedHook"),
                topicCategory = r.optString("topicCategory"),
                reasonAndEvidence = r.optString("reasonAndEvidence")
            )
        }
        ParsedChannelAnalysis(
            overallChannelHealth = obj.optString("overallChannelHealth"),
            bestPerforming = arrToList("bestPerformingSummary"),
            weakestPerforming = arrToList("weakestPerformingSummary"),
            winningTopicsAndFormats = arrToList("winningTopicsAndFormats"),
            performanceTrend = obj.optString("performanceTrend"),
            unavailableDataNotice = obj.optString("unavailableDataNotice"),
            recommendations = recs,
            epistemicCaveat = obj.optString("epistemicCaveat")
        )
    }.getOrNull()
}
