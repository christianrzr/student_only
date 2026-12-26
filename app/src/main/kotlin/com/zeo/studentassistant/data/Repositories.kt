package com.zeo.studentassistant.data

import androidx.room.withTransaction
import com.zeo.studentassistant.core.OfflineAssistant
import com.zeo.studentassistant.core.Priority
import com.zeo.studentassistant.core.Task
import com.zeo.studentassistant.core.TaskSource
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

private fun TaskEntity.toModel() = Task(
    id = id,
    title = title,
    subject = subject,
    dueDate = dueEpochDay?.let(LocalDate::ofEpochDay),
    dueTime = dueMinute?.let { LocalTime.ofSecondOfDay(it * 60L) },
    priority = Priority.valueOf(priority),
    done = done,
    source = TaskSource.valueOf(source),
    sourceId = sourceId,
)

private fun Task.toEntity() = TaskEntity(
    id = id,
    title = title.trim(),
    subject = subject.trim(),
    dueEpochDay = dueDate?.toEpochDay(),
    dueMinute = dueTime?.let { it.hour * 60 + it.minute },
    priority = priority.name,
    done = done,
    source = source.name,
    sourceId = sourceId,
)

@Singleton
class TaskRepository @Inject constructor(private val dao: TaskDao) {
    val tasks = dao.observe().map { list -> list.map { it.toModel() } }
    suspend fun all() = dao.all().map { it.toModel() }

    suspend fun add(task: Task): Long {
        require(task.title.isNotBlank()) { "A task needs a title" }
        return dao.insert(task.toEntity())
    }

    suspend fun save(task: Task) {
        require(task.title.isNotBlank()) { "A task needs a title" }
        dao.upsert(task.toEntity())
    }

    suspend fun setDone(id: Long, done: Boolean) = dao.setDone(id, done)
    suspend fun delete(id: Long) = dao.delete(id)
    suspend fun findBySourceId(sourceId: String): Task? = dao.findBySourceId(sourceId)?.toModel()
    suspend fun deleteClassroomTasks() = dao.deleteClassroomTasks()
}

@Singleton
class ChatRepository @Inject constructor(
    private val db: AppDatabase,
    private val chat: ChatDao,
    private val tasks: TaskRepository,
    private val classroom: ClassroomRepository,
) {
    val conversations = chat.conversations()
    fun messages(conversationId: Long) = chat.messages(conversationId)
    suspend fun delete(conversationId: Long) = chat.delete(conversationId)

    /** Saves the message, runs the offline assistant and saves its reply as one transaction. */
    suspend fun send(conversationId: Long?, text: String): Long = db.withTransaction {
        val now = System.currentTimeMillis()
        val id = conversationId ?: chat.insert(ConversationEntity(title = text.take(40), updatedAt = now))
        chat.insert(MessageEntity(conversationId = id, fromUser = true, text = text, createdAt = now))
        val reply = OfflineAssistant.respond(text, tasks.all(), LocalDate.now(), classroom.allItems())
        val taskId = reply.newTask?.let { tasks.add(it) }
        chat.insert(MessageEntity(conversationId = id, fromUser = false, text = reply.text, taskId = taskId, createdAt = now))
        chat.touch(id, now)
        id
    }
}
