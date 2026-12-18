package app.clippilot

import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.webkit.JavascriptInterface

/** What the web app can call as window.ClipPilotNative. Only local app pages are ever loaded into the WebView. */
class Bridge(private val context: Context) {

    @JavascriptInterface
    fun push(json: String) {
        WidgetStore.setSnapshot(context, json)
        ClipWidget.refreshAll(context)
        Reminders.schedule(context)
    }

    /** False when the phone's notification setting for ClipPilot is off. */
    @JavascriptInterface
    fun notificationsAllowed(): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return nm.areNotificationsEnabled()
    }

    @JavascriptInterface
    fun openNotificationSettings() {
        try {
            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (e: Exception) {
            // settings screen not available
        }
    }

    /** Shows one reminder right now so you can see what they look like. */
    @JavascriptInterface
    fun testReminder() {
        Reminders.test(context)
    }

    @JavascriptInterface
    fun getPending(): String = WidgetStore.pendingJson(context)

    @JavascriptInterface
    fun ack(id: Int) {
        WidgetStore.ack(context, id)
    }

    /** Saves a text file into the phone's Downloads folder. Returns true on success. */
    @JavascriptInterface
    fun saveFile(name: String, mime: String, text: String): Boolean {
        return try {
            val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val values = ContentValues()
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, safe)
            values.put(MediaStore.MediaColumns.MIME_TYPE, mime)
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri == null) {
                false
            } else {
                val out = resolver.openOutputStream(uri)
                if (out == null) {
                    false
                } else {
                    out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                    true
                }
            }
        } catch (e: Exception) {
            false
        }
    }
}
