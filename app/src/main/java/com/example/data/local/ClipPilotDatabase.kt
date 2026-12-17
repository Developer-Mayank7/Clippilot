package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DailyClipLog::class,
        ClipEntry::class,
        EarningEntry::class,
        ChatMessageEntity::class,
        ChannelProfileEntity::class,
        ChannelVideoEntity::class,
        ChannelAnalysisEntity::class,
        WeeklyReportEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ClipPilotDatabase : RoomDatabase() {
    abstract fun dao(): ClipPilotDao

    companion object {
        @Volatile
        private var INSTANCE: ClipPilotDatabase? = null

        fun getInstance(context: Context): ClipPilotDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ClipPilotDatabase::class.java,
                    "clippilot.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
