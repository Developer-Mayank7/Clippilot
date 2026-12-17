package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object DateUtil {
    private val isoFormat: ThreadLocal<SimpleDateFormat> = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                isLenient = false
            }
    }

    private val displayDayFormat: ThreadLocal<SimpleDateFormat> = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("EEE, MMM d", Locale.US)
    }

    private val shortDayFormat: ThreadLocal<SimpleDateFormat> = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("MMM d", Locale.US)
    }

    private val monthYearFormat: ThreadLocal<SimpleDateFormat> = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("MMMM yyyy", Locale.US)
    }

    private val rfc3339Format: ThreadLocal<SimpleDateFormat> = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat =
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
    }

    fun todayIso(): String = isoFormat.get()!!.format(Date())

    fun monthPrefix(dateIso: String = todayIso()): String =
        if (dateIso.length >= 7) dateIso.substring(0, 7) else todayIso().substring(0, 7)

    fun daysAgoIso(daysAgo: Int, fromIso: String = todayIso()): String {
        val cal = parseCalendar(fromIso)
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
        return isoFormat.get()!!.format(cal.time)
    }

    fun addDaysIso(dateIso: String, deltaDays: Int): String {
        val cal = parseCalendar(dateIso)
        cal.add(Calendar.DAY_OF_YEAR, deltaDays)
        return isoFormat.get()!!.format(cal.time)
    }

    fun parseCalendar(dateIso: String): Calendar {
        val cal = Calendar.getInstance()
        val parsed = runCatching { isoFormat.get()!!.parse(dateIso) }.getOrNull()
        if (parsed != null) {
            cal.time = parsed
        }
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal
    }

    fun formatDisplayDay(dateIso: String): String {
        val parsed = runCatching { isoFormat.get()!!.parse(dateIso) }.getOrNull() ?: return dateIso
        return displayDayFormat.get()!!.format(parsed)
    }

    fun formatShortDay(dateIso: String): String {
        val parsed = runCatching { isoFormat.get()!!.parse(dateIso) }.getOrNull() ?: return dateIso
        return shortDayFormat.get()!!.format(parsed)
    }

    fun formatMonthYear(year: Int, monthZeroBased: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return monthYearFormat.get()!!.format(cal.time)
    }

    fun formatIsoForMonthDay(year: Int, monthZeroBased: Int, dayOfMonth: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, dayOfMonth)
        }
        return isoFormat.get()!!.format(cal.time)
    }

    fun daysInMonth(year: Int, monthZeroBased: Int): Int {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    fun firstDayOfWeekOffset(year: Int, monthZeroBased: Int): Int {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        // Monday = 0 .. Sunday = 6
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        return when (dow) {
            Calendar.MONDAY -> 0
            Calendar.TUESDAY -> 1
            Calendar.WEDNESDAY -> 2
            Calendar.THURSDAY -> 3
            Calendar.FRIDAY -> 4
            Calendar.SATURDAY -> 5
            else -> 6
        }
    }

    fun parseIsoTimestampMs(iso: String): Long {
        val clean = iso.trim().take(19)
        return runCatching { rfc3339Format.get()!!.parse(clean)?.time }.getOrNull()
            ?: System.currentTimeMillis()
    }
}
