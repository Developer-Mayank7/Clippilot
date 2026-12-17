package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_clip_logs")
data class DailyClipLog(
    @PrimaryKey val dateIso: String,
    val editedCount: Int = 0,
    val uploadedCount: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "clip_entries")
data class ClipEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateIso: String,
    val title: String,
    val platform: String,
    val status: String, // "EDITED" or "UPLOADED"
    val durationSec: Int? = null,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "earning_entries")
data class EarningEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateIso: String,
    val amount: Double,
    val source: String,
    val status: String, // "RECEIVED" or "PENDING"
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String, // "user" or "model"
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "channel_profiles")
data class ChannelProfileEntity(
    @PrimaryKey val channelId: String,
    val title: String,
    val handle: String,
    val channelUrl: String,
    val description: String,
    val thumbnailUrl: String?,
    val subscriberCount: Long?,
    val totalViewCount: Long?,
    val videoCount: Int?,
    val lastSyncedAt: Long,
    val lastAnalyzedVideoCount: Int = 0
)

@Entity(tableName = "channel_videos")
data class ChannelVideoEntity(
    @PrimaryKey val videoId: String,
    val channelId: String,
    val title: String,
    val description: String,
    val thumbnailUrl: String,
    val publishedAtIso: String,
    val publishedEpochMs: Long,
    val durationSeconds: Int?,
    val format: String, // "SHORT", "LONG_FORM", "UNKNOWN"
    val views: Long,
    val likes: Long?,
    val comments: Long?,
    val transcriptSnippet: String?,
    val uploadAgeDays: Double,
    val viewsPerDay: Double
)

@Entity(tableName = "channel_analyses")
data class ChannelAnalysisEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val channelId: String,
    val generatedAt: Long,
    val videoCountAnalyzed: Int,
    val summaryJson: String
)

@Entity(tableName = "weekly_reports")
data class WeeklyReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val weekStartIso: String,
    val weekEndIso: String,
    val generatedAt: Long,
    val clipsEdited: Int,
    val clipsUploaded: Int,
    val completionRatePercent: Int,
    val totalEarnings: Double,
    val reportJson: String
)
