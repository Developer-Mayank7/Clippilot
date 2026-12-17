package com.example.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ClipPilotRepository
import com.example.data.local.ChannelAnalysisEntity
import com.example.data.local.ChannelProfileEntity
import com.example.data.local.ChannelVideoEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ClipEntry
import com.example.data.local.DailyClipLog
import com.example.data.local.EarningEntry
import com.example.data.local.UserPreferences
import com.example.data.local.WeeklyReportEntity
import com.example.domain.AchievementItem
import com.example.domain.DashboardMetrics
import com.example.domain.StatsCalculator
import com.example.notifications.ReminderScheduler
import com.example.util.DateUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "MainViewModel"

sealed interface AssistantState {
    data object Idle : AssistantState
    data object Loading : AssistantState
    data class Streaming(val partialText: String) : AssistantState
    data class Error(val message: String) : AssistantState
}

sealed interface AnalystActionState {
    data object Idle : AnalystActionState
    data class Loading(val status: String) : AnalystActionState
    data class Success(val message: String) : AnalystActionState
    data class Error(val message: String) : AnalystActionState
}

sealed interface WeeklyReportActionState {
    data object Idle : WeeklyReportActionState
    data object Loading : WeeklyReportActionState
    data class Error(val message: String) : WeeklyReportActionState
}

data class ClipPilotUiState(
    val metrics: DashboardMetrics = DashboardMetrics(),
    val prefs: UserPreferences = UserPreferences(),
    val dailyLogs: List<DailyClipLog> = emptyList(),
    val clipEntries: List<ClipEntry> = emptyList(),
    val earnings: List<EarningEntry> = emptyList(),
    val achievements: List<AchievementItem> = emptyList(),
    val motivationText: String = "",
    val motivationError: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = ClipPilotRepository(application)

    val uiState: StateFlow<ClipPilotUiState> = combine(
        repo.dailyLogsFlow,
        repo.clipEntriesFlow,
        repo.earningsFlow,
        repo.preferencesFlow
    ) { logs, clips, earnings, prefs ->
        val metrics = StatsCalculator.computeMetrics(logs, earnings, prefs)
        val achievements = StatsCalculator.computeAchievements(metrics, prefs.currencySymbol)
        val fallbackMotivation = when {
            metrics.todayUploaded >= metrics.dailyIdealTarget ->
                "Ideal target locked in (${metrics.todayUploaded}/${metrics.dailyIdealTarget}). Consistency compounds every single day."
            metrics.todayUploaded >= metrics.dailyMinTarget ->
                "Minimum target hit! Push for ${metrics.dailyIdealTarget - metrics.todayUploaded} more to reach today's ideal output."
            metrics.currentStreak > 0 ->
                "${metrics.currentStreak}-day streak active. ${metrics.dailyMinTarget - metrics.todayUploaded} upload(s) today keeps your momentum intact."
            else ->
                "Show up, cut clean hooks, and hit ${metrics.dailyMinTarget} uploads today. Every clip builds your pipeline."
        }
        ClipPilotUiState(
            metrics = metrics,
            prefs = prefs,
            dailyLogs = logs,
            clipEntries = clips,
            earnings = earnings,
            achievements = achievements,
            motivationText = prefs.dailyMotivationText.ifBlank { fallbackMotivation }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ClipPilotUiState()
    )

    val chatMessages: StateFlow<List<ChatMessageEntity>> = repo.chatMessagesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val channelProfile: StateFlow<ChannelProfileEntity?> = repo.channelProfileFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val channelVideos: StateFlow<List<ChannelVideoEntity>> = repo.channelVideosFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val latestAnalysis: StateFlow<ChannelAnalysisEntity?> = repo.latestAnalysisFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val weeklyReports: StateFlow<List<WeeklyReportEntity>> = repo.weeklyReportsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _assistantState = MutableStateFlow<AssistantState>(AssistantState.Idle)
    val assistantState: StateFlow<AssistantState> = _assistantState.asStateFlow()

    private val _analystState = MutableStateFlow<AnalystActionState>(AnalystActionState.Idle)
    val analystState: StateFlow<AnalystActionState> = _analystState.asStateFlow()

    private val _weeklyReportState = MutableStateFlow<WeeklyReportActionState>(WeeklyReportActionState.Idle)
    val weeklyReportState: StateFlow<WeeklyReportActionState> = _weeklyReportState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    init {
        viewModelScope.launch {
            repo.ensureTodayInitialized()
            ReminderScheduler.scheduleAdaptiveReminders(getApplication())
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun postMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun clearAnalystStatus() {
        _analystState.value = AnalystActionState.Idle
    }

    // --- Daily Clip Controls ---
    fun adjustTodayEdited(delta: Int) {
        viewModelScope.launch { repo.adjustTodayEdited(delta) }
    }

    fun adjustTodayUploaded(delta: Int) {
        viewModelScope.launch { repo.adjustTodayUploaded(delta) }
    }

    fun addClipEntry(
        dateIso: String,
        title: String,
        platform: String,
        status: String,
        durationSec: Int?,
        notes: String
    ) {
        if (title.isBlank()) return
        viewModelScope.launch {
            repo.addClipEntry(dateIso, title, platform, status, durationSec, notes)
            _snackbarMessage.value = "Clip logged: $title"
        }
    }

    fun toggleClipStatus(entry: ClipEntry) {
        viewModelScope.launch { repo.toggleClipStatus(entry) }
    }

    fun deleteClipEntry(entry: ClipEntry) {
        viewModelScope.launch {
            repo.deleteClipEntry(entry)
            _snackbarMessage.value = "Clip removed"
        }
    }

    // --- Earnings ---
    fun saveEarning(entry: EarningEntry) {
        viewModelScope.launch {
            repo.saveEarning(entry)
            _snackbarMessage.value = "Transaction saved"
        }
    }

    fun toggleEarningStatus(entry: EarningEntry) {
        val next = if (entry.status == "RECEIVED") "PENDING" else "RECEIVED"
        viewModelScope.launch { repo.saveEarning(entry.copy(status = next)) }
    }

    fun deleteEarning(entry: EarningEntry) {
        viewModelScope.launch {
            repo.deleteEarning(entry)
            _snackbarMessage.value = "Transaction deleted"
        }
    }

    // --- Settings & Reminders ---
    fun updateTargets(minTarget: Int, idealTarget: Int, monthlyIncomeTarget: Double, currencySymbol: String) {
        viewModelScope.launch {
            repo.updateTargets(minTarget, idealTarget, monthlyIncomeTarget, currencySymbol)
            _snackbarMessage.value = "Targets updated"
        }
    }

    fun updateReminderSettings(enabled: Boolean, countPerDay: Int, startHour: Int, endHour: Int) {
        viewModelScope.launch {
            repo.updateReminderSettings(enabled, countPerDay, startHour, endHour)
            _snackbarMessage.value = if (enabled) "Adaptive reminders scheduled" else "Reminders paused"
        }
    }

    fun setYoutubeConsent(granted: Boolean) {
        viewModelScope.launch { repo.setYoutubeConsent(granted) }
    }

    fun saveYoutubeApiKey(apiKey: String) {
        viewModelScope.launch {
            repo.setYoutubeApiKey(apiKey)
            _snackbarMessage.value = if (apiKey.isBlank()) "YouTube API key cleared" else "YouTube Data API key saved"
        }
    }

    // --- Daily AI Motivation ---
    fun refreshAiMotivation() {
        viewModelScope.launch {
            try {
                repo.refreshDailyMotivationIfNeeded(force = true)
                    .onSuccess { _snackbarMessage.value = "Daily motivation refreshed" }
                    .onFailure { e ->
                        Log.e(TAG, "Motivation refresh failed", e)
                        _snackbarMessage.value = e.localizedMessage ?: "Unable to refresh AI motivation"
                    }
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    // --- ClipPilot AI Assistant ---
    fun sendAssistantMessage(question: String) {
        val trimmed = question.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            val historySnapshot = chatMessages.value
            repo.saveChatMessage("user", trimmed)
            _assistantState.value = AssistantState.Loading
            try {
                val contextSnapshot = repo.buildLiveContextSnapshot()
                val finalBuffer = StringBuilder()
                repo.streamAssistantReply(historySnapshot, trimmed, contextSnapshot).collect { partial ->
                    finalBuffer.clear()
                    finalBuffer.append(partial)
                    _assistantState.value = AssistantState.Streaming(partial)
                }
                val finalReply = finalBuffer.toString().trim()
                if (finalReply.isNotBlank()) {
                    repo.saveChatMessage("model", finalReply)
                    _assistantState.value = AssistantState.Idle
                } else {
                    _assistantState.value = AssistantState.Error("ClipPilot AI returned an empty response.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Assistant request timed out", e)
                _assistantState.value = AssistantState.Error("AI response timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Assistant request failed", e)
                _assistantState.value = AssistantState.Error(
                    e.localizedMessage ?: "Unable to reach ClipPilot AI."
                )
            }
        }
    }

    fun clearAssistantChat() {
        viewModelScope.launch {
            repo.clearChatHistory()
            _assistantState.value = AssistantState.Idle
        }
    }

    // --- YouTube Channel Analyst ---
    fun syncAndAnalyzeChannel(channelInput: String, runAnalysisAfterSync: Boolean = true) {
        viewModelScope.launch {
            _analystState.value = AnalystActionState.Loading("Fetching channel & video performance...")
            val syncRes = repo.connectOrSyncYouTubeChannel(channelInput)
            if (syncRes.isFailure) {
                val err = syncRes.exceptionOrNull()
                Log.e(TAG, "Channel sync failed", err)
                _analystState.value = AnalystActionState.Error(
                    err?.localizedMessage ?: "Failed to sync YouTube channel."
                )
                return@launch
            }
            val syncNote = syncRes.getOrNull().orEmpty()
            if (!runAnalysisAfterSync) {
                _analystState.value = AnalystActionState.Success(syncNote)
                return@launch
            }
            analyzeConnectedChannel(prefixNote = syncNote)
        }
    }

    fun analyzeConnectedChannel(prefixNote: String? = null) {
        viewModelScope.launch {
            _analystState.value = AnalystActionState.Loading("Analyzing titles, hooks, formats & views/day...")
            try {
                val res = repo.analyzeConnectedChannel()
                res.onSuccess {
                    val msg = if (!prefixNote.isNullOrBlank()) prefixNote else "Channel analysis & recommendations updated."
                    _analystState.value = AnalystActionState.Success(msg)
                }.onFailure { e ->
                    Log.e(TAG, "Channel analysis failed", e)
                    _analystState.value = AnalystActionState.Error(
                        e.localizedMessage ?: "Channel analysis failed."
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Channel analysis timed out", e)
                _analystState.value = AnalystActionState.Error("Channel analysis timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    fun disconnectChannel() {
        viewModelScope.launch {
            repo.disconnectYouTubeChannel()
            _analystState.value = AnalystActionState.Idle
            _snackbarMessage.value = "YouTube channel disconnected"
        }
    }

    // --- Weekly AI Report ---
    fun generateWeeklyReport() {
        viewModelScope.launch {
            _weeklyReportState.value = WeeklyReportActionState.Loading
            try {
                repo.generateWeeklyReport()
                    .onSuccess {
                        _weeklyReportState.value = WeeklyReportActionState.Idle
                        _snackbarMessage.value = "Weekly AI Report generated"
                    }
                    .onFailure { e ->
                        Log.e(TAG, "Weekly report failed", e)
                        _weeklyReportState.value = WeeklyReportActionState.Error(
                            e.localizedMessage ?: "Failed to generate weekly report."
                        )
                    }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Weekly report timed out", e)
                _weeklyReportState.value = WeeklyReportActionState.Error("Weekly report timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    // --- JSON Backup Export / Import ---
    suspend fun buildExportJson(): String = repo.exportBackupJson()

    fun importBackupJson(json: String) {
        viewModelScope.launch {
            repo.importBackupJson(json)
                .onSuccess { msg -> _snackbarMessage.value = msg }
                .onFailure { e -> _snackbarMessage.value = "Restore failed: ${e.localizedMessage}" }
        }
    }
}
