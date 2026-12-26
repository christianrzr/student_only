package com.zeo.studentassistant.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** [newTask] is a request; the caller saves it and only then reports success. */
data class Reply(val text: String, val newTask: Task? = null)

object OfflineAssistant {
    private val dateFormat = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
    private val timeFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

    fun respond(
        input: String,
        tasks: List<Task>,
        today: LocalDate,
        announcements: List<ClassroomItem> = emptyList(),
    ): Reply =
        when (val command = CommandParser.parse(input, today)) {
            is Command.AddTask -> Reply(
                text = listOfNotNull("Saved this task.", command.warning).joinToString(" "),
                newTask = Task(
                    title = command.title,
                    dueDate = command.date,
                    dueTime = command.time,
                    source = TaskSource.ASSISTANT,
                ),
            )
            is Command.ListTasks -> Reply(list(command, tasks, today))
            Command.ListAnnouncements -> Reply(listAnnouncements(announcements))
            is Command.NotAvailable -> Reply("${command.feature}: not available in this version yet. Nothing was changed.")
            Command.Unknown -> Reply(
                "I'm running on basic offline commands and didn't understand that. Try:\n" +
                    "• add task review HCI notes tomorrow at 7pm\n" +
                    "• what's due this week?\n" +
                    "• do I have an upcoming quiz?\n" +
                    "• show announcements",
            )
        }

    private fun listAnnouncements(announcements: List<ClassroomItem>): String {
        val items = announcements
            .filter { it.type == ClassroomItemType.ANNOUNCEMENT }
            .sortedByDescending { it.updatedAtMillis }
            .take(5)
        if (items.isEmpty()) {
            return "No synced Classroom announcements yet. Connect Google Classroom in Inbox or Settings to sync them."
        }
        return "Latest Classroom announcements:\n" + items.joinToString("\n") { item ->
            val preview = (item.body.ifBlank { item.title }).replace('\n', ' ').trim().take(120)
            "• [${item.courseName}] $preview"
        }
    }

    fun describe(task: Task): String = buildString {
        append(task.title)
        task.dueDate?.let { append(" · ").append(dateFormat.format(it)) }
        task.dueTime?.let { append(" ").append(timeFormat.format(it)) }
    }

    private fun list(command: Command.ListTasks, tasks: List<Task>, today: LocalDate): String {
        val sunday = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
        fun inRange(date: LocalDate?) = when (command.range) {
            Range.TODAY -> date == today
            Range.TOMORROW -> date == today.plusDays(1)
            Range.THIS_WEEK -> date != null && date in today..sunday
            Range.NEXT_WEEK -> date != null && date in sunday.plusDays(1)..sunday.plusDays(7)
            Range.OVERDUE -> date != null && date < today
            Range.UPCOMING -> date == null || date >= today
        }
        val word = when (command.kind) {
            Kind.ANY -> null
            Kind.QUIZ -> "quiz"
            Kind.EXAM -> "exam"
        }
        val matches = tasks
            .filter { !it.done && inRange(it.dueDate) && (word == null || it.title.contains(word, ignoreCase = true)) }
            .byUrgency()
        val label = command.range.name.lowercase().replace('_', ' ')
        val note = if (word == null) "" else "\n\nI only matched tasks with \"$word\" in the title."
        if (matches.isEmpty()) return "No matching open tasks ($label) in your task list.$note"
        return "From your task list ($label):\n" + matches.joinToString("\n") { "• ${describe(it)}" } + note
    }
}
