package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.EarningEntry
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanContainer
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioEmeraldContainer
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.DateUtil

@Composable
fun StudioCard(
    modifier: Modifier = Modifier,
    containerColor: Color = StudioSurface,
    borderColor: Color = StudioBorder,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    textColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = textColor,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun DualMilestoneProgressBar(
    current: Int,
    minTarget: Int,
    idealTarget: Int,
    modifier: Modifier = Modifier
) {
    val safeIdeal = idealTarget.coerceAtLeast(1)
    val safeMin = minTarget.coerceIn(1, safeIdeal)
    val rawFraction = (current.toFloat() / safeIdeal.toFloat()).coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = rawFraction,
        animationSpec = spring(stiffness = 300f),
        label = "clip_progress"
    )
    val minFraction = (safeMin.toFloat() / safeIdeal.toFloat()).coerceIn(0.1f, 0.95f)

    Column(modifier = modifier.fillMaxWidth()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(StudioSurfaceElevated)
                .border(1.dp, StudioBorder, RoundedCornerShape(7.dp))
        ) {
            val totalWidth = maxWidth
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animatedFraction)
                    .clip(RoundedCornerShape(7.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = if (current >= safeIdeal) {
                                listOf(ElectricCyan, StudioEmerald)
                            } else if (current >= safeMin) {
                                listOf(ElectricCyan, ElectricCyan)
                            } else {
                                listOf(ElectricCyan.copy(alpha = 0.75f), ElectricCyan)
                            }
                        )
                    )
            )
            // Minimum target marker tick
            Box(
                modifier = Modifier
                    .offset(x = totalWidth * minFraction - 1.dp)
                    .width(2.dp)
                    .fillMaxHeight()
                    .background(StudioAmber)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "0",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
            Text(
                text = "Min $safeMin",
                style = MaterialTheme.typography.labelSmall,
                color = if (current >= safeMin) StudioEmerald else StudioAmber
            )
            Text(
                text = "Ideal $safeIdeal",
                style = MaterialTheme.typography.labelSmall,
                color = if (current >= safeIdeal) StudioEmerald else TextSecondary
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddClipDialog(
    onDismiss: () -> Unit,
    onSave: (dateIso: String, title: String, platform: String, status: String, durationSec: Int?, notes: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var platform by remember { mutableStateOf("YouTube Shorts") }
    var status by remember { mutableStateOf("UPLOADED") }
    var durationText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    val todayIso = remember { DateUtil.todayIso() }

    val platforms = listOf("YouTube Shorts", "YouTube Long-Form", "Instagram Reels", "TikTok")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurface,
        titleContentColor = TextPrimary,
        title = { Text("Log Clip", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Clip Title / Hook") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("clip_title_input")
                )
                Text("Status", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = status == "EDITED",
                        onClick = { status = "EDITED" },
                        label = { Text("Edited") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricCyanContainer,
                            selectedLabelColor = ElectricCyan
                        )
                    )
                    FilterChip(
                        selected = status == "UPLOADED",
                        onClick = { status = "UPLOADED" },
                        label = { Text("Uploaded") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudioEmeraldContainer,
                            selectedLabelColor = StudioEmerald
                        )
                    )
                }
                Text("Platform", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    platforms.forEach { p ->
                        FilterChip(
                            selected = platform == p,
                            onClick = { platform = p },
                            label = { Text(p, style = MaterialTheme.typography.bodySmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = durationText,
                    onValueChange = { durationText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Duration in seconds (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val dur = durationText.toIntOrNull()
                    onSave(todayIso, title.ifBlank { "Untitled Clip" }, platform, status, dur, notes)
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = StudioObsidian),
                modifier = Modifier.testTag("save_clip_button")
            ) {
                Text("Save Clip", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun EarningEditorDialog(
    initial: EarningEntry? = null,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (EarningEntry) -> Unit
) {
    var amountText by remember { mutableStateOf(initial?.amount?.toString() ?: "") }
    var source by remember { mutableStateOf(initial?.source ?: "") }
    var status by remember { mutableStateOf(initial?.status ?: "RECEIVED") }
    var dateIso by remember { mutableStateOf(initial?.dateIso ?: DateUtil.todayIso()) }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurface,
        titleContentColor = TextPrimary,
        title = {
            Text(
                if (initial == null) "Add Earning" else "Edit Transaction",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        errorText = null
                    },
                    label = { Text("Amount ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    isError = errorText != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("earning_amount_input")
                )
                if (errorText != null) {
                    Text(errorText!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(
                    value = source,
                    onValueChange = { source = it },
                    label = { Text("Source / Client / AdSense") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("earning_source_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = status == "RECEIVED",
                        onClick = { status = "RECEIVED" },
                        label = { Text("Received") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = StudioEmeraldContainer,
                            selectedLabelColor = StudioEmerald
                        )
                    )
                    FilterChip(
                        selected = status == "PENDING",
                        onClick = { status = "PENDING" },
                        label = { Text("Pending") }
                    )
                }
                OutlinedTextField(
                    value = dateIso,
                    onValueChange = { dateIso = it },
                    label = { Text("Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull()
                    if (amt == null || amt <= 0.0) {
                        errorText = "Enter a valid positive amount."
                        return@Button
                    }
                    onSave(
                        EarningEntry(
                            id = initial?.id ?: 0L,
                            dateIso = dateIso.ifBlank { DateUtil.todayIso() },
                            amount = amt,
                            source = source.trim().ifBlank { "Clipping Client" },
                            status = status,
                            notes = notes.trim(),
                            createdAt = initial?.createdAt ?: System.currentTimeMillis()
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = StudioEmerald, contentColor = StudioObsidian),
                modifier = Modifier.testTag("save_earning_button")
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
