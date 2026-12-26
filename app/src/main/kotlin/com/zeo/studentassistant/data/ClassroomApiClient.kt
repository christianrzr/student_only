package com.zeo.studentassistant.data

import com.zeo.studentassistant.core.ClassroomCourse
import com.zeo.studentassistant.core.ClassroomItem
import com.zeo.studentassistant.core.ClassroomItemType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

class ClassroomApiException(val code: Int, override val message: String) : Exception(message)

data class GoogleAccountProfile(
    val email: String = "",
    val name: String = "",
)

data class ClassroomSyncPayload(
    val courses: List<ClassroomCourse>,
    val items: List<ClassroomItem>,
    val warnings: List<String>,
)

@Singleton
class ClassroomApiClient @Inject constructor() {
    suspend fun fetchUserProfile(accessToken: String): GoogleAccountProfile = withContext(Dispatchers.IO) {
        val json = getJson(USER_INFO_URL, accessToken)
        GoogleAccountProfile(
            email = json.optString("email"),
            name = json.optString("name"),
        )
    }

    suspend fun fetchAll(accessToken: String): ClassroomSyncPayload = withContext(Dispatchers.IO) {
        val courses = fetchCourses(accessToken)
        val items = mutableListOf<ClassroomItem>()
        val warnings = mutableListOf<String>()

        for (course in courses) {
            val topics = fetchTopicsSafe(course.id, accessToken)
            val submissions = fetchSubmissionsSafe(course, accessToken, warnings)

            fetchAnnouncementsSafe(course, accessToken, warnings).let(items::addAll)
            fetchCourseWorkSafe(course, topics, submissions, accessToken, warnings).let(items::addAll)
            fetchMaterialsSafe(course, topics, accessToken, warnings).let(items::addAll)
        }

        ClassroomSyncPayload(
            courses = courses,
            items = items.sortedByDescending { it.updatedAtMillis },
            warnings = warnings.distinct(),
        )
    }

    private fun fetchCourses(accessToken: String): List<ClassroomCourse> {
        val result = mutableListOf<ClassroomCourse>()
        var pageToken: String? = null
        do {
            val url = buildUrl(
                "$BASE_URL/courses",
                mapOf(
                    "courseStates" to "ACTIVE",
                    "pageSize" to "100",
                    "pageToken" to pageToken,
                ),
            )
            val json = getJson(url, accessToken)
            val array = json.optJSONArray("courses") ?: JSONArray()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                if (id.isBlank()) continue
                result += ClassroomCourse(
                    id = id,
                    name = obj.optString("name").ifBlank { "Untitled class" },
                    section = obj.optString("section"),
                    alternateLink = obj.optNullableString("alternateLink"),
                    courseState = obj.optString("courseState", "ACTIVE"),
                )
            }
            pageToken = json.optNullableString("nextPageToken")
        } while (!pageToken.isNullOrBlank())
        return result
    }

    private fun fetchTopicsSafe(courseId: String, accessToken: String): Map<String, String> = try {
        val map = mutableMapOf<String, String>()
        var pageToken: String? = null
        do {
            val url = buildUrl(
                "$BASE_URL/courses/${enc(courseId)}/topics",
                mapOf("pageSize" to "100", "pageToken" to pageToken),
            )
            val json = getJson(url, accessToken)
            val array = json.optJSONArray("topic") ?: JSONArray()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val topicId = obj.optString("topicId")
                val name = obj.optString("name")
                if (topicId.isNotBlank() && name.isNotBlank()) map[topicId] = name
            }
            pageToken = json.optNullableString("nextPageToken")
        } while (!pageToken.isNullOrBlank())
        map
    } catch (e: ClassroomApiException) {
        if (e.code == 401) throw e
        emptyMap()
    } catch (_: Exception) {
        emptyMap()
    }

    private data class SubmissionInfo(val state: String?, val assignedGrade: Double?)

    private fun fetchSubmissionsSafe(
        course: ClassroomCourse,
        accessToken: String,
        warnings: MutableList<String>,
    ): Map<String, SubmissionInfo> = try {
        val map = mutableMapOf<String, SubmissionInfo>()
        var pageToken: String? = null
        do {
            val url = buildUrl(
                "$BASE_URL/courses/${enc(course.id)}/courseWork/-/studentSubmissions",
                mapOf(
                    "userId" to "me",
                    "pageSize" to "100",
                    "pageToken" to pageToken,
                ),
            )
            val json = getJson(url, accessToken)
            val array = json.optJSONArray("studentSubmissions") ?: JSONArray()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val workId = obj.optString("courseWorkId")
                if (workId.isBlank()) continue
                val state = obj.optNullableString("state")
                val grade = if (obj.has("assignedGrade") && !obj.isNull("assignedGrade")) {
                    obj.optDouble("assignedGrade")
                } else {
                    null
                }
                map[workId] = SubmissionInfo(state = state, assignedGrade = grade)
            }
            pageToken = json.optNullableString("nextPageToken")
        } while (!pageToken.isNullOrBlank())
        map
    } catch (e: ClassroomApiException) {
        if (e.code == 401) throw e
        if (e.code == 403) warnings += "Submission statuses were blocked for ${course.name}."
        emptyMap()
    }

    private fun fetchAnnouncementsSafe(
        course: ClassroomCourse,
        accessToken: String,
        warnings: MutableList<String>,
    ): List<ClassroomItem> = try {
        val list = mutableListOf<ClassroomItem>()
        var pageToken: String? = null
        do {
            val url = buildUrl(
                "$BASE_URL/courses/${enc(course.id)}/announcements",
                mapOf("pageSize" to "50", "pageToken" to pageToken),
            )
            val json = getJson(url, accessToken)
            val array = json.optJSONArray("announcements") ?: JSONArray()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val rawId = obj.optString("id")
                if (rawId.isBlank()) continue
                val text = obj.optString("text").trim()
                val title = text.lineSequence().firstOrNull()?.trim()?.take(90).orEmpty()
                    .ifBlank { "Announcement" }
                list += ClassroomItem(
                    id = "${ClassroomItemType.ANNOUNCEMENT.name}:${course.id}:$rawId",
                    courseId = course.id,
                    courseName = course.name,
                    type = ClassroomItemType.ANNOUNCEMENT,
                    title = title,
                    body = text,
                    alternateLink = obj.optNullableString("alternateLink"),
                    updatedAtMillis = parseTimestamp(obj.optNullableString("updateTime") ?: obj.optNullableString("creationTime")),
                    materialsSummary = summarizeMaterials(obj.optJSONArray("materials")),
                )
            }
            pageToken = json.optNullableString("nextPageToken")
        } while (!pageToken.isNullOrBlank())
        list
    } catch (e: ClassroomApiException) {
        if (e.code == 401) throw e
        if (e.code == 403) warnings += "Announcements were blocked for ${course.name}."
        emptyList()
    }

    private fun fetchCourseWorkSafe(
        course: ClassroomCourse,
        topics: Map<String, String>,
        submissions: Map<String, SubmissionInfo>,
        accessToken: String,
        warnings: MutableList<String>,
    ): List<ClassroomItem> = try {
        val list = mutableListOf<ClassroomItem>()
        var pageToken: String? = null
        do {
            val url = buildUrl(
                "$BASE_URL/courses/${enc(course.id)}/courseWork",
                mapOf("pageSize" to "50", "pageToken" to pageToken),
            )
            val json = getJson(url, accessToken)
            val array = json.optJSONArray("courseWork") ?: JSONArray()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val rawId = obj.optString("id")
                if (rawId.isBlank()) continue
                val (dueDate, dueTime) = parseDue(obj.optJSONObject("dueDate"), obj.optJSONObject("dueTime"))
                val maxPoints = if (obj.has("maxPoints") && !obj.isNull("maxPoints")) {
                    obj.optDouble("maxPoints")
                } else {
                    null
                }
                val submission = submissions[rawId]
                val topicName = obj.optNullableString("topicId")?.let { topics[it] }.orEmpty()
                list += ClassroomItem(
                    id = "${ClassroomItemType.ASSIGNMENT.name}:${course.id}:$rawId",
                    courseId = course.id,
                    courseName = course.name,
                    type = ClassroomItemType.ASSIGNMENT,
                    title = obj.optString("title").ifBlank { "Untitled classwork" },
                    body = obj.optString("description").trim(),
                    topicName = topicName,
                    dueDate = dueDate,
                    dueTime = dueTime,
                    maxPoints = maxPoints,
                    submissionState = submission?.state,
                    assignedGrade = submission?.assignedGrade,
                    alternateLink = obj.optNullableString("alternateLink"),
                    updatedAtMillis = parseTimestamp(obj.optNullableString("updateTime") ?: obj.optNullableString("creationTime")),
                    materialsSummary = summarizeMaterials(obj.optJSONArray("materials")),
                )
            }
            pageToken = json.optNullableString("nextPageToken")
        } while (!pageToken.isNullOrBlank())
        list
    } catch (e: ClassroomApiException) {
        if (e.code == 401) throw e
        if (e.code == 403) warnings += "Classwork was blocked for ${course.name}."
        emptyList()
    }

    private fun fetchMaterialsSafe(
        course: ClassroomCourse,
        topics: Map<String, String>,
        accessToken: String,
        warnings: MutableList<String>,
    ): List<ClassroomItem> = try {
        val list = mutableListOf<ClassroomItem>()
        var pageToken: String? = null
        do {
            val url = buildUrl(
                "$BASE_URL/courses/${enc(course.id)}/courseWorkMaterials",
                mapOf("pageSize" to "50", "pageToken" to pageToken),
            )
            val json = getJson(url, accessToken)
            val array = json.optJSONArray("courseWorkMaterial") ?: JSONArray()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val rawId = obj.optString("id")
                if (rawId.isBlank()) continue
                val topicName = obj.optNullableString("topicId")?.let { topics[it] }.orEmpty()
                list += ClassroomItem(
                    id = "${ClassroomItemType.MATERIAL.name}:${course.id}:$rawId",
                    courseId = course.id,
                    courseName = course.name,
                    type = ClassroomItemType.MATERIAL,
                    title = obj.optString("title").ifBlank { "Class material" },
                    body = obj.optString("description").trim(),
                    topicName = topicName,
                    alternateLink = obj.optNullableString("alternateLink"),
                    updatedAtMillis = parseTimestamp(obj.optNullableString("updateTime") ?: obj.optNullableString("creationTime")),
                    materialsSummary = summarizeMaterials(obj.optJSONArray("materials")),
                )
            }
            pageToken = json.optNullableString("nextPageToken")
        } while (!pageToken.isNullOrBlank())
        list
    } catch (e: ClassroomApiException) {
        if (e.code == 401) throw e
        if (e.code == 403) warnings += "Class materials were blocked for ${course.name}."
        emptyList()
    }

    private fun getJson(urlString: String, accessToken: String): JSONObject {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 25_000
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Accept", "application/json")
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val apiMessage = extractApiError(body)
                val message = when (code) {
                    401 -> "Your Google session expired. Reconnect to continue syncing."
                    403 -> apiMessage.ifBlank {
                        "Access denied by Google Classroom. Check that the Classroom API is enabled and allowed by your school account."
                    }
                    else -> apiMessage.ifBlank { "Google Classroom returned HTTP $code." }
                }
                throw ClassroomApiException(code, message)
            }
            if (body.isBlank()) JSONObject() else JSONObject(body)
        } finally {
            connection?.disconnect()
        }
    }

    private fun extractApiError(body: String): String = try {
        val root = JSONObject(body)
        root.optJSONObject("error")?.optString("message").orEmpty()
    } catch (_: Exception) {
        ""
    }

    private fun buildUrl(base: String, params: Map<String, String?>): String {
        val query = params.entries
            .filter { !it.value.isNullOrBlank() }
            .joinToString("&") { "${enc(it.key)}=${enc(it.value!!)}" }
        return if (query.isEmpty()) base else "$base?$query"
    }

    private fun enc(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

    private fun JSONObject.optNullableString(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

    private fun parseDue(dateObj: JSONObject?, timeObj: JSONObject?): Pair<LocalDate?, LocalTime?> {
        if (dateObj == null) return null to null
        val year = dateObj.optInt("year", 0)
        val month = dateObj.optInt("month", 0)
        val day = dateObj.optInt("day", 0)
        if (year <= 0 || month <= 0 || day <= 0) return null to null

        return try {
            if (timeObj == null) {
                LocalDate.of(year, month, day) to null
            } else {
                val hour = timeObj.optInt("hours", 0)
                val minute = timeObj.optInt("minutes", 0)
                val local = ZonedDateTime.of(year, month, day, hour, minute, 0, 0, ZoneOffset.UTC)
                    .withZoneSameInstant(ZoneId.systemDefault())
                local.toLocalDate() to local.toLocalTime()
            }
        } catch (_: Exception) {
            null to null
        }
    }

    private fun parseTimestamp(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        return try {
            Instant.parse(raw).toEpochMilli()
        } catch (_: Exception) {
            0L
        }
    }

    private fun summarizeMaterials(materials: JSONArray?): String {
        if (materials == null || materials.length() == 0) return ""
        var driveFiles = 0
        var links = 0
        var videos = 0
        var forms = 0
        for (i in 0 until materials.length()) {
            val obj = materials.optJSONObject(i) ?: continue
            when {
                obj.has("driveFile") -> driveFiles++
                obj.has("youtubeVideo") -> videos++
                obj.has("form") -> forms++
                obj.has("link") -> links++
            }
        }
        return listOfNotNull(
            driveFiles.takeIf { it > 0 }?.let { "$it Drive ${if (it == 1) "file" else "files"}" },
            videos.takeIf { it > 0 }?.let { "$it ${if (it == 1) "video" else "videos"}" },
            forms.takeIf { it > 0 }?.let { "$it ${if (it == 1) "form" else "forms"}" },
            links.takeIf { it > 0 }?.let { "$it ${if (it == 1) "link" else "links"}" },
        ).joinToString(" · ")
    }

    companion object {
        private const val BASE_URL = "https://classroom.googleapis.com/v1"
        private const val USER_INFO_URL = "https://www.googleapis.com/oauth2/v3/userinfo"
    }
}
