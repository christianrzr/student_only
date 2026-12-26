package com.zeo.studentassistant.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class CoreTest {
    private val today = LocalDate.of(2026, 12, 26) // Saturday

    private fun add(input: String) = CommandParser.parse(input, today) as Command.AddTask
    private fun list(input: String) = CommandParser.parse(input, today) as Command.ListTasks

    @Test fun addsTaskWithDateAndTime() {
        val c = add("add task finish HCI assignment tomorrow at 7pm")
        assertEquals("finish HCI assignment", c.title)
        assertEquals(today.plusDays(1), c.date)
        assertEquals(LocalTime.of(19, 0), c.time)
        assertNull(c.warning)
    }

    @Test fun acceptsBisayaAndTaglishDayWords() {
        assertEquals(today.plusDays(1), add("add task study ugma").date)
        assertEquals(today.plusDays(1), add("add task study bukas").date)
    }

    @Test fun weekdayMeansTheNextOne() {
        assertEquals(LocalDate.of(2027, 1, 1), add("new task submit lab on friday").date)
        assertEquals(LocalDate.of(2027, 1, 2), add("new task laundry saturday").date)
    }

    @Test fun ambiguousInputIsNotGuessed() {
        val noHalf = add("add task review tomorrow at 7")
        assertNull(noHalf.time)
        assertTrue(noHalf.warning!!.contains("AM or PM"))
        val nextDay = add("add task review next monday")
        assertNull(nextDay.date)
        assertEquals("review", nextDay.title)
    }

    @Test fun keepsDayWordsInsideTitles() {
        val c = add("add task read today's announcement handout")
        assertEquals("read today's announcement handout", c.title)
        assertNull(c.date)
    }

    @Test fun invalidTimeStaysInTitle() {
        assertEquals("call at 13pm", add("add task call at 13pm").title)
    }

    @Test fun emptyTitleIsRejected() {
        assertEquals(Command.Unknown, CommandParser.parse("add task", today))
    }

    @Test fun understandsSpecExamples() {
        assertEquals(Command.ListTasks(Range.THIS_WEEK, Kind.ANY), list("unsa akong assignments this week?"))
        assertEquals(Command.ListTasks(Range.NEXT_WEEK, Kind.QUIZ), list("show me all quizzes next week"))
        assertEquals(Command.ListTasks(Range.UPCOMING, Kind.ANY), list("naa bay upcoming deadlines?"))
    }

    @Test fun unbuiltFeaturesSayNothingChanged() {
        val reply = OfflineAssistant.respond("remind me tomorrow at 7pm to finish my HCI assignment", emptyList(), today)
        assertNull(reply.newTask)
        assertTrue(reply.text.contains("Nothing was changed"))
    }

    @Test fun listsOnlyOpenTasksInRange() {
        val tasks = listOf(
            Task(title = "Math quiz", dueDate = today.plusDays(3)),
            Task(title = "Done quiz", dueDate = today.plusDays(3), done = true),
            Task(title = "Far quiz", dueDate = today.plusDays(30)),
        )
        val text = OfflineAssistant.respond("show quizzes next week", tasks, today).text
        assertTrue(text.contains("Math quiz"))
        assertTrue("Done quiz" !in text && "Far quiz" !in text)
    }

    @Test fun summaryBucketsTasks() {
        val s = summarize(
            listOf(
                Task(title = "late", dueDate = today.minusDays(1)),
                Task(title = "now", dueDate = today),
                Task(title = "soon", dueDate = today.plusDays(7)),
                Task(title = "later", dueDate = today.plusDays(8)),
                Task(title = "undated"),
            ),
            today,
        )
        assertEquals(listOf("late"), s.overdue.map { it.title })
        assertEquals(listOf("now"), s.today.map { it.title })
        assertEquals(listOf("soon"), s.upcoming.map { it.title })
    }

    @Test fun classroomAssignmentConvertsToTaskAndRespectsSubmissionState() {
        val item = ClassroomItem(
            id = "ASSIGNMENT:c1:a1",
            courseId = "c1",
            courseName = "HCI 101",
            type = ClassroomItemType.ASSIGNMENT,
            title = "Wireframe Draft",
            dueDate = today.plusDays(2),
            submissionState = "TURNED_IN",
        )
        val task = item.toTask()
        assertEquals(TaskSource.CLASSROOM, task.source)
        assertEquals("HCI 101", task.subject)
        assertEquals("Wireframe Draft", task.title)
        assertEquals(today.plusDays(2), task.dueDate)
        assertTrue(task.done)
        assertTrue(item.matchesQuery("wireframe"))
        assertTrue(item.matchesQuery("hci"))
    }

    @Test fun assistantListsSyncedAnnouncements() {
        assertEquals(Command.ListAnnouncements, CommandParser.parse("show announcements", today))
        val emptyReply = OfflineAssistant.respond("any announcements?", emptyList(), today)
        assertTrue(emptyReply.text.contains("No synced Classroom announcements"))

        val announcement = ClassroomItem(
            id = "ANNOUNCEMENT:c1:n1",
            courseId = "c1",
            courseName = "CS 201",
            type = ClassroomItemType.ANNOUNCEMENT,
            title = "Room change",
            body = "Class moves to Lab 3 tomorrow.",
            updatedAtMillis = 1000L,
        )
        val reply = OfflineAssistant.respond("show announcements", emptyList(), today, listOf(announcement))
        assertTrue(reply.text.contains("CS 201"))
        assertTrue(reply.text.contains("Lab 3"))
    }
}
