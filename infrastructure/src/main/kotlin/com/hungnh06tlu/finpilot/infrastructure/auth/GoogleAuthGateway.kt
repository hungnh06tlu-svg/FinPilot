package com.hungnh06tlu.finpilot.infrastructure.auth

import android.util.Base64
import com.hungnh06tlu.finpilot.application.contract.AppError
import com.hungnh06tlu.finpilot.application.contract.AppResult
import com.hungnh06tlu.finpilot.application.contract.AuthFailureReason
import com.hungnh06tlu.finpilot.application.contract.AvailabilityReason
import com.hungnh06tlu.finpilot.application.port.AccountMatchStatus
import com.hungnh06tlu.finpilot.application.port.AuthGateway
import com.hungnh06tlu.finpilot.application.port.AuthSessionSnapshot
import com.hungnh06tlu.finpilot.application.port.AuthenticatedAccount
import com.hungnh06tlu.finpilot.application.port.DriveScopeStatus
import java.security.SecureRandom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Infrastructure implementation of [AuthGateway] and [DriveAccessTokenProvider] combining:
 * - Step A: Credential Manager Google Sign-In (`googleid`) with ID token validation.
 * - Step B: Separate `AuthorizationClient` consent for `https://www.googleapis.com/auth/drive.appdata`.
 * - Mandatory [AccountMatchGuard] via Drive `about.get` before any Drive I/O or cache writes.
 *
 * Security invariants:
 * - Tokens (`idToken`, `accessToken`) are held strictly in volatile process memory inside [state],
 *   never written to disk/Room/DataStore/SharedPreferences, and never passed to [logger].
 * - Sign-out, account switches, and account-match failures wipe the in-memory Drive token and
 *   keep session cache writes blocked.
 */
class GoogleAuthGateway(
  private val config: GoogleAuthConfig,
  private val credentialManagerAdapter: CredentialManagerAdapter,
  private val driveAuthorizationAdapter: DriveAuthorizationAdapter,
  private val driveAboutApiClient: DriveAboutApiClient,
  private val idTokenValidator: GoogleIdTokenValidator = GoogleIdTokenValidator(),
  private val nonceGenerator: () -> String = { generateSecureNonce() },
  private val logger: AuthDiagnosticLogger = NoOpAuthDiagnosticLogger,
) : AuthGateway, DriveAccessTokenProvider {

  private val stateMutex = Mutex()
  private var state = VolatileSessionState()

  override suspend fun getCurrentSession(): AppResult<AuthSessionSnapshot> =
    stateMutex.withLock {
      AppResult.Success(state.toSnapshot())
    }

  override suspend fun requestSignIn(): AppResult<AuthSessionSnapshot> {
    val clientId = config.serverClientId.trim()
    if (clientId.isBlank()) {
      logger.logEvent("signin_failed_missing_server_client_id")
      return AppResult.Failure(
        AppError.ValidationError(
          field = "serverClientId",
          message = "Google OAuth Web Client ID is not configured.",
        ),
      )
    }

    val nonce = nonceGenerator()
    return when (
      val signInResult =
        credentialManagerAdapter.signIn(
          serverClientId = clientId,
          nonce = nonce,
          filterByAuthorizedAccountsFirst = config.filterByAuthorizedAccountsFirst,
        )
    ) {
      is SignInCredentialResult.Success -> {
        val validated =
          try {
            idTokenValidator.validate(
              rawIdToken = signInResult.idToken,
              expectedAudience = clientId,
              expectedNonce = nonce,
              clockSkewSeconds = config.clockSkewSeconds,
            )
          } catch (ex: InvalidGoogleIdTokenException) {
            logger.logEvent("signin_failed_invalid_id_token")
            return AppResult.Failure(
              AppError.ValidationError(
                field = "idToken",
                message = ex.message ?: "Google ID token validation failed.",
              ),
            )
          }

        val account =
          AuthenticatedAccount(
            accountId = validated.subject,
            email = validated.email,
            displayName = validated.displayName ?: signInResult.displayNameHint,
          )

        stateMutex.withLock {
          // Clear any prior Drive token/identity so switching accounts cannot carry old Drive auth.
          state =
            VolatileSessionState(
              signedInAccount = account,
              signedInEmailVerified = validated.emailVerified,
              driveAccessToken = null,
              driveScopeStatus = DriveScopeStatus.MISSING,
              driveAboutUser = null,
              accountMatchStatus = AccountMatchStatus.DRIVE_SCOPE_MISSING,
              sessionCacheWriteBlocked = true,
            )
          logger.logEvent("signin_succeeded")
          AppResult.Success(state.toSnapshot())
        }
      }

      is SignInCredentialResult.Cancelled -> {
        logger.logEvent("signin_cancelled")
        AppResult.Failure(
          AppError.AuthorizationError(
            reason = AuthFailureReason.NOT_SIGNED_IN,
            message = signInResult.message,
          ),
        )
      }

      is SignInCredentialResult.NoCredential -> {
        logger.logEvent("signin_no_credential")
        AppResult.Failure(
          AppError.AuthorizationError(
            reason = AuthFailureReason.NOT_SIGNED_IN,
            message = signInResult.message,
          ),
        )
      }

      is SignInCredentialResult.NetworkOrTransientError -> {
        logger.logEvent("signin_transient_error")
        AppResult.Failure(
          AppError.UnavailableError(
            reason = AvailabilityReason.NETWORK_UNAVAILABLE,
            message = signInResult.message,
          ),
        )
      }

      is SignInCredentialResult.Failure -> {
        logger.logEvent("signin_failed")
        AppResult.Failure(
          AppError.AuthorizationError(
            reason = AuthFailureReason.NOT_SIGNED_IN,
            message = signInResult.message,
          ),
        )
      }
    }
  }

  override suspend fun requestDriveAppDataScope(): AppResult<AuthSessionSnapshot> {
    val currentAccount =
      stateMutex.withLock { state.signedInAccount }
        ?: run {
          logger.logEvent("drive_auth_blocked_not_signed_in")
          return AppResult.Failure(
            AppError.AuthorizationError(
              reason = AuthFailureReason.NOT_SIGNED_IN,
              message = "Sign in with Google before requesting Drive AppData authorization.",
            ),
          )
        }

    // Hinting the signed-in email helps Play Services select the matching Google account when
    // known, while AccountMatchGuard still verifies about.get independently afterward.
    return when (
      val authResult = driveAuthorizationAdapter.requestDriveAppDataAuthorization(currentAccount.email)
    ) {
      is DriveScopeAuthResult.Granted -> {
        if (FinPilotOAuthConstants.DRIVE_APPDATA_SCOPE !in authResult.grantedScopes) {
          stateMutex.withLock {
            state =
              state.copy(
                driveAccessToken = null,
                driveScopeStatus = DriveScopeStatus.MISSING,
                driveAboutUser = null,
                accountMatchStatus = AccountMatchStatus.DRIVE_SCOPE_MISSING,
                sessionCacheWriteBlocked = true,
              )
          }
          logger.logEvent("drive_auth_missing_required_scope")
          return AppResult.Failure(
            AppError.AuthorizationError(
              reason = AuthFailureReason.DRIVE_SCOPE_MISSING,
              message = "Required drive.appdata scope was not granted.",
            ),
          )
        }

        stateMutex.withLock {
          state =
            state.copy(
              driveAccessToken = authResult.accessToken,
              driveScopeStatus = DriveScopeStatus.GRANTED,
              driveAboutUser = null,
              accountMatchStatus = AccountMatchStatus.UNVERIFIED,
              sessionCacheWriteBlocked = true,
            )
        }
        verifyAccountMatch()
      }

      is DriveScopeAuthResult.Denied -> {
        stateMutex.withLock {
          state =
            state.copy(
              driveAccessToken = null,
              driveScopeStatus = DriveScopeStatus.MISSING,
              driveAboutUser = null,
              accountMatchStatus = AccountMatchStatus.DRIVE_SCOPE_MISSING,
              sessionCacheWriteBlocked = true,
            )
        }
        logger.logEvent("drive_auth_denied")
        AppResult.Failure(
          AppError.AuthorizationError(
            reason = AuthFailureReason.DRIVE_SCOPE_MISSING,
            message = authResult.message,
          ),
        )
      }

      is DriveScopeAuthResult.Missing -> {
        stateMutex.withLock {
          state =
            state.copy(
              driveAccessToken = null,
              driveScopeStatus = DriveScopeStatus.MISSING,
              driveAboutUser = null,
              accountMatchStatus = AccountMatchStatus.DRIVE_SCOPE_MISSING,
              sessionCacheWriteBlocked = true,
            )
        }
        logger.logEvent("drive_auth_missing")
        AppResult.Failure(
          AppError.AuthorizationError(
            reason = AuthFailureReason.DRIVE_SCOPE_MISSING,
            message = authResult.message,
          ),
        )
      }

      is DriveScopeAuthResult.RevokedOrExpired -> {
        stateMutex.withLock {
          state =
            state.copy(
              driveAccessToken = null,
              driveScopeStatus = DriveScopeStatus.REVOKED_OR_EXPIRED,
              driveAboutUser = null,
              accountMatchStatus = AccountMatchStatus.DRIVE_SCOPE_MISSING,
              sessionCacheWriteBlocked = true,
            )
        }
        logger.logEvent("drive_auth_revoked_or_expired")
        AppResult.Failure(
          AppError.AuthorizationError(
            reason = AuthFailureReason.SESSION_EXPIRED,
            message = authResult.message,
          ),
        )
      }

      is DriveScopeAuthResult.NetworkOrTransientError -> {
        logger.logEvent("drive_auth_transient_error")
        AppResult.Failure(
          AppError.UnavailableError(
            reason = AvailabilityReason.NETWORK_UNAVAILABLE,
            message = authResult.message,
          ),
        )
      }

      is DriveScopeAuthResult.Failure -> {
        logger.logEvent("drive_auth_failed")
        AppResult.Failure(
          AppError.AuthorizationError(
            reason = AuthFailureReason.DRIVE_SCOPE_MISSING,
            message = authResult.message,
          ),
        )
      }
    }
  }

  override suspend fun verifyAccountMatch(): AppResult<AuthSessionSnapshot> {
    val snapshotBeforeLookup = stateMutex.withLock { state }

    if (snapshotBeforeLookup.signedInAccount == null) {
      val decision =
        AccountMatchGuard.evaluate(
          signedInAccount = null,
          signedInEmailVerified = false,
          driveScopeStatus = DriveScopeStatus.MISSING,
          driveAboutUser = null,
        )
      return stateMutex.withLock {
        state =
          state.copy(
            driveAccessToken = null,
            driveAboutUser = null,
            accountMatchStatus = decision.status,
            sessionCacheWriteBlocked = decision.blockSessionCacheWrites,
          )
        AppResult.Success(state.toSnapshot())
      }
    }

    val accessToken = snapshotBeforeLookup.driveAccessToken
    if (snapshotBeforeLookup.driveScopeStatus != DriveScopeStatus.GRANTED || accessToken.isNullOrBlank()) {
      val decision =
        AccountMatchGuard.evaluate(
          signedInAccount = snapshotBeforeLookup.signedInAccount,
          signedInEmailVerified = snapshotBeforeLookup.signedInEmailVerified,
          driveScopeStatus = snapshotBeforeLookup.driveScopeStatus,
          driveAboutUser = null,
        )
      return stateMutex.withLock {
        state =
          state.copy(
            driveAccessToken = null,
            driveAboutUser = null,
            accountMatchStatus = decision.status,
            sessionCacheWriteBlocked = decision.blockSessionCacheWrites,
          )
        AppResult.Success(state.toSnapshot())
      }
    }

    return when (val aboutLookup = driveAboutApiClient.fetchAboutUser(accessToken)) {
      is DriveAboutLookupResult.Success -> {
        stateMutex.withLock {
          val decision =
            AccountMatchGuard.evaluate(
              signedInAccount = state.signedInAccount,
              signedInEmailVerified = state.signedInEmailVerified,
              driveScopeStatus = state.driveScopeStatus,
              driveAboutUser = aboutLookup.user,
            )
          val keepToken = decision.isDriveIoAllowed
          state =
            state.copy(
              driveAccessToken = if (keepToken) state.driveAccessToken else null,
              driveAboutUser = aboutLookup.user,
              accountMatchStatus = decision.status,
              sessionCacheWriteBlocked = decision.blockSessionCacheWrites,
            )
          logger.logEvent("account_match_${decision.status.name.lowercase()}")
          AppResult.Success(state.toSnapshot())
        }
      }

      is DriveAboutLookupResult.UnauthorizedOrRevoked -> {
        stateMutex.withLock {
          state =
            state.copy(
              driveAccessToken = null,
              driveScopeStatus = DriveScopeStatus.REVOKED_OR_EXPIRED,
              driveAboutUser = null,
              accountMatchStatus = AccountMatchStatus.DRIVE_SCOPE_MISSING,
              sessionCacheWriteBlocked = true,
            )
        }
        logger.logEvent("drive_about_unauthorized_revoked")
        AppResult.Failure(
          AppError.AuthorizationError(
            reason = AuthFailureReason.SESSION_EXPIRED,
            message = aboutLookup.message,
          ),
        )
      }

      is DriveAboutLookupResult.NetworkOrTransientError -> {
        stateMutex.withLock {
          state =
            state.copy(
              driveAboutUser = null,
              accountMatchStatus = AccountMatchStatus.UNVERIFIED,
              sessionCacheWriteBlocked = true,
            )
        }
        logger.logEvent("drive_about_network_error")
        AppResult.Failure(
          AppError.UnavailableError(
            reason = AvailabilityReason.NETWORK_UNAVAILABLE,
            message = aboutLookup.message,
          ),
        )
      }

      is DriveAboutLookupResult.Failure -> {
        stateMutex.withLock {
          state =
            state.copy(
              driveAccessToken = null,
              driveAboutUser = null,
              accountMatchStatus = AccountMatchStatus.UNVERIFIED,
              sessionCacheWriteBlocked = true,
            )
        }
        logger.logEvent("drive_about_failure")
        AppResult.Failure(
          AppError.UnexpectedError(
            message = aboutLookup.message,
          ),
        )
      }
    }
  }

  override suspend fun signOut(): AppResult<Unit> {
    val clearResult =
      try {
        credentialManagerAdapter.clearSession()
      } catch (ex: CancellationException) {
        withContext(NonCancellable) {
          stateMutex.withLock {
            state = VolatileSessionState()
          }
        }
        throw ex
      } catch (ex: Exception) {
        Result.failure(ex)
      }
    stateMutex.withLock {
      state = VolatileSessionState()
    }
    return if (clearResult.isSuccess) {
      logger.logEvent("signout_completed")
      AppResult.Success(Unit)
    } else {
      logger.logEvent("signout_credential_clear_failed")
      AppResult.Failure(
        AppError.UnexpectedError(
          code = "CREDENTIAL_CLEAR_FAILED",
          message = "Local FinPilot session was cleared, but Credential Manager session cleanup failed.",
        ),
      )
    }
  }

  override suspend fun requireAuthorizedAccessToken(): AppResult<String> =
    stateMutex.withLock {
      val current = state
      val snapshot = current.toSnapshot()
      if (current.signedInAccount == null) {
        return@withLock AppResult.Failure(
          AppError.AuthorizationError(
            reason = AuthFailureReason.NOT_SIGNED_IN,
            message = "Drive I/O blocked: user is not signed in.",
          ),
        )
      }
      if (current.driveScopeStatus == DriveScopeStatus.REVOKED_OR_EXPIRED) {
        return@withLock AppResult.Failure(
          AppError.AuthorizationError(
            reason = AuthFailureReason.SESSION_EXPIRED,
            message = "Drive I/O blocked: Drive authorization was revoked or expired.",
          ),
        )
      }
      if (current.driveScopeStatus != DriveScopeStatus.GRANTED) {
        return@withLock AppResult.Failure(
          AppError.AuthorizationError(
            reason = AuthFailureReason.DRIVE_SCOPE_MISSING,
            message = "Drive I/O blocked: drive.appdata permission has not been granted.",
          ),
        )
      }
      when (current.accountMatchStatus) {
        AccountMatchStatus.MISMATCH ->
          return@withLock AppResult.Failure(
            AppError.AuthorizationError(
              reason = AuthFailureReason.ACCOUNT_MISMATCH,
              message = "Drive I/O blocked: Drive account does not match signed-in Google account.",
            ),
          )
        AccountMatchStatus.UNVERIFIED,
        AccountMatchStatus.NOT_SIGNED_IN,
        AccountMatchStatus.DRIVE_SCOPE_MISSING ->
          return@withLock AppResult.Failure(
            AppError.AuthorizationError(
              reason = AuthFailureReason.ACCOUNT_MISMATCH,
              message = "Drive I/O blocked: account identity match has not been verified.",
            ),
          )
        AccountMatchStatus.MATCHED -> Unit
      }
      val token = current.driveAccessToken
      if (!snapshot.isReadyForDriveIo || token.isNullOrBlank()) {
        return@withLock AppResult.Failure(
          AppError.AuthorizationError(
            reason = AuthFailureReason.ACCOUNT_MISMATCH,
            message = "Drive I/O blocked: verified Drive session token is unavailable.",
          ),
        )
      }
      AppResult.Success(token)
    }

  suspend fun isSessionCacheWriteBlocked(): Boolean =
    stateMutex.withLock { state.sessionCacheWriteBlocked }

  private data class VolatileSessionState(
    val signedInAccount: AuthenticatedAccount? = null,
    val signedInEmailVerified: Boolean = false,
    val driveAccessToken: String? = null,
    val driveScopeStatus: DriveScopeStatus = DriveScopeStatus.MISSING,
    val driveAboutUser: DriveAboutUser? = null,
    val accountMatchStatus: AccountMatchStatus = AccountMatchStatus.NOT_SIGNED_IN,
    val sessionCacheWriteBlocked: Boolean = true,
  ) {
    fun toSnapshot(): AuthSessionSnapshot =
      AuthSessionSnapshot(
        signedInAccount = signedInAccount,
        driveScopeStatus = driveScopeStatus,
        driveAccountId = driveAboutUser?.permissionId,
        accountMatchStatus = accountMatchStatus,
        driveAccountEmail = driveAboutUser?.emailAddress,
      )
  }

  companion object {
    fun generateSecureNonce(byteLength: Int = 32): String {
      val randomBytes = ByteArray(byteLength)
      SecureRandom().nextBytes(randomBytes)
      return Base64.encodeToString(randomBytes, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
    }
  }
}
