package com.hungnh06tlu.finpilot.infrastructure.auth

import android.content.Context
import android.content.MutableContextWrapper
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

/**
 * Credential Manager + Sign in with Google (`googleid`) implementation for Step A (Identity Only).
 *
 * Strictly does NOT request Google Drive OAuth scopes and does NOT use deprecated legacy
 * `GoogleSignIn` APIs.
 */
class AndroidCredentialManagerAdapter(
  private val appContext: Context,
  private val activityHost: AuthActivityHost,
  private val credentialManagerFactory: (Context) -> CredentialManager = { ctx ->
    CredentialManager.create(ctx)
  },
) : CredentialManagerAdapter {

  override suspend fun signIn(
    serverClientId: String,
    nonce: String,
    filterByAuthorizedAccountsFirst: Boolean,
  ): SignInCredentialResult {
    val activityContext =
      try {
        activityHost.requireActivityContext()
      } catch (ex: Exception) {
        return SignInCredentialResult.Failure(
          ex.message ?: "Foreground Activity context is required for Google Sign-In.",
        )
      }

    val mutableContext = MutableContextWrapper(activityContext)
    val credentialManager = credentialManagerFactory(mutableContext)

    if (filterByAuthorizedAccountsFirst) {
      val authorizedOption =
        GetGoogleIdOption.Builder()
          .setFilterByAuthorizedAccounts(true)
          .setServerClientId(serverClientId)
          .setAutoSelectEnabled(true)
          .setNonce(nonce)
          .build()

      val firstAttempt = executeGetCredential(credentialManager, mutableContext, authorizedOption)
      if (firstAttempt !is SignInCredentialResult.NoCredential) {
        return firstAttempt
      }
    }

    val buttonOption =
      GetSignInWithGoogleOption.Builder(serverClientId = serverClientId)
        .setNonce(nonce)
        .build()

    return executeGetCredential(credentialManager, mutableContext, buttonOption)
  }

  override suspend fun clearSession(): Result<Unit> =
    try {
      val credentialManager = credentialManagerFactory(appContext.applicationContext ?: appContext)
      credentialManager.clearCredentialState(ClearCredentialStateRequest())
      Result.success(Unit)
    } catch (ex: Exception) {
      Result.failure(ex)
    }

  private suspend fun executeGetCredential(
    credentialManager: CredentialManager,
    context: Context,
    credentialOption: androidx.credentials.CredentialOption,
  ): SignInCredentialResult {
    val request = GetCredentialRequest.Builder().addCredentialOption(credentialOption).build()
    return try {
      val response = credentialManager.getCredential(context = context, request = request)
      extractGoogleIdToken(response)
    } catch (ex: GetCredentialCancellationException) {
      SignInCredentialResult.Cancelled(ex.message ?: "Google Sign-In was cancelled by the user.")
    } catch (ex: NoCredentialException) {
      SignInCredentialResult.NoCredential(ex.message ?: "No eligible Google account credential was found.")
    } catch (ex: GetCredentialInterruptedException) {
      SignInCredentialResult.NetworkOrTransientError(
        ex.message ?: "Google Sign-In was interrupted. Please retry.",
      )
    } catch (ex: GetCredentialException) {
      SignInCredentialResult.Failure(ex.message ?: "Google Sign-In credential request failed.")
    } catch (ex: Exception) {
      SignInCredentialResult.Failure(ex.message ?: "Unexpected failure during Google Sign-In.")
    }
  }

  internal fun extractGoogleIdToken(response: GetCredentialResponse): SignInCredentialResult {
    val credential = response.credential
    if (credential !is CustomCredential ||
      credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
    ) {
      return SignInCredentialResult.Failure("Unexpected credential type returned by Credential Manager.")
    }

    return try {
      val googleIdCredential = GoogleIdTokenCredential.createFrom(credential.data)
      if (googleIdCredential.idToken.isBlank()) {
        SignInCredentialResult.Failure("Credential Manager returned a blank Google ID token.")
      } else {
        SignInCredentialResult.Success(
          idToken = googleIdCredential.idToken,
          displayNameHint = googleIdCredential.displayName,
        )
      }
    } catch (ex: GoogleIdTokenParsingException) {
      SignInCredentialResult.Failure("Failed to parse Google ID token credential.")
    }
  }
}
