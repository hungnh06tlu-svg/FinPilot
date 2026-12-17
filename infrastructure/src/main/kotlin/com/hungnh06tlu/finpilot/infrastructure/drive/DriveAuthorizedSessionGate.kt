package com.hungnh06tlu.finpilot.infrastructure.drive

import com.hungnh06tlu.finpilot.application.contract.AppError
import com.hungnh06tlu.finpilot.application.contract.AppResult
import com.hungnh06tlu.finpilot.application.contract.AuthFailureReason
import com.hungnh06tlu.finpilot.application.port.AccountMatchStatus
import com.hungnh06tlu.finpilot.application.port.AuthGateway
import com.hungnh06tlu.finpilot.application.port.DriveScopeStatus
import com.hungnh06tlu.finpilot.infrastructure.auth.DriveAccessTokenProvider
import com.hungnh06tlu.finpilot.infrastructure.auth.GoogleAuthGateway

/**
 * Verified volatile authorization context for a single Drive `AppDataFolder` operation (`P01-005`).
 * Never persisted to disk or logged.
 */
internal data class AuthorizedDriveContext(
  val accessToken: String,
  val ownerAccountId: String,
  val signedInEmail: String,
)

/**
 * Enforces all mandatory pre-operation authentication and account-match checks (`P01-004` / `P01-005`):
 * 1. User is signed in (`signedInAccount != null` with non-blank `accountId`).
 * 2. Separate `drive.appdata` OAuth scope is `GRANTED`.
 * 3. Signed-in account identity (including verified email) is present.
 * 4. Drive account identity (`about.get`) is present.
 * 5. `AccountMatchStatus == MATCHED` and `AuthSessionSnapshot.isReadyForDriveIo == true`.
 * 6. Fail closed on any missing/mismatched/unverified check before touching Drive API.
 * 7. Obtain a valid volatile access token from [DriveAccessTokenProvider].
 */
internal class DriveAuthorizedSessionGate(
  private val authGateway: AuthGateway,
  private val accessTokenProvider: DriveAccessTokenProvider,
) {
  constructor(googleAuthGateway: GoogleAuthGateway) : this(
    authGateway = googleAuthGateway,
    accessTokenProvider = googleAuthGateway,
  )

  suspend fun authorizeDriveOperation(): AppResult<AuthorizedDriveContext> {
    val sessionResult = authGateway.getCurrentSession()
    val snapshot =
      when (sessionResult) {
        is AppResult.Success -> sessionResult.data
        is AppResult.Failure -> return sessionResult
      }

    val signedIn =
      snapshot.signedInAccount
        ?: return AppResult.Failure(
          AppError.AuthorizationError(
            reason = AuthFailureReason.NOT_SIGNED_IN,
            message = "Drive AppData operation blocked: user is not signed in.",
          ),
        )

    when (snapshot.driveScopeStatus) {
      DriveScopeStatus.MISSING ->
        return AppResult.Failure(
          AppError.AuthorizationError(
            reason = AuthFailureReason.DRIVE_SCOPE_MISSING,
            message = "Drive AppData operation blocked: drive.appdata permission has not been granted.",
          ),
        )
      DriveScopeStatus.REVOKED_OR_EXPIRED ->
        return AppResult.Failure(
          AppError.AuthorizationError(
            reason = AuthFailureReason.SESSION_EXPIRED,
            message = "Drive AppData operation blocked: Drive authorization was revoked or expired.",
          ),
        )
      DriveScopeStatus.GRANTED -> Unit
    }

    val signedInEmail = signedIn.email?.trim()?.ifBlank { null }
    if (signedInEmail == null) {
      return AppResult.Failure(
        AppError.AuthorizationError(
          reason = AuthFailureReason.ACCOUNT_MISMATCH,
          message = "Drive AppData operation blocked: signed-in Google account email is missing or unverified.",
        ),
      )
    }

    val hasDriveIdentity =
      !snapshot.driveAccountEmail.isNullOrBlank() || !snapshot.driveAccountId.isNullOrBlank()
    if (!hasDriveIdentity ||
      snapshot.accountMatchStatus != AccountMatchStatus.MATCHED ||
      !snapshot.isReadyForDriveIo
    ) {
      return AppResult.Failure(
        AppError.AuthorizationError(
          reason = AuthFailureReason.ACCOUNT_MISMATCH,
          message = "Drive AppData operation blocked: Drive account identity does not match signed-in account or is unverified.",
        ),
      )
    }

    val tokenResult = accessTokenProvider.requireAuthorizedAccessToken()
    val accessToken =
      when (tokenResult) {
        is AppResult.Success -> tokenResult.data
        is AppResult.Failure -> return tokenResult
      }

    if (accessToken.isBlank()) {
      return AppResult.Failure(
        AppError.AuthorizationError(
          reason = AuthFailureReason.SESSION_EXPIRED,
          message = "Drive AppData operation blocked: valid Drive access token is unavailable.",
        ),
      )
    }

    return AppResult.Success(
      AuthorizedDriveContext(
        accessToken = accessToken,
        ownerAccountId = signedIn.accountId,
        signedInEmail = signedInEmail,
      ),
    )
  }
}
