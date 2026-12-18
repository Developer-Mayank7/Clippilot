package app.clippilot

import android.content.Context
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Small store shared by the app screen and the home-screen widget.
 * It keeps the last numbers the web app sent, plus widget taps the web app has not applied yet.
 * The web app (IndexedDB) stays the single source of truth; this is only a mirror plus a queue.
 */
object WidgetStore {
    private const val PREFS = "cp_widget"
    private const val MAX_PENDING = 500
    private val lock = Any()

    /** True while the app screen is open; reminders stay quiet then because Home shows them. */
    @Volatile
    var foreground = false

    class State(
        val value: Int,
        val edited: Int,
        val queue: Int,
        val streak: Int,
        val min: Int,
        val ideal: Int,
        val mode: String,
        val hasData: Boolean,
        val remind: Boolean,
        val perDay: Int
    )

    private fun prefs(c: Context) =
        c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun readPending(c: Context): JSONArray {
        val raw = prefs(c).getString("pending", "[]") ?: "[]"
        return try {
            JSONArray(raw)
        } catch (e: JSONException) {
            JSONArray()
        }
    }

    /** Called by the web app whenever today's numbers change. */
    fun setSnapshot(c: Context, json: String) {
        try {
            JSONObject(json)
        } catch (e: JSONException) {
            return
        }
        synchronized(lock) {
            prefs(c).edit().putString("snap", json).apply()
        }
    }

    /** Called by the widget buttons. Stamps the tap with the day it happened on. */
    fun addPending(c: Context, type: String, day: String) {
        synchronized(lock) {
            val sp = prefs(c)
            val arr = readPending(c)
            if (arr.length() >= MAX_PENDING) return
            val id = sp.getInt("nextId", 1)
            val item = JSONObject()
            item.put("id", id)
            item.put("type", type)
            item.put("day", day)
            arr.put(item)
            sp.edit().putInt("nextId", id + 1).putString("pending", arr.toString()).apply()
        }
    }

    fun pendingJson(c: Context): String = synchronized(lock) { readPending(c).toString() }

    /** The web app confirms it has saved this tap, so it is removed from the queue. */
    fun ack(c: Context, id: Int) {
        synchronized(lock) {
            val old = readPending(c)
            val kept = JSONArray()
            for (i in 0 until old.length()) {
                val o = old.optJSONObject(i)
                if (o != null && o.optInt("id") != id) kept.put(o)
            }
            prefs(c).edit().putString("pending", kept.toString()).apply()
        }
    }

    /** What the widget should show right now: last snapshot, rolled over to today, plus unapplied taps. */
    fun state(c: Context, today: String, yesterday: String): State {
        var snap: JSONObject? = null
        var pending = JSONArray()
        synchronized(lock) {
            val raw = prefs(c).getString("snap", null)
            if (raw != null) {
                snap = try {
                    JSONObject(raw)
                } catch (e: JSONException) {
                    null
                }
            }
            pending = readPending(c)
        }
        val s = snap
        val min = s?.optInt("min", 3) ?: 3
        val ideal = s?.optInt("ideal", 5) ?: 5
        val mode = s?.optString("mode", "uploaded") ?: "uploaded"
        val snapDay = s?.optString("day", "") ?: ""
        val remind = s?.optBoolean("remind", true) ?: true
        val perDay = s?.optInt("perDay", 3) ?: 3
        var queue = s?.optInt("queue", 0) ?: 0
        var edited = 0
        var uploaded = 0
        if (s != null && snapDay == today) {
            edited = s.optInt("edited", 0)
            uploaded = s.optInt("uploaded", 0)
        }
        val baseStreak = if (s != null && (snapDay == today || snapDay == yesterday)) s.optInt("streak", 0) else 0
        val baseValue = if (mode == "edited") edited else uploaded

        for (i in 0 until pending.length()) {
            val o = pending.optJSONObject(i) ?: continue
            val isToday = o.optString("day") == today
            val type = o.optString("type")
            if (type == "edited") {
                queue += 1
                if (isToday) edited += 1
            } else if (type == "uploaded") {
                if (queue > 0) {
                    queue -= 1
                } else if (isToday) {
                    edited += 1
                }
                if (isToday) uploaded += 1
            }
        }

        val value = if (mode == "edited") edited else uploaded
        val streak = if (baseValue < min && value >= min) baseStreak + 1 else baseStreak
        return State(value, edited, queue, streak, min, ideal, mode, s != null, remind, perDay)
    }
}
