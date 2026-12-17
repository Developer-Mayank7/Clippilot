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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.EarningEntry
import com.example.ui.ClipPilotUiState
import com.example.ui.components.EarningEditorDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioAmberContainer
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
fun EarningsScreen(
    uiState: ClipPilotUiState,
    onSaveEarning: (EarningEntry) -> Unit,
    onToggleStatus: (EarningEntry) -> Unit,
    onDeleteEarning: (EarningEntry) -> Unit,
    onUpdateGoal: (Int, Int, Double, String) -> Unit
) {
    var filter by remember { mutableStateOf("ALL") }
    var editingEntry by remember { mutableStateOf<EarningEntry?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showGoalDialog by remember { mutableStateOf(false) }

    val m = uiState.metrics
    val sym = uiState.prefs.currencySymbol
    val filtered = remember(uiState.earnings, filter) {
        when (filter) {
            "RECEIVED" -> uiState.earnings.filter { it.status == "RECEIVED" }
            "PENDING" -> uiState.earnings.filter { it.status == "PENDING" }
            else -> uiState.earnings
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StudioCard(borderColor = StudioEmerald.copy(alpha = 0.45f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("MONTHLY INCOME GOAL", style = MaterialTheme.typography.labelMedium, color = StudioEmerald)
                    TextButton(onClick = { showGoalDialog = true }) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Edit Target")
                    }
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = "$sym${String.format("%.2f", m.monthEarnings)}",
                        style = MaterialTheme.typography.displaySmall,
                        color = TextPrimary
                    )
                    Text(
                        text = " / $sym${String.format("%.0f", m.monthlyIncomeTarget)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(bottom = 5.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                val progress = (m.monthEarnings / m.monthlyIncomeTarget.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progress },
                    color = StudioEmerald,
                    trackColor = StudioSurfaceElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Lifetime", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text("$sym${String.format("%.2f", m.lifetimeEarnings)}", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                    Column {
                        Text("Today", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text("$sym${String.format("%.2f", m.todayEarnings)}", style = MaterialTheme.typography.titleMedium, color = ElectricCyan)
                    }
                    Column {
                        Text("Received", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text("$sym${String.format("%.2f", m.receivedEarnings)}", style = MaterialTheme.typography.titleMedium, color = StudioEmerald)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Pending", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text("$sym${String.format("%.2f", m.pendingEarnings)}", style = MaterialTheme.typography.titleMedium, color = StudioAmber)
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = { showAddDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioEmerald, contentColor = StudioObsidian),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("add_earning_btn")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Earning Transaction", fontWeight = FontWeight.Bold)
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filter == "ALL",
                    onClick = { filter = "ALL" },
                    label = { Text("All (${uiState.earnings.size})") }
                )
                FilterChip(
                    selected = filter == "RECEIVED",
                    onClick = { filter = "RECEIVED" },
                    label = { Text("Received") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StudioEmeraldContainer,
                        selectedLabelColor = StudioEmerald
                    )
                )
                FilterChip(
                    selected = filter == "PENDING",
                    onClick = { filter = "PENDING" },
                    label = { Text("Pending") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = StudioAmberContainer,
                        selectedLabelColor = StudioAmber
                    )
                )
            }
        }

        if (filtered.isEmpty()) {
            item {
                StudioCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AttachMoney,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("No transactions recorded yet", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(
                            "Log AdSense payouts, retainers, or per-clip payments to track your income progress.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { item ->
                val isReceived = item.status == "RECEIVED"
                StudioCard(onClick = { editingEntry = item }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.source, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                DateUtil.formatDisplayDay(item.dateIso),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            if (item.notes.isNotBlank()) {
                                Text(item.notes, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "$sym${String.format("%.2f", item.amount)}",
                                style = MaterialTheme.typography.titleLarge,
                                color = if (isReceived) StudioEmerald else StudioAmber
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            StatusPill(
                                text = item.status,
                                textColor = if (isReceived) StudioEmerald else StudioAmber,
                                containerColor = if (isReceived) StudioEmeraldContainer else StudioAmberContainer
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(onClick = { onToggleStatus(item) }) {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isReceived) "Mark Pending" else "Mark Received")
                        }
                        Row {
                            IconButton(onClick = { editingEntry = item }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Edit transaction", tint = ElectricCyan)
                            }
                            IconButton(onClick = { onDeleteEarning(item) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete transaction", tint = TextMuted)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        EarningEditorDialog(
            currencySymbol = sym,
            onDismiss = { showAddDialog = false },
            onSave = { entry ->
                onSaveEarning(entry)
                showAddDialog = false
            }
        )
    }

    if (editingEntry != null) {
        EarningEditorDialog(
            initial = editingEntry,
            currencySymbol = sym,
            onDismiss = { editingEntry = null },
            onSave = { entry ->
                onSaveEarning(entry)
                editingEntry = null
            }
        )
    }

    if (showGoalDialog) {
        var goalText by remember { mutableStateOf(m.monthlyIncomeTarget.toInt().toString()) }
        var currText by remember { mutableStateOf(sym) }
        AlertDialog(
            onDismissRequest = { showGoalDialog = false },
            containerColor = StudioSurface,
            title = { Text("Monthly Income Target") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = goalText,
                        onValueChange = { goalText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Monthly Target") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = currText,
                        onValueChange = { currText = it.take(3) },
                        label = { Text("Currency Symbol (e.g. $, ₹, €)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val goal = goalText.toDoubleOrNull() ?: m.monthlyIncomeTarget
                        onUpdateGoal(uiState.prefs.dailyMinTarget, uiState.prefs.dailyIdealTarget, goal, currText)
                        showGoalDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioEmerald, contentColor = StudioObsidian)
                ) {
                    Text("Save Goal", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showGoalDialog = false }) { Text("Cancel") }
            }
        )
    }
}
