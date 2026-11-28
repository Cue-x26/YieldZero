package com.yieldzero.prototype.model

enum class Quadrant(val roman: String, val title: String) {
    Q1("I", "Urgent & Important"),
    Q2("II", "Not Urgent & Important"),
    Q3("III", "Urgent & Unimportant"),
    Q4("IV", "Not Urgent & Unimportant")
}

data class Subtask(
    val id: String,
    val title: String,
    val isCompleted: Boolean = false,
    val wasCompletedBeforeParent: Boolean = false
)

data class TaskAttachment(
    val id: String,
    val taskId: String,
    val fileName: String,
    val filePath: String = "",
    val byteSize: Long = 0L,
    val mimeType: String = "image/jpeg",
    val contentHash: String = ""
)

data class Task(
    val id: String,
    val title: String,
    val description: String = "",
    val quadrant: Quadrant,
    val isCompleted: Boolean = false,
    val deadlineDate: String? = null,
    val deadlineTime: String? = null,
    val subtasks: List<Subtask> = emptyList(),
    val hasAttachment: Boolean = false,
    val attachmentName: String? = null,
    val attachments: List<TaskAttachment> = emptyList(),
    val recurrenceRule: RecurrenceRule? = null,
    val createdAt: Long = 0L,
    val notifyAtDeadline: Boolean = false
)

data class Habit(
    val id: String,
    val title: String,
    val scheduledDays: Set<Int>, // 1 = Mon .. 7 = Sun
    val currentStreak: Int,
    val completionRate: Int,
    val isCompletedToday: Boolean = false,
    val reminderTime: String? = null
)

data class HeatmapDay(
    val date: String,
    val count: Int,
    val level: Int, // 0 = empty, 1 = low, 2 = mid, 3 = high
    val isRestDay: Boolean = false,
    val isMissedDay: Boolean = false
)

data class CalendarDay(
    val dayNumber: Int,
    val dateString: String,
    val isCurrentMonth: Boolean,
    val isToday: Boolean,
    val isHoliday: Boolean = false,
    val moodEmoji: String? = null,
    val tasks: List<Task> = emptyList()
)

enum class PomodoroPhase {
    IDLE,
    WORK,
    WORK_COMPLETE_WAITING_BREAK,
    BREAK,
    BREAK_COMPLETE_WAITING_WORK
}

data class LapRecord(
    val lapIndex: Int,
    val splitDurationMs: Long,
    val totalElapsedMs: Long
)
