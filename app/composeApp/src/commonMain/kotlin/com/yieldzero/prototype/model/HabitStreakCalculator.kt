package com.yieldzero.prototype.model

/**
 * Pure multiplatform date math and calendar-aware streak calculator.
 *
 * Requirements from PRODUCT_SPEC §12:
 * 1. Calculate streaks using calendar dates, not dates when the app is opened.
 * 2. Missing a scheduled day breaks the streak.
 * 3. Rest days (unscheduled weekdays) do NOT break a streak.
 * 4. Backfilled completions recalculate statistics and can restore a streak.
 */
object HabitStreakCalculator {

    fun isLeapYear(year: Int): Boolean {
        return (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)
    }

    fun daysInMonth(year: Int, month: Int): Int {
        return when (month) {
            1, 3, 5, 7, 8, 10, 12 -> 31
            4, 6, 9, 11 -> 30
            2 -> if (isLeapYear(year)) 29 else 28
            else -> 30
        }
    }

    /**
     * Day of week using Sakamoto's algorithm.
     * Returns 1 for Monday through 7 for Sunday (ISO-8601).
     */
    fun getDayOfWeek(year: Int, month: Int, day: Int): Int {
        val t = intArrayOf(0, 3, 2, 5, 0, 3, 5, 1, 4, 6, 2, 4)
        var y = year
        if (month < 3) y -= 1
        val dow = (y + y / 4 - y / 100 + y / 400 + t[month - 1] + day) % 7
        return if (dow == 0) 7 else dow
    }

    fun formatIsoDate(year: Int, month: Int, day: Int): String {
        val mStr = if (month < 10) "0$month" else "$month"
        val dStr = if (day < 10) "0$day" else "$day"
        return "$year-$mStr-$dStr"
    }

    fun parseIsoDate(dateStr: String): Triple<Int, Int, Int>? {
        val parts = dateStr.split("-")
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        return Triple(y, m, d)
    }

    fun previousDay(year: Int, month: Int, day: Int): Triple<Int, Int, Int> {
        val date = java.time.LocalDate.of(year, month, day).minusDays(1)
        return Triple(date.year, date.monthValue, date.dayOfMonth)
    }

    fun nextDay(year: Int, month: Int, day: Int): Triple<Int, Int, Int> {
        val date = java.time.LocalDate.of(year, month, day).plusDays(1)
        return Triple(date.year, date.monthValue, date.dayOfMonth)
    }

    fun addDays(year: Int, month: Int, day: Int, offset: Int): Triple<Int, Int, Int> {
        val date = java.time.LocalDate.of(year, month, day).plusDays(offset.toLong())
        return Triple(date.year, date.monthValue, date.dayOfMonth)
    }

    fun todayIsoDate(): String = java.time.LocalDate.now().toString()

    /**
     * Calculates the active streak for a habit ending on [anchorDateStr].
     *
     * @param scheduledDays Weekdays this habit is scheduled (1 = Mon .. 7 = Sun).
     * @param completionDates Set of 'YYYY-MM-DD' dates on which the habit was completed.
     * @param anchorDateStr 'YYYY-MM-DD' anchor date (typically today).
     */
    fun calculateStreak(
        scheduledDays: Set<Int>,
        completionDates: Set<String>,
        anchorDateStr: String = todayIsoDate()
    ): Int {
        val anchor = parseIsoDate(anchorDateStr) ?: return 0
        var (currY, currM, currD) = anchor

        var streak = 0

        // Check anchor date (today)
        val todayDow = getDayOfWeek(currY, currM, currD)
        val isTodayScheduled = todayDow in scheduledDays
        val isTodayCompleted = anchorDateStr in completionDates

        if (isTodayCompleted) {
            streak++
        }

        // Now traverse backwards from yesterday
        val yesterday = previousDay(currY, currM, currD)
        currY = yesterday.first
        currM = yesterday.second
        currD = yesterday.third

        var safetyLimit = 36500
        while (safetyLimit-- > 0) {
            val dow = getDayOfWeek(currY, currM, currD)
            val isScheduled = dow in scheduledDays
            val dateStr = formatIsoDate(currY, currM, currD)
            val isCompleted = dateStr in completionDates

            if (!isScheduled) {
                // REST DAY: Rest days do not break a streak per spec!
                // Continue scanning backwards.
                val prev = previousDay(currY, currM, currD)
                currY = prev.first
                currM = prev.second
                currD = prev.third
                continue
            }

            // Scheduled Day
            if (isCompleted) {
                streak++
                val prev = previousDay(currY, currM, currD)
                currY = prev.first
                currM = prev.second
                currD = prev.third
            } else {
                // Scheduled day was MISSED -> Streak is broken!
                break
            }
        }

        return streak
    }
}
