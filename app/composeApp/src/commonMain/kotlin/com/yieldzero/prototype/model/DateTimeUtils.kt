package com.yieldzero.prototype.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

data class DeadlineShortcut(
    val label: String,
    val formattedDate: String,
    val isoDate: String
)

/**
 * Shared pure date, time, calendar-week, and task-ordering utilities.
 * Uses java.time calendar & local timezone APIs across both Android (API 26+) and Linux Desktop JVM.
 */
object DateTimeUtils {

    private val shortMonths = listOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )

    val fullMonthNames = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )

    val shortMonthNames = shortMonths

    fun currentLocalDate(zoneId: ZoneId = ZoneId.systemDefault()): LocalDate =
        LocalDate.now(zoneId)

    fun formatHumanDate(date: LocalDate): String =
        formatHumanDate(date.year, date.monthValue, date.dayOfMonth)

    fun formatHumanDate(year: Int, month: Int, day: Int): String {
        val mStr = shortMonths.getOrElse(month - 1) { "Jan" }
        val dStr = day.toString().padStart(2, '0')
        return "$mStr $dStr, $year"
    }

    /**
     * Dynamically builds the 4 deadline quick shortcuts anchored to [today]:
     * - Today (today + 0)
     * - Tomorrow (today + 1)
     * - In 3 Days (today + 3)
     * - Next Week (today + 7)
     */
    fun buildDeadlineShortcuts(today: LocalDate = currentLocalDate()): List<DeadlineShortcut> {
        val offsets = listOf(
            "Today" to 0L,
            "Tomorrow" to 1L,
            "In 3 Days" to 3L,
            "Next Week" to 7L
        )
        return offsets.map { (label, days) ->
            val target = today.plusDays(days)
            DeadlineShortcut(
                label = label,
                formattedDate = formatHumanDate(target),
                isoDate = target.toString()
            )
        }
    }

    fun parseDeadlineDate(
        dateStr: String?,
        today: LocalDate = currentLocalDate()
    ): LocalDate? {
        val clean = dateStr?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (clean.equals("Today", ignoreCase = true)) {
            return today
        }
        if (clean.equals("Tomorrow", ignoreCase = true)) {
            return today.plusDays(1)
        }
        if (clean.contains("-")) {
            val parts = clean.split("-")
            if (parts.size == 3) {
                val y = parts[0].toIntOrNull()
                val m = parts[1].toIntOrNull()
                val d = parts[2].toIntOrNull()
                if (y != null && m in 1..12 && d != null) {
                    return runCatching { LocalDate.of(y, m!!, d) }.getOrNull()
                }
            }
        }
        val tokens = clean.replace(",", " ").split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.size >= 3) {
            val month = when (tokens[0].take(3).lowercase()) {
                "jan" -> 1
                "feb" -> 2
                "mar" -> 3
                "apr" -> 4
                "may" -> 5
                "jun" -> 6
                "jul" -> 7
                "aug" -> 8
                "sep" -> 9
                "oct" -> 10
                "nov" -> 11
                "dec" -> 12
                else -> null
            }
            val day = tokens[1].toIntOrNull()
            val year = tokens[2].toIntOrNull()
            if (month != null && day != null && year != null) {
                return runCatching { LocalDate.of(year, month, day) }.getOrNull()
            }
        }
        return null
    }

    fun parseClockTime24(timeStr: String?): Pair<Int, Int>? {
        val clean = timeStr?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val isPm = clean.endsWith("PM", ignoreCase = true)
        val isAm = clean.endsWith("AM", ignoreCase = true)
        val timePart = clean
            .replace("AM", "", ignoreCase = true)
            .replace("PM", "", ignoreCase = true)
            .trim()
        val segments = timePart.split(":")
        if (segments.size < 2) return null
        val rawHour = segments[0].trim().toIntOrNull() ?: return null
        val rawMin = segments[1].trim().take(2).toIntOrNull() ?: return null
        if (rawMin !in 0..59) return null
        val hour24 = when {
            isAm || isPm -> {
                if (rawHour !in 1..12) return null
                from12HourParts(rawHour, isPm)
            }
            else -> {
                if (rawHour !in 0..23) return null
                rawHour
            }
        }
        return hour24 to rawMin
    }

    fun formatClockTime24(hour24: Int, minute: Int): String {
        val safeH = hour24.coerceIn(0, 23)
        val safeM = minute.coerceIn(0, 59)
        return "${safeH.toString().padStart(2, '0')}:${safeM.toString().padStart(2, '0')}"
    }

    /**
     * Converts a 24-hour hour [0..23] to `(displayHour1to12, isPm)`.
     * - 0 -> (12, false)  [12 AM midnight]
     * - 1..11 -> (1..11, false) [AM]
     * - 12 -> (12, true)  [12 PM noon]
     * - 13..23 -> (1..11, true) [PM]
     */
    fun to12HourParts(hour24: Int): Pair<Int, Boolean> {
        val h = hour24.coerceIn(0, 23)
        return when {
            h == 0 -> 12 to false
            h < 12 -> h to false
            h == 12 -> 12 to true
            else -> (h - 12) to true
        }
    }

    /**
     * Converts a 12-hour hour [1..12] and [isPm] flag back to canonical 24-hour [0..23].
     */
    fun from12HourParts(hour12: Int, isPm: Boolean): Int {
        val h = hour12.coerceIn(1, 12)
        return if (isPm) {
            if (h == 12) 12 else h + 12
        } else {
            if (h == 12) 0 else h
        }
    }

    fun formatClockTimeForDisplay(hour24: Int, minute: Int, is24Hour: Boolean): String {
        val safeH = hour24.coerceIn(0, 23)
        val safeM = minute.coerceIn(0, 59)
        val minStr = safeM.toString().padStart(2, '0')
        return if (is24Hour) {
            "${safeH.toString().padStart(2, '0')}:$minStr"
        } else {
            val (h12, isPm) = to12HourParts(safeH)
            "$h12:$minStr ${if (isPm) "PM" else "AM"}"
        }
    }

    fun formatTimeForDisplay(timeStr: String, is24Hour: Boolean): String {
        val parsed = parseClockTime24(timeStr) ?: return timeStr
        return formatClockTimeForDisplay(parsed.first, parsed.second, is24Hour)
    }

    fun formatEpochTimeForDisplay(
        epochMs: Long,
        is24Hour: Boolean,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val zdt = ZonedDateTime.ofInstant(Instant.ofEpochMilli(epochMs), zoneId)
        return formatClockTimeForDisplay(zdt.hour, zdt.minute, is24Hour)
    }

    fun validateHourInput(raw: String, is24Hour: Boolean): Int? {
        val digits = raw.trim()
        if (digits.isEmpty() || digits.length > 2 || !digits.all { it.isDigit() }) return null
        val num = digits.toIntOrNull() ?: return null
        return if (is24Hour) {
            if (num in 0..23) num else null
        } else {
            if (num in 1..12) num else null
        }
    }

    fun validateMinuteInput(raw: String): Int? {
        val digits = raw.trim()
        if (digits.isEmpty() || digits.length > 2 || !digits.all { it.isDigit() }) return null
        val num = digits.toIntOrNull() ?: return null
        return if (num in 0..59) num else null
    }

    /**
     * Calculates local timezone epoch millis for a task deadline so alarms & reminders fire at the exact
     * intended wall-clock local date and time (handling DST and timezone offsets accurately).
     */
    fun calculateDeadlineTimestampMillis(
        dateStr: String?,
        timeStr: String?,
        today: LocalDate = currentLocalDate(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        fallbackNowMs: Long = System.currentTimeMillis()
    ): Long {
        val date = parseDeadlineDate(dateStr, today) ?: return fallbackNowMs
        val parsedTime = parseClockTime24(timeStr)
        val localTime = if (parsedTime != null) {
            LocalTime.of(parsedTime.first, parsedTime.second)
        } else {
            LocalTime.of(9, 0)
        }
        return ZonedDateTime.of(date, localTime, zoneId).toInstant().toEpochMilli()
    }
}

object WeekCalendarUtils {

    private val short1 = listOf("M", "T", "W", "T", "F", "S", "S")
    private val short2 = listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")
    private val short3 = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    private val fullNames = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

    val allWeekdays: List<Int> = listOf(1, 2, 3, 4, 5, 6, 7)

    fun normalizeFirstDayOfWeek(dayOfWeek: Int): Int =
        if (dayOfWeek in 1..7) dayOfWeek else AppSettingsState.DEFAULT_FIRST_DAY_OF_WEEK

    /**
     * Returns the 7 ISO weekday values (1=Mon..7=Sun) ordered starting from [firstDayOfWeek].
     */
    fun orderedWeekdays(firstDayOfWeek: Int): List<Int> {
        val start = normalizeFirstDayOfWeek(firstDayOfWeek)
        return (0 until 7).map { offset -> ((start - 1 + offset) % 7) + 1 }
    }

    fun weekdayInitial(dow: Int): String = short1.getOrElse(dow - 1) { "M" }
    fun weekdayShort2(dow: Int): String = short2.getOrElse(dow - 1) { "Mo" }
    fun weekdayShort3(dow: Int): String = short3.getOrElse(dow - 1) { "Mon" }
    fun weekdayFullName(dow: Int): String = fullNames.getOrElse(dow - 1) { "Monday" }

    /**
     * Number of leading blank/previous-month cells needed before day 1 of [year]-[month]
     * when columns start on [firstDayOfWeek].
     */
    fun leadingBlanksForMonth(year: Int, month: Int, firstDayOfWeek: Int): Int {
        val firstDow = HabitStreakCalculator.getDayOfWeek(year, month, 1) // 1..7
        val start = normalizeFirstDayOfWeek(firstDayOfWeek)
        return (firstDow - start + 7) % 7
    }

    /**
     * Days since the start of the configured week for ISO weekday [dow] (`1..7`).
     */
    fun offsetFromWeekStart(dow: Int, firstDayOfWeek: Int): Int {
        val start = normalizeFirstDayOfWeek(firstDayOfWeek)
        return (dow - start + 7) % 7
    }

    fun weekStartDate(date: LocalDate, firstDayOfWeek: Int): LocalDate {
        val offset = offsetFromWeekStart(date.dayOfWeek.value, firstDayOfWeek)
        return date.minusDays(offset.toLong())
    }

    fun weekDatesContaining(date: LocalDate, firstDayOfWeek: Int): List<LocalDate> {
        val start = weekStartDate(date, firstDayOfWeek)
        return (0L..6L).map { start.plusDays(it) }
    }

    fun heatmapEndDateForWeek(
        anchorYear: Int,
        anchorMonth: Int,
        anchorDay: Int,
        firstDayOfWeek: Int
    ): Triple<Int, Int, Int> {
        val anchorDow = HabitStreakCalculator.getDayOfWeek(anchorYear, anchorMonth, anchorDay)
        val daysSinceStart = offsetFromWeekStart(anchorDow, firstDayOfWeek)
        val daysToWeekEnd = 6 - daysSinceStart
        return HabitStreakCalculator.addDays(anchorYear, anchorMonth, anchorDay, daysToWeekEnd)
    }
}

/**
 * Authoritative Quadrant & Matrix task comparator:
 * 1. Unfinished tasks (`isCompleted == false`) always precede completed tasks (`isCompleted == true`).
 * 2. Within both groups, tasks preserve newest-first ordering (`createdAt DESC`, deterministic tie-break by `id`).
 */
object TaskOrdering {
    val comparator: Comparator<Task> = Comparator { a, b ->
        val compDiff = a.isCompleted.compareTo(b.isCompleted)
        if (compDiff != 0) return@Comparator compDiff
        val createdDiff = b.createdAt.compareTo(a.createdAt)
        if (createdDiff != 0) return@Comparator createdDiff
        a.id.compareTo(b.id)
    }

    fun sortTasks(tasks: List<Task>): List<Task> = tasks.sortedWith(comparator)
}
