package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.local.ClipPilotDatabase
import com.example.data.local.PreferencesStore
import com.example.util.DateUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ClipPilotWidgetUpdater {
    const val ACTION_ADD_EDIT = "com.example.widget.ACTION_ADD_EDIT"
    const val ACTION_ADD_UPLOAD = "com.example.widget.ACTION_ADD_UPLOAD"

    suspend fun updateAll(context: Context) = withContext(Dispatchers.IO) {
        val manager = AppWidgetManager.getInstance(context)
        val component = ComponentName(context, ClipPilotWidgetProvider::class.java)
        val ids = manager.getAppWidgetIds(component)
        if (ids.isEmpty()) return@withContext

        val db = ClipPilotDatabase.getInstance(context)
        val dao = db.dao()
        val prefs = PreferencesStore(context).getSnapshot()
        val todayIso = DateUtil.todayIso()
        val todayLog = dao.getDailyLogSync(todayIso)
        val edited = todayLog?.editedCount ?: 0
        val uploaded = todayLog?.uploadedCount ?: 0
        val idealTarget = prefs.dailyIdealTarget.coerceAtLeast(1)
        val minTarget = prefs.dailyMinTarget.coerceAtLeast(1)
        val todayEarnings = dao.getDayEarningsSync(todayIso)
        val monthEarnings = dao.getMonthEarningsSync(DateUtil.monthPrefix(todayIso))
        val sym = prefs.currencySymbol

        val views = RemoteViews(context.packageName, R.layout.widget_clippilot).apply {
            setTextViewText(R.id.widget_count_badge, "$uploaded / $idealTarget")
            val statusLabel = when {
                uploaded >= idealTarget -> "Ideal goal hit! ($edited edited)"
                uploaded >= minTarget -> "Min hit • ${idealTarget - uploaded} to ideal ($edited edited)"
                else -> "$edited edited today • Min target $minTarget"
            }
            setTextViewText(R.id.widget_subtitle, statusLabel)
            setProgressBar(R.id.widget_progress, idealTarget, uploaded.coerceAtMost(idealTarget), false)
            setTextViewText(
                R.id.widget_earnings,
                "Today $sym${String.format("%.0f", todayEarnings)} • Month $sym${String.format("%.0f", monthEarnings)}"
            )

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val launchPi = PendingIntent.getActivity(
                context,
                100,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            setOnClickPendingIntent(R.id.widget_root, launchPi)

            val editIntent = Intent(context, ClipPilotWidgetProvider::class.java).apply {
                action = ACTION_ADD_EDIT
            }
            val editPi = PendingIntent.getBroadcast(
                context,
                101,
                editIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            setOnClickPendingIntent(R.id.widget_btn_edit, editPi)

            val uploadIntent = Intent(context, ClipPilotWidgetProvider::class.java).apply {
                action = ACTION_ADD_UPLOAD
            }
            val uploadPi = PendingIntent.getBroadcast(
                context,
                102,
                uploadIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            setOnClickPendingIntent(R.id.widget_btn_upload, uploadPi)
        }

        ids.forEach { appWidgetId ->
            manager.updateAppWidget(appWidgetId, views)
        }
    }
}
