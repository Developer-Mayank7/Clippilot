package com.example

import com.example.data.local.DailyClipLog
import com.example.data.local.EarningEntry
import com.example.data.local.UserPreferences
import com.example.domain.StatsCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsCalculatorTest {

    @Test
    fun computeMetrics_calculatesStreaksEarningsAndCompletionRate() {
        val prefs = UserPreferences(dailyMinTarget = 3, dailyIdealTarget = 5, monthlyIncomeTarget = 1000.0)
        val logs = listOf(
            DailyClipLog("2026-12-16", editedCount = 2, uploadedCount = 1), // today not yet at min 3
            DailyClipLog("2026-12-15", editedCount = 5, uploadedCount = 5), // ideal
            DailyClipLog("2026-12-14", editedCount = 4, uploadedCount = 3), // min
            DailyClipLog("2026-12-13", editedCount = 3, uploadedCount = 4), // min
            DailyClipLog("2026-12-12", editedCount = 2, uploadedCount = 1)  // missed min
        )
        val earnings = listOf(
            EarningEntry(dateIso = "2026-12-16", amount = 120.0, source = "Retainer", status = "RECEIVED"),
            EarningEntry(dateIso = "2026-12-14", amount = 80.0, source = "Client B", status = "PENDING"),
            EarningEntry(dateIso = "2026-11-28", amount = 300.0, source = "Last Month", status = "RECEIVED")
        )

        val m = StatsCalculator.computeMetrics(logs, earnings, prefs, todayIso = "2026-12-16")

        assertEquals(1, m.todayUploaded)
        assertEquals(2, m.todayEdited)
        assertEquals(14, m.lifetimeUploaded)
        assertEquals(16, m.lifetimeEdited)
        // Streak from yesterday (Dec 13, 14, 15) = 3 days preserved mid-day!
        assertEquals(3, m.currentStreak)
        assertEquals(3, m.bestStreak)
        // 3 out of 5 active days hit min target -> 60%
        assertEquals(60, m.completionRatePercent)
        assertEquals(120.0, m.todayEarnings, 0.01)
        assertEquals(200.0, m.monthEarnings, 0.01)
        assertEquals(500.0, m.lifetimeEarnings, 0.01)
        assertEquals(420.0, m.receivedEarnings, 0.01)
        assertEquals(80.0, m.pendingEarnings, 0.01)

        val achievements = StatsCalculator.computeAchievements(m, "$")
        assertTrue(achievements.first { it.id == "clips_10" }.unlocked)
        assertTrue(achievements.first { it.id == "streak_3" }.unlocked)
        assertTrue(achievements.first { it.id == "earn_500" }.unlocked)
        assertTrue(achievements.first { it.id == "record_ideal" }.unlocked)
    }
}
