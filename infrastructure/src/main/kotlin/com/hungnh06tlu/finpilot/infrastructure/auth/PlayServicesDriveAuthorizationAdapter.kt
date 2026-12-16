package com.hungnh06tlu.finpilot.infrastructure.auth

import android.accounts.Account
import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationClient
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.tasks.await

/**
 * Separate incremental Drive OAuth adapter using Google Play Services `AuthorizationClient`
 * (`ADR-004`, `DRIVE_SYNC_RULES.md` §1).
 *
 * Strictly requests ONLY `https://www.googleapis.com/auth/drive.appdata`, never logs or persists
 * access tokens, and never calls deprecated `toGoogleSignInAccount()`.
 */
class PlayServicesDriveAuthorizationAdapter(
  private val activityHost: AuthActivityHost,
  private val authorizationClientFactory: (Context) -> AuthorizationClient = { ctx ->
    Identity.getAuthorizationClient(ctx)
  },
) : DriveAuthorizationAdapter {

  override suspend fun requestDriveAppDataAuthorization(accountEmailHint: String?): DriveScopeAuthResult {
    val activityContext =
      try {
        activityHost.requireActivityContext()
      } catch (ex: Exception) {
        return DriveScopeAuthResult.Failure(
          ex.message ?: "Foreground Activity context is required for Drive authorization.",
        )
      }

    val client = authorizationClientFactory(activityContext)
    val requestBuilder =
      AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(FinPilotOAuthConstants.DRIVE_APPDATA_SCOPE)))

    if (!accountEmailHint.isNullOrBlank()) {
      requestBuilder.setAccount(Account(accountEmailHint.trim(), GOOGLE_ACCOUNT_TYPE))
    }

    return try {
      val initialResult = client.authorize(requestBuilder.build()).await()
      if (initialResult.hasResolution()) {
        val pendingIntent =
          initialResult.pendingIntent
            ?: return DriveScopeAuthResult.Missing(
              "Drive authorization requires user consent, but no PendingIntent was returned.",
            )
        val resolution = activityHost.launchDriveResolution(pendingIntent)
        if (resolution.isCanceled || !resolution.isOk) {
          return DriveScopeAuthResult.Denied("User cancelled or denied Google Drive AppData consent.")
        }
        val intentData =
          resolution.data
            ?: return DriveScopeAuthResult.Failure(
              "Drive authorization completed without result Intent data.",
            )
        val resolvedResult = client.getAuthorizationResultFromIntent(intentData)
        evaluateAuthorizationResult(resolvedResult)
      } else {
        evaluateAuthorizationResult(initialResult)
      }
    } catch (ex: ApiException) {
      mapApiException(ex)
    } catch (ex: Exception) {
      DriveScopeAuthResult.Failure(ex.message ?: "Unexpected failure during Drive authorization.")
    }
  }

  internal fun evaluateAuthorizationResult(result: AuthorizationResult): DriveScopeAuthResult {
    val grantedScopes = result.grantedScopes.toSet()
    if (grantedScopes.isNotEmpty() && FinPilotOAuthConstants.DRIVE_APPDATA_SCOPE !in grantedScopes) {
      return DriveScopeAuthResult.Missing(
        "Google Drive AppData scope (${FinPilotOAuthConstants.DRIVE_APPDATA_SCOPE}) was not granted.",
      )
    }
    val accessToken = result.accessToken
    if (accessToken.isNullOrBlank()) {
      return DriveScopeAuthResult.Missing("AuthorizationResult did not contain an access token.")
    }
    return DriveScopeAuthResult.Granted(
      accessToken = accessToken,
      grantedScopes =
        if (grantedScopes.isEmpty()) setOf(FinPilotOAuthConstants.DRIVE_APPDATA_SCOPE) else grantedScopes,
    )
  }

  private fun mapApiException(ex: ApiException): DriveScopeAuthResult =
    when (ex.statusCode) {
      CommonStatusCodes.CANCELED ->
        DriveScopeAuthResult.Denied("Drive authorization was cancelled by the user.")
      CommonStatusCodes.NETWORK_ERROR,
      CommonStatusCodes.TIMEOUT ->
        DriveScopeAuthResult.NetworkOrTransientError(
          "Network error occurred while requesting Google Drive authorization.",
        )
      CommonStatusCodes.SIGN_IN_REQUIRED ->
        DriveScopeAuthResult.RevokedOrExpired("Google Drive authorization requires re-authentication.")
      CommonStatusCodes.RESOLUTION_REQUIRED ->
        DriveScopeAuthResult.Missing("Google Drive authorization requires user consent resolution.")
      else ->
        DriveScopeAuthResult.Failure("Drive authorization failed with status code ${ex.statusCode}.")
    }

  companion object {
    private const val GOOGLE_ACCOUNT_TYPE = "com.google"
  }
}
