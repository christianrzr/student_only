package com.zeo.studentassistant.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import javax.inject.Singleton

@Entity(tableName = "tasks", indices = [Index("dueEpochDay")])
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val subject: String,
    val dueEpochDay: Long?,
    val dueMinute: Int?,
    val priority: String,
    val done: Boolean,
    val source: String,
    val sourceId: String?,
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val body: String,
    val subject: String,
    val pinned: Boolean,
    val updatedAt: Long,
)

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val updatedAt: Long,
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(ConversationEntity::class, ["id"], ["conversationId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(TaskEntity::class, ["id"], ["taskId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("conversationId"), Index("taskId")],
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    val fromUser: Boolean,
    val text: String,
    val taskId: Long? = null,
    val createdAt: Long,
)

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks") fun observe(): Flow<List<TaskEntity>>
    @Query("SELECT * FROM tasks") suspend fun all(): List<TaskEntity>
    @Insert suspend fun insert(task: TaskEntity): Long
    @Upsert suspend fun upsert(task: TaskEntity)
    @Query("UPDATE tasks SET done = :done WHERE id = :id") suspend fun setDone(id: Long, done: Boolean)
    @Query("DELETE FROM tasks WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface NoteDao {
    @Query(
        "SELECT * FROM notes WHERE instr(lower(title || ' ' || body || ' ' || subject), lower(:query)) > 0 " +
            "OR :query = '' ORDER BY pinned DESC, updatedAt DESC",
    )
    fun search(query: String): Flow<List<NoteEntity>>
    @Upsert suspend fun upsert(note: NoteEntity)
    @Query("DELETE FROM notes WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC") fun conversations(): Flow<List<ConversationEntity>>
    @Query("SELECT * FROM messages WHERE conversationId = :id ORDER BY id") fun messages(id: Long): Flow<List<MessageEntity>>
    @Insert suspend fun insert(conversation: ConversationEntity): Long
    @Insert suspend fun insert(message: MessageEntity)
    @Query("UPDATE conversations SET updatedAt = :at WHERE id = :id") suspend fun touch(id: Long, at: Long)
    @Query("DELETE FROM conversations WHERE id = :id") suspend fun delete(id: Long)
}

@Database(
    entities = [TaskEntity::class, NoteEntity::class, ConversationEntity::class, MessageEntity::class],
    version = 1,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tasks(): TaskDao
    abstract fun notes(): NoteDao
    abstract fun chat(): ChatDao
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "student.db").build()

    @Provides fun tasks(db: AppDatabase): TaskDao = db.tasks()
    @Provides fun notes(db: AppDatabase): NoteDao = db.notes()
    @Provides fun chat(db: AppDatabase): ChatDao = db.chat()
}
