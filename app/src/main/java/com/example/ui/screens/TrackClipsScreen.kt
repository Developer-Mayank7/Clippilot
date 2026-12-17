package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.ClipEntry
import com.example.ui.ClipPilotUiState
import com.example.ui.components.AddClipDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioEmeraldContainer
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.DateUtil

@Composable
fun TrackClipsScreen(
    uiState: ClipPilotUiState,
    onAdjustEdited: (Int) -> Unit,
    onAdjustUploaded: (Int) -> Unit,
    onAddClipEntry: (String, String, String, String, Int?, String) -> Unit,
    onToggleStatus: (ClipEntry) -> Unit,
    onDeleteEntry: (ClipEntry) -> Unit
) {
    var filter by remember { mutableStateOf("ALL") }
    var showAddDialog by remember { mutableStateOf(false) }

    val filteredClips = remember(uiState.clipEntries, filter) {
        when (filter) {
            "UPLOADED" -> uiState.clipEntries.filter { it.status == "UPLOADED" }
            "EDITED" -> uiState.clipEntries.filter { it.status == "EDITED" }
            else -> uiState.clipEntries
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StudioCard {
                Text("CLIP WORKFLOW TRACKER", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Today Edited", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text("${uiState.metrics.todayEdited}", style = MaterialTheme.typography.headlineSmall, color = ElectricCyan)
                    }
                    Column {
                        Text("Today Uploaded", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text("${uiState.metrics.todayUploaded} / ${uiState.metrics.dailyIdealTarget}", style = MaterialTheme.typography.headlineSmall, color = StudioEmerald)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Lifetime Uploads", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text("${uiState.metrics.lifetimeUploaded}", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onAdjustEdited(1) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("track_quick_edit_btn")
                    ) {
                        Icon(Icons.Filled.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("+1 Edited")
                    }
                    Button(
                        onClick = { onAdjustUploaded(1) },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioEmerald, contentColor = StudioObsidian),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("track_quick_upload_btn")
                    ) {
                        Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("+1 Uploaded", fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { showAddDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = StudioObsidian),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("track_add_named_clip_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Log Clip With Title & Platform", fontWeight = FontWeight.Bold)
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filter == "ALL",
                    onClick = { filter = "ALL" },
                    label = { Text("All (${uiState.clipEntries.size})") }
                )
                FilterChip(
                    selected = filter == "UPLOADED",
                    onClick = { filter = "UPLOADED" },
                    label = { Text("Uploaded") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StudioEmeraldContainer,
                        selectedLabelColor = StudioEmerald
                    )
                )
                FilterChip(
                    selected = filter == "EDITED",
                    onClick = { filter = "EDITED" },
                    label = { Text("Edited") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricCyanContainer,
                        selectedLabelColor = ElectricCyan
                    )
                )
            }
        }

        if (filteredClips.isEmpty()) {
            item {
                StudioCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Movie,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No named clips logged yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Tap \"Log Clip With Title & Platform\" above to track titles, platforms, and upload dates.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            items(filteredClips, key = { it.id }) { clip ->
                val isUploaded = clip.status == "UPLOADED"
                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = clip.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = buildString {
                                    append(clip.platform)
                                    append(" • ")
                                    append(DateUtil.formatDisplayDay(clip.dateIso))
                                    if (clip.durationSec != null) append(" • ${clip.durationSec}s")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            if (clip.notes.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(clip.notes, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                            }
                        }
                        StatusPill(
                            text = if (isUploaded) "UPLOADED" else "EDITED",
                            textColor = if (isUploaded) StudioEmerald else ElectricCyan,
                            containerColor = if (isUploaded) StudioEmeraldContainer else ElectricCyanContainer
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { onToggleStatus(clip) }) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = if (isUploaded) ElectricCyan else StudioEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isUploaded) "Move to Edited" else "Mark Uploaded",
                                color = if (isUploaded) ElectricCyan else StudioEmerald
                            )
                        }
                        IconButton(onClick = { onDeleteEntry(clip) }) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "Delete clip",
                                tint = TextMuted
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddClipDialog(
            onDismiss = { showAddDialog = false },
            onSave = { dateIso, title, platform, status, dur, notes ->
                onAddClipEntry(dateIso, title, platform, status, dur, notes)
                showAddDialog = false
            }
        )
    }
}
