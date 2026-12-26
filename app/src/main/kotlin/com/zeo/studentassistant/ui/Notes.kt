package com.zeo.studentassistant.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.zeo.studentassistant.data.NoteDao
import com.zeo.studentassistant.data.NoteEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class NotesViewModel @Inject constructor(
    private val dao: NoteDao,
    private val saved: SavedStateHandle,
) : ViewModel() {
    val query = saved.getStateFlow("query", "")
    val notes = query.flatMapLatest { dao.search(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun search(value: String) {
        saved["query"] = value
    }

    fun save(note: NoteEntity) = viewModelScope.launch { dao.upsert(note) }
    fun delete(id: Long) = viewModelScope.launch { dao.delete(id) }
}

@Composable
fun NotesScreen(model: NotesViewModel = hiltViewModel()) {
    val notes by model.notes.collectAsStateWithLifecycle()
    val query by model.query.collectAsStateWithLifecycle()
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Notes") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = { editingId = 0 }) { Icon(Icons.Default.Add, "New note") }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = query,
                onValueChange = model::search,
                label = { Text("Search notes") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                items(notes, key = { it.id }) { note ->
                    ListItem(
                        modifier = Modifier.clickable { editingId = note.id },
                        headlineContent = { Text(note.title) },
                        supportingContent = {
                            Text(
                                listOf(note.subject, note.body).filter { it.isNotBlank() }.joinToString(" · "),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingContent = { if (note.pinned) Icon(Icons.Default.Star, "Pinned") },
                    )
                }
            }
        }
    }

    val id = editingId ?: return
    val note = if (id == 0L) NoteEntity(0, "", "", "", false, 0) else notes.find { it.id == id } ?: return
    var title by rememberSaveable(id) { mutableStateOf(note.title) }
    var subject by rememberSaveable(id) { mutableStateOf(note.subject) }
    var body by rememberSaveable(id) { mutableStateOf(note.body) }
    var pinned by rememberSaveable(id) { mutableStateOf(note.pinned) }
    var confirmingDelete by remember(id) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { editingId = null },
        title = { Text(if (id == 0L) "New note" else "Edit note") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Title") })
                OutlinedTextField(subject, { subject = it }, label = { Text("Subject") }, singleLine = true)
                OutlinedTextField(body, { body = it }, label = { Text("Note") }, minLines = 4)
                FilterChip(selected = pinned, onClick = { pinned = !pinned }, label = { Text("Pinned") })
                if (id != 0L) {
                    TextButton(onClick = {
                        if (confirmingDelete) {
                            model.delete(id)
                            editingId = null
                        } else {
                            confirmingDelete = true
                        }
                    }) {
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
                    model.save(NoteEntity(id, title.trim(), body, subject.trim(), pinned, System.currentTimeMillis()))
                    editingId = null
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = { editingId = null }) { Text("Cancel") } },
    )
}
