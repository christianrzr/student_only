package com.zeo.studentassistant.core

import java.time.LocalDate
import java.time.LocalTime

enum class Priority { LOW, NORMAL, HIGH }

/** Where a task came from. Imported and AI-extracted sources are added with their milestones. */
enum class TaskSource { MANUAL, ASSISTANT }

data class Task(
    val id: Long = 0,
    val title: String,
    val subject: String = "",
    val dueDate: LocalDate? = null,
    val dueTime: LocalTime? = null,
    val priority: Priority = Priority.NORMAL,
    val done: Boolean = false,
    val source: TaskSource = TaskSource.MANUAL,
    val sourceId: String? = null,
)

/** Open tasks in the order a student should look at them. */
fun List<Task>.byUrgency(): List<Task> = sortedWith(
    compareBy<Task, LocalDate?>(nullsLast()) { it.dueDate }
        .thenBy(nullsLast()) { it.dueTime }
        .thenByDescending { it.priority },
)

data class DaySummary(
    val overdue: List<Task>,
    val today: List<Task>,
    val upcoming: List<Task>,
)

/** A task due today counts as due today for the whole day, even after its due time. */
fun summarize(tasks: List<Task>, today: LocalDate, horizonDays: Long = 7): DaySummary {
    val open = tasks.filter { !it.done && it.dueDate != null }.byUrgency()
    return DaySummary(
        overdue = open.filter { it.dueDate!! < today },
        today = open.filter { it.dueDate == today },
        upcoming = open.filter { it.dueDate!! > today && it.dueDate <= today.plusDays(horizonDays) },
    )
}
