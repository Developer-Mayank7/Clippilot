package app.clippilot

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Reminders that work while the app is closed.
 * A few inexact alarms a day are spread between 11:00 and 20:00. Each one checks your latest numbers and only
 * notifies if you are below the ideal target, are not snoozed, have not used up today's limit, and ClipPilot is closed.
 */
object Reminders {
    const val ACTION_FIRE = "app.clippilot.REMIND"
    const val ACTION_SNOOZE = "app.clippilot.SNOOZE"
    const val ACTION_SNOOZED_FIRE = "app.clippilot.SNOOZED_FIRE"

    private const val CHANNEL = "reminders"
    private const val NOTIF_ID = 1001
    private const val HOUR_MS = 3_600_000L

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("cp_remind", Context.MODE_PRIVATE)

    /** Times of day to check: 1 -> 18:00; otherwise evenly from 11:00 to 20:00. */
    fun slots(perDay: Int): List<LocalTime> {
        val n = perDay.coerceIn(1, 6)
        if (n == 1) return listOf(LocalTime.of(18, 0))
        val out = ArrayList<LocalTime>()
        for (i in 0 until n) {
            out.add(LocalTime.of(11, 0).plusMinutes(540L * i / (n - 1)))
        }
        return out
    }

    private fun stateNow(c: Context): WidgetStore.State {
        val today = LocalDate.now()
        return WidgetStore.state(c, today.toString(), today.minusDays(1).toString())
    }

    private fun alarmIntent(c: Context, action: String, code: Int): PendingIntent {
        val intent = Intent(c, ReminderReceiver::class.java)
        intent.action = action
        return PendingIntent.getBroadcast(
            c, code, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Line up the next reminder check. Safe to call any time; it replaces the previous one. */
    fun schedule(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = alarmIntent(c, ACTION_FIRE, 10)
        val st = stateNow(c)
        if (!st.hasData || !st.remind) {
            am.cancel(pi)
            return
        }
        val list = slots(st.perDay)
        val now = LocalDateTime.now()
        var next: LocalDateTime? = null
        for (t in list) {
            val candidate = now.toLocalDate().atTime(t)
            if (candidate.isAfter(now)) {
                next = candidate
                break
            }
        }
        val target: LocalDateTime = next ?: now.toLocalDate().plusDays(1).atTime(list[0])
        val at = target.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    /** An alarm went off: decide whether to notify, and line up the next one. */
    fun onFire(c: Context, afterSnooze: Boolean) {
        schedule(c)
        val st = stateNow(c)
        if (!st.hasData || !st.remind) return
        if (WidgetStore.foreground) return
        if (st.value >= st.ideal) return

        val sp = prefs(c)
        val today = LocalDate.now().toString()
        val now = System.currentTimeMillis()
        val count = if (sp.getString("day", "") == today) sp.getInt("count", 0) else 0
        if (!afterSnooze && now < sp.getLong("snoozeUntil", 0L)) return
        if (!afterSnooze && count >= st.perDay) return
        if (now - sp.getLong("last", 0L) < HOUR_MS) return

        post(c, st)
        // A follow-up you asked for with Snooze does not use up one of the day's reminders.
        val newCount = if (afterSnooze) count else count + 1
        sp.edit().putString("day", today).putInt("count", newCount).putLong("last", now).apply()
    }

    /** The Snooze button: hide this reminder and check again in an hour. */
    fun onSnooze(c: Context) {
        val until = System.currentTimeMillis() + HOUR_MS
        prefs(c).edit().putLong("snoozeUntil", until).apply()
        clearNotification(c)
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, until, alarmIntent(c, ACTION_SNOOZED_FIRE, 11))
    }

    /** Sends one reminder immediately, ignoring the rules above. */
    fun test(c: Context) {
        val st = stateNow(c)
        if (st.hasData) post(c, st) else postText(c, "Reminders work. Open ClipPilot once so it can read your numbers.")
    }

    fun clearNotification(c: Context) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIF_ID)
    }

    private fun message(st: WidgetStore.State): String {
        val word = if (st.mode == "edited") "edited" else "uploaded"
        if (st.value < st.min) {
            var text = "You have $word ${st.value} of ${st.min} today. ${st.min - st.value} more to reach your minimum."
            if (st.mode != "edited" && st.queue > 0) text += " ${st.queue} clips are waiting to upload."
            return text
        }
        return "Minimum done. ${st.ideal - st.value} more for today's ideal of ${st.ideal}."
    }

    private fun post(c: Context, st: WidgetStore.State) {
        postText(c, message(st))
    }

    private fun postText(c: Context, text: String) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Clip reminders", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), flags)
        val upIntent = Intent(c, ClipWidget::class.java)
        upIntent.action = ClipWidget.ACTION_UPLOADED
        val addUpload = PendingIntent.getBroadcast(c, 13, upIntent, flags)

        val n = Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("ClipPilot")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(0, "Snooze 1h", alarmIntent(c, ACTION_SNOOZE, 12))
            .addAction(0, "+ Uploaded", addUpload)
            .build()
        nm.notify(NOTIF_ID, n)
    }
}
