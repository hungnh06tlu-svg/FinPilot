package com.hungnh06tlu.finpilot.infrastructure.auth

import com.hungnh06tlu.finpilot.application.port.AccountMatchStatus
import com.hungnh06tlu.finpilot.application.port.AuthenticatedAccount
import com.hungnh06tlu.finpilot.application.port.DriveScopeStatus
import java.util.Locale

data class AccountMatchDecision(
  val status: AccountMatchStatus,
  val isDriveIoAllowed: Boolean,
  val blockSessionCacheWrites: Boolean,
  val reason: String,
)

/**
 * Mandatory account-matching guard (`ADR-004`, `DRIVE_SYNC_RULES.md` §1).
 *
 * Identity comparison method and limitations:
 * - Google ID tokens identify users by OpenID `sub` (`AuthenticatedAccount.accountId`) plus
 *   verified `email` (`email_verified == true`), whereas Google Drive `about.get` returns
 *   `user.emailAddress` and Drive `user.permissionId` (NOT `sub`).
 * - This guard NEVER compares ID-token `sub` against Drive `permissionId`, as they belong to
 *   different Google identifier namespaces and are not interchangeable.
 * - Instead, it compares the canonicalized (`trim().lowercase(Locale.ROOT)`) verified Google
 *   Sign-In email against `driveAboutUser.emailAddress`.
 * - Limitation: if `email_verified` is false, either email is absent/blank, or `about.get`
 *   identity cannot be fetched, the guard NEVER assumes a match; it returns [AccountMatchStatus.UNVERIFIED],
 *   blocks Drive I/O, and blocks session cache writes.
 */
object AccountMatchGuard {

  fun evaluate(
    signedInAccount: AuthenticatedAccount?,
    signedInEmailVerified: Boolean,
    driveScopeStatus: DriveScopeStatus,
    driveAboutUser: DriveAboutUser?,
  ): AccountMatchDecision {
    if (signedInAccount == null) {
      return AccountMatchDecision(
        status = AccountMatchStatus.NOT_SIGNED_IN,
        isDriveIoAllowed = false,
        blockSessionCacheWrites = true,
        reason = "No Google account is currently signed in.",
      )
    }

    if (driveScopeStatus != DriveScopeStatus.GRANTED) {
      return AccountMatchDecision(
        status = AccountMatchStatus.DRIVE_SCOPE_MISSING,
        isDriveIoAllowed = false,
        blockSessionCacheWrites = true,
        reason = "Separate drive.appdata authorization has not been granted or is expired/revoked.",
      )
    }

    if (driveAboutUser == null) {
      return AccountMatchDecision(
        status = AccountMatchStatus.UNVERIFIED,
        isDriveIoAllowed = false,
        blockSessionCacheWrites = true,
        reason = "Drive account identity has not been verified via about.get.",
      )
    }

    if (!signedInEmailVerified) {
      return AccountMatchDecision(
        status = AccountMatchStatus.UNVERIFIED,
        isDriveIoAllowed = false,
        blockSessionCacheWrites = true,
        reason = "Signed-in Google ID token email is not verified (email_verified != true).",
      )
    }

    val normalizedSignedInEmail = normalizeEmail(signedInAccount.email)
    val normalizedDriveEmail = normalizeEmail(driveAboutUser.emailAddress)
    if (normalizedSignedInEmail == null || normalizedDriveEmail == null) {
      return AccountMatchDecision(
        status = AccountMatchStatus.UNVERIFIED,
        isDriveIoAllowed = false,
        blockSessionCacheWrites = true,
        reason = "Unable to verify account match because verified email is missing from Sign-In or Drive about.get.",
      )
    }

    return if (normalizedSignedInEmail == normalizedDriveEmail) {
      AccountMatchDecision(
        status = AccountMatchStatus.MATCHED,
        isDriveIoAllowed = true,
        blockSessionCacheWrites = false,
        reason = "Verified Google Sign-In email matches Drive about.get user email.",
      )
    } else {
      AccountMatchDecision(
        status = AccountMatchStatus.MISMATCH,
        isDriveIoAllowed = false,
        blockSessionCacheWrites = true,
        reason = "Drive-authorized Google account does not match the signed-in Google account.",
      )
    }
  }

  internal fun normalizeEmail(email: String?): String? =
    email?.trim()?.lowercase(Locale.ROOT)?.ifBlank { null }
}
