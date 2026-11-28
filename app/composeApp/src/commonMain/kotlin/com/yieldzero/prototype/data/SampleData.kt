package com.yieldzero.prototype.data

import com.yieldzero.prototype.model.*

object SampleData {
    val initialTasks = listOf(
        // Quadrant I: Urgent & Important
        Task(
            id = "t1",
            title = "Submit quarterly tax compliance filings",
            description = "Reconcile expense ledgers and upload audited receipts to portal before cutoff.",
            quadrant = Quadrant.Q1,
            isCompleted = false,
            deadlineDate = "Nov 24, 2026",
            deadlineTime = "17:00",
            subtasks = listOf(
                Subtask("s1", "Collect bank interest certificates", isCompleted = true, wasCompletedBeforeParent = true),
                Subtask("s2", "Reconcile business expense receipts", isCompleted = true, wasCompletedBeforeParent = true),
                Subtask("s3", "Submit verified portal return", isCompleted = false)
            ),
            hasAttachment = true,
            attachmentName = "tax_receipts_summary.png",
            createdAt = 1732350000000L
        ),
        Task(
            id = "t2",
            title = "Renew driver's license before expiry",
            description = "Bring proof of address and current license to appointment.",
            quadrant = Quadrant.Q1,
            isCompleted = false,
            deadlineDate = "Today",
            deadlineTime = "18:30",
            subtasks = listOf(
                Subtask("s4", "Gather proof of address documents", isCompleted = true, wasCompletedBeforeParent = true),
                Subtask("s5", "Book renewal appointment online", isCompleted = false)
            ),
            hasAttachment = false,
            createdAt = 1732351000000L
        ),
        Task(
            id = "t3",
            title = "Review and sign client NDA contract",
            description = "Legal team approved indemnity clauses; countersign and return PDF.",
            quadrant = Quadrant.Q1,
            isCompleted = true,
            deadlineDate = "Nov 23, 2026",
            deadlineTime = "14:00",
            subtasks = emptyList(),
            createdAt = 1732340000000L
        ),

        // Quadrant II: Not Urgent & Important
        Task(
            id = "t4",
            title = "Plan annual household budget and savings",
            description = "Review recurring expenses and set quarterly savings targets.",
            quadrant = Quadrant.Q2,
            isCompleted = false,
            deadlineDate = "Nov 28, 2026",
            deadlineTime = null,
            subtasks = listOf(
                Subtask("s6", "Audit monthly streaming subscriptions", isCompleted = true, wasCompletedBeforeParent = true),
                Subtask("s7", "Allocate emergency reserve fund", isCompleted = false)
            ),
            hasAttachment = true,
            attachmentName = "budget_summary.png",
            createdAt = 1732352000000L
        ),
        Task(
            id = "t5",
            title = "Complete architecture reading notes",
            description = "Summarize system design trade-offs and consistency patterns.",
            quadrant = Quadrant.Q2,
            isCompleted = false,
            deadlineDate = "Nov 29, 2026",
            deadlineTime = null,
            createdAt = 1732353000000L
        ),
        Task(
            id = "t6",
            title = "Annual health insurance policy renewal",
            description = "Compare preventive care riders and submit family member declarations.",
            quadrant = Quadrant.Q2,
            isCompleted = false,
            deadlineDate = "Dec 05, 2026",
            deadlineTime = null,
            createdAt = 1732354000000L
        ),
        Task(
            id = "t7",
            title = "Back up family photo archive",
            description = "Verify external drive copy and organize albums.",
            quadrant = Quadrant.Q2,
            isCompleted = true,
            deadlineDate = "Nov 22, 2026",
            createdAt = 1732330000000L
        ),

        // Quadrant III: Urgent & Unimportant
        Task(
            id = "t8",
            title = "Respond to office lease renewal questionnaire",
            description = "Facilities committee requesting desk headcount projections.",
            quadrant = Quadrant.Q3,
            isCompleted = false,
            deadlineDate = "Nov 25, 2026",
            deadlineTime = "12:00",
            createdAt = 1732355000000L
        ),
        Task(
            id = "t9",
            title = "Forward tech conference travel expenses to finance",
            description = "Attach boarding passes and hotel invoice.",
            quadrant = Quadrant.Q3,
            isCompleted = false,
            deadlineDate = "Today",
            deadlineTime = null,
            hasAttachment = true,
            attachmentName = "hotel_receipt.jpg",
            createdAt = 1732356000000L
        ),
        Task(
            id = "t10",
            title = "Reschedule weekly sync with external design advisor",
            description = "Move Friday 15:00 slot to Monday 11:00.",
            quadrant = Quadrant.Q3,
            isCompleted = true,
            createdAt = 1732335000000L
        ),

        // Quadrant IV: Not Urgent & Unimportant
        Task(
            id = "t11",
            title = "Organize laptop downloads folder",
            description = "Sort downloaded documents and clear old installers.",
            quadrant = Quadrant.Q4,
            isCompleted = false,
            deadlineDate = null,
            createdAt = 1732357000000L
        ),
        Task(
            id = "t12",
            title = "Research desk lighting options",
            description = "Compare adjustable brightness and color temperature reviews.",
            quadrant = Quadrant.Q4,
            isCompleted = false,
            deadlineDate = "Nov 26, 2026",
            createdAt = 1732358000000L
        ),
        Task(
            id = "t13",
            title = "Clean up browser bookmarks",
            description = "Remove broken links and organize folders.",
            quadrant = Quadrant.Q4,
            isCompleted = true,
            createdAt = 1732320000000L
        )
    )

    val initialHabits = listOf(
        Habit(
            id = "h1",
            title = "Morning Workout",
            scheduledDays = setOf(1, 2, 3, 4, 5, 6, 7),
            currentStreak = 18,
            completionRate = 92,
            isCompletedToday = true,
            reminderTime = "07:00"
        ),
        Habit(
            id = "h2",
            title = "Deep Reading (30m)",
            scheduledDays = setOf(1, 2, 3, 4, 5, 6, 7),
            currentStreak = 24,
            completionRate = 96,
            isCompletedToday = false,
            reminderTime = "21:30"
        ),
        Habit(
            id = "h3",
            title = "Zero Added Sugar",
            scheduledDays = setOf(1, 2, 3, 4, 5, 6, 7),
            currentStreak = 5,
            completionRate = 80,
            isCompletedToday = true,
            reminderTime = null
        ),
        Habit(
            id = "h4",
            title = "Evening Reflection & Journaling",
            scheduledDays = setOf(1, 2, 3, 4, 5, 6, 7),
            currentStreak = 12,
            completionRate = 88,
            isCompletedToday = false,
            reminderTime = "22:00"
        )
    )

    val ambientSounds = listOf(
        "Clock",
        "Campfire",
        "Boiling",
        "Wooden Fish",
        "Storm",
        "Rain",
        "Cafe",
        "Music Box",
        "Morning",
        "Summer",
        "Chirp",
        "Forest",
        "Stream",
        "Deep Sea",
        "Wave",
        "Street Traffic"
    )

    // Calendar simulation for November 2026 (Monday-first)
    // Nov 1, 2026 was a Sunday -> in Monday-first calendar, Nov 1 is position 7 (offset 6 days of Oct)
    fun getNovemberCalendarDays(tasks: List<Task>): List<CalendarDay> {
        val days = mutableListOf<CalendarDay>()
        
        // Days 26 to 31 of October (leading days)
        for (d in 26..31) {
            days.add(
                CalendarDay(
                    dayNumber = d,
                    dateString = "2026-10-$d",
                    isCurrentMonth = false,
                    isToday = false
                )
            )
        }

        // Days 1 to 30 of November
        for (d in 1..30) {
            val dateStr = "2026-11-" + if (d < 10) "0$d" else "$d"
            val isToday = (d == 23)
            val isHoliday = (d == 26) // Thanksgiving visual red holiday marker
            val mood = when (d) {
                23 -> "⚡"
                24 -> "🔥"
                25 -> "☕"
                26 -> "🍁"
                28 -> "🎯"
                else -> null
            }

            val matchingTasks = when (d) {
                23 -> tasks.filter { !it.isCompleted && it.id in listOf("t2", "t9") }
                24 -> tasks.filter { !it.isCompleted && it.id == "t1" }
                25 -> tasks.filter { !it.isCompleted && it.id == "t8" }
                26 -> tasks.filter { !it.isCompleted && it.id in listOf("t4", "t5", "t6") } // 3 tasks -> triggers +2 more
                28 -> tasks.filter { !it.isCompleted && it.id == "t4" }
                29 -> tasks.filter { !it.isCompleted && it.id == "t5" }
                else -> emptyList()
            }

            days.add(
                CalendarDay(
                    dayNumber = d,
                    dateString = dateStr,
                    isCurrentMonth = true,
                    isToday = isToday,
                    isHoliday = isHoliday,
                    moodEmoji = mood,
                    tasks = matchingTasks
                )
            )
        }

        // Trailing days for December to fill 6 rows (42 cells total)
        val remaining = 42 - days.size
        for (d in 1..remaining) {
            days.add(
                CalendarDay(
                    dayNumber = d,
                    dateString = "2026-12-" + if (d < 10) "0$d" else "$d",
                    isCurrentMonth = false,
                    isToday = false
                )
            )
        }

        return days
    }

    // Heatmap generator (52 weeks x 7 days, all days tracked without rest days)
    fun generateHeatmapDays(): List<HeatmapDay> {
        val list = mutableListOf<HeatmapDay>()
        for (w in 0 until 52) {
            for (d in 1..7) {
                val count = when {
                    w % 3 == 0 -> (d % 4) + 1
                    w % 5 == 0 -> 0
                    else -> (d % 3) + 1
                }
                val level = when {
                    count >= 4 -> 3
                    count in 2..3 -> 2
                    count == 1 -> 1
                    else -> 0
                }
                list.add(
                    HeatmapDay(
                        date = "W$w-D$d",
                        count = count,
                        level = level,
                        isRestDay = false,
                        isMissedDay = (count == 0 && w > 48)
                    )
                )
            }
        }
        return list
    }
}
