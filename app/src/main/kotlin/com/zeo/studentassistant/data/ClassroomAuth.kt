package com.zeo.studentassistant.data

import android.accounts.Account
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.RevokeAccessRequest
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface ClassroomAuthOutcome {
    data class Authorized(
        val accessToken: String,
        val grantedScopes: List<String>,
    ) : ClassroomAuthOutcome

    data class NeedsConsent(val pendingIntent: PendingIntent) : ClassroomAuthOutcome
    data class Failed(val message: String) : ClassroomAuthOutcome
}

object ClassroomAuth {
    const val SCOPE_COURSES_READONLY = "https://www.googleapis.com/auth/classroom.courses.readonly"
    const val SCOPE_ANNOUNCEMENTS_READONLY = "https://www.googleapis.com/auth/classroom.announcements.readonly"
    const val SCOPE_COURSEWORK_ME_READONLY = "https://www.googleapis.com/auth/classroom.coursework.me.readonly"
    const val SCOPE_COURSEWORK_MATERIALS_READONLY =
        "https://www.googleapis.com/auth/classroom.courseworkmaterials.readonly"
    const val SCOPE_SUBMISSIONS_ME_READONLY =
        "https://www.googleapis.com/auth/classroom.student-submissions.me.readonly"
    const val SCOPE_TOPICS_READONLY = "https://www.googleapis.com/auth/classroom.topics.readonly"
    const val SCOPE_EMAIL = "https://www.googleapis.com/auth/userinfo.email"
    const val SCOPE_PROFILE = "https://www.googleapis.com/auth/userinfo.profile"

    val requestedScopes: List<String> = listOf(
        SCOPE_COURSES_READONLY,
        SCOPE_ANNOUNCEMENTS_READONLY,
        SCOPE_COURSEWORK_ME_READONLY,
        SCOPE_COURSEWORK_MATERIALS_READONLY,
        SCOPE_SUBMISSIONS_ME_READONLY,
        SCOPE_TOPICS_READONLY,
        SCOPE_EMAIL,
        SCOPE_PROFILE,
    )

    val scopeLabels: List<Pair<String, String>> = listOf(
        "classroom.courses.readonly" to "View enrolled classes",
        "classroom.announcements.readonly" to "View class announcements",
        "classroom.coursework.me.readonly" to "View your assignments & classwork",
        "classroom.courseworkmaterials.readonly" to "View classwork materials & handouts",
        "classroom.student-submissions.me.readonly" to "View your submission status & grades",
        "classroom.topics.readonly" to "View classwork topics",
        "userinfo.email / userinfo.profile" to "Display the connected Google account",
    )

    suspend fun authorize(activity: Activity): ClassroomAuthOutcome {
        val availability = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(activity)
        if (availability != ConnectionResult.SUCCESS) {
            return ClassroomAuthOutcome.Failed(
                "Google Play services isn't available on this device, which is required for Google OAuth.",
            )
        }

        val request = AuthorizationRequest.builder()
            .setRequestedScopes(requestedScopes.map(::Scope))
            .build()

        return try {
            val result = awaitTask {
                Identity.getAuthorizationClient(activity).authorize(request)
            }
            result.toOutcome()
        } catch (e: ApiException) {
            ClassroomAuthOutcome.Failed(friendlyMessage(e))
        } catch (e: Exception) {
            ClassroomAuthOutcome.Failed(e.message ?: "Google authorization failed.")
        }
    }

    fun parseResult(context: Context, resultCode: Int, data: Intent?): ClassroomAuthOutcome {
        if (data == null) {
            return ClassroomAuthOutcome.Failed(cancelledChecklistMessage(resultCode))
        }
        return try {
            val result = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
            if (resultCode != Activity.RESULT_OK && result.accessToken.isNullOrBlank()) {
                ClassroomAuthOutcome.Failed(cancelledChecklistMessage(resultCode))
            } else {
                result.toOutcome()
            }
        } catch (e: ApiException) {
            ClassroomAuthOutcome.Failed(friendlyMessage(e))
        } catch (e: Exception) {
            ClassroomAuthOutcome.Failed(e.message ?: "Couldn't read Google authorization result.")
        }
    }

    suspend fun clearToken(context: Context, token: String) {
        if (token.isBlank()) return
        try {
            awaitVoidTask {
                Identity.getAuthorizationClient(context).clearToken(
                    ClearTokenRequest.builder().setToken(token).build(),
                )
            }
        } catch (_: Exception) {
            // Best-effort cache eviction.
        }
    }

    suspend fun revokeAccess(context: Context, accountEmail: String, token: String) {
        clearToken(context, token)
        if (accountEmail.isNotBlank()) {
            try {
                awaitVoidTask {
                    Identity.getAuthorizationClient(context).revokeAccess(
                        RevokeAccessRequest.builder()
                            .setAccount(Account(accountEmail, "com.google"))
                            .setScopes(requestedScopes.map(::Scope))
                            .build(),
                    )
                }
            } catch (_: Exception) {
                // Fall through to HTTP token revocation.
            }
        }
        if (token.isNotBlank()) {
            withContext(Dispatchers.IO) {
                var conn: HttpURLConnection? = null
                try {
                    val encoded = URLEncoder.encode(token, Charsets.UTF_8.name())
                    conn = (URL("https://oauth2.googleapis.com/revoke?token=$encoded").openConnection() as HttpURLConnection)
                        .apply {
                            requestMethod = "POST"
                            connectTimeout = 10_000
                            readTimeout = 10_000
                            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                        }
                    conn.responseCode
                } catch (_: Exception) {
                    // Best-effort revocation.
                } finally {
                    conn?.disconnect()
                }
            }
        }
    }

    private fun AuthorizationResult.toOutcome(): ClassroomAuthOutcome {
        if (hasResolution()) {
            val intent = pendingIntent
                ?: return ClassroomAuthOutcome.Failed("Google returned a consent step without a prompt.")
            return ClassroomAuthOutcome.NeedsConsent(intent)
        }
        val token = accessToken
        if (token.isNullOrBlank()) {
            return ClassroomAuthOutcome.Failed("Google didn't return an access token.")
        }
        return ClassroomAuthOutcome.Authorized(
            accessToken = token,
            grantedScopes = grantedScopes,
        )
    }

    private fun cancelledChecklistMessage(resultCode: Int): String =
        "Google sign-in was cancelled (result $resultCode). If you tried to log in and it closed right away, " +
            "check Settings → OAuth setup details: verify your Google Cloud Android OAuth client has package " +
            "com.zeo.studentassistant and this build's SHA-1, your email is added under OAuth Test Users, " +
            "and your school Workspace account doesn't block third-party apps."

    private fun friendlyMessage(error: ApiException): String {
        val raw = "${error.statusMessage.orEmpty()} ${error.message.orEmpty()}"
        if (raw.contains("UNREGISTERED_ON_API_CONSOLE", ignoreCase = true)) {
            return "This app build isn't registered in Google Cloud Console (UNREGISTERED_ON_API_CONSOLE). " +
                "Open Settings → Show OAuth setup details, copy the Package name (com.zeo.studentassistant) and " +
                "Signing SHA-1, and add them to an Android OAuth 2.0 Client ID in your Google Cloud project."
        }
        return when (error.statusCode) {
            CommonStatusCodes.CANCELED ->
                "Google sign-in was cancelled (code 16). If you completed login and still see this, verify this " +
                    "build's SHA-1 in Google Cloud Console, add your email as an OAuth Test User, and check whether " +
                    "a school Workspace admin blocks third-party Classroom apps."
            CommonStatusCodes.NETWORK_ERROR -> "Network error while contacting Google. Check your connection."
            CommonStatusCodes.DEVELOPER_ERROR ->
                "OAuth isn't configured for this app build yet (code 10). In Google Cloud Console, enable the Google " +
                    "Classroom API and add an Android OAuth client for package com.zeo.studentassistant with this build's SHA-1 (see Settings)."
            CommonStatusCodes.SIGN_IN_REQUIRED -> "Please connect your Google account again."
            else -> "Google authorization failed (code ${error.statusCode}). ${error.statusMessage.orEmpty()}".trim()
        }
    }

    private suspend fun <T> awaitTask(
        createTask: () -> com.google.android.gms.tasks.Task<T>,
    ): T = suspendCancellableCoroutine { cont ->
        createTask()
            .addOnSuccessListener { result -> if (cont.isActive) cont.resume(result) }
            .addOnFailureListener { error -> if (cont.isActive) cont.resumeWithException(error) }
            .addOnCanceledListener { if (cont.isActive) cont.cancel() }
    }

    private suspend fun awaitVoidTask(
        createTask: () -> com.google.android.gms.tasks.Task<Void>,
    ) = suspendCancellableCoroutine { cont ->
        createTask()
            .addOnSuccessListener { if (cont.isActive) cont.resume(Unit) }
            .addOnFailureListener { error -> if (cont.isActive) cont.resumeWithException(error) }
            .addOnCanceledListener { if (cont.isActive) cont.cancel() }
    }
}
