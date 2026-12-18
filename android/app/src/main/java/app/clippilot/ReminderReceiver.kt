package app.clippilot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Receives the reminder alarms, the Snooze button, and the phone-restarted / app-updated signals. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Reminders.ACTION_FIRE -> Reminders.onFire(context, false)
            Reminders.ACTION_SNOOZED_FIRE -> Reminders.onFire(context, true)
            Reminders.ACTION_SNOOZE -> Reminders.onSnooze(context)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> Reminders.schedule(context)
            else -> {
            }
        }
    }
}
