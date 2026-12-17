package com.example.ui.screens

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.local.UserPreferences
import com.example.ui.components.StudioCard
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioEmerald
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.DateUtil
import com.example.widget.ClipPilotWidgetProvider
import kotlinx.coroutines.launch

@Composable
fun SettingsBackupScreen(
    prefs: UserPreferences,
    onUpdateTargets: (Int, Int, Double, String) -> Unit,
    onUpdateReminderSettings: (Boolean, Int, Int, Int) -> Unit,
    onBuildExportJson: suspend () -> String,
    onImportBackupJson: (String) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var minTargetText by remember(prefs.dailyMinTarget) { mutableStateOf(prefs.dailyMinTarget.toString()) }
    var idealTargetText by remember(prefs.dailyIdealTarget) { mutableStateOf(prefs.dailyIdealTarget.toString()) }
    var incomeGoalText by remember(prefs.monthlyIncomeTarget) { mutableStateOf(prefs.monthlyIncomeTarget.toInt().toString()) }
    var currencyText by remember(prefs.currencySymbol) { mutableStateOf(prefs.currencySymbol) }

    var remindersEnabled by remember(prefs.remindersEnabled) { mutableStateOf(prefs.remindersEnabled) }
    var reminderCount by remember(prefs.reminderCountPerDay) { mutableFloatStateOf(prefs.reminderCountPerDay.toFloat()) }
    var startHour by remember(prefs.activeWindowStartHour) { mutableFloatStateOf(prefs.activeWindowStartHour.toFloat()) }
    var endHour by remember(prefs.activeWindowEndHour) { mutableFloatStateOf(prefs.activeWindowEndHour.toFloat()) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            remindersEnabled = true
            onUpdateReminderSettings(true, reminderCount.toInt(), startHour.toInt(), endHour.toInt())
        } else {
            remindersEnabled = false
            onNotify("Notification permission denied. Enable it in Android Settings for reminders.")
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = onBuildExportJson()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("Cannot open output stream")
                }.onSuccess {
                    onNotify("Backup exported successfully")
                }.onFailure { e ->
                    onNotify("Export failed: ${e.localizedMessage}")
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("Cannot read file")
                }.onSuccess { json ->
                    onImportBackupJson(json)
                }.onFailure { e ->
                    onNotify("Import failed: ${e.localizedMessage}")
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Daily & Financial Goals
        item {
            StudioCard {
                Text("DAILY & INCOME TARGETS", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = minTargetText,
                        onValueChange = { minTargetText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Min Clips/Day") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = idealTargetText,
                        onValueChange = { idealTargetText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Ideal Clips/Day") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = incomeGoalText,
                        onValueChange = { incomeGoalText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Monthly Income Goal") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(
                        value = currencyText,
                        onValueChange = { currencyText = it.take(3) },
                        label = { Text("Currency") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        val minT = minTargetText.toIntOrNull() ?: 3
                        val idealT = idealTargetText.toIntOrNull() ?: 5
                        val incT = incomeGoalText.toDoubleOrNull() ?: 1000.0
                        onUpdateTargets(minT, idealT, incT, currencyText)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = StudioObsidian),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("save_targets_btn")
                ) {
                    Text("Save Targets", fontWeight = FontWeight.Bold)
                }
            }
        }

        // 2. Adaptive Reminders & Productivity Manager
        item {
            StudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = StudioAmber)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("Adaptive Daily Reminders", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                "Stops automatically when you hit your ideal daily target.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                    Switch(
                        checked = remindersEnabled,
                        onCheckedChange = { wantEnable ->
                            if (wantEnable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) == PackageManager.PERMISSION_GRANTED
                                if (!granted) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    return@Switch
                                }
                            }
                            remindersEnabled = wantEnable
                            onUpdateReminderSettings(wantEnable, reminderCount.toInt(), startHour.toInt(), endHour.toInt())
                        },
                        modifier = Modifier.testTag("reminders_switch")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    "Reminders per day: ${reminderCount.toInt()}",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary
                )
                Slider(
                    value = reminderCount,
                    onValueChange = { reminderCount = it },
                    valueRange = 1f..6f,
                    steps = 4
                )

                Text(
                    "Flexible active window: ${formatHour(startHour.toInt())} → ${formatHour(endHour.toInt())}",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary
                )
                Text("Start hour", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Slider(
                    value = startHour,
                    onValueChange = { startHour = it },
                    valueRange = 0f..23f,
                    steps = 22
                )
                Text("End hour", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Slider(
                    value = endHour,
                    onValueChange = { endHour = it },
                    valueRange = 0f..23f,
                    steps = 22
                )

                OutlinedButton(
                    onClick = {
                        onUpdateReminderSettings(
                            remindersEnabled,
                            reminderCount.toInt(),
                            startHour.toInt(),
                            endHour.toInt()
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Apply Reminder Schedule")
                }
            }
        }

        // 3. Home-Screen Widget
        item {
            StudioCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Widgets, contentDescription = null, tint = StudioEmerald)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("NATIVE HOME-SCREEN WIDGET", style = MaterialTheme.typography.labelMedium, color = StudioEmerald)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Track daily progress out of ${prefs.dailyIdealTarget}, earnings summary, and tap +1 Edit or +1 Upload directly from your Samsung home screen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            val manager = context.getSystemService(AppWidgetManager::class.java)
                            val provider = ComponentName(context, ClipPilotWidgetProvider::class.java)
                            if (manager != null && manager.isRequestPinAppWidgetSupported) {
                                manager.requestPinAppWidget(provider, null, null)
                            } else {
                                onNotify("Long-press your home screen -> Widgets -> ClipPilot to add it.")
                            }
                        } else {
                            onNotify("Long-press your home screen -> Widgets -> ClipPilot to add it.")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioEmerald, contentColor = StudioObsidian),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("pin_widget_btn")
                ) {
                    Text("Pin ClipPilot Widget to Home Screen", fontWeight = FontWeight.Bold)
                }
            }
        }

        // 4. JSON Backup & Restore + Privacy
        item {
            StudioCard {
                Text("BACKUP & LOCAL PRIVACY", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "All productivity logs, clips, earnings, channel cache, and weekly reports are stored locally on your device in SQLite. Export a JSON backup anytime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            exportLauncher.launch("clippilot_backup_${DateUtil.todayIso()}.json")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = StudioObsidian),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_backup_btn")
                    ) {
                        Icon(Icons.Filled.CloudDownload, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export JSON", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            importLauncher.launch(arrayOf("application/json", "*/*"))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("import_backup_btn")
                    ) {
                        Icon(Icons.Filled.CloudUpload, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Restore JSON")
                    }
                }
            }
        }
    }
}

private fun formatHour(hour24: Int): String {
    val h = hour24 % 24
    val suffix = if (h < 12) "AM" else "PM"
    val h12 = when {
        h == 0 -> 12
        h > 12 -> h - 12
        else -> h
    }
    return "$h12:00 $suffix"
}
