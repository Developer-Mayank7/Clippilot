package com.example.data

import android.content.Context
import com.example.data.ai.ClipPilotAiService
import com.example.data.backup.BackupManager
import com.example.data.local.ChannelAnalysisEntity
import com.example.data.local.ChannelProfileEntity
import com.example.data.local.ChannelVideoEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ClipEntry
import com.example.data.local.ClipPilotDatabase
import com.example.data.local.DailyClipLog
import com.example.data.local.EarningEntry
import com.example.data.local.PreferencesStore
import com.example.data.local.UserPreferences
import com.example.data.local.WeeklyReportEntity
import com.example.data.youtube.YouTubeFetcher
import com.example.domain.StatsCalculator
import com.example.notifications.ReminderScheduler
import com.example.util.DateUtil
import com.example.widget.ClipPilotWidgetUpdater
import kotlinx.coroutines.flow.Flow

class ClipPilotRepository(private val context: Context) {
    private val db = ClipPilotDatabase.getInstance(context)
    private val dao = db.dao()
    val prefsStore = PreferencesStore(context)
    private val youTubeFetcher = YouTubeFetcher()
    private val aiService = ClipPilotAiService()
    private val backupManager = BackupManager(dao, prefsStore)

    val preferencesFlow: Flow<UserPreferences> = prefsStore.preferencesFlow
    val dailyLogsFlow: Flow<List<DailyClipLog>> = dao.observeAllDailyLogs()
    val clipEntriesFlow: Flow<List<ClipEntry>> = dao.observeAllClipEntries()
    val earningsFlow: Flow<List<EarningEntry>> = dao.observeAllEarnings()
    val chatMessagesFlow: Flow<List<ChatMessageEntity>> = dao.observeChatMessages()
    val channelProfileFlow: Flow<ChannelProfileEntity?> = dao.observeChannelProfile()
    val channelVideosFlow: Flow<List<ChannelVideoEntity>> = dao.observeAllChannelVideos()
    val latestAnalysisFlow: Flow<ChannelAnalysisEntity?> = dao.observeLatestChannelAnalysis()
    val weeklyReportsFlow: Flow<List<WeeklyReportEntity>> = dao.observeWeeklyReports()

    suspend fun adjustTodayEdited(delta: Int) {
        val today = DateUtil.todayIso()
        val existing = dao.getDailyLogSync(today) ?: DailyClipLog(dateIso = today)
        val next = (existing.editedCount + delta).coerceAtLeast(0)
        dao.upsertDailyLog(existing.copy(editedCount = next, updatedAt = System.currentTimeMillis()))
        ClipPilotWidgetUpdater.updateAll(context)
    }

    suspend fun adjustTodayUploaded(delta: Int) {
        val today = DateUtil.todayIso()
        val existing = dao.getDailyLogSync(today) ?: DailyClipLog(dateIso = today)
        val next = (existing.uploadedCount + delta).coerceAtLeast(0)
        dao.upsertDailyLog(existing.copy(uploadedCount = next, updatedAt = System.currentTimeMillis()))
        ClipPilotWidgetUpdater.updateAll(context)
    }

    suspend fun ensureTodayInitialized() {
        val today = DateUtil.todayIso()
        if (dao.getDailyLogSync(today) == null) {
            dao.upsertDailyLog(DailyClipLog(dateIso = today, editedCount = 0, uploadedCount = 0))
        }
        ClipPilotWidgetUpdater.updateAll(context)
    }

    suspend fun addClipEntry(
        dateIso: String,
        title: String,
        platform: String,
        status: String,
        durationSec: Int?,
        notes: String
    ) {
        dao.insertClipEntry(
            ClipEntry(
                dateIso = dateIso,
                title = title.trim(),
                platform = platform,
                status = status,
                durationSec = durationSec,
                notes = notes.trim()
            )
        )
        val log = dao.getDailyLogSync(dateIso) ?: DailyClipLog(dateIso = dateIso)
        val updated = if (status == "UPLOADED") {
            log.copy(uploadedCount = log.uploadedCount + 1, updatedAt = System.currentTimeMillis())
        } else {
            log.copy(editedCount = log.editedCount + 1, updatedAt = System.currentTimeMillis())
        }
        dao.upsertDailyLog(updated)
        ClipPilotWidgetUpdater.updateAll(context)
    }

    suspend fun toggleClipStatus(entry: ClipEntry) {
        val newStatus = if (entry.status == "UPLOADED") "EDITED" else "UPLOADED"
        dao.updateClipEntry(entry.copy(status = newStatus))
        val log = dao.getDailyLogSync(entry.dateIso) ?: DailyClipLog(dateIso = entry.dateIso)
        val updated = if (newStatus == "UPLOADED") {
            log.copy(
                editedCount = (log.editedCount - 1).coerceAtLeast(0),
                uploadedCount = log.uploadedCount + 1,
                updatedAt = System.currentTimeMillis()
            )
        } else {
            log.copy(
                uploadedCount = (log.uploadedCount - 1).coerceAtLeast(0),
                editedCount = log.editedCount + 1,
                updatedAt = System.currentTimeMillis()
            )
        }
        dao.upsertDailyLog(updated)
        ClipPilotWidgetUpdater.updateAll(context)
    }

    suspend fun deleteClipEntry(entry: ClipEntry) {
        dao.deleteClipEntry(entry)
        val log = dao.getDailyLogSync(entry.dateIso)
        if (log != null) {
            val updated = if (entry.status == "UPLOADED") {
                log.copy(uploadedCount = (log.uploadedCount - 1).coerceAtLeast(0))
            } else {
                log.copy(editedCount = (log.editedCount - 1).coerceAtLeast(0))
            }
            dao.upsertDailyLog(updated)
        }
        ClipPilotWidgetUpdater.updateAll(context)
    }

    suspend fun saveEarning(entry: EarningEntry) {
        if (entry.id == 0L) {
            dao.insertEarning(entry)
        } else {
            dao.updateEarning(entry)
        }
        ClipPilotWidgetUpdater.updateAll(context)
    }

    suspend fun deleteEarning(entry: EarningEntry) {
        dao.deleteEarning(entry)
        ClipPilotWidgetUpdater.updateAll(context)
    }

    suspend fun updateTargets(minTarget: Int, idealTarget: Int, monthlyIncomeTarget: Double, currencySymbol: String) {
        prefsStore.updateTargets(minTarget, idealTarget, monthlyIncomeTarget, currencySymbol)
        ClipPilotWidgetUpdater.updateAll(context)
    }

    suspend fun updateReminderSettings(enabled: Boolean, countPerDay: Int, startHour: Int, endHour: Int) {
        prefsStore.updateReminderSettings(enabled, countPerDay, startHour, endHour)
        ReminderScheduler.scheduleAdaptiveReminders(context)
    }

    suspend fun setYoutubeConsent(granted: Boolean) {
        prefsStore.setYoutubeConsent(granted)
    }

    suspend fun setYoutubeApiKey(apiKey: String) {
        prefsStore.setYoutubeApiKey(apiKey)
    }

    suspend fun connectOrSyncYouTubeChannel(channelInput: String): Result<String> {
        val prefs = prefsStore.getSnapshot()
        if (!prefs.youtubeConsentGranted) {
            return Result.failure(IllegalStateException("Please grant YouTube connection permission first."))
        }
        val result = youTubeFetcher.fetchChannelAndVideos(channelInput, prefs.youtubeApiKey)
        return result.map { sync ->
            val existingProfile = dao.getChannelProfileSync()
            val lastAnalyzedCount = if (existingProfile?.channelId == sync.profile.channelId) {
                existingProfile.lastAnalyzedVideoCount
            } else 0

            dao.upsertChannelProfile(sync.profile.copy(lastAnalyzedVideoCount = lastAnalyzedCount))
            dao.deleteVideosForChannel(sync.profile.channelId)
            dao.upsertChannelVideos(sync.videos)
            sync.dataSourceNote
        }
    }

    suspend fun disconnectYouTubeChannel() {
        dao.clearChannelProfiles()
        dao.clearChannelVideos()
        dao.clearChannelAnalyses()
    }

    suspend fun analyzeConnectedChannel(): Result<ChannelAnalysisEntity> = runCatching {
        val profile = dao.getChannelProfileSync()
            ?: throw IllegalStateException("No YouTube channel connected.")
        val videos = dao.getAllChannelVideosSync()
        if (videos.isEmpty()) {
            throw IllegalStateException("No videos found for this channel yet. Sync the channel first.")
        }
        val json = aiService.analyzeChannelAndRecommend(profile, videos)
        val analysis = ChannelAnalysisEntity(
            channelId = profile.channelId,
            generatedAt = System.currentTimeMillis(),
            videoCountAnalyzed = videos.size,
            summaryJson = json
        )
        dao.insertChannelAnalysis(analysis)
        dao.upsertChannelProfile(profile.copy(lastAnalyzedVideoCount = videos.size))
        analysis
    }

    suspend fun buildLiveContextSnapshot(): String {
        val prefs = prefsStore.getSnapshot()
        val logs = dao.getAllDailyLogsSync()
        val clips = dao.getAllClipEntriesSync()
        val earnings = dao.getAllEarningsSync()
        val profile = dao.getChannelProfileSync()
        val videos = dao.getAllChannelVideosSync()
        val reports = dao.getWeeklyReportsSync()
        val todayIso = DateUtil.todayIso()
        val m = StatsCalculator.computeMetrics(logs, earnings, prefs, todayIso)
        val sym = prefs.currencySymbol

        val recentLogsText = (0..13).joinToString("; ") { d ->
            val iso = DateUtil.daysAgoIso(d, todayIso)
            val l = logs.find { it.dateIso == iso }
            "$iso: ${l?.editedCount ?: 0} edited / ${l?.uploadedCount ?: 0} uploaded"
        }

        val recentClipsText = clips.take(10).joinToString("; ") {
            "${it.dateIso} [${it.status}] \"${it.title}\" (${it.platform})"
        }.ifBlank { "No named clips logged yet." }

        val channelText = if (profile != null) {
            val top3 = videos.sortedByDescending { it.viewsPerDay }.take(3).joinToString("; ") {
                "\"${it.title}\" (${it.views} views, ${String.format("%.1f", it.viewsPerDay)} views/day, ${it.format})"
            }
            "Connected channel: ${profile.title} (${videos.size} synced videos). Top velocity: $top3"
        } else {
            "No YouTube channel connected."
        }

        val lastReportText = reports.firstOrNull()?.let {
            "Last weekly report (${it.weekStartIso} to ${it.weekEndIso}): ${it.clipsUploaded} uploaded, ${it.completionRatePercent}% completion, $sym${String.format("%.2f", it.totalEarnings)}."
        } ?: "No weekly reports generated yet."

        return """
            Today ($todayIso): ${m.todayEdited} edited, ${m.todayUploaded} uploaded (Targets: min ${m.dailyMinTarget}, ideal ${m.dailyIdealTarget}).
            Streaks: current ${m.currentStreak} days, best ${m.bestStreak} days, overall daily completion rate ${m.completionRatePercent}%.
            Lifetime: ${m.lifetimeEdited} edited, ${m.lifetimeUploaded} uploaded across ${m.trackedDaysCount} active days.
            Earnings: Today $sym${String.format("%.2f", m.todayEarnings)}, Month $sym${String.format("%.2f", m.monthEarnings)} / $sym${String.format("%.0f", m.monthlyIncomeTarget)} goal, Lifetime $sym${String.format("%.2f", m.lifetimeEarnings)} (Received $sym${String.format("%.2f", m.receivedEarnings)}, Pending $sym${String.format("%.2f", m.pendingEarnings)}).
            Last 14 days log: $recentLogsText
            Recent clip entries: $recentClipsText
            $channelText
            $lastReportText
        """.trimIndent()
    }

    fun streamAssistantReply(
        history: List<ChatMessageEntity>,
        question: String,
        contextSnapshot: String
    ) = aiService.streamAssistantReply(history, question, contextSnapshot)

    suspend fun saveChatMessage(role: String, text: String) {
        dao.insertChatMessage(ChatMessageEntity(role = role, text = text))
    }

    suspend fun clearChatHistory() {
        dao.clearChatMessages()
    }

    suspend fun refreshDailyMotivationIfNeeded(force: Boolean = false): Result<String> = runCatching {
        val prefs = prefsStore.getSnapshot()
        val today = DateUtil.todayIso()
        if (!force && prefs.dailyMotivationDateIso == today && prefs.dailyMotivationText.isNotBlank()) {
            return@runCatching prefs.dailyMotivationText
        }
        val logs = dao.getAllDailyLogsSync()
        val earnings = dao.getAllEarningsSync()
        val metrics = StatsCalculator.computeMetrics(logs, earnings, prefs, today)
        val msg = aiService.generateDailyMotivation(metrics, prefs.currencySymbol)
        prefsStore.setDailyMotivation(today, msg)
        msg
    }

    suspend fun generateWeeklyReport(): Result<WeeklyReportEntity> = runCatching {
        val prefs = prefsStore.getSnapshot()
        val logs = dao.getAllDailyLogsSync()
        val clips = dao.getAllClipEntriesSync()
        val earnings = dao.getAllEarningsSync()
        val profile = dao.getChannelProfileSync()
        val videos = dao.getAllChannelVideosSync()
        val prevReports = dao.getWeeklyReportsSync()

        val todayIso = DateUtil.todayIso()
        val weekStartIso = DateUtil.daysAgoIso(6, todayIso)
        val weekDates = (0..6).map { DateUtil.daysAgoIso(it, todayIso) }.toSet()

        val weekEdited = logs.filter { it.dateIso in weekDates }.sumOf { it.editedCount }
        val weekUploaded = logs.filter { it.dateIso in weekDates }.sumOf { it.uploadedCount }
        val daysCompleted = weekDates.count { d -> (logs.find { it.dateIso == d }?.uploadedCount ?: 0) >= prefs.dailyMinTarget }
        val completionRate = ((daysCompleted.toDouble() / 7.0) * 100.0).toInt()
        val weekEarnings = earnings.filter { it.dateIso in weekDates }.sumOf { it.amount }

        val weekClipsList = clips.filter { it.dateIso in weekDates }.joinToString("; ") {
            "${it.dateIso} [${it.status}] \"${it.title}\" (${it.platform})"
        }.ifBlank { "No named clip logs entered this week." }

        val channelContext = if (profile != null && videos.isNotEmpty()) {
            val top = videos.sortedByDescending { it.viewsPerDay }.take(3).joinToString("; ") {
                "\"${it.title}\" (${it.views} views, ${String.format("%.1f", it.viewsPerDay)} views/day)"
            }
            val bottom = videos.sortedBy { it.viewsPerDay }.take(2).joinToString("; ") {
                "\"${it.title}\" (${it.views} views, ${String.format("%.1f", it.viewsPerDay)} views/day)"
            }
            "Channel ${profile.title}: Top velocity: $top. Weakest velocity: $bottom."
        } else {
            "No YouTube channel connected."
        }

        val prevContext = prevReports.firstOrNull()?.let {
            "Previous report (${it.weekStartIso}..${it.weekEndIso}): ${it.clipsUploaded} uploaded, ${it.completionRatePercent}% completion, ${prefs.currencySymbol}${String.format("%.2f", it.totalEarnings)}."
        } ?: "First weekly report."

        val contextBlock = """
            Period: $weekStartIso to $todayIso
            Clips Edited: $weekEdited
            Clips Uploaded: $weekUploaded
            Days hitting min target (${prefs.dailyMinTarget}): $daysCompleted / 7 ($completionRate%)
            Earnings in period: ${prefs.currencySymbol}${String.format("%.2f", weekEarnings)}
            Named clips this week: $weekClipsList
            $channelContext
            $prevContext
        """.trimIndent()

        val json = aiService.generateWeeklyReport(contextBlock)
        val entity = WeeklyReportEntity(
            weekStartIso = weekStartIso,
            weekEndIso = todayIso,
            generatedAt = System.currentTimeMillis(),
            clipsEdited = weekEdited,
            clipsUploaded = weekUploaded,
            completionRatePercent = completionRate,
            totalEarnings = weekEarnings,
            reportJson = json
        )
        dao.insertWeeklyReport(entity)
        entity
    }

    suspend fun exportBackupJson(): String = backupManager.exportToJson()

    suspend fun importBackupJson(json: String): Result<String> {
        val res = backupManager.importFromJson(json)
        if (res.isSuccess) {
            ClipPilotWidgetUpdater.updateAll(context)
            ReminderScheduler.scheduleAdaptiveReminders(context)
        }
        return res
    }
}
