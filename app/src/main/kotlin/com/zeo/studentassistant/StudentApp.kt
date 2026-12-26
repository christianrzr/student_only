package com.zeo.studentassistant

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.zeo.studentassistant.ui.AppRoot
import com.zeo.studentassistant.data.SecureSettingsStore
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import javax.inject.Inject
import com.zeo.studentassistant.ui.AppTheme
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class StudentApp : Application()

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var settingsStore: SecureSettingsStore
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val settings by settingsStore.state.collectAsStateWithLifecycle()
            AppTheme(settings.appearanceMode, settings.accentPalette) { AppRoot() }
        }
    }
}
