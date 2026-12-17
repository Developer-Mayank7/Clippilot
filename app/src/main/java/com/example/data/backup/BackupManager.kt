package com.example.data.backup

import com.example.data.local.ChannelAnalysisEntity
import com.example.data.local.ChannelProfileEntity
import com.example.data.local.ChannelVideoEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ClipEntry
import com.example.data.local.ClipPilotDao
import com.example.data.local.DailyClipLog
import com.example.data.local.EarningEntry
import com.example.data.local.PreferencesStore
import com.example.data.local.UserPreferences
import com.example.data.local.WeeklyReportEntity
import org.json.JSONArray
import org.json.JSONObject

class BackupManager(
    private val dao: ClipPilotDao,
    private val prefsStore: PreferencesStore
) {
    suspend fun exportToJson(): String {
        val prefs = prefsStore.getSnapshot()
        val dailyLogs = dao.getAllDailyLogsSync()
        val clips = dao.getAllClipEntriesSync()
        val earnings = dao.getAllEarningsSync()
        val chats = dao.getChatMessagesSync()
        val profile = dao.getChannelProfileSync()
        val videos = dao.getAllChannelVideosSync()
        val analyses = dao.getAllChannelAnalysesSync()
        val reports = dao.getWeeklyReportsSync()

        val root = JSONObject().apply {
            put("app", "ClipPilot")
            put("schemaVersion", 1)
            put("exportedAt", System.currentTimeMillis())

            put("preferences", JSONObject().apply {
                put("dailyMinTarget", prefs.dailyMinTarget)
                put("dailyIdealTarget", prefs.dailyIdealTarget)
                put("monthlyIncomeTarget", prefs.monthlyIncomeTarget)
                put("currencySymbol", prefs.currencySymbol)
                put("remindersEnabled", prefs.remindersEnabled)
                put("reminderCountPerDay", prefs.reminderCountPerDay)
                put("activeWindowStartHour", prefs.activeWindowStartHour)
                put("activeWindowEndHour", prefs.activeWindowEndHour)
                put("youtubeConsentGranted", prefs.youtubeConsentGranted)
            })

            put("dailyLogs", JSONArray().apply {
                dailyLogs.forEach { log ->
                    put(JSONObject().apply {
                        put("dateIso", log.dateIso)
                        put("editedCount", log.editedCount)
                        put("uploadedCount", log.uploadedCount)
                        put("updatedAt", log.updatedAt)
                    })
                }
            })

            put("clipEntries", JSONArray().apply {
                clips.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("dateIso", c.dateIso)
                        put("title", c.title)
                        put("platform", c.platform)
                        put("status", c.status)
                        if (c.durationSec != null) put("durationSec", c.durationSec)
                        put("notes", c.notes)
                        put("createdAt", c.createdAt)
                    })
                }
            })

            put("earningEntries", JSONArray().apply {
                earnings.forEach { e ->
                    put(JSONObject().apply {
                        put("id", e.id)
                        put("dateIso", e.dateIso)
                        put("amount", e.amount)
                        put("source", e.source)
                        put("status", e.status)
                        put("notes", e.notes)
                        put("createdAt", e.createdAt)
                    })
                }
            })

            put("chatMessages", JSONArray().apply {
                chats.forEach { m ->
                    put(JSONObject().apply {
                        put("role", m.role)
                        put("text", m.text)
                        put("timestamp", m.timestamp)
                    })
                }
            })

            if (profile != null) {
                put("channelProfile", JSONObject().apply {
                    put("channelId", profile.channelId)
                    put("title", profile.title)
                    put("handle", profile.handle)
                    put("channelUrl", profile.channelUrl)
                    put("description", profile.description)
                    if (profile.thumbnailUrl != null) put("thumbnailUrl", profile.thumbnailUrl)
                    if (profile.subscriberCount != null) put("subscriberCount", profile.subscriberCount)
                    if (profile.totalViewCount != null) put("totalViewCount", profile.totalViewCount)
                    if (profile.videoCount != null) put("videoCount", profile.videoCount)
                    put("lastSyncedAt", profile.lastSyncedAt)
                    put("lastAnalyzedVideoCount", profile.lastAnalyzedVideoCount)
                })
            }

            put("channelVideos", JSONArray().apply {
                videos.forEach { v ->
                    put(JSONObject().apply {
                        put("videoId", v.videoId)
                        put("channelId", v.channelId)
                        put("title", v.title)
                        put("description", v.description)
                        put("thumbnailUrl", v.thumbnailUrl)
                        put("publishedAtIso", v.publishedAtIso)
                        put("publishedEpochMs", v.publishedEpochMs)
                        if (v.durationSeconds != null) put("durationSeconds", v.durationSeconds)
                        put("format", v.format)
                        put("views", v.views)
                        if (v.likes != null) put("likes", v.likes)
                        if (v.comments != null) put("comments", v.comments)
                        if (v.transcriptSnippet != null) put("transcriptSnippet", v.transcriptSnippet)
                        put("uploadAgeDays", v.uploadAgeDays)
                        put("viewsPerDay", v.viewsPerDay)
                    })
                }
            })

            put("channelAnalyses", JSONArray().apply {
                analyses.forEach { a ->
                    put(JSONObject().apply {
                        put("channelId", a.channelId)
                        put("generatedAt", a.generatedAt)
                        put("videoCountAnalyzed", a.videoCountAnalyzed)
                        put("summaryJson", a.summaryJson)
                    })
                }
            })

            put("weeklyReports", JSONArray().apply {
                reports.forEach { r ->
                    put(JSONObject().apply {
                        put("weekStartIso", r.weekStartIso)
                        put("weekEndIso", r.weekEndIso)
                        put("generatedAt", r.generatedAt)
                        put("clipsEdited", r.clipsEdited)
                        put("clipsUploaded", r.clipsUploaded)
                        put("completionRatePercent", r.completionRatePercent)
                        put("totalEarnings", r.totalEarnings)
                        put("reportJson", r.reportJson)
                    })
                }
            })
        }

        return root.toString(2)
    }

    suspend fun importFromJson(jsonText: String): Result<String> = runCatching {
        val root = JSONObject(jsonText)
        require(root.optString("app") == "ClipPilot") { "Invalid ClipPilot backup file." }

        val prefsObj = root.optJSONObject("preferences")
        if (prefsObj != null) {
            prefsStore.restoreFromBackup(
                UserPreferences(
                    dailyMinTarget = prefsObj.optInt("dailyMinTarget", 3),
                    dailyIdealTarget = prefsObj.optInt("dailyIdealTarget", 5),
                    monthlyIncomeTarget = prefsObj.optDouble("monthlyIncomeTarget", 1000.0),
                    currencySymbol = prefsObj.optString("currencySymbol", "$"),
                    remindersEnabled = prefsObj.optBoolean("remindersEnabled", true),
                    reminderCountPerDay = prefsObj.optInt("reminderCountPerDay", 4),
                    activeWindowStartHour = prefsObj.optInt("activeWindowStartHour", 9),
                    activeWindowEndHour = prefsObj.optInt("activeWindowEndHour", 22),
                    youtubeConsentGranted = prefsObj.optBoolean("youtubeConsentGranted", false)
                )
            )
        }

        dao.clearDailyLogs()
        val dailyArr = root.optJSONArray("dailyLogs") ?: JSONArray()
        for (i in 0 until dailyArr.length()) {
            val obj = dailyArr.getJSONObject(i)
            dao.upsertDailyLog(
                DailyClipLog(
                    dateIso = obj.getString("dateIso"),
                    editedCount = obj.optInt("editedCount", 0),
                    uploadedCount = obj.optInt("uploadedCount", 0),
                    updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                )
            )
        }

        dao.clearClipEntries()
        val clipsArr = root.optJSONArray("clipEntries") ?: JSONArray()
        for (i in 0 until clipsArr.length()) {
            val obj = clipsArr.getJSONObject(i)
            dao.insertClipEntry(
                ClipEntry(
                    dateIso = obj.getString("dateIso"),
                    title = obj.getString("title"),
                    platform = obj.optString("platform", "YouTube Shorts"),
                    status = obj.optString("status", "UPLOADED"),
                    durationSec = if (obj.has("durationSec")) obj.getInt("durationSec") else null,
                    notes = obj.optString("notes", ""),
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }

        dao.clearEarnings()
        val earnArr = root.optJSONArray("earningEntries") ?: JSONArray()
        for (i in 0 until earnArr.length()) {
            val obj = earnArr.getJSONObject(i)
            dao.insertEarning(
                EarningEntry(
                    dateIso = obj.getString("dateIso"),
                    amount = obj.getDouble("amount"),
                    source = obj.optString("source", "Client"),
                    status = obj.optString("status", "RECEIVED"),
                    notes = obj.optString("notes", ""),
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }

        dao.clearChatMessages()
        val chatArr = root.optJSONArray("chatMessages") ?: JSONArray()
        for (i in 0 until chatArr.length()) {
            val obj = chatArr.getJSONObject(i)
            dao.insertChatMessage(
                ChatMessageEntity(
                    role = obj.getString("role"),
                    text = obj.getString("text"),
                    timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                )
            )
        }

        dao.clearChannelProfiles()
        val profileObj = root.optJSONObject("channelProfile")
        if (profileObj != null) {
            dao.upsertChannelProfile(
                ChannelProfileEntity(
                    channelId = profileObj.getString("channelId"),
                    title = profileObj.getString("title"),
                    handle = profileObj.optString("handle", ""),
                    channelUrl = profileObj.optString("channelUrl", ""),
                    description = profileObj.optString("description", ""),
                    thumbnailUrl = if (profileObj.has("thumbnailUrl")) profileObj.getString("thumbnailUrl") else null,
                    subscriberCount = if (profileObj.has("subscriberCount")) profileObj.getLong("subscriberCount") else null,
                    totalViewCount = if (profileObj.has("totalViewCount")) profileObj.getLong("totalViewCount") else null,
                    videoCount = if (profileObj.has("videoCount")) profileObj.getInt("videoCount") else null,
                    lastSyncedAt = profileObj.optLong("lastSyncedAt", System.currentTimeMillis()),
                    lastAnalyzedVideoCount = profileObj.optInt("lastAnalyzedVideoCount", 0)
                )
            )
        }

        dao.clearChannelVideos()
        val vidArr = root.optJSONArray("channelVideos") ?: JSONArray()
        val videos = mutableListOf<ChannelVideoEntity>()
        for (i in 0 until vidArr.length()) {
            val obj = vidArr.getJSONObject(i)
            videos.add(
                ChannelVideoEntity(
                    videoId = obj.getString("videoId"),
                    channelId = obj.getString("channelId"),
                    title = obj.getString("title"),
                    description = obj.optString("description", ""),
                    thumbnailUrl = obj.optString("thumbnailUrl", ""),
                    publishedAtIso = obj.optString("publishedAtIso", ""),
                    publishedEpochMs = obj.optLong("publishedEpochMs", System.currentTimeMillis()),
                    durationSeconds = if (obj.has("durationSeconds")) obj.getInt("durationSeconds") else null,
                    format = obj.optString("format", "UNKNOWN"),
                    views = obj.optLong("views", 0L),
                    likes = if (obj.has("likes")) obj.getLong("likes") else null,
                    comments = if (obj.has("comments")) obj.getLong("comments") else null,
                    transcriptSnippet = if (obj.has("transcriptSnippet")) obj.getString("transcriptSnippet") else null,
                    uploadAgeDays = obj.optDouble("uploadAgeDays", 1.0),
                    viewsPerDay = obj.optDouble("viewsPerDay", 0.0)
                )
            )
        }
        if (videos.isNotEmpty()) dao.upsertChannelVideos(videos)

        dao.clearChannelAnalyses()
        val anaArr = root.optJSONArray("channelAnalyses") ?: JSONArray()
        for (i in 0 until anaArr.length()) {
            val obj = anaArr.getJSONObject(i)
            dao.insertChannelAnalysis(
                ChannelAnalysisEntity(
                    channelId = obj.getString("channelId"),
                    generatedAt = obj.optLong("generatedAt", System.currentTimeMillis()),
                    videoCountAnalyzed = obj.optInt("videoCountAnalyzed", 0),
                    summaryJson = obj.getString("summaryJson")
                )
            )
        }

        dao.clearWeeklyReports()
        val repArr = root.optJSONArray("weeklyReports") ?: JSONArray()
        for (i in 0 until repArr.length()) {
            val obj = repArr.getJSONObject(i)
            dao.insertWeeklyReport(
                WeeklyReportEntity(
                    weekStartIso = obj.getString("weekStartIso"),
                    weekEndIso = obj.getString("weekEndIso"),
                    generatedAt = obj.optLong("generatedAt", System.currentTimeMillis()),
                    clipsEdited = obj.optInt("clipsEdited", 0),
                    clipsUploaded = obj.optInt("clipsUploaded", 0),
                    completionRatePercent = obj.optInt("completionRatePercent", 0),
                    totalEarnings = obj.optDouble("totalEarnings", 0.0),
                    reportJson = obj.getString("reportJson")
                )
            )
        }

        "Restored ${dailyArr.length()} daily logs, ${clipsArr.length()} clips, and ${earnArr.length()} earnings."
    }
}
