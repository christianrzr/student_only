package com.zeo.studentassistant.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

data class SettingsSnapshot(
    val appearanceMode: String = "System",
    val accentPalette: String = "Sage",
    val nvidiaApiKey: String = "",
    val nvidiaModel: String = DEFAULT_NVIDIA_MODEL,
    val geminiApiKey: String = "",
    val geminiModel: String = DEFAULT_GEMINI_MODEL,
    val openAiApiKey: String = "",
    val openAiBaseUrl: String = DEFAULT_OPENAI_BASE_URL,
    val openAiModel: String = DEFAULT_OPENAI_MODEL,
    val googleApiKey: String = "",
    val googleOAuthClientId: String = "",
    val classroomConnected: Boolean = false,
    val classroomAccountEmail: String = "",
    val classroomAccountName: String = "",
    val classroomLastSyncAt: Long = 0L,
    val classroomAutoImportTasks: Boolean = true,
    val classroomGrantedScopes: Set<String> = emptySet(),
) {
    companion object {
        const val DEFAULT_NVIDIA_MODEL = "nvidia/llama-3.1-nemotron-70b-instruct"
        const val DEFAULT_GEMINI_MODEL = "gemini-2.5-flash"
        const val DEFAULT_OPENAI_BASE_URL = "https://api.openai.com/v1"
        const val DEFAULT_OPENAI_MODEL = "gpt-4o-mini"
    }
}

/**
 * Local-only settings store. API keys, OAuth client IDs, and cached access tokens are encrypted
 * with an AES-256-GCM key held in Android Keystore.
 */
@Singleton
class SecureSettingsStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val secretPrefs = context.getSharedPreferences(SECRET_PREFS, Context.MODE_PRIVATE)
    private val prefs = context.getSharedPreferences(PLAIN_PREFS, Context.MODE_PRIVATE)
    private val lock = Any()

    private val _state = MutableStateFlow(loadSnapshot())
    val state: StateFlow<SettingsSnapshot> = _state.asStateFlow()

    fun getClassroomAccessToken(): String = decrypt(KEY_CLASSROOM_ACCESS_TOKEN)

    fun saveClassroomSession(
        accessToken: String,
        grantedScopes: Collection<String>,
        email: String? = null,
        name: String? = null,
    ) {
        synchronized(lock) {
            encryptAndSave(KEY_CLASSROOM_ACCESS_TOKEN, accessToken)
            prefs.edit().apply {
                putBoolean(PREF_CLASSROOM_CONNECTED, true)
                putStringSet(PREF_CLASSROOM_SCOPES, grantedScopes.toSet())
                if (!email.isNullOrBlank()) putString(PREF_CLASSROOM_EMAIL, email.trim())
                if (!name.isNullOrBlank()) putString(PREF_CLASSROOM_NAME, name.trim())
            }.apply()
            _state.value = loadSnapshot()
        }
    }

    fun updateClassroomProfile(email: String?, name: String?) {
        synchronized(lock) {
            prefs.edit().apply {
                if (!email.isNullOrBlank()) putString(PREF_CLASSROOM_EMAIL, email.trim())
                if (!name.isNullOrBlank()) putString(PREF_CLASSROOM_NAME, name.trim())
            }.apply()
            _state.value = loadSnapshot()
        }
    }

    fun setClassroomLastSyncAt(timestampMillis: Long) {
        synchronized(lock) {
            prefs.edit().putLong(PREF_CLASSROOM_LAST_SYNC, timestampMillis).apply()
            _state.value = loadSnapshot()
        }
    }

    fun setAppearance(mode: String, palette: String) {
        synchronized(lock) {
            prefs.edit().putString("appearance_mode", mode).putString("accent_palette", palette).apply()
            _state.value = loadSnapshot()
        }
    }

    fun setClassroomAutoImportTasks(enabled: Boolean) {
        synchronized(lock) {
            prefs.edit().putBoolean(PREF_CLASSROOM_AUTO_IMPORT, enabled).apply()
            _state.value = loadSnapshot()
        }
    }

    fun clearClassroomAccessToken() {
        synchronized(lock) {
            secretPrefs.edit().remove(KEY_CLASSROOM_ACCESS_TOKEN).apply()
            _state.value = loadSnapshot()
        }
    }

    fun clearClassroomSession() {
        synchronized(lock) {
            secretPrefs.edit().remove(KEY_CLASSROOM_ACCESS_TOKEN).apply()
            prefs.edit()
                .remove(PREF_CLASSROOM_CONNECTED)
                .remove(PREF_CLASSROOM_EMAIL)
                .remove(PREF_CLASSROOM_NAME)
                .remove(PREF_CLASSROOM_SCOPES)
                .remove(PREF_CLASSROOM_LAST_SYNC)
                .apply()
            _state.value = loadSnapshot()
        }
    }

    fun saveNvidiaConfig(apiKey: String, model: String) {
        synchronized(lock) {
            encryptAndSave(KEY_NVIDIA_API, apiKey.trim())
            prefs.edit()
                .putString(PREF_NVIDIA_MODEL, model.trim().ifBlank { SettingsSnapshot.DEFAULT_NVIDIA_MODEL })
                .apply()
            _state.value = loadSnapshot()
        }
    }

    fun clearNvidiaApiKey() {
        synchronized(lock) {
            secretPrefs.edit().remove(KEY_NVIDIA_API).apply()
            _state.value = loadSnapshot()
        }
    }

    fun saveGeminiConfig(apiKey: String, model: String) {
        synchronized(lock) {
            encryptAndSave(KEY_GEMINI_API, apiKey.trim())
            prefs.edit()
                .putString(PREF_GEMINI_MODEL, model.trim().ifBlank { SettingsSnapshot.DEFAULT_GEMINI_MODEL })
                .apply()
            _state.value = loadSnapshot()
        }
    }

    fun clearGeminiApiKey() {
        synchronized(lock) {
            secretPrefs.edit().remove(KEY_GEMINI_API).apply()
            _state.value = loadSnapshot()
        }
    }

    fun saveOpenAiConfig(apiKey: String, baseUrl: String, model: String) {
        synchronized(lock) {
            encryptAndSave(KEY_OPENAI_API, apiKey.trim())
            prefs.edit()
                .putString(PREF_OPENAI_BASE_URL, baseUrl.trim().ifBlank { SettingsSnapshot.DEFAULT_OPENAI_BASE_URL })
                .putString(PREF_OPENAI_MODEL, model.trim().ifBlank { SettingsSnapshot.DEFAULT_OPENAI_MODEL })
                .apply()
            _state.value = loadSnapshot()
        }
    }

    fun clearOpenAiApiKey() {
        synchronized(lock) {
            secretPrefs.edit().remove(KEY_OPENAI_API).apply()
            _state.value = loadSnapshot()
        }
    }

    fun saveGoogleApiKey(apiKey: String) {
        synchronized(lock) {
            encryptAndSave(KEY_GOOGLE_API, apiKey.trim())
            _state.value = loadSnapshot()
        }
    }

    fun saveGoogleOAuthClientId(clientId: String) {
        synchronized(lock) {
            encryptAndSave(KEY_GOOGLE_OAUTH_CLIENT_ID, clientId.trim())
            _state.value = loadSnapshot()
        }
    }

    fun clearAllApiKeys() {
        synchronized(lock) {
            secretPrefs.edit()
                .remove(KEY_NVIDIA_API)
                .remove(KEY_GEMINI_API)
                .remove(KEY_OPENAI_API)
                .remove(KEY_GOOGLE_API)
                .remove(KEY_GOOGLE_OAUTH_CLIENT_ID)
                .apply()
            _state.value = loadSnapshot()
        }
    }

    fun signingSha1(): String? = computeAppSigningSha1(context)

    private fun loadSnapshot(): SettingsSnapshot = SettingsSnapshot(
        appearanceMode = prefs.getString("appearance_mode", "System") ?: "System",
        accentPalette = prefs.getString("accent_palette", "Sage") ?: "Sage",
        nvidiaApiKey = decrypt(KEY_NVIDIA_API),
        nvidiaModel = prefs.getString(PREF_NVIDIA_MODEL, SettingsSnapshot.DEFAULT_NVIDIA_MODEL)
            ?: SettingsSnapshot.DEFAULT_NVIDIA_MODEL,
        geminiApiKey = decrypt(KEY_GEMINI_API),
        geminiModel = prefs.getString(PREF_GEMINI_MODEL, SettingsSnapshot.DEFAULT_GEMINI_MODEL)
            ?: SettingsSnapshot.DEFAULT_GEMINI_MODEL,
        openAiApiKey = decrypt(KEY_OPENAI_API),
        openAiBaseUrl = prefs.getString(PREF_OPENAI_BASE_URL, SettingsSnapshot.DEFAULT_OPENAI_BASE_URL)
            ?: SettingsSnapshot.DEFAULT_OPENAI_BASE_URL,
        openAiModel = prefs.getString(PREF_OPENAI_MODEL, SettingsSnapshot.DEFAULT_OPENAI_MODEL)
            ?: SettingsSnapshot.DEFAULT_OPENAI_MODEL,
        googleApiKey = decrypt(KEY_GOOGLE_API),
        googleOAuthClientId = decrypt(KEY_GOOGLE_OAUTH_CLIENT_ID),
        classroomConnected = prefs.getBoolean(PREF_CLASSROOM_CONNECTED, false),
        classroomAccountEmail = prefs.getString(PREF_CLASSROOM_EMAIL, "").orEmpty(),
        classroomAccountName = prefs.getString(PREF_CLASSROOM_NAME, "").orEmpty(),
        classroomLastSyncAt = prefs.getLong(PREF_CLASSROOM_LAST_SYNC, 0L),
        classroomAutoImportTasks = prefs.getBoolean(PREF_CLASSROOM_AUTO_IMPORT, true),
        classroomGrantedScopes = prefs.getStringSet(PREF_CLASSROOM_SCOPES, emptySet())?.toSet().orEmpty(),
    )

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encryptAndSave(key: String, value: String) {
        if (value.isEmpty()) {
            secretPrefs.edit().remove(key).apply()
            return
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val packed = ByteArray(1 + iv.size + ciphertext.size)
        packed[0] = iv.size.toByte()
        System.arraycopy(iv, 0, packed, 1, iv.size)
        System.arraycopy(ciphertext, 0, packed, 1 + iv.size, ciphertext.size)
        secretPrefs.edit().putString(key, Base64.encodeToString(packed, Base64.NO_WRAP)).apply()
    }

    private fun decrypt(key: String): String {
        val encoded = secretPrefs.getString(key, null) ?: return ""
        return try {
            val packed = Base64.decode(encoded, Base64.NO_WRAP)
            if (packed.size < 2) return ""
            val ivSize = packed[0].toInt() and 0xFF
            if (packed.size <= 1 + ivSize) return ""
            val iv = packed.copyOfRange(1, 1 + ivSize)
            val ciphertext = packed.copyOfRange(1 + ivSize, packed.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "student_assistant_secrets_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128

        private const val SECRET_PREFS = "secure_settings"
        private const val PLAIN_PREFS = "app_settings"

        private const val KEY_NVIDIA_API = "nvidia_api_key"
        private const val KEY_GEMINI_API = "gemini_api_key"
        private const val KEY_OPENAI_API = "openai_api_key"
        private const val KEY_GOOGLE_API = "google_api_key"
        private const val KEY_GOOGLE_OAUTH_CLIENT_ID = "google_oauth_client_id"
        private const val KEY_CLASSROOM_ACCESS_TOKEN = "classroom_access_token"

        private const val PREF_NVIDIA_MODEL = "nvidia_model"
        private const val PREF_GEMINI_MODEL = "gemini_model"
        private const val PREF_OPENAI_BASE_URL = "openai_base_url"
        private const val PREF_OPENAI_MODEL = "openai_model"
        private const val PREF_CLASSROOM_CONNECTED = "classroom_connected"
        private const val PREF_CLASSROOM_EMAIL = "classroom_email"
        private const val PREF_CLASSROOM_NAME = "classroom_name"
        private const val PREF_CLASSROOM_LAST_SYNC = "classroom_last_sync"
        private const val PREF_CLASSROOM_AUTO_IMPORT = "classroom_auto_import"
        private const val PREF_CLASSROOM_SCOPES = "classroom_scopes"
    }
}

private fun computeAppSigningSha1(context: Context): String? = try {
    val pm = context.packageManager
    val signatureBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        val signingInfo = info.signingInfo ?: return null
        val signers = if (signingInfo.hasMultipleSigners()) {
            signingInfo.apkContentsSigners
        } else {
            signingInfo.signingCertificateHistory
        }
        signers?.firstOrNull()?.toByteArray()
    } else {
        @Suppress("DEPRECATION")
        val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
        @Suppress("DEPRECATION")
        info.signatures?.firstOrNull()?.toByteArray()
    } ?: return null

    val digest = MessageDigest.getInstance("SHA-1").digest(signatureBytes)
    digest.joinToString(":") { "%02X".format(it) }
} catch (_: Exception) {
    null
}
