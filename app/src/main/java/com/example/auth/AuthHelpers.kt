package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

object VoxaAuth {
    private const val LOG_TAG = "Auth"

    private tailrec fun resolveActivity(ctx: Context?): Activity? = when (ctx) {
        is Activity -> ctx
        is ContextWrapper -> resolveActivity(ctx.baseContext)
        else -> null
    }

    fun trySilentRestore(
        context: Context,
        scope: CoroutineScope,
        onComplete: () -> Unit,
    ) {
        if (Firebase.auth.currentUser != null) {
            onComplete()
            return
        }
        val host = resolveActivity(context) ?: run {
            onComplete()
            return
        }
        val serverClientId = runCatching { context.getString(R.string.default_web_client_id) }.getOrNull()
            ?: run {
                onComplete()
                return
            }
        val manager = CredentialManager.create(context)
        val option = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(serverClientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()

        scope.launch {
            try {
                val credential = manager.getCredential(host, request).credential
                signInWithGoogleCredential(credential)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Silent restore failed; user will use interactive Google button.
            } finally {
                onComplete()
            }
        }
    }

    fun launchInteractiveSignIn(
        context: Context,
        scope: CoroutineScope,
        onSuccess: () -> Unit,
        onCancelled: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val host = resolveActivity(context)
        if (host == null) {
            onError("Could not open Google Sign-In in this window.")
            return
        }
        val serverClientId = runCatching { context.getString(R.string.default_web_client_id) }.getOrNull()
        if (serverClientId.isNullOrBlank()) {
            onError("Missing default_web_client_id configuration.")
            return
        }
        val manager = CredentialManager.create(context)
        val option = GetSignInWithGoogleOption.Builder(serverClientId = serverClientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()

        scope.launch {
            try {
                val credential = manager.getCredential(host, request).credential
                if (signInWithGoogleCredential(credential)) {
                    onSuccess()
                } else {
                    onError("Received an unsupported credential type.")
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w(LOG_TAG, "Google Sign-In cancelled or dismissed: ${e.message}", e)
                onCancelled()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(LOG_TAG, "Google Sign-In error", e)
                onError(e.localizedMessage ?: "Google Sign-In failed.")
            }
        }
    }

    fun performSignOut(
        context: Context,
        scope: CoroutineScope,
        onDone: () -> Unit,
    ) {
        val manager = CredentialManager.create(context)
        scope.launch {
            withContext(NonCancellable) {
                try {
                    manager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w(LOG_TAG, "Credential state clear failed: ${e.message}")
                } finally {
                    Firebase.auth.signOut()
                    onDone()
                }
            }
        }
    }

    private suspend fun signInWithGoogleCredential(credential: androidx.credentials.Credential): Boolean {
        if (credential !is CustomCredential ||
            credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            return false
        }
        val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
        return true
    }
}
