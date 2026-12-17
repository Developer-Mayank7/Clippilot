package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import com.example.data.local.ClipPilotDatabase
import com.example.data.local.DailyClipLog
import com.example.util.DateUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ClipPilotWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ClipPilotWidgetUpdater.updateAll(context)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action == ClipPilotWidgetUpdater.ACTION_ADD_EDIT ||
            action == ClipPilotWidgetUpdater.ACTION_ADD_UPLOAD
        ) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val dao = ClipPilotDatabase.getInstance(context).dao()
                    val todayIso = DateUtil.todayIso()
                    val existing = dao.getDailyLogSync(todayIso) ?: DailyClipLog(dateIso = todayIso)
                    val updated = if (action == ClipPilotWidgetUpdater.ACTION_ADD_EDIT) {
                        existing.copy(
                            editedCount = existing.editedCount + 1,
                            updatedAt = System.currentTimeMillis()
                        )
                    } else {
                        existing.copy(
                            uploadedCount = existing.uploadedCount + 1,
                            updatedAt = System.currentTimeMillis()
                        )
                    }
                    dao.upsertDailyLog(updated)
                    ClipPilotWidgetUpdater.updateAll(context)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
