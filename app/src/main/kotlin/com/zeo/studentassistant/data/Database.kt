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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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

@Entity(tableName = "classroom_courses")
data class ClassroomCourseEntity(
    @PrimaryKey val id: String,
    val name: String,
    val section: String,
    val alternateLink: String?,
    val courseState: String,
)

@Entity(
    tableName = "classroom_items",
    foreignKeys = [
        ForeignKey(ClassroomCourseEntity::class, ["id"], ["courseId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("courseId"), Index("type"), Index("updatedAtMillis")],
)
data class ClassroomItemEntity(
    @PrimaryKey val id: String,
    val courseId: String,
    val courseName: String,
    val type: String,
    val title: String,
    val body: String,
    val topicName: String,
    val dueEpochDay: Long?,
    val dueMinute: Int?,
    val maxPoints: Double?,
    val submissionState: String?,
    val assignedGrade: Double?,
    val alternateLink: String?,
    val updatedAtMillis: Long,
    val materialsSummary: String,
)

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks") fun observe(): Flow<List<TaskEntity>>
    @Query("SELECT * FROM tasks") suspend fun all(): List<TaskEntity>
    @Query("SELECT * FROM tasks WHERE sourceId = :sourceId LIMIT 1") suspend fun findBySourceId(sourceId: String): TaskEntity?
    @Insert suspend fun insert(task: TaskEntity): Long
    @Upsert suspend fun upsert(task: TaskEntity)
    @Query("UPDATE tasks SET done = :done WHERE id = :id") suspend fun setDone(id: Long, done: Boolean)
    @Query("DELETE FROM tasks WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM tasks WHERE source = 'CLASSROOM'") suspend fun deleteClassroomTasks()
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

@Dao
interface ClassroomDao {
    @Query("SELECT * FROM classroom_courses ORDER BY name COLLATE NOCASE ASC")
    fun observeCourses(): Flow<List<ClassroomCourseEntity>>

    @Query("SELECT * FROM classroom_items ORDER BY updatedAtMillis DESC")
    fun observeItems(): Flow<List<ClassroomItemEntity>>

    @Query("SELECT * FROM classroom_items ORDER BY updatedAtMillis DESC")
    suspend fun allItems(): List<ClassroomItemEntity>

    @Upsert suspend fun upsertCourses(courses: List<ClassroomCourseEntity>)
    @Upsert suspend fun upsertItems(items: List<ClassroomItemEntity>)
    @Query("DELETE FROM classroom_courses") suspend fun clearCourses()
    @Query("DELETE FROM classroom_items") suspend fun clearItems()
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `classroom_courses` (
                `id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `section` TEXT NOT NULL,
                `alternateLink` TEXT,
                `courseState` TEXT NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `classroom_items` (
                `id` TEXT NOT NULL,
                `courseId` TEXT NOT NULL,
                `courseName` TEXT NOT NULL,
                `type` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `body` TEXT NOT NULL,
                `topicName` TEXT NOT NULL,
                `dueEpochDay` INTEGER,
                `dueMinute` INTEGER,
                `maxPoints` REAL,
                `submissionState` TEXT,
                `assignedGrade` REAL,
                `alternateLink` TEXT,
                `updatedAtMillis` INTEGER NOT NULL,
                `materialsSummary` TEXT NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`courseId`) REFERENCES `classroom_courses`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_classroom_items_courseId` ON `classroom_items` (`courseId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_classroom_items_type` ON `classroom_items` (`type`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_classroom_items_updatedAtMillis` ON `classroom_items` (`updatedAtMillis`)")
    }
}

@Database(
    entities = [
        TaskEntity::class,
        NoteEntity::class,
        ConversationEntity::class,
        MessageEntity::class,
        ClassroomCourseEntity::class,
        ClassroomItemEntity::class,
    ],
    version = 2,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tasks(): TaskDao
    abstract fun notes(): NoteDao
    abstract fun chat(): ChatDao
    abstract fun classroom(): ClassroomDao
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "student.db")
            .addMigrations(MIGRATION_1_2)
            .build()

    @Provides fun tasks(db: AppDatabase): TaskDao = db.tasks()
    @Provides fun notes(db: AppDatabase): NoteDao = db.notes()
    @Provides fun chat(db: AppDatabase): ChatDao = db.chat()
    @Provides fun classroom(db: AppDatabase): ClassroomDao = db.classroom()
}
