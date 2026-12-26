package com.zeo.studentassistant.core

import java.time.LocalDate
import java.time.LocalTime

enum class Priority { LOW, NORMAL, HIGH }

/** Where a task came from. Imported and AI-extracted sources are added with their milestones. */
enum class TaskSource { MANUAL, ASSISTANT, CLASSROOM }

enum class ClassroomItemType { ANNOUNCEMENT, ASSIGNMENT, MATERIAL }

data class ClassroomCourse(
    val id: String,
    val name: String,
    val section: String = "",
    val alternateLink: String? = null,
    val courseState: String = "ACTIVE",
)

data class ClassroomItem(
    val id: String,
    val courseId: String,
    val courseName: String,
    val type: ClassroomItemType,
    val title: String,
    val body: String = "",
    val topicName: String = "",
    val dueDate: LocalDate? = null,
    val dueTime: LocalTime? = null,
    val maxPoints: Double? = null,
    val submissionState: String? = null,
    val assignedGrade: Double? = null,
    val alternateLink: String? = null,
    val updatedAtMillis: Long = 0L,
    val materialsSummary: String = "",
)

fun ClassroomItem.isSubmitted(): Boolean =
    submissionState == "TURNED_IN" || submissionState == "RETURNED"

fun ClassroomItem.taskSourceId(): String = "classroom:$courseId:$id"

fun ClassroomItem.toTask(existingId: Long = 0, existingDone: Boolean = false): Task = Task(
    id = existingId,
    title = title.ifBlank { body.lineSequence().firstOrNull()?.take(80).orEmpty().ifBlank { "Classroom assignment" } },
    subject = courseName,
    dueDate = dueDate,
    dueTime = dueTime,
    priority = Priority.NORMAL,
    done = existingDone || isSubmitted(),
    source = TaskSource.CLASSROOM,
    sourceId = taskSourceId(),
)

fun ClassroomItem.matchesQuery(query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    return title.contains(q, ignoreCase = true) ||
        body.contains(q, ignoreCase = true) ||
        courseName.contains(q, ignoreCase = true) ||
        topicName.contains(q, ignoreCase = true) ||
        materialsSummary.contains(q, ignoreCase = true)
}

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
