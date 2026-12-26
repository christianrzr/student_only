package com.zeo.studentassistant.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.zeo.studentassistant.core.OfflineAssistant
import com.zeo.studentassistant.core.Priority
import com.zeo.studentassistant.core.Task
import com.zeo.studentassistant.core.TaskSource
import com.zeo.studentassistant.core.byUrgency
import com.zeo.studentassistant.core.summarize
import com.zeo.studentassistant.core.ClassroomItemType
import com.zeo.studentassistant.data.ClassroomRepository
import com.zeo.studentassistant.data.SecureSettingsStore
import com.zeo.studentassistant.data.TaskRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class TasksViewModel @Inject constructor(
    private val repository: TaskRepository,
    classroom: ClassroomRepository,
    settingsStore: SecureSettingsStore,
) : ViewModel() {
    private val started = SharingStarted.WhileSubscribed(5_000)

    val tasks = repository.tasks.stateIn(viewModelScope, started, emptyList())
    val settings = settingsStore.state
    val announcementCount = classroom.items
        .map { list -> list.count { it.type == ClassroomItemType.ANNOUNCEMENT } }
        .stateIn(viewModelScope, started, 0)
    val classworkCount = classroom.items
        .map { list -> list.count { it.type == ClassroomItemType.ASSIGNMENT } }
        .stateIn(viewModelScope, started, 0)

    /** Re-checked every minute so the dashboard rolls over at midnight. */
    val today = flow {
        while (true) {
            emit(LocalDate.now())
            delay(60_000)
        }
    }.stateIn(viewModelScope, started, LocalDate.now())

    fun setDone(task: Task, done: Boolean) = viewModelScope.launch { repository.setDone(task.id, done) }
    fun save(task: Task) = viewModelScope.launch { repository.save(task) }
    fun delete(task: Task) = viewModelScope.launch { repository.delete(task.id) }
}

@Composable
fun TaskRow(task: Task, onDone: (Boolean) -> Unit, onClick: (() -> Unit)? = null) {
    ListItem(
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
        leadingContent = { Checkbox(checked = task.done, onCheckedChange = onDone) },
        headlineContent = {
            Text(task.title, textDecoration = if (task.done) TextDecoration.LineThrough else null)
        },
        supportingContent = {
            val details = listOfNotNull(
                task.subject.ifBlank { null },
                task.dueDate?.let { OfflineAssistant.describe(task).substringAfterLast(" · ") },
                "High priority".takeIf { task.priority == Priority.HIGH },
                "Classroom".takeIf { task.source == TaskSource.CLASSROOM },
            )
            if (details.isNotEmpty()) Text(details.joinToString(" · "))
        },
    )
}

private fun LazyListScope.section(
    title: String,
    tasks: List<Task>,
    onDone: (Task, Boolean) -> Unit,
    onClick: ((Task) -> Unit)? = null,
) {
    if (tasks.isEmpty()) return
    item(key = "header-$title") {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
    items(tasks, key = { it.id }) { task ->
        TaskRow(task, { onDone(task, it) }, onClick?.let { { it(task) } })
    }
}

@Composable
fun HomeScreen(
    onAskAssistant: () -> Unit,
    onOpenInbox: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    model: TasksViewModel = hiltViewModel(),
) {
    val tasks by model.tasks.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    val settings by model.settings.collectAsStateWithLifecycle()
    val announcementCount by model.announcementCount.collectAsStateWithLifecycle()
    val classworkCount by model.classworkCount.collectAsStateWithLifecycle()
    val summary = summarize(tasks, today)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Today") },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "${summary.today.size} due today · ${summary.overdue.size} overdue · ${summary.upcoming.size} in the next 7 days",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Button(onClick = onAskAssistant, modifier = Modifier.fillMaxWidth()) { Text("Ask the assistant") }
                    OutlinedCard(
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenInbox),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text("Google Classroom", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (settings.classroomConnected) {
                                    "$announcementCount announcements · $classworkCount assignments synced"
                                } else {
                                    "Connect via Google OAuth to sync announcements, classwork, and materials."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            val done = { task: Task, value: Boolean -> model.setDone(task, value); Unit }
            section("Overdue", summary.overdue, done)
            section("Due today", summary.today, done)
            section("Coming up", summary.upcoming, done)
        }
    }
}

@Composable
fun TasksScreen(model: TasksViewModel = hiltViewModel()) {
    val tasks by model.tasks.collectAsStateWithLifecycle()
    // The id survives rotation; 0 means a new task and null means the editor is closed.
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Tasks") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = { editingId = 0 }) { Icon(Icons.Default.Add, "New task") }
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 88.dp)) {
            val done = { task: Task, value: Boolean -> model.setDone(task, value); Unit }
            section("Open", tasks.filter { !it.done }.byUrgency(), done) { editingId = it.id }
            section("Completed", tasks.filter { it.done }, done) { editingId = it.id }
            if (tasks.isEmpty()) item { Text("No tasks yet.", Modifier.padding(16.dp)) }
        }
    }

    val id = editingId ?: return
    val task = if (id == 0L) Task(title = "") else tasks.find { it.id == id } ?: return
    TaskEditor(
        task = task,
        onDismiss = { editingId = null },
        onSave = { model.save(it); editingId = null },
        onDelete = if (id == 0L) null else ({ model.delete(task); editingId = null }),
    )
}

@Composable
private fun TaskEditor(task: Task, onDismiss: () -> Unit, onSave: (Task) -> Unit, onDelete: (() -> Unit)?) {
    var title by rememberSaveable(task.id) { mutableStateOf(task.title) }
    var subject by rememberSaveable(task.id) { mutableStateOf(task.subject) }
    var day by rememberSaveable(task.id) { mutableStateOf(task.dueDate?.toEpochDay()) }
    var high by rememberSaveable(task.id) { mutableStateOf(task.priority == Priority.HIGH) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var confirmingDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (onDelete == null) "New task" else "Edit task") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Title") })
                OutlinedTextField(subject, { subject = it }, label = { Text("Subject") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { picking = true }) {
                        Text(day?.let { LocalDate.ofEpochDay(it).toString() } ?: "Set due date")
                    }
                    if (day != null) TextButton(onClick = { day = null }) { Text("Clear") }
                }
                FilterChip(selected = high, onClick = { high = !high }, label = { Text("High priority") })
                if (onDelete != null) {
                    TextButton(onClick = { if (confirmingDelete) onDelete() else confirmingDelete = true }) {
                        Text(
                            if (confirmingDelete) "Tap again to delete" else "Delete",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank(),
                onClick = {
                    onSave(
                        task.copy(
                            title = title,
                            subject = subject,
                            dueDate = day?.let(LocalDate::ofEpochDay),
                            dueTime = task.dueTime.takeIf { day != null },
                            priority = when {
                                high -> Priority.HIGH
                                task.priority == Priority.HIGH -> Priority.NORMAL
                                else -> task.priority
                            },
                        ),
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )

    if (picking) {
        val millisPerDay = 86_400_000L
        val state = rememberDatePickerState(initialSelectedDateMillis = day?.times(millisPerDay))
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { day = Math.floorDiv(it, millisPerDay) }
                    picking = false
                }) { Text("OK") }
            },
        ) { DatePicker(state) }
    }
}
