package app.clippilot

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.ZoneId

/** The home-screen widget: today's count against the daily target, plus +Edited and +Uploaded buttons. */
class ClipWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val views = build(context)
        for (id in appWidgetIds) appWidgetManager.updateAppWidget(id, views)
        scheduleMidnight(context)
    }

    override fun onEnabled(context: Context) {
        scheduleMidnight(context)
    }

    override fun onDisabled(context: Context) {
        cancelMidnight(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_EDITED -> {
                WidgetStore.addPending(context, "edited", LocalDate.now().toString())
                Reminders.clearNotification(context)
                refreshAll(context)
            }
            ACTION_UPLOADED -> {
                WidgetStore.addPending(context, "uploaded", LocalDate.now().toString())
                Reminders.clearNotification(context)
                refreshAll(context)
            }
            ACTION_TICK -> {
                refreshAll(context)
                scheduleMidnight(context)
            }
            else -> super.onReceive(context, intent)
        }
    }

    companion object {
        const val ACTION_EDITED = "app.clippilot.ADD_EDITED"
        const val ACTION_UPLOADED = "app.clippilot.ADD_UPLOADED"
        const val ACTION_TICK = "app.clippilot.TICK"

        /** Redraw every ClipPilot widget on the home screen. */
        fun refreshAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, ClipWidget::class.java))
            if (ids.isEmpty()) return
            val views = build(context)
            for (id in ids) mgr.updateAppWidget(id, views)
        }

        private fun build(context: Context): RemoteViews {
            val today = LocalDate.now()
            val st = WidgetStore.state(context, today.toString(), today.minusDays(1).toString())
            val rv = RemoteViews(context.packageName, R.layout.widget)

            val base = if (st.mode == "edited") "Edited today" else "Uploaded today"
            val label = when {
                !st.hasData -> base
                st.value >= st.ideal -> "$base · ideal reached"
                st.value >= st.min -> "$base · minimum done"
                else -> base
            }
            val meta = if (st.hasData) {
                "Edited ${st.edited} · Waiting ${st.queue} · Streak ${st.streak}"
            } else {
                "Open ClipPilot once to sync"
            }
            val max = if (st.ideal > 0) st.ideal else 1

            rv.setTextViewText(R.id.w_label, label)
            rv.setTextViewText(R.id.w_value, st.value.toString())
            rv.setTextViewText(R.id.w_target, " / ${st.ideal}")
            rv.setProgressBar(R.id.w_bar, max, if (st.value < max) st.value else max, false)
            rv.setTextViewText(R.id.w_meta, meta)

            rv.setOnClickPendingIntent(R.id.w_btn_edit, broadcast(context, ACTION_EDITED, 1))
            rv.setOnClickPendingIntent(R.id.w_btn_up, broadcast(context, ACTION_UPLOADED, 2))
            rv.setOnClickPendingIntent(R.id.w_root, openApp(context))
            return rv
        }

        private fun broadcast(context: Context, action: String, code: Int): PendingIntent {
            val intent = Intent(context, ClipWidget::class.java)
            intent.action = action
            return PendingIntent.getBroadcast(
                context, code, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun openApp(context: Context): PendingIntent {
            val intent = Intent(context, MainActivity::class.java)
            return PendingIntent.getActivity(
                context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        /** Wake the widget just after midnight so the count rolls over to a fresh day. */
        private fun scheduleMidnight(context: Context) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val next = LocalDate.now().plusDays(1)
                .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 2000L
            am.setAndAllowWhileIdle(AlarmManager.RTC, next, broadcast(context, ACTION_TICK, 3))
        }

        private fun cancelMidnight(context: Context) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.cancel(broadcast(context, ACTION_TICK, 3))
        }
    }
}
