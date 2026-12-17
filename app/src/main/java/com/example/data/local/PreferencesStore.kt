package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "clippilot_prefs")

data class UserPreferences(
    val dailyMinTarget: Int = 3,
    val dailyIdealTarget: Int = 5,
    val monthlyIncomeTarget: Double = 1000.0,
    val currencySymbol: String = "$",
    val remindersEnabled: Boolean = true,
    val reminderCountPerDay: Int = 4,
    val activeWindowStartHour: Int = 9,
    val activeWindowEndHour: Int = 22,
    val snoozedUntilMs: Long = 0L,
    val dismissedDateIso: String = "",
    val youtubeConsentGranted: Boolean = false,
    val youtubeApiKey: String = "",
    val dailyMotivationDateIso: String = "",
    val dailyMotivationText: String = ""
)

class PreferencesStore(private val context: Context) {
    private object Keys {
        val DAILY_MIN_TARGET = intPreferencesKey("daily_min_target")
        val DAILY_IDEAL_TARGET = intPreferencesKey("daily_ideal_target")
        val MONTHLY_INCOME_TARGET = doublePreferencesKey("monthly_income_target")
        val CURRENCY_SYMBOL = stringPreferencesKey("currency_symbol")
        val REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
        val REMINDER_COUNT = intPreferencesKey("reminder_count")
        val ACTIVE_START_HOUR = intPreferencesKey("active_start_hour")
        val ACTIVE_END_HOUR = intPreferencesKey("active_end_hour")
        val SNOOZED_UNTIL_MS = longPreferencesKey("snoozed_until_ms")
        val DISMISSED_DATE_ISO = stringPreferencesKey("dismissed_date_iso")
        val YOUTUBE_CONSENT = booleanPreferencesKey("youtube_consent")
        val YOUTUBE_API_KEY = stringPreferencesKey("youtube_api_key")
        val MOTIVATION_DATE = stringPreferencesKey("motivation_date")
        val MOTIVATION_TEXT = stringPreferencesKey("motivation_text")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            dailyMinTarget = prefs[Keys.DAILY_MIN_TARGET] ?: 3,
            dailyIdealTarget = prefs[Keys.DAILY_IDEAL_TARGET] ?: 5,
            monthlyIncomeTarget = prefs[Keys.MONTHLY_INCOME_TARGET] ?: 1000.0,
            currencySymbol = prefs[Keys.CURRENCY_SYMBOL] ?: "$",
            remindersEnabled = prefs[Keys.REMINDERS_ENABLED] ?: true,
            reminderCountPerDay = prefs[Keys.REMINDER_COUNT] ?: 4,
            activeWindowStartHour = prefs[Keys.ACTIVE_START_HOUR] ?: 9,
            activeWindowEndHour = prefs[Keys.ACTIVE_END_HOUR] ?: 22,
            snoozedUntilMs = prefs[Keys.SNOOZED_UNTIL_MS] ?: 0L,
            dismissedDateIso = prefs[Keys.DISMISSED_DATE_ISO] ?: "",
            youtubeConsentGranted = prefs[Keys.YOUTUBE_CONSENT] ?: false,
            youtubeApiKey = prefs[Keys.YOUTUBE_API_KEY] ?: "",
            dailyMotivationDateIso = prefs[Keys.MOTIVATION_DATE] ?: "",
            dailyMotivationText = prefs[Keys.MOTIVATION_TEXT] ?: ""
        )
    }

    suspend fun getSnapshot(): UserPreferences = preferencesFlow.first()

    suspend fun updateTargets(minTarget: Int, idealTarget: Int, monthlyIncomeTarget: Double, currencySymbol: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DAILY_MIN_TARGET] = minTarget.coerceIn(1, 20)
            prefs[Keys.DAILY_IDEAL_TARGET] = idealTarget.coerceAtLeast(minTarget).coerceAtMost(30)
            prefs[Keys.MONTHLY_INCOME_TARGET] = monthlyIncomeTarget.coerceAtLeast(1.0)
            prefs[Keys.CURRENCY_SYMBOL] = currencySymbol.ifBlank { "$" }.take(3)
        }
    }

    suspend fun updateReminderSettings(enabled: Boolean, countPerDay: Int, startHour: Int, endHour: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.REMINDERS_ENABLED] = enabled
            prefs[Keys.REMINDER_COUNT] = countPerDay.coerceIn(1, 6)
            prefs[Keys.ACTIVE_START_HOUR] = startHour.coerceIn(0, 23)
            prefs[Keys.ACTIVE_END_HOUR] = endHour.coerceIn(0, 23)
        }
    }

    suspend fun setSnoozedUntil(untilMs: Long) {
        context.dataStore.edit { prefs -> prefs[Keys.SNOOZED_UNTIL_MS] = untilMs }
    }

    suspend fun setDismissedDate(dateIso: String) {
        context.dataStore.edit { prefs -> prefs[Keys.DISMISSED_DATE_ISO] = dateIso }
    }

    suspend fun setYoutubeConsent(granted: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.YOUTUBE_CONSENT] = granted }
    }

    suspend fun setYoutubeApiKey(apiKey: String) {
        context.dataStore.edit { prefs -> prefs[Keys.YOUTUBE_API_KEY] = apiKey.trim() }
    }

    suspend fun setDailyMotivation(dateIso: String, text: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.MOTIVATION_DATE] = dateIso
            prefs[Keys.MOTIVATION_TEXT] = text
        }
    }

    suspend fun restoreFromBackup(prefs: UserPreferences) {
        context.dataStore.edit { store ->
            store[Keys.DAILY_MIN_TARGET] = prefs.dailyMinTarget
            store[Keys.DAILY_IDEAL_TARGET] = prefs.dailyIdealTarget
            store[Keys.MONTHLY_INCOME_TARGET] = prefs.monthlyIncomeTarget
            store[Keys.CURRENCY_SYMBOL] = prefs.currencySymbol
            store[Keys.REMINDERS_ENABLED] = prefs.remindersEnabled
            store[Keys.REMINDER_COUNT] = prefs.reminderCountPerDay
            store[Keys.ACTIVE_START_HOUR] = prefs.activeWindowStartHour
            store[Keys.ACTIVE_END_HOUR] = prefs.activeWindowEndHour
            store[Keys.YOUTUBE_CONSENT] = prefs.youtubeConsentGranted
        }
    }
}
