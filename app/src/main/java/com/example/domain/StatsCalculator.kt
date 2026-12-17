package com.example.domain

import com.example.data.local.DailyClipLog
import com.example.data.local.EarningEntry
import com.example.data.local.UserPreferences
import com.example.util.DateUtil
import kotlin.math.max

data class AchievementItem(
    val id: String,
    val title: String,
    val description: String,
    val category: String, // "Clips", "Consistency", "Earnings", "Records"
    val unlocked: Boolean,
    val progressLabel: String,
    val progressFraction: Float
)

data class DashboardMetrics(
    val todayEdited: Int = 0,
    val todayUploaded: Int = 0,
    val dailyMinTarget: Int = 3,
    val dailyIdealTarget: Int = 5,
    val lifetimeEdited: Int = 0,
    val lifetimeUploaded: Int = 0,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val completionRatePercent: Int = 0,
    val idealDaysCount: Int = 0,
    val trackedDaysCount: Int = 0,
    val todayEarnings: Double = 0.0,
    val monthEarnings: Double = 0.0,
    val lifetimeEarnings: Double = 0.0,
    val receivedEarnings: Double = 0.0,
    val pendingEarnings: Double = 0.0,
    val monthlyIncomeTarget: Double = 1000.0,
    val weekEdited: Int = 0,
    val weekUploaded: Int = 0,
    val weekEarnings: Double = 0.0,
    val bestDayUploads: Int = 0,
    val bestDayEarnings: Double = 0.0,
    val levelNumber: Int = 1,
    val levelTitle: String = "Rookie Clipper",
    val levelProgress: Float = 0f,
    val xpTotal: Int = 0
)

object StatsCalculator {
    fun computeMetrics(
        dailyLogs: List<DailyClipLog>,
        earnings: List<EarningEntry>,
        prefs: UserPreferences,
        todayIso: String = DateUtil.todayIso()
    ): DashboardMetrics {
        val logMap = dailyLogs.associateBy { it.dateIso }
        val todayLog = logMap[todayIso]
        val todayEdited = todayLog?.editedCount ?: 0
        val todayUploaded = todayLog?.uploadedCount ?: 0

        val lifetimeEdited = dailyLogs.sumOf { it.editedCount }
        val lifetimeUploaded = dailyLogs.sumOf { it.uploadedCount }

        val minTarget = prefs.dailyMinTarget.coerceAtLeast(1)
        val idealTarget = prefs.dailyIdealTarget.coerceAtLeast(minTarget)

        // Current streak: consecutive days >= minTarget ending at today (or yesterday if today not finished yet)
        var currentStreak = 0
        val todayMet = todayUploaded >= minTarget
        var cursorIso = if (todayMet) todayIso else DateUtil.daysAgoIso(1, todayIso)
        while (true) {
            val count = logMap[cursorIso]?.uploadedCount ?: 0
            if (count >= minTarget) {
                currentStreak++
                cursorIso = DateUtil.daysAgoIso(1, cursorIso)
            } else {
                break
            }
        }

        // Best streak across all chronological dates
        var bestStreak = 0
        if (dailyLogs.isNotEmpty()) {
            val sortedDates = dailyLogs.map { it.dateIso }.sorted()
            var run = 0
            var prevDate: String? = null
            for (d in sortedDates) {
                val met = (logMap[d]?.uploadedCount ?: 0) >= minTarget
                if (met) {
                    if (prevDate != null && DateUtil.addDaysIso(prevDate, 1) == d) {
                        run++
                    } else {
                        run = 1
                    }
                    if (run > bestStreak) bestStreak = run
                    prevDate = d
                } else {
                    run = 0
                    prevDate = null
                }
            }
        }
        bestStreak = max(bestStreak, currentStreak)

        val activeLogs = dailyLogs.filter { it.editedCount > 0 || it.uploadedCount > 0 }
        val trackedDaysCount = activeLogs.size
        val completedDays = activeLogs.count { it.uploadedCount >= minTarget }
        val idealDaysCount = activeLogs.count { it.uploadedCount >= idealTarget }
        val completionRatePercent = if (trackedDaysCount > 0) {
            ((completedDays.toDouble() / trackedDaysCount) * 100.0).toInt().coerceIn(0, 100)
        } else 0

        val monthPrefix = DateUtil.monthPrefix(todayIso)
        val todayEarnings = earnings.filter { it.dateIso == todayIso }.sumOf { it.amount }
        val monthEarnings = earnings.filter { it.dateIso.startsWith(monthPrefix) }.sumOf { it.amount }
        val lifetimeEarnings = earnings.sumOf { it.amount }
        val receivedEarnings = earnings.filter { it.status == "RECEIVED" }.sumOf { it.amount }
        val pendingEarnings = earnings.filter { it.status == "PENDING" }.sumOf { it.amount }

        val last7Days = (0..6).map { DateUtil.daysAgoIso(it, todayIso) }.toSet()
        val weekEdited = dailyLogs.filter { it.dateIso in last7Days }.sumOf { it.editedCount }
        val weekUploaded = dailyLogs.filter { it.dateIso in last7Days }.sumOf { it.uploadedCount }
        val weekEarnings = earnings.filter { it.dateIso in last7Days }.sumOf { it.amount }

        val bestDayUploads = dailyLogs.maxOfOrNull { it.uploadedCount } ?: 0
        val bestDayEarnings = earnings.groupBy { it.dateIso }.values.maxOfOrNull { list -> list.sumOf { it.amount } } ?: 0.0

        // Progress Level & XP focused on consistency, clips & financial progress
        val xpTotal = (lifetimeEdited * 5) + (lifetimeUploaded * 15) + (bestStreak * 30) + (lifetimeEarnings.toInt() / 2)
        val levelStep = 250
        val levelNumber = (xpTotal / levelStep) + 1
        val levelProgress = ((xpTotal % levelStep).toFloat() / levelStep.toFloat()).coerceIn(0f, 1f)
        val levelTitle = when {
            levelNumber >= 20 -> "Clip Mogul"
            levelNumber >= 12 -> "Studio Director"
            levelNumber >= 7 -> "Pro Output Clipper"
            levelNumber >= 4 -> "Consistent Creator"
            levelNumber >= 2 -> "Momentum Builder"
            else -> "Rookie Clipper"
        }

        return DashboardMetrics(
            todayEdited = todayEdited,
            todayUploaded = todayUploaded,
            dailyMinTarget = minTarget,
            dailyIdealTarget = idealTarget,
            lifetimeEdited = lifetimeEdited,
            lifetimeUploaded = lifetimeUploaded,
            currentStreak = currentStreak,
            bestStreak = bestStreak,
            completionRatePercent = completionRatePercent,
            idealDaysCount = idealDaysCount,
            trackedDaysCount = trackedDaysCount,
            todayEarnings = todayEarnings,
            monthEarnings = monthEarnings,
            lifetimeEarnings = lifetimeEarnings,
            receivedEarnings = receivedEarnings,
            pendingEarnings = pendingEarnings,
            monthlyIncomeTarget = prefs.monthlyIncomeTarget,
            weekEdited = weekEdited,
            weekUploaded = weekUploaded,
            weekEarnings = weekEarnings,
            bestDayUploads = bestDayUploads,
            bestDayEarnings = bestDayEarnings,
            levelNumber = levelNumber,
            levelTitle = levelTitle,
            levelProgress = levelProgress,
            xpTotal = xpTotal
        )
    }

    fun computeAchievements(metrics: DashboardMetrics, currency: String): List<AchievementItem> {
        fun clipMilestone(id: String, title: String, target: Int) = AchievementItem(
            id = id,
            title = title,
            description = "Upload $target lifetime clips",
            category = "Clips",
            unlocked = metrics.lifetimeUploaded >= target,
            progressLabel = "${metrics.lifetimeUploaded.coerceAtMost(target)} / $target",
            progressFraction = (metrics.lifetimeUploaded.toFloat() / target.toFloat()).coerceIn(0f, 1f)
        )

        fun streakMilestone(id: String, title: String, target: Int) = AchievementItem(
            id = id,
            title = title,
            description = "Maintain a $target-day minimum target streak",
            category = "Consistency",
            unlocked = metrics.bestStreak >= target,
            progressLabel = "${metrics.bestStreak.coerceAtMost(target)} / $target days",
            progressFraction = (metrics.bestStreak.toFloat() / target.toFloat()).coerceIn(0f, 1f)
        )

        fun earningMilestone(id: String, title: String, target: Double) = AchievementItem(
            id = id,
            title = title,
            description = "Earn $currency${target.toInt()} total clipping income",
            category = "Earnings",
            unlocked = metrics.lifetimeEarnings >= target,
            progressLabel = "$currency${String.format("%.0f", metrics.lifetimeEarnings.coerceAtMost(target))} / $currency${target.toInt()}",
            progressFraction = (metrics.lifetimeEarnings.toFloat() / target.toFloat()).coerceIn(0f, 1f)
        )

        return listOf(
            clipMilestone("clips_10", "First Cut Batch", 10),
            clipMilestone("clips_50", "50 Clip Machine", 50),
            clipMilestone("clips_150", "150 Clip Studio", 150),
            clipMilestone("clips_500", "500 Clip Legend", 500),
            streakMilestone("streak_3", "3-Day Ignition", 3),
            streakMilestone("streak_7", "Full Week Locked", 7),
            streakMilestone("streak_14", "Two-Week Discipline", 14),
            streakMilestone("streak_30", "30-Day Unstoppable", 30),
            earningMilestone("earn_100", "First $currency 100", 100.0),
            earningMilestone("earn_500", "$currency 500 Milestone", 500.0),
            earningMilestone("earn_1000", "$currency 1,000 Club", 1000.0),
            earningMilestone("earn_5000", "$currency 5,000 Pro", 5000.0),
            AchievementItem(
                id = "record_ideal",
                title = "Ideal Day Master",
                description = "Hit ${metrics.dailyIdealTarget}+ uploads in a single day",
                category = "Records",
                unlocked = metrics.bestDayUploads >= metrics.dailyIdealTarget,
                progressLabel = "Best: ${metrics.bestDayUploads} / ${metrics.dailyIdealTarget}",
                progressFraction = (metrics.bestDayUploads.toFloat() / metrics.dailyIdealTarget.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
            )
        )
    }
}
