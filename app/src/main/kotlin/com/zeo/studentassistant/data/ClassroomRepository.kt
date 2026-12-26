package com.zeo.studentassistant.data

import android.content.Context
import androidx.room.withTransaction
import com.zeo.studentassistant.core.ClassroomCourse
import com.zeo.studentassistant.core.ClassroomItem
import com.zeo.studentassistant.core.ClassroomItemType
import com.zeo.studentassistant.core.taskSourceId
import com.zeo.studentassistant.core.toTask
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

data class ClassroomSyncResult(
    val courseCount: Int,
    val itemCount: Int,
    val importedTasks: Int,
    val warnings: List<String>,
)

private fun ClassroomCourseEntity.toModel() = ClassroomCourse(
    id = id,
    name = name,
    section = section,
    alternateLink = alternateLink,
    courseState = courseState,
)

private fun ClassroomCourse.toEntity() = ClassroomCourseEntity(
    id = id,
    name = name,
    section = section,
    alternateLink = alternateLink,
    courseState = courseState,
)

private fun ClassroomItemEntity.toModel() = ClassroomItem(
    id = id,
    courseId = courseId,
    courseName = courseName,
    type = ClassroomItemType.valueOf(type),
    title = title,
    body = body,
    topicName = topicName,
    dueDate = dueEpochDay?.let(LocalDate::ofEpochDay),
    dueTime = dueMinute?.let { LocalTime.ofSecondOfDay(it * 60L) },
    maxPoints = maxPoints,
    submissionState = submissionState,
    assignedGrade = assignedGrade,
    alternateLink = alternateLink,
    updatedAtMillis = updatedAtMillis,
    materialsSummary = materialsSummary,
)

private fun ClassroomItem.toEntity() = ClassroomItemEntity(
    id = id,
    courseId = courseId,
    courseName = courseName,
    type = type.name,
    title = title,
    body = body,
    topicName = topicName,
    dueEpochDay = dueDate?.toEpochDay(),
    dueMinute = dueTime?.let { it.hour * 60 + it.minute },
    maxPoints = maxPoints,
    submissionState = submissionState,
    assignedGrade = assignedGrade,
    alternateLink = alternateLink,
    updatedAtMillis = updatedAtMillis,
    materialsSummary = materialsSummary,
)

@Singleton
class ClassroomRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val dao: ClassroomDao,
    private val tasks: TaskRepository,
    private val api: ClassroomApiClient,
    private val settings: SecureSettingsStore,
) {
    val courses: Flow<List<ClassroomCourse>> = dao.observeCourses().map { list -> list.map { it.toModel() } }
    val items: Flow<List<ClassroomItem>> = dao.observeItems().map { list -> list.map { it.toModel() } }

    suspend fun allItems(): List<ClassroomItem> = dao.allItems().map { it.toModel() }

    suspend fun refreshProfile(accessToken: String) {
        try {
            val profile = api.fetchUserProfile(accessToken)
            settings.updateClassroomProfile(profile.email, profile.name)
        } catch (_: Exception) {
            // Non-fatal: Classroom sync can still run without profile metadata.
        }
    }

    suspend fun sync(accessToken: String): ClassroomSyncResult {
        val payload = try {
            api.fetchAll(accessToken)
        } catch (e: ClassroomApiException) {
            if (e.code == 401) {
                ClassroomAuth.clearToken(context, accessToken)
                settings.clearClassroomAccessToken()
            }
            throw e
        }

        val autoImport = settings.state.value.classroomAutoImportTasks
        var imported = 0

        db.withTransaction {
            dao.clearItems()
            dao.clearCourses()
            dao.upsertCourses(payload.courses.map { it.toEntity() })
            dao.upsertItems(payload.items.map { it.toEntity() })

            if (autoImport) {
                for (item in payload.items) {
                    if (item.type != ClassroomItemType.ASSIGNMENT) continue
                    val existing = tasks.findBySourceId(item.taskSourceId())
                    tasks.save(item.toTask(existingId = existing?.id ?: 0L, existingDone = existing?.done ?: false))
                    if (existing == null) imported++
                }
            }
        }

        settings.setClassroomLastSyncAt(System.currentTimeMillis())
        return ClassroomSyncResult(
            courseCount = payload.courses.size,
            itemCount = payload.items.size,
            importedTasks = imported,
            warnings = payload.warnings,
        )
    }

    suspend fun importAssignmentAsTask(item: ClassroomItem): Boolean {
        if (item.type != ClassroomItemType.ASSIGNMENT) return false
        val existing = tasks.findBySourceId(item.taskSourceId())
        tasks.save(item.toTask(existingId = existing?.id ?: 0L, existingDone = existing?.done ?: false))
        return existing == null
    }

    suspend fun disconnect(clearSyncedData: Boolean) {
        val email = settings.state.value.classroomAccountEmail
        val token = settings.getClassroomAccessToken()
        ClassroomAuth.revokeAccess(context, email, token)
        settings.clearClassroomSession()
        if (clearSyncedData) {
            db.withTransaction {
                dao.clearItems()
                dao.clearCourses()
                tasks.deleteClassroomTasks()
            }
        }
    }
}
