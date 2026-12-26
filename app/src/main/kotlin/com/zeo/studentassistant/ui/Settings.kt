package com.zeo.studentassistant.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.zeo.studentassistant.data.AppUpdateChecker
import com.zeo.studentassistant.data.ClassroomAuth
import com.zeo.studentassistant.data.ClassroomAuthOutcome
import com.zeo.studentassistant.data.ClassroomRepository
import com.zeo.studentassistant.data.SecureSettingsStore
import com.zeo.studentassistant.data.UpdateCheckResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsStore: SecureSettingsStore,
    private val classroom: ClassroomRepository,
    private val updateChecker: AppUpdateChecker,
) : ViewModel() {
    private val started = SharingStarted.WhileSubscribed(5_000)

    val settings = settingsStore.state
    val courseCount = classroom.courses.map { it.size }.stateIn(viewModelScope, started, 0)
    val itemCount = classroom.items.map { it.size }.stateIn(viewModelScope, started, 0)
    val signingSha1: String? = settingsStore.signingSha1()
    val currentVersion: String = updateChecker.currentVersionName()

    private val _checkingUpdate = MutableStateFlow(false)
    val checkingUpdate = _checkingUpdate.asStateFlow()

    private val _updateResult = MutableStateFlow<UpdateCheckResult?>(null)
    val updateResult = _updateResult.asStateFlow()

    fun checkForUpdates() {
        if (_checkingUpdate.value) return
        _checkingUpdate.value = true
        viewModelScope.launch {
            try {
                _updateResult.value = updateChecker.checkForUpdate()
            } finally {
                _checkingUpdate.value = false
            }
        }
    }

    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback = _feedback.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    fun clearMessages() {
        _feedback.value = null
        _error.value = null
    }

    fun setAppearance(mode: String, palette: String) = settingsStore.setAppearance(mode, palette)

    fun setAutoImportTasks(enabled: Boolean) {
        settingsStore.setClassroomAutoImportTasks(enabled)
    }

    fun saveNvidia(apiKey: String, model: String) {
        settingsStore.saveNvidiaConfig(apiKey, model)
        _feedback.value = "Saved NVIDIA API settings (encrypted)."
        _error.value = null
    }

    fun clearNvidiaKey() {
        settingsStore.clearNvidiaApiKey()
        _feedback.value = "Removed NVIDIA API key."
    }

    fun saveGemini(apiKey: String, model: String) {
        settingsStore.saveGeminiConfig(apiKey, model)
        _feedback.value = "Saved Gemini API settings (encrypted)."
        _error.value = null
    }

    fun clearGeminiKey() {
        settingsStore.clearGeminiApiKey()
        _feedback.value = "Removed Gemini API key."
    }

    fun saveOpenAi(apiKey: String, baseUrl: String, model: String) {
        settingsStore.saveOpenAiConfig(apiKey, baseUrl, model)
        _feedback.value = "Saved OpenAI-compatible API settings (encrypted)."
        _error.value = null
    }

    fun clearOpenAiKey() {
        settingsStore.clearOpenAiApiKey()
        _feedback.value = "Removed OpenAI-compatible API key."
    }

    fun saveGoogleApiKey(apiKey: String) {
        settingsStore.saveGoogleApiKey(apiKey)
        _feedback.value = "Saved Google Cloud API key (encrypted)."
        _error.value = null
    }

    fun saveGoogleOAuthClientId(clientId: String) {
        settingsStore.saveGoogleOAuthClientId(clientId)
        _feedback.value = if (clientId.isBlank()) {
            "Cleared OAuth Client ID."
        } else {
            "Saved OAuth Client ID (encrypted)."
        }
        _error.value = null
    }

    fun clearAllApiKeys() {
        settingsStore.clearAllApiKeys()
        _feedback.value = "Cleared all stored API keys and OAuth Client ID."
        _error.value = null
    }

    fun connectOrSync(activity: Activity, onNeedsConsent: (IntentSenderRequest) -> Unit) {
        if (_busy.value) return
        _busy.value = true
        clearMessages()
        viewModelScope.launch {
            try {
                when (val outcome = ClassroomAuth.authorize(activity)) {
                    is ClassroomAuthOutcome.NeedsConsent -> {
                        _busy.value = false
                        onNeedsConsent(IntentSenderRequest.Builder(outcome.pendingIntent).build())
                    }
                    is ClassroomAuthOutcome.Authorized -> {
                        settingsStore.saveClassroomSession(outcome.accessToken, outcome.grantedScopes)
                        finishSync(outcome.accessToken)
                    }
                    is ClassroomAuthOutcome.Failed -> {
                        _error.value = outcome.message
                        _busy.value = false
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.message ?: "Couldn't start Google OAuth."
                _busy.value = false
            }
        }
    }

    fun handleConsentResult(context: Context, resultCode: Int, data: Intent?) {
        when (val outcome = ClassroomAuth.parseResult(context, resultCode, data)) {
            is ClassroomAuthOutcome.Authorized -> {
                _busy.value = true
                clearMessages()
                settingsStore.saveClassroomSession(outcome.accessToken, outcome.grantedScopes)
                viewModelScope.launch { finishSync(outcome.accessToken) }
            }
            is ClassroomAuthOutcome.NeedsConsent -> {
                _busy.value = false
                _error.value = "Google asked for additional consent. Please tap Connect again."
            }
            is ClassroomAuthOutcome.Failed -> {
                _busy.value = false
                _error.value = outcome.message
            }
        }
    }

    private suspend fun finishSync(accessToken: String) {
        try {
            classroom.refreshProfile(accessToken)
            val result = classroom.sync(accessToken)
            _feedback.value = buildString {
                append("Synced ${result.courseCount} ${if (result.courseCount == 1) "class" else "classes"}")
                append(" · ${result.itemCount} items")
                if (result.importedTasks > 0) append(" · ${result.importedTasks} added to Tasks")
                if (result.warnings.isNotEmpty()) append("\n" + result.warnings.joinToString("\n"))
            }
            _error.value = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _error.value = e.message ?: "Couldn't sync Google Classroom."
        } finally {
            _busy.value = false
        }
    }

    fun disconnectClassroom(clearSyncedData: Boolean) {
        if (_busy.value) return
        _busy.value = true
        clearMessages()
        viewModelScope.launch {
            try {
                classroom.disconnect(clearSyncedData)
                _feedback.value = if (clearSyncedData) {
                    "Disconnected Google Classroom and removed synced data."
                } else {
                    "Disconnected Google Classroom."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = e.message ?: "Couldn't disconnect Google Classroom."
            } finally {
                _busy.value = false
            }
        }
    }
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    model: SettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val settings by model.settings.collectAsStateWithLifecycle()
    val courseCount by model.courseCount.collectAsStateWithLifecycle()
    val itemCount by model.itemCount.collectAsStateWithLifecycle()
    val busy by model.busy.collectAsStateWithLifecycle()
    val feedback by model.feedback.collectAsStateWithLifecycle()
    val error by model.error.collectAsStateWithLifecycle()
    val checkingUpdate by model.checkingUpdate.collectAsStateWithLifecycle()
    val updateResult by model.updateResult.collectAsStateWithLifecycle()

    var showOAuthSetup by rememberSaveable { mutableStateOf(false) }
    var showDisconnectDialog by remember { mutableStateOf(false) }
    var clearDataOnDisconnect by remember { mutableStateOf(false) }
    var showClearKeysDialog by remember { mutableStateOf(false) }

    val consentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        model.handleConsentResult(context, result.resultCode, result.data)
    }

    fun triggerConnectOrSync() {
        val activity = context.findActivity()
        if (activity != null) {
            model.connectOrSync(activity) { request -> consentLauncher.launch(request) }
        }
    }

    fun copyToClipboard(label: String, value: String) {
        context.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText(label, value))
    }

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(error, feedback) {
        val message = error ?: feedback
        if (message != null) {
            snackbar.showSnackbar(message, withDismissAction = true)
            model.clearMessages()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Appearance", style = MaterialTheme.typography.titleLarge)
                    Text("Mode", style = MaterialTheme.typography.labelLarge)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        listOf("System", "Light", "Dark").forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = settings.appearanceMode == mode,
                                onClick = { model.setAppearance(mode, settings.accentPalette) },
                                shape = SegmentedButtonDefaults.itemShape(index, 3),
                            ) { Text(mode) }
                        }
                    }
                    Text("Accent color", style = MaterialTheme.typography.labelLarge)
                    accentNames.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { palette ->
                                FilterChip(
                                    selected = settings.accentPalette == palette,
                                    onClick = { model.setAppearance(settings.appearanceMode, palette) },
                                    label = { Text(palette) },
                                )
                            }
                        }
                    }
                    HorizontalDivider()
                }
            }

            // Section 1: Google Classroom OAuth
            item {
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Default.AccountCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text("Google Classroom (OAuth 2.0)", style = MaterialTheme.typography.titleMedium)
                        }

                        if (settings.classroomConnected) {
                            val identity = settings.classroomAccountEmail.ifBlank {
                                settings.classroomAccountName.ifBlank { "Connected Google account" }
                            }
                            Text(identity, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                "$courseCount classes · $itemCount items · Last synced ${formatSyncTime(settings.classroomLastSyncAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = ::triggerConnectOrSync, enabled = !busy) {
                                    if (busy) {
                                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(8.dp))
                                    } else {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    Text("Sync now")
                                }
                                OutlinedButton(
                                    onClick = { showDisconnectDialog = true },
                                    enabled = !busy,
                                ) {
                                    Text("Disconnect")
                                }
                            }
                        } else {
                            Text(
                                "Connect your Google account with read-only OAuth scopes to sync classes, announcements, " +
                                    "assignments/classwork, materials, submission status, and grades.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = ::triggerConnectOrSync,
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (busy) {
                                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text(if (busy) "Connecting…" else "Connect Google Classroom")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                                Text("Auto-import assignments to Tasks", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "Keep Classroom coursework synced in your Tasks list",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = settings.classroomAutoImportTasks,
                                onCheckedChange = model::setAutoImportTasks,
                            )
                        }

                        HorizontalDivider()

                        TextButton(onClick = { showOAuthSetup = !showOAuthSetup }) {
                            Text(if (showOAuthSetup) "Hide OAuth setup details" else "Show OAuth setup details")
                        }

                        if (showOAuthSetup) {
                            OAuthSetupDetails(
                                packageName = context.packageName,
                                sha1 = model.signingSha1,
                                savedClientId = settings.googleOAuthClientId,
                                onCopy = ::copyToClipboard,
                                onSaveClientId = model::saveGoogleOAuthClientId,
                            )
                        }
                    }
                }
            }

            // Section 2: API Keys header
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Column {
                        Text("API Keys", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Stored locally and encrypted with Android Keystore (AES-256-GCM).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                ProviderKeyCard(
                    title = "NVIDIA API Catalog (Nemotron)",
                    description = "Use your own NVIDIA API key (build.nvidia.com) for cloud AI assistance.",
                    keyPlaceholder = "nvapi-...",
                    savedKey = settings.nvidiaApiKey,
                    savedModel = settings.nvidiaModel,
                    onSave = { key, modelName -> model.saveNvidia(key, modelName) },
                    onClear = model::clearNvidiaKey,
                )
            }

            item {
                ProviderKeyCard(
                    title = "Google Gemini",
                    description = "Optional Gemini API key from Google AI Studio.",
                    keyPlaceholder = "AIza...",
                    savedKey = settings.geminiApiKey,
                    savedModel = settings.geminiModel,
                    onSave = { key, modelName -> model.saveGemini(key, modelName) },
                    onClear = model::clearGeminiKey,
                )
            }

            item {
                OpenAiCompatibleCard(
                    savedKey = settings.openAiApiKey,
                    savedBaseUrl = settings.openAiBaseUrl,
                    savedModel = settings.openAiModel,
                    onSave = model::saveOpenAi,
                    onClear = model::clearOpenAiKey,
                )
            }

            item {
                SimpleKeyCard(
                    title = "Google Cloud API Key (optional)",
                    description = "For public Google APIs only. Google Classroom user data always requires OAuth 2.0 above.",
                    placeholder = "AIza...",
                    savedValue = settings.googleApiKey,
                    onSave = model::saveGoogleApiKey,
                )
            }

            // Section 3: App Updates
            item {
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("App Updates", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Installed version: v${model.currentVersion}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        when (val result = updateResult) {
                            is UpdateCheckResult.UpdateAvailable -> {
                                Text(
                                    "New version available: v${result.info.latestVersion}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            is UpdateCheckResult.UpToDate -> {
                                Text(
                                    "You're on the latest version.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            is UpdateCheckResult.Unavailable -> {
                                Text(
                                    result.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            null -> Unit
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = model::checkForUpdates, enabled = !checkingUpdate) {
                                if (checkingUpdate) {
                                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text(if (checkingUpdate) "Checking…" else "Check for updates")
                            }
                            val available = (updateResult as? UpdateCheckResult.UpdateAvailable)?.info
                            if (available != null) {
                                Button(
                                    onClick = {
                                        val url = available.apkDownloadUrl ?: available.releaseUrl
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                        } catch (_: Exception) {
                                        }
                                    },
                                ) {
                                    Text(if (available.apkDownloadUrl != null) "Download APK" else "View release")
                                }
                            }
                        }
                    }
                }
            }

            item {
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("About Minaw", style = MaterialTheme.typography.titleMedium)
                    Text("Minaw � Student Assistant", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Section 4: Privacy & Data
            item {
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Privacy & Data", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Minaw keeps tasks, notes, Classroom cache, and " +
                                "encrypted API keys stay on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = { showClearKeysDialog = true }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Clear all API keys", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showDisconnectDialog) {
        AlertDialog(
            onDismissRequest = { showDisconnectDialog = false },
            title = { Text("Disconnect Google Classroom?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This revokes the app's OAuth token and clears your saved session.")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = clearDataOnDisconnect,
                            onCheckedChange = { clearDataOnDisconnect = it },
                        )
                        Text("Also remove synced Classroom items and imported tasks")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        model.disconnectClassroom(clearDataOnDisconnect)
                        showDisconnectDialog = false
                        clearDataOnDisconnect = false
                    },
                ) {
                    Text("Disconnect", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisconnectDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showClearKeysDialog) {
        AlertDialog(
            onDismissRequest = { showClearKeysDialog = false },
            title = { Text("Clear all API keys?") },
            text = { Text("All saved AI provider keys, Google Cloud API key, and optional OAuth Client ID will be deleted from this device.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        model.clearAllApiKeys()
                        showClearKeysDialog = false
                    },
                ) {
                    Text("Clear all", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearKeysDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun OAuthSetupDetails(
    packageName: String,
    sha1: String?,
    savedClientId: String,
    onCopy: (String, String) -> Unit,
    onSaveClientId: (String) -> Unit,
) {
    var clientId by remember(savedClientId) { mutableStateOf(savedClientId) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "In Google Cloud Console, enable the Google Classroom API and create an OAuth 2.0 Android client " +
                "using the package name and SHA-1 below. Classroom scopes may require verification, and school " +
                "admins can block third-party apps.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        CopyableValueRow(label = "Package name", value = packageName, onCopy = onCopy)
        CopyableValueRow(
            label = "Signing SHA-1",
            value = sha1 ?: "Unavailable on this build",
            onCopy = if (sha1 != null) onCopy else null,
        )

        OutlinedTextField(
            value = clientId,
            onValueChange = { clientId = it },
            label = { Text("OAuth Client ID (optional reference)") },
            placeholder = { Text("123456.apps.googleusercontent.com") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(onClick = { onSaveClientId(clientId) }) {
            Text("Save Client ID")
        }

        Text("Read-only scopes requested:", style = MaterialTheme.typography.labelMedium)
        ClassroomAuth.scopeLabels.forEach { (scope, desc) ->
            Text(
                "• $scope — $desc",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CopyableValueRow(
    label: String,
    value: String,
    onCopy: ((String, String) -> Unit)?,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
        }
        if (onCopy != null) {
            TextButton(onClick = { onCopy(label, value) }) { Text("Copy") }
        }
    }
}

@Composable
private fun ProviderKeyCard(
    title: String,
    description: String,
    keyPlaceholder: String,
    savedKey: String,
    savedModel: String,
    onSave: (String, String) -> Unit,
    onClear: () -> Unit,
) {
    var apiKey by remember(savedKey) { mutableStateOf(savedKey) }
    var modelName by remember(savedModel) { mutableStateOf(savedModel) }
    var reveal by rememberSaveable { mutableStateOf(false) }

    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CardTitleWithSavedBadge(title = title, saved = savedKey.isNotBlank())
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("API key") },
                placeholder = { Text(keyPlaceholder) },
                singleLine = true,
                visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    TextButton(onClick = { reveal = !reveal }) { Text(if (reveal) "Hide" else "Show") }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = modelName,
                onValueChange = { modelName = it },
                label = { Text("Model") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onSave(apiKey, modelName) }) { Text("Save") }
                if (savedKey.isNotBlank()) {
                    TextButton(onClick = onClear) {
                        Text("Clear", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun OpenAiCompatibleCard(
    savedKey: String,
    savedBaseUrl: String,
    savedModel: String,
    onSave: (String, String, String) -> Unit,
    onClear: () -> Unit,
) {
    var apiKey by remember(savedKey) { mutableStateOf(savedKey) }
    var baseUrl by remember(savedBaseUrl) { mutableStateOf(savedBaseUrl) }
    var modelName by remember(savedModel) { mutableStateOf(savedModel) }
    var reveal by rememberSaveable { mutableStateOf(false) }

    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CardTitleWithSavedBadge(title = "OpenAI-Compatible Provider", saved = savedKey.isNotBlank())
            Text(
                "Works with OpenAI, OpenRouter, Groq, or any OpenAI-compatible endpoint.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("API key") },
                placeholder = { Text("sk-...") },
                singleLine = true,
                visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    TextButton(onClick = { reveal = !reveal }) { Text(if (reveal) "Hide" else "Show") }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = baseUrl,
                onValueChange = { baseUrl = it },
                label = { Text("Base URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = modelName,
                onValueChange = { modelName = it },
                label = { Text("Model") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onSave(apiKey, baseUrl, modelName) }) { Text("Save") }
                if (savedKey.isNotBlank()) {
                    TextButton(onClick = onClear) {
                        Text("Clear", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun SimpleKeyCard(
    title: String,
    description: String,
    placeholder: String,
    savedValue: String,
    onSave: (String) -> Unit,
) {
    var value by remember(savedValue) { mutableStateOf(savedValue) }
    var reveal by rememberSaveable { mutableStateOf(false) }

    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CardTitleWithSavedBadge(title = title, saved = savedValue.isNotBlank())
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text("API key") },
                placeholder = { Text(placeholder) },
                singleLine = true,
                visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    TextButton(onClick = { reveal = !reveal }) { Text(if (reveal) "Hide" else "Show") }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onSave(value) }) { Text("Save") }
                if (savedValue.isNotBlank()) {
                    TextButton(onClick = { onSave("") }) {
                        Text("Clear", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun CardTitleWithSavedBadge(title: String, saved: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        if (saved) {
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
                Text("Saved", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
