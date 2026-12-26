package com.zeo.studentassistant.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

enum class Range { TODAY, TOMORROW, THIS_WEEK, NEXT_WEEK, OVERDUE, UPCOMING }
enum class Kind { ANY, QUIZ, EXAM }

sealed interface Command {
    data class AddTask(
        val title: String,
        val date: LocalDate?,
        val time: LocalTime?,
        /** Set when a date or time was mentioned but could be read two ways. */
        val warning: String? = null,
    ) : Command

    data class ListTasks(val range: Range, val kind: Kind) : Command
    data object ListAnnouncements : Command
    data class NotAvailable(val feature: String) : Command
    data object Unknown : Command
}

/**
 * Deterministic command matching, NOT a language model. This is the small Milestone 1 subset;
 * the full intent classifier and date parser belong to Milestone 4.
 */
object CommandParser {
    private val options = setOf(RegexOption.IGNORE_CASE)

    private val addPrefix = Regex(
        """^\s*(?:please\s+)?(?:(?:add|create|new|make)\s+(?:a\s+|an\s+)?(?:new\s+)?(?:task|todo|to-do)|todo)\b(?:\s+to\b)?[\s:\-]*""",
        options,
    )
    private val reminder = Regex("""\b(remind me|set (?:a |an )?(?:reminder|alarm)|create (?:a |an )?(?:reminder|alarm)|pahinumdom|paalala)""", options)
    private val note = Regex("""^\s*(?:add|create|new|make)\s+(?:a\s+)?note\b""", options)
    private val summarizeRequest = Regex("""\bsummari[sz]e\b""", options)
    private val announcementsRequest = Regex("""\bannouncements?\b""", options)
    private val question = Regex("""\b(what|what's|whats|show|list|find|any|do i have|unsa|unsay|ano|anong|naa|naay|mayroon|meron)\b""", options)
    private val subjectOfQuestion = Regex("""\b(tasks?|assignments?|quiz(?:zes)?|exams?|examinations?|deadlines?|due|overdue)\b""", options)

    // Date and time phrases are only read from the END of a task, so titles keep words like "Today's".
    private val trailingDate = Regex(
        """[\s,]+(?:(?:on|due|by|this)\s+)?(next\s+)?(today|tonight|tomorrow|tmrw|bukas|ugma|karon|monday|tuesday|wednesday|thursday|friday|saturday|sunday)\s*[.!]?\s*$""",
        options,
    )
    private val trailingTime = Regex(
        """[\s,]+(?:at|@|by|alas)\s+(\d{1,2})(?::(\d{2}))?\s*(am|pm)?\s*[.!]?\s*$""",
        options,
    )

    fun parse(input: String, today: LocalDate): Command {
        val text = input.trim()
        addPrefix.find(text)?.let { return parseAdd(text.substring(it.range.last + 1), today) }
        if (reminder.containsMatchIn(text)) return Command.NotAvailable("Reminders and alarms")
        if (note.containsMatchIn(text)) return Command.NotAvailable("Creating notes from chat (use the Notes tab)")
        if (summarizeRequest.containsMatchIn(text)) return Command.NotAvailable("AI summaries")
        if (announcementsRequest.containsMatchIn(text) && question.containsMatchIn(text)) return Command.ListAnnouncements
        if (question.containsMatchIn(text) && subjectOfQuestion.containsMatchIn(text)) return parseList(text.lowercase())
        return Command.Unknown
    }

    private fun parseAdd(body: String, today: LocalDate): Command {
        var rest = " " + body.trim()
        var date: LocalDate? = null
        var time: LocalTime? = null
        val warnings = mutableListOf<String>()
        var sawDate = false
        var sawTime = false

        while (true) {
            val d = if (sawDate) null else trailingDate.find(rest)
            if (d != null) {
                sawDate = true
                val word = d.groupValues[2].lowercase()
                if (d.groupValues[1].isNotEmpty()) {
                    warnings += "\"next $word\" could mean two different dates, so I left the date empty."
                } else {
                    date = resolveDay(word, today)
                }
                rest = rest.removeRange(d.range)
                continue
            }
            val t = if (sawTime) null else trailingTime.find(rest)
            if (t != null) {
                val hour = t.groupValues[1].toInt()
                val minute = t.groupValues[2].ifEmpty { "0" }.toInt()
                val half = t.groupValues[3].lowercase()
                val valid = minute < 60 && if (half.isEmpty()) hour < 24 else hour in 1..12
                if (!valid) break
                sawTime = true
                when {
                    half.isNotEmpty() -> time = LocalTime.of(hour % 12 + if (half == "pm") 12 else 0, minute)
                    hour >= 13 || hour == 0 -> time = LocalTime.of(hour, minute)
                    else -> warnings += "I couldn't tell if $hour is AM or PM, so I left the time empty."
                }
                rest = rest.removeRange(t.range)
                continue
            }
            break
        }

        val title = rest.trim().trimEnd('.', ',')
        if (title.isEmpty()) return Command.Unknown
        if (time != null && date == null) warnings += "No date was given, so check the date."
        return Command.AddTask(title, date, time, warnings.joinToString(" ").ifEmpty { null })
    }

    private fun resolveDay(word: String, today: LocalDate): LocalDate = when (word) {
        "today", "tonight", "karon" -> today
        "tomorrow", "tmrw", "bukas", "ugma" -> today.plusDays(1)
        else -> today.with(TemporalAdjusters.next(DayOfWeek.valueOf(word.uppercase())))
    }

    private fun parseList(text: String): Command {
        fun has(pattern: String) = Regex(pattern).containsMatchIn(text)
        val range = when {
            has("""\boverdue\b""") -> Range.OVERDUE
            has("""\bnext week\b""") -> Range.NEXT_WEEK
            has("""\b(this week|karong semanaha|ngayong linggo)\b""") -> Range.THIS_WEEK
            has("""\b(tomorrow|bukas|ugma)\b""") -> Range.TOMORROW
            has("""\b(today|karon|ngayon)\b""") -> Range.TODAY
            else -> Range.UPCOMING
        }
        val kind = when {
            has("""\bquiz""") -> Kind.QUIZ
            has("""\bexam""") -> Kind.EXAM
            else -> Kind.ANY
        }
        return Command.ListTasks(range, kind)
    }
}
