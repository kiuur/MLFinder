package com.example.ui.auth

import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface AuthSignInResult {
    data object Success : AuthSignInResult
    data object Cancelled : AuthSignInResult
    data object NoCredential : AuthSignInResult
    data class Error(val message: String) : AuthSignInResult
}

tailrec fun Context?.findActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

// default_web_client_id hanya ada kalau google-services.json dipasang saat build.
// Resolve dinamis supaya build CI tanpa file itu tetap bisa dikompilasi.
internal fun Context.webClientIdOrNull(): String? {
    val id = resources.getIdentifier("default_web_client_id", "string", packageName)
    return if (id != 0) getString(id) else null
}

suspend fun attemptAutoSignIn(context: Context): AuthSignInResult {
    val activity = context.findActivity()
        ?: return AuthSignInResult.NoCredential
    return try {
        val webClientId = context.webClientIdOrNull()
            ?: return AuthSignInResult.Error("Build ini tidak menyertakan konfigurasi Google Sign-In.")
        val credentialManager = CredentialManager.create(context)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setServerClientId(webClientId)
            .setFilterByAuthorizedAccounts(true)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        val result = credentialManager.getCredential(activity, request)
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
            Firebase.auth.signInWithCredential(
                GoogleAuthProvider.getCredential(googleIdToken, null),
            ).await()
            AuthSignInResult.Success
        } else {
            AuthSignInResult.NoCredential
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: GetCredentialCancellationException) {
        AuthSignInResult.Cancelled
    } catch (_: NoCredentialException) {
        AuthSignInResult.NoCredential
    } catch (e: Exception) {
        Log.w("Auth", "Silent Google sign-in skipped", e)
        AuthSignInResult.NoCredential
    }
}

suspend fun signInWithGoogle(context: Context): AuthSignInResult {
    val activity = context.findActivity()
        ?: return AuthSignInResult.Error("Aktivitas tidak tersedia untuk membuka login Google.")
    return try {
        val webClientId = context.webClientIdOrNull()
            ?: return AuthSignInResult.Error("Build ini tidak menyertakan konfigurasi Google Sign-In.")
        val credentialManager = CredentialManager.create(context)
        val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()
        val result = credentialManager.getCredential(activity, request)
        val credential = result.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
            Firebase.auth.signInWithCredential(
                GoogleAuthProvider.getCredential(googleIdToken, null),
            ).await()
            AuthSignInResult.Success
        } else {
            AuthSignInResult.Error("Kredensial Google tidak dikenali.")
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: GetCredentialCancellationException) {
        Log.w("Auth", "User cancelled Google sign-in", e)
        AuthSignInResult.Cancelled
    } catch (e: NoCredentialException) {
        Log.w("Auth", "No Google credential available on device", e)
        AuthSignInResult.Error("Tidak ada akun Google yang tersedia di perangkat ini.")
    } catch (e: GetCredentialException) {
        Log.w("Auth", "Credential Manager error during Google sign-in", e)
        AuthSignInResult.Error(e.errorMessage?.toString() ?: "Gagal masuk dengan Google.")
    } catch (e: Exception) {
        Log.e("Auth", "Unexpected error during Google sign-in", e)
        AuthSignInResult.Error(e.localizedMessage ?: "Gagal masuk dengan Google.")
    }
}

suspend fun signOutGoogle(context: Context) {
    withContext(NonCancellable) {
        try {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
            Log.w("Auth", "Failed to clear credential state", e)
        } finally {
            Firebase.auth.signOut()
        }
    }
}

@Composable
fun GoogleSignInButton(
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        enabled = !isLoading,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag("google_sign_in_button"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.contact_mail_signing_in),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.AccountCircle,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.contact_mail_sign_in_google),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        }
    }
}
