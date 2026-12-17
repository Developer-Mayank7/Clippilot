package com.example.notifications

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.ClipPilotDatabase
import com.example.data.local.PreferencesStore
import com.example.util.DateUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    Intent.ACTION_BOOT_COMPLETED -> {
                        ReminderScheduler.scheduleAdaptiveReminders(context)
                    }
                    ReminderScheduler.ACTION_SNOOZE -> {
                        PreferencesStore(context).setSnoozedUntil(System.currentTimeMillis() + 30 * 60_000L)
                        ReminderScheduler.scheduleSnooze(context, 30)
                        cancelNotification(context)
                    }
                    ReminderScheduler.ACTION_DISMISS -> {
                        PreferencesStore(context).setDismissedDate(DateUtil.todayIso())
                        cancelNotification(context)
                    }
                    ReminderScheduler.ACTION_REMINDER_TICK -> {
                        handleReminderTick(context)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleReminderTick(context: Context) {
        val prefs = PreferencesStore(context).getSnapshot()
        if (!prefs.remindersEnabled) return

        val todayIso = DateUtil.todayIso()
        if (prefs.dismissedDateIso == todayIso) return
        if (System.currentTimeMillis() < prefs.snoozedUntilMs) return

        val dao = ClipPilotDatabase.getInstance(context).dao()
        val todayLog = dao.getDailyLogSync(todayIso)
        val uploaded = todayLog?.uploadedCount ?: 0
        val edited = todayLog?.editedCount ?: 0

        // Stop reminders automatically once the daily ideal target is reached
        if (uploaded >= prefs.dailyIdealTarget) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ReminderScheduler.ensureNotificationChannel(context)

        val (title, body) = when {
            uploaded == 0 && edited == 0 ->
                "Start your clipping block" to "0/${prefs.dailyIdealTarget} clips today. Knock out your first edit to build momentum."
            uploaded < prefs.dailyMinTarget ->
                "Keep the streak alive ($uploaded/${prefs.dailyMinTarget} min)" to "${prefs.dailyMinTarget - uploaded} more upload(s) to hit today's minimum target ($edited edited)."
            else ->
                "Finish strong: $uploaded/${prefs.dailyIdealTarget} ideal" to "Minimum target secured! ${prefs.dailyIdealTarget - uploaded} more clip(s) to hit today's ideal goal."
        }

        val openPi = PendingIntent.getActivity(
            context,
            3001,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val snoozePi = PendingIntent.getBroadcast(
            context,
            3002,
            Intent(context, ReminderReceiver::class.java).apply { action = ReminderScheduler.ACTION_SNOOZE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val dismissPi = PendingIntent.getBroadcast(
            context,
            3003,
            Intent(context, ReminderReceiver::class.java).apply { action = ReminderScheduler.ACTION_DISMISS },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openPi)
            .setAutoCancel(true)
            .addAction(0, "Snooze 30m", snoozePi)
            .addAction(0, "Dismiss Today", dismissPi)
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(ReminderScheduler.NOTIFICATION_ID, notification)
    }

    private fun cancelNotification(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(ReminderScheduler.NOTIFICATION_ID)
    }
}
