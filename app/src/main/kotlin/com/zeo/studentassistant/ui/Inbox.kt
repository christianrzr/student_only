package com.zeo.studentassistant.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.zeo.studentassistant.core.ClassroomItem
import com.zeo.studentassistant.core.ClassroomItemType
import com.zeo.studentassistant.core.matchesQuery
import com.zeo.studentassistant.core.taskSourceId
import com.zeo.studentassistant.data.ClassroomAuth
import com.zeo.studentassistant.data.ClassroomAuthOutcome
import com.zeo.studentassistant.data.ClassroomRepository
import com.zeo.studentassistant.data.SecureSettingsStore
import com.zeo.studentassistant.data.TaskRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.DecimalFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@HiltViewModel
class ClassroomViewModel @Inject constructor(
    private val classroom: ClassroomRepository,
    private val tasks: TaskRepository,
    private val settingsStore: SecureSettingsStore,
) : ViewModel() {
    private val started = SharingStarted.WhileSubscribed(5_000)

    val settings = settingsStore.state
    val courses = classroom.courses.stateIn(viewModelScope, started, emptyList())
    val items = classroom.items.stateIn(viewModelScope, started, emptyList())
    val importedSourceIds = tasks.tasks
        .map { list -> list.mapNotNull { it.sourceId }.toSet() }
        .stateIn(viewModelScope, started, emptySet())

    private val _syncing = MutableStateFlow(false)
    val syncing = _syncing.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage = _statusMessage.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    fun clearBanner() {
        _error.value = null
        _statusMessage.value = null
    }

    fun startOAuth(activity: Activity, onNeedsConsent: (IntentSenderRequest) -> Unit) {
        if (_syncing.value) return
        _syncing.value = true
        _error.value = null
        _statusMessage.value = null
        viewModelScope.launch {
            try {
                when (val outcome = ClassroomAuth.authorize(activity)) {
                    is ClassroomAuthOutcome.NeedsConsent -> {
                        _syncing.value = false
                        onNeedsConsent(IntentSenderRequest.Builder(outcome.pendingIntent).build())
                    }
                    is ClassroomAuthOutcome.Authorized -> {
                        settingsStore.saveClassroomSession(outcome.accessToken, outcome.grantedScopes)
                        syncWithToken(outcome.accessToken)
                    }
                    is ClassroomAuthOutcome.Failed -> {
                        _error.value = outcome.message
                        _syncing.value = false
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.message ?: "Couldn't start Google authorization."
                _syncing.value = false
            }
        }
    }

    fun handleConsentResult(context: Context, resultCode: Int, data: Intent?) {
        if (resultCode != Activity.RESULT_OK) {
            _syncing.value = false
            _error.value = "Google sign-in was cancelled."
            return
        }
        when (val outcome = ClassroomAuth.parseResult(context, data)) {
            is ClassroomAuthOutcome.Authorized -> {
                _syncing.value = true
                _error.value = null
                settingsStore.saveClassroomSession(outcome.accessToken, outcome.grantedScopes)
                viewModelScope.launch { syncWithToken(outcome.accessToken) }
            }
            is ClassroomAuthOutcome.NeedsConsent -> {
                _syncing.value = false
                _error.value = "Additional Google consent is still required. Please try connecting again."
            }
            is ClassroomAuthOutcome.Failed -> {
                _syncing.value = false
                _error.value = outcome.message
            }
        }
    }

    private suspend fun syncWithToken(accessToken: String) {
        try {
            classroom.refreshProfile(accessToken)
            val result = classroom.sync(accessToken)
            val summary = buildString {
                append("Synced ${result.courseCount} ${if (result.courseCount == 1) "class" else "classes"}")
                append(" · ${result.itemCount} ${if (result.itemCount == 1) "item" else "items"}")
                if (result.importedTasks > 0) append(" · ${result.importedTasks} added to Tasks")
                if (result.warnings.isNotEmpty()) {
                    append("\n")
                    append(result.warnings.joinToString("\n"))
                }
            }
            _statusMessage.value = summary
            _error.value = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _error.value = e.message ?: "Couldn't sync Google Classroom."
        } finally {
            _syncing.value = false
        }
    }

    fun importAsTask(item: ClassroomItem) = viewModelScope.launch {
        val added = classroom.importAssignmentAsTask(item)
        _statusMessage.value = if (added) "Added \"${item.title}\" to Tasks." else "Updated task in Tasks."
    }
}

private enum class InboxFilter(val label: String) {
    ALL("All"),
    ANNOUNCEMENTS("Announcements"),
    ASSIGNMENTS("Classwork"),
    MATERIALS("Materials"),
}

@Composable
fun InboxScreen(
    onOpenSettings: () -> Unit,
    model: ClassroomViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val settings by model.settings.collectAsStateWithLifecycle()
    val courses by model.courses.collectAsStateWithLifecycle()
    val items by model.items.collectAsStateWithLifecycle()
    val importedSourceIds by model.importedSourceIds.collectAsStateWithLifecycle()
    val syncing by model.syncing.collectAsStateWithLifecycle()
    val statusMessage by model.statusMessage.collectAsStateWithLifecycle()
    val error by model.error.collectAsStateWithLifecycle()

    var filterName by rememberSaveable { mutableStateOf(InboxFilter.ALL.name) }
    val selectedFilter = InboxFilter.valueOf(filterName)
    var selectedCourseId by rememberSaveable { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var expandedItemId by rememberSaveable { mutableStateOf<String?>(null) }

    val consentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        model.handleConsentResult(context, result.resultCode, result.data)
    }

    fun connectAndSync() {
        val activity = context.findActivity()
        if (activity != null) {
            model.startOAuth(activity) { request -> consentLauncher.launch(request) }
        }
    }

    val filtered = remember(items, selectedFilter, selectedCourseId, searchQuery) {
        items.filter { item ->
            val typeOk = when (selectedFilter) {
                InboxFilter.ALL -> true
                InboxFilter.ANNOUNCEMENTS -> item.type == ClassroomItemType.ANNOUNCEMENT
                InboxFilter.ASSIGNMENTS -> item.type == ClassroomItemType.ASSIGNMENT
                InboxFilter.MATERIALS -> item.type == ClassroomItemType.MATERIAL
            }
            val courseOk = selectedCourseId == null || item.courseId == selectedCourseId
            typeOk && courseOk && item.matchesQuery(searchQuery)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Classroom") },
                actions = {
                    if (settings.classroomConnected) {
                        IconButton(onClick = ::connectAndSync, enabled = !syncing) {
                            if (syncing) {
                                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = "Sync Classroom")
                            }
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (error != null) {
                StatusBanner(
                    message = error!!,
                    isError = true,
                    actionLabel = if (settings.classroomConnected) "Reconnect" else null,
                    onAction = ::connectAndSync,
                    onDismiss = model::clearBanner,
                )
            } else if (statusMessage != null) {
                StatusBanner(
                    message = statusMessage!!,
                    isError = false,
                    actionLabel = null,
                    onAction = null,
                    onDismiss = model::clearBanner,
                )
            }

            if (!settings.classroomConnected && items.isEmpty()) {
                DisconnectedClassroomState(
                    syncing = syncing,
                    onConnect = ::connectAndSync,
                    onOpenSettings = onOpenSettings,
                )
            } else {
                if (settings.classroomConnected) {
                    val accountLabel = settings.classroomAccountEmail.ifBlank {
                        settings.classroomAccountName.ifBlank { "Google account connected" }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Default.AccountCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            buildString {
                                append(accountLabel)
                                if (settings.classroomLastSyncAt > 0L) {
                                    append(" · Synced ")
                                    append(formatSyncTime(settings.classroomLastSyncAt))
                                }
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search announcements, classwork, materials") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    InboxFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { filterName = filter.name },
                            label = { Text(filter.label) },
                        )
                    }
                }

                if (courses.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = selectedCourseId == null,
                            onClick = { selectedCourseId = null },
                            label = { Text("All classes") },
                        )
                        courses.forEach { course ->
                            FilterChip(
                                selected = selectedCourseId == course.id,
                                onClick = {
                                    selectedCourseId = if (selectedCourseId == course.id) null else course.id
                                },
                                label = { Text(course.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (filtered.isEmpty()) {
                        item {
                            Text(
                                if (items.isEmpty()) {
                                    "No Classroom items synced yet. Tap the refresh icon to sync."
                                } else {
                                    "No items match your current filter."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 24.dp),
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { item ->
                            ClassroomItemCard(
                                item = item,
                                expanded = expandedItemId == item.id,
                                inTasks = item.taskSourceId() in importedSourceIds,
                                onToggleExpand = {
                                    expandedItemId = if (expandedItemId == item.id) null else item.id
                                },
                                onImportTask = { model.importAsTask(item) },
                                onOpenLink = { url -> openExternalUrl(context, url) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DisconnectedClassroomState(
    syncing: Boolean,
    onConnect: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    Icons.Default.AccountCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp),
                )
                Text("Connect Google Classroom", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Sign in with Google OAuth (read-only) to sync your classes, announcements, assignments, " +
                        "classwork materials, submission statuses, and grades directly to this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onConnect,
                    enabled = !syncing,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (syncing) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (syncing) "Connecting…" else "Connect Google Classroom")
                }
                OutlinedButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("OAuth Setup & API Keys")
                }
            }
        }
    }
}

@Composable
private fun ClassroomItemCard(
    item: ClassroomItem,
    expanded: Boolean,
    inTasks: Boolean,
    onToggleExpand: () -> Unit,
    onImportTask: () -> Unit,
    onOpenLink: (String) -> Unit,
) {
    val typeLabel = when (item.type) {
        ClassroomItemType.ANNOUNCEMENT -> "Announcement"
        ClassroomItemType.ASSIGNMENT -> "Assignment"
        ClassroomItemType.MATERIAL -> "Material"
    }
    val typeContainer = when (item.type) {
        ClassroomItemType.ANNOUNCEMENT -> MaterialTheme.colorScheme.secondaryContainer
        ClassroomItemType.ASSIGNMENT -> MaterialTheme.colorScheme.primaryContainer
        ClassroomItemType.MATERIAL -> MaterialTheme.colorScheme.surfaceVariant
    }
    val typeContent = when (item.type) {
        ClassroomItemType.ANNOUNCEMENT -> MaterialTheme.colorScheme.onSecondaryContainer
        ClassroomItemType.ASSIGNMENT -> MaterialTheme.colorScheme.onPrimaryContainer
        ClassroomItemType.MATERIAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleExpand),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(color = typeContainer, shape = MaterialTheme.shapes.small) {
                    Text(
                        typeLabel,
                        color = typeContent,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                Text(
                    item.courseName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }

            Text(
                item.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (item.body.isNotBlank() && item.body != item.title) {
                Text(
                    item.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val metaParts = buildList {
                if (item.topicName.isNotBlank()) add(item.topicName)
                item.dueDate?.let { date ->
                    val dateStr = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US).format(date)
                    val timeStr = item.dueTime?.let {
                        " " + DateTimeFormatter.ofPattern("h:mm a", Locale.US).format(it)
                    }.orEmpty()
                    add("Due $dateStr$timeStr")
                }
                formatPoints(item.assignedGrade, item.maxPoints)?.let(::add)
                formatSubmissionState(item.submissionState)?.let(::add)
            }
            if (metaParts.isNotEmpty()) {
                Text(
                    metaParts.joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            if (item.materialsSummary.isNotBlank()) {
                Text(
                    "Attachments: ${item.materialsSummary}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (expanded || item.type == ClassroomItemType.ASSIGNMENT || !item.alternateLink.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (item.type == ClassroomItemType.ASSIGNMENT) {
                        if (inTasks) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    "In Tasks",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else {
                            TextButton(onClick = onImportTask) { Text("Add to Tasks") }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    item.alternateLink?.let { link ->
                        TextButton(onClick = { onOpenLink(link) }) { Text("Open") }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusBanner(
    message: String,
    isError: Boolean,
    actionLabel: String?,
    onAction: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val container = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val content = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer

    Surface(
        color = container,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    if (isError) Icons.Default.Warning else Icons.Default.Info,
                    contentDescription = null,
                    tint = content,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    message,
                    color = content,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = content, modifier = Modifier.size(16.dp))
                }
            }
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = onAction) { Text(actionLabel, color = content) }
            }
        }
    }
}

private fun formatPoints(assignedGrade: Double?, maxPoints: Double?): String? {
    val df = DecimalFormat("#.##")
    return when {
        assignedGrade != null && maxPoints != null -> "${df.format(assignedGrade)} / ${df.format(maxPoints)} pts"
        assignedGrade != null -> "Grade ${df.format(assignedGrade)}"
        maxPoints != null && maxPoints > 0 -> "${df.format(maxPoints)} pts"
        else -> null
    }
}

private fun formatSubmissionState(state: String?): String? = when (state) {
    "TURNED_IN" -> "Turned in"
    "RETURNED" -> "Returned"
    "RECLAIMED_BY_STUDENT" -> "Reclaimed"
    "CREATED", "NEW" -> "Assigned"
    else -> null
}

fun formatSyncTime(epochMillis: Long): String {
    if (epochMillis <= 0L) return "Never"
    val formatter = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.US)
        .withZone(ZoneId.systemDefault())
    return formatter.format(Instant.ofEpochMilli(epochMillis))
}

private fun openExternalUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Exception) {
        // Ignore if no handler app exists.
    }
}
