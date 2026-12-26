package com.zeo.studentassistant.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.zeo.studentassistant.data.ChatRepository
import com.zeo.studentassistant.data.MessageEntity
import com.zeo.studentassistant.data.TaskRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private fun onlineFlow(context: Context) = callbackFlow {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            trySend(capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
        }

        override fun onLost(network: Network) {
            trySend(false)
        }
    }
    trySend(false)
    manager.registerDefaultNetworkCallback(callback)
    awaitClose { manager.unregisterNetworkCallback(callback) }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ChatViewModel @Inject constructor(
    private val chat: ChatRepository,
    private val taskRepository: TaskRepository,
    private val saved: SavedStateHandle,
    @ApplicationContext context: Context,
) : ViewModel() {
    private val started = SharingStarted.WhileSubscribed(5_000)
    private val currentId = saved.getStateFlow<Long?>("conversation", null)

    val messages = currentId.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else chat.messages(id) }
        .stateIn(viewModelScope, started, emptyList())
    val conversations = chat.conversations.stateIn(viewModelScope, started, emptyList())
    val tasks = taskRepository.tasks.stateIn(viewModelScope, started, emptyList())
    val online = onlineFlow(context).stateIn(viewModelScope, started, false)

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()
    private var sending = false

    fun send(text: String, onSent: () -> Unit) {
        val message = text.trim()
        if (message.isEmpty() || sending) return
        sending = true
        viewModelScope.launch {
            try {
                saved["conversation"] = chat.send(currentId.value, message)
                _error.value = null
                onSent()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // No message text in the error: chats are private.
                _error.value = "Couldn't save that message. Nothing was changed."
            } finally {
                sending = false
            }
        }
    }

    fun open(id: Long?) {
        saved["conversation"] = id
    }

    fun deleteCurrent() = viewModelScope.launch {
        currentId.value?.let { chat.delete(it) }
        open(null)
    }

    fun setDone(id: Long, done: Boolean) = viewModelScope.launch { taskRepository.setDone(id, done) }
}

private val suggestions = listOf(
    "What's due today?",
    "What's due this week?",
    "Do I have an upcoming quiz?",
    "Show announcements",
    "Add task review notes tomorrow at 7pm",
)

@Composable
fun ChatScreen(
    onOpenSettings: () -> Unit = {},
    model: ChatViewModel = hiltViewModel(),
) {
    val messages by model.messages.collectAsStateWithLifecycle()
    val conversations by model.conversations.collectAsStateWithLifecycle()
    val online by model.online.collectAsStateWithLifecycle()
    val error by model.error.collectAsStateWithLifecycle()
    var draft by rememberSaveable { mutableStateOf("") }
    var showHistory by remember { mutableStateOf(false) }
    var confirmingDelete by remember { mutableStateOf(false) }
    val list = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) list.animateScrollToItem(messages.lastIndex)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Minaw")
                        Text(
                            (if (online) "Online" else "Offline") + " · basic on-device commands",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { showHistory = true }) { Icon(Icons.Default.Menu, "Chat history") }
                        DropdownMenu(expanded = showHistory, onDismissRequest = { showHistory = false }) {
                            if (conversations.isEmpty()) {
                                DropdownMenuItem(text = { Text("No chats yet") }, onClick = { showHistory = false })
                            }
                            conversations.forEach { conversation ->
                                DropdownMenuItem(
                                    text = { Text(conversation.title, maxLines = 1) },
                                    onClick = { model.open(conversation.id); showHistory = false },
                                )
                            }
                        }
                    }
                    IconButton(onClick = { model.open(null) }) { Icon(Icons.Default.Add, "New chat") }
                    if (messages.isNotEmpty()) {
                        if (confirmingDelete) {
                            TextButton(onClick = { model.deleteCurrent(); confirmingDelete = false }) {
                                Text("Delete chat?")
                            }
                        } else {
                            IconButton(onClick = { confirmingDelete = true }) { Icon(Icons.Default.Delete, "Delete chat") }
                        }
                    }
                    IconButton(onClick = onOpenSettings) { Icon(MinawIcons.settings, "Settings") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (messages.isEmpty()) {
                    Column(
                        Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(MinawIcons.assistant(), null, tint = MaterialTheme.colorScheme.primary)
                        Text("What do you need to get done?", style = MaterialTheme.typography.headlineSmall)
                        suggestions.forEach { prompt ->
                            SuggestionChip(onClick = { model.send(prompt) {} }, label = { Text(prompt) })
                        }
                    }
                } else {
                    LazyColumn(
                        state = list,
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(messages, key = { it.id }) { Message(it, model) }
                    }
                }
            }
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp))
            }
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("Message") },
                    maxLines = 4,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { model.send(draft) { draft = "" } }, enabled = draft.isNotBlank()) {
                    Icon(Icons.AutoMirrored.Filled.Send, "Send")
                }
            }
        }
    }
}

@Composable
private fun Message(message: MessageEntity, model: ChatViewModel) {
    val context = LocalContext.current
    val tasks by model.tasks.collectAsStateWithLifecycle()

    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (message.fromUser) Alignment.End else Alignment.Start,
    ) {
        if (message.fromUser) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.large) {
                Text(message.text, Modifier.widthIn(max = 300.dp).padding(12.dp))
            }
        } else {
            Text(message.text)
            tasks.find { it.id == message.taskId }?.let { task ->
                Card(Modifier.padding(top = 8.dp)) { TaskRow(task, { model.setDone(task.id, it) }) }
            }
            TextButton(onClick = {
                context.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("Reply", message.text))
            }) { Text("Copy") }
        }
    }
}
