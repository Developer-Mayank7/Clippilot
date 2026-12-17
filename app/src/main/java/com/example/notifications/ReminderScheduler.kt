package com.example.notifications

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.local.PreferencesStore
import java.util.Calendar

object ReminderScheduler {
    const val CHANNEL_ID = "clippilot_adaptive_reminders"
    const val NOTIFICATION_ID = 7001
    const val ACTION_REMINDER_TICK = "com.example.notifications.ACTION_REMINDER_TICK"
    const val ACTION_SNOOZE = "com.example.notifications.ACTION_SNOOZE"
    const val ACTION_DISMISS = "com.example.notifications.ACTION_DISMISS"

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "ClipPilot Daily Reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Adaptive reminders that pause automatically once your daily ideal clip target is reached."
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    suspend fun scheduleAdaptiveReminders(context: Context) {
        ensureNotificationChannel(context)
        val prefs = PreferencesStore(context).getSnapshot()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        // Cancel existing reminder slots 0..5
        for (slot in 0..5) {
            alarmManager.cancel(buildSlotPendingIntent(context, slot))
        }

        if (!prefs.remindersEnabled) return

        val count = prefs.reminderCountPerDay.coerceIn(1, 6)
        val startHour = prefs.activeWindowStartHour.coerceIn(0, 23)
        val endHour = prefs.activeWindowEndHour.coerceIn(0, 23)
        val spanHours = if (endHour > startHour) {
            (endHour - startHour)
        } else {
            (24 - startHour + endHour).coerceAtLeast(4)
        }

        val stepMinutes = ((spanHours * 60) / count.coerceAtLeast(1)).coerceAtLeast(45)
        val nowMs = System.currentTimeMillis()

        for (slot in 0 until count) {
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, startHour)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.MINUTE, slot * stepMinutes)
                if (timeInMillis <= nowMs + 60_000L) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
            }
            val pi = buildSlotPendingIntent(context, slot)
            alarmManager.setInexactRepeating(
                AlarmManager.RTC_WAKEUP,
                cal.timeInMillis,
                AlarmManager.INTERVAL_DAY,
                pi
            )
        }
    }

    fun scheduleSnooze(context: Context, delayMinutes: Int = 30) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAt = System.currentTimeMillis() + delayMinutes * 60_000L
        val pi = buildSlotPendingIntent(context, 99)
        alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pi)
    }

    private fun buildSlotPendingIntent(context: Context, slot: Int): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_REMINDER_TICK
            putExtra("slot", slot)
        }
        return PendingIntent.getBroadcast(
            context,
            2000 + slot,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
