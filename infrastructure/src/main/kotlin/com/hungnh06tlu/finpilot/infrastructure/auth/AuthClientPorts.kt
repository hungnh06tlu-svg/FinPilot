package com.hungnh06tlu.finpilot.infrastructure.auth

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.hungnh06tlu.finpilot.application.contract.AppResult

/**
 * Infrastructure-level UI host bridge needed by Android Credential Manager (`Activity` context)
 * and Play Services `AuthorizationClient` (`PendingIntent` consent resolution) without exposing
 * Android UI types into `:application` or `:domain` (`ADR-013`–`ADR-017`).
 */
interface AuthActivityHost {
  fun requireActivityContext(): Context

  suspend fun launchDriveResolution(pendingIntent: PendingIntent): DriveResolutionResult
}

data class DriveResolutionResult(
  val isOk: Boolean,
  val isCanceled: Boolean,
  val data: Intent?,
)

sealed interface SignInCredentialResult {
  data class Success(
    val idToken: String,
    val displayNameHint: String? = null,
  ) : SignInCredentialResult

  data class Cancelled(val message: String) : SignInCredentialResult

  data class NoCredential(val message: String) : SignInCredentialResult

  data class NetworkOrTransientError(val message: String) : SignInCredentialResult

  data class Failure(val message: String) : SignInCredentialResult
}

sealed interface DriveScopeAuthResult {
  data class Granted(
    val accessToken: String,
    val grantedScopes: Set<String>,
  ) : DriveScopeAuthResult

  data class Denied(val message: String) : DriveScopeAuthResult

  data class Missing(val message: String) : DriveScopeAuthResult

  data class RevokedOrExpired(val message: String) : DriveScopeAuthResult

  data class NetworkOrTransientError(val message: String) : DriveScopeAuthResult

  data class Failure(val message: String) : DriveScopeAuthResult
}

data class DriveAboutUser(
  val emailAddress: String?,
  val displayName: String?,
  val permissionId: String?,
  val isMe: Boolean = true,
)

sealed interface DriveAboutLookupResult {
  data class Success(val user: DriveAboutUser) : DriveAboutLookupResult

  data class UnauthorizedOrRevoked(
    val httpCode: Int,
    val message: String,
  ) : DriveAboutLookupResult

  data class NetworkOrTransientError(val message: String) : DriveAboutLookupResult

  data class Failure(val message: String) : DriveAboutLookupResult
}

interface CredentialManagerAdapter {
  suspend fun signIn(
    serverClientId: String,
    nonce: String,
    filterByAuthorizedAccountsFirst: Boolean,
  ): SignInCredentialResult

  suspend fun clearSession(): Result<Unit>
}

interface DriveAuthorizationAdapter {
  suspend fun requestDriveAppDataAuthorization(accountEmailHint: String?): DriveScopeAuthResult
}

interface DriveAboutApiClient {
  suspend fun fetchAboutUser(accessToken: String): DriveAboutLookupResult
}

/**
 * Diagnostic logger interface for auth state transitions. Implementations MUST NEVER receive
 * or write raw ID tokens, access tokens, or authorization headers.
 */
fun interface AuthDiagnosticLogger {
  fun logEvent(event: String)
}

object NoOpAuthDiagnosticLogger : AuthDiagnosticLogger {
  override fun logEvent(event: String) = Unit
}

/**
 * Infrastructure-only gate consumed by future Drive transport adapters (`P01-005`).
 * Refuses to release an access token unless Sign-In, `drive.appdata` scope, and
 * `AccountMatchGuard` (`MATCHED`) have all been positively verified.
 */
interface DriveAccessTokenProvider {
  suspend fun requireAuthorizedAccessToken(): AppResult<String>
}
