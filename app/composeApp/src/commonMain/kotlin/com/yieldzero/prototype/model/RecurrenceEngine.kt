package com.yieldzero.prototype.model

/**
 * Multiplatform Recurrence Calculation Engine for YieldZero.
 *
 * Implements authoritative recurrence rules from PRODUCT_SPEC.md §2.6:
 * 1. Supports intervals: DAYS, WEEKS, MONTHS, YEARS.
 * 2. Interval values: every N periods.
 * 3. Weekday matching for weekly intervals (e.g., every Mon, Wed, Fri).
 * 4. Month-end clamping for monthly intervals (e.g. Jan 31 -> Feb 28/29 -> Mar 31).
 * 5. Automatic next-occurrence instantiation upon task completion.
 */

enum class RecurrenceInterval(val displayName: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly")
}

data class RecurrenceRule(
    val interval: RecurrenceInterval,
    val intervalValue: Int = 1,
    val daysOfWeek: Set<Int> = emptySet() // 1 = Monday .. 7 = Sunday (ISO-8601)
) {
    fun toDisplayString(): String {
        return when (interval) {
            RecurrenceInterval.DAILY -> if (intervalValue == 1) "Daily" else "Every $intervalValue days"
            RecurrenceInterval.WEEKLY -> {
                if (daysOfWeek.isEmpty()) {
                    if (intervalValue == 1) "Weekly" else "Every $intervalValue weeks"
                } else {
                    val dayNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                    val names = daysOfWeek.sorted().map { dayNames[it - 1] }.joinToString(", ")
                    if (intervalValue == 1) "Weekly ($names)" else "Every $intervalValue weeks ($names)"
                }
            }
            RecurrenceInterval.MONTHLY -> if (intervalValue == 1) "Monthly" else "Every $intervalValue months"
            RecurrenceInterval.YEARLY -> if (intervalValue == 1) "Yearly" else "Every $intervalValue years"
        }
    }
}

object RecurrenceEngine {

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

    fun parseIsoDate(dateStr: String): Triple<Int, Int, Int>? {
        val parts = dateStr.split("-")
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        return Triple(y, m, d)
    }

    fun formatIsoDate(year: Int, month: Int, day: Int): String {
        val mStr = if (month < 10) "0$month" else "$month"
        val dStr = if (day < 10) "0$day" else "$day"
        return "$year-$mStr-$dStr"
    }

    fun addDays(year: Int, month: Int, day: Int, daysToAdd: Int): Triple<Int, Int, Int> {
        var y = year
        var m = month
        var d = day + daysToAdd

        while (true) {
            val dim = daysInMonth(y, m)
            if (d <= dim) break
            d -= dim
            m += 1
            if (m > 12) {
                m = 1
                y += 1
            }
        }
        return Triple(y, m, d)
    }

    fun addMonths(year: Int, month: Int, originalDay: Int, monthsToAdd: Int): Triple<Int, Int, Int> {
        var totalMonths = (year * 12 + (month - 1)) + monthsToAdd
        val targetYear = totalMonths / 12
        val targetMonth = (totalMonths % 12) + 1

        val dim = daysInMonth(targetYear, targetMonth)
        // Clamp to last day of month if originalDay exceeds days in target month
        val targetDay = if (originalDay > dim) dim else originalDay

        return Triple(targetYear, targetMonth, targetDay)
    }

    fun addYears(year: Int, month: Int, day: Int, yearsToAdd: Int): Triple<Int, Int, Int> {
        val targetYear = year + yearsToAdd
        val dim = daysInMonth(targetYear, month)
        val targetDay = if (day > dim) dim else day
        return Triple(targetYear, month, targetDay)
    }

    /**
     * Computes the next occurrence date for a given base date and recurrence rule.
     *
     * @param baseDateStr ISO 'YYYY-MM-DD' base date.
     * @param rule The recurrence configuration.
     * @return ISO 'YYYY-MM-DD' next occurrence date, or null if invalid base date.
     */
    fun calculateNextOccurrenceDate(baseDateStr: String, rule: RecurrenceRule): String? {
        val parsed = parseIsoDate(baseDateStr) ?: return null
        val (year, month, day) = parsed

        return when (rule.interval) {
            RecurrenceInterval.DAILY -> {
                val interval = if (rule.intervalValue < 1) 1 else rule.intervalValue
                val next = addDays(year, month, day, interval)
                formatIsoDate(next.first, next.second, next.third)
            }
            RecurrenceInterval.WEEKLY -> {
                val interval = if (rule.intervalValue < 1) 1 else rule.intervalValue
                if (rule.daysOfWeek.isEmpty()) {
                    // Simple interval weeks
                    val next = addDays(year, month, day, interval * 7)
                    formatIsoDate(next.first, next.second, next.third)
                } else {
                    // Weekday matching: find the next matching day of week
                    val currentDow = getDayOfWeek(year, month, day)
                    // Check if there is another matching day in the current week
                    val upcomingInWeek = rule.daysOfWeek.filter { it > currentDow }.sorted()
                    if (upcomingInWeek.isNotEmpty()) {
                        val nextDow = upcomingInWeek.first()
                        val diffDays = nextDow - currentDow
                        val next = addDays(year, month, day, diffDays)
                        formatIsoDate(next.first, next.second, next.third)
                    } else {
                        // Advance to the first matching day in the next interval week
                        val firstDow = rule.daysOfWeek.sorted().first()
                        val daysToEndOfWeek = 7 - currentDow
                        val daysInSkipWeeks = (interval - 1) * 7
                        val totalDays = daysToEndOfWeek + daysInSkipWeeks + firstDow
                        val next = addDays(year, month, day, totalDays)
                        formatIsoDate(next.first, next.second, next.third)
                    }
                }
            }
            RecurrenceInterval.MONTHLY -> {
                val interval = if (rule.intervalValue < 1) 1 else rule.intervalValue
                val next = addMonths(year, month, day, interval)
                formatIsoDate(next.first, next.second, next.third)
            }
            RecurrenceInterval.YEARLY -> {
                val interval = if (rule.intervalValue < 1) 1 else rule.intervalValue
                val next = addYears(year, month, day, interval)
                formatIsoDate(next.first, next.second, next.third)
            }
        }
    }
}
