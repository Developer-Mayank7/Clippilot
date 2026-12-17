package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ClipPilotDao {
    // Daily Clip Logs
    @Query("SELECT * FROM daily_clip_logs ORDER BY dateIso DESC")
    fun observeAllDailyLogs(): Flow<List<DailyClipLog>>

    @Query("SELECT * FROM daily_clip_logs ORDER BY dateIso DESC")
    suspend fun getAllDailyLogsSync(): List<DailyClipLog>

    @Query("SELECT * FROM daily_clip_logs WHERE dateIso = :dateIso LIMIT 1")
    fun observeDailyLog(dateIso: String): Flow<DailyClipLog?>

    @Query("SELECT * FROM daily_clip_logs WHERE dateIso = :dateIso LIMIT 1")
    suspend fun getDailyLogSync(dateIso: String): DailyClipLog?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyLog(log: DailyClipLog)

    @Query("DELETE FROM daily_clip_logs")
    suspend fun clearDailyLogs()

    // Clip Entries
    @Query("SELECT * FROM clip_entries ORDER BY dateIso DESC, createdAt DESC")
    fun observeAllClipEntries(): Flow<List<ClipEntry>>

    @Query("SELECT * FROM clip_entries ORDER BY dateIso DESC, createdAt DESC")
    suspend fun getAllClipEntriesSync(): List<ClipEntry>

    @Query("SELECT * FROM clip_entries WHERE dateIso = :dateIso ORDER BY createdAt DESC")
    fun observeClipEntriesForDate(dateIso: String): Flow<List<ClipEntry>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClipEntry(entry: ClipEntry): Long

    @Update
    suspend fun updateClipEntry(entry: ClipEntry)

    @Delete
    suspend fun deleteClipEntry(entry: ClipEntry)

    @Query("DELETE FROM clip_entries")
    suspend fun clearClipEntries()

    // Earnings
    @Query("SELECT * FROM earning_entries ORDER BY dateIso DESC, createdAt DESC")
    fun observeAllEarnings(): Flow<List<EarningEntry>>

    @Query("SELECT * FROM earning_entries ORDER BY dateIso DESC, createdAt DESC")
    suspend fun getAllEarningsSync(): List<EarningEntry>

    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM earning_entries WHERE dateIso LIKE :monthPrefix || '%'")
    suspend fun getMonthEarningsSync(monthPrefix: String): Double

    @Query("SELECT COALESCE(SUM(amount), 0.0) FROM earning_entries WHERE dateIso = :dateIso")
    suspend fun getDayEarningsSync(dateIso: String): Double

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEarning(entry: EarningEntry): Long

    @Update
    suspend fun updateEarning(entry: EarningEntry)

    @Delete
    suspend fun deleteEarning(entry: EarningEntry)

    @Query("DELETE FROM earning_entries")
    suspend fun clearEarnings()

    // Chat Messages
    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC, id ASC")
    fun observeChatMessages(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC, id ASC")
    suspend fun getChatMessagesSync(): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChatMessage(msg: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages")
    suspend fun clearChatMessages()

    // YouTube Channel Profile & Videos & Analyses
    @Query("SELECT * FROM channel_profiles ORDER BY lastSyncedAt DESC LIMIT 1")
    fun observeChannelProfile(): Flow<ChannelProfileEntity?>

    @Query("SELECT * FROM channel_profiles ORDER BY lastSyncedAt DESC LIMIT 1")
    suspend fun getChannelProfileSync(): ChannelProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChannelProfile(profile: ChannelProfileEntity)

    @Query("DELETE FROM channel_profiles")
    suspend fun clearChannelProfiles()

    @Query("SELECT * FROM channel_videos WHERE channelId = :channelId ORDER BY publishedEpochMs DESC")
    fun observeChannelVideos(channelId: String): Flow<List<ChannelVideoEntity>>

    @Query("SELECT * FROM channel_videos ORDER BY publishedEpochMs DESC")
    fun observeAllChannelVideos(): Flow<List<ChannelVideoEntity>>

    @Query("SELECT * FROM channel_videos ORDER BY publishedEpochMs DESC")
    suspend fun getAllChannelVideosSync(): List<ChannelVideoEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChannelVideos(videos: List<ChannelVideoEntity>)

    @Query("DELETE FROM channel_videos WHERE channelId = :channelId")
    suspend fun deleteVideosForChannel(channelId: String)

    @Query("DELETE FROM channel_videos")
    suspend fun clearChannelVideos()

    @Query("SELECT * FROM channel_analyses ORDER BY generatedAt DESC LIMIT 1")
    fun observeLatestChannelAnalysis(): Flow<ChannelAnalysisEntity?>

    @Query("SELECT * FROM channel_analyses ORDER BY generatedAt DESC")
    suspend fun getAllChannelAnalysesSync(): List<ChannelAnalysisEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannelAnalysis(analysis: ChannelAnalysisEntity): Long

    @Query("DELETE FROM channel_analyses")
    suspend fun clearChannelAnalyses()

    // Weekly Reports
    @Query("SELECT * FROM weekly_reports ORDER BY generatedAt DESC")
    fun observeWeeklyReports(): Flow<List<WeeklyReportEntity>>

    @Query("SELECT * FROM weekly_reports ORDER BY generatedAt DESC")
    suspend fun getWeeklyReportsSync(): List<WeeklyReportEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWeeklyReport(report: WeeklyReportEntity): Long

    @Query("DELETE FROM weekly_reports")
    suspend fun clearWeeklyReports()
}
