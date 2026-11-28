package com.yieldzero.prototype.gatea.domain

enum class Quadrant(val code: String, val label: String, val subtitle: String) {
    Q1("I", "Q1: Urgent & Important", "Do first"),
    Q2("II", "Q2: Not Urgent & Important", "Schedule"),
    Q3("III", "Q3: Urgent & Unimportant", "Delegate"),
    Q4("IV", "Q4: Not Urgent & Unimportant", "Eliminate");

    companion object {
        fun fromCode(code: String): Quadrant = entries.firstOrNull { it.code == code } ?: Q1
    }
}

data class TaskItem(
    val id: String,
    val title: String,
    val description: String,
    val quadrant: Quadrant,
    val isCompleted: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val syncStatus: String
)

data class MigrationTestResult(
    val success: Boolean,
    val message: String,
    val verifiedTasks: List<TaskItem> = emptyList()
)

data class TransactionTestResult(
    val success: Boolean,
    val message: String,
    val itemsInserted: Int
)
