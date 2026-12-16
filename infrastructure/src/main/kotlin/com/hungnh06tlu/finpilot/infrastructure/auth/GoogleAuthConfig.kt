package com.hungnh06tlu.finpilot.infrastructure.auth

/**
 * Canonical OAuth constants for FinPilot (`ADR-004`, `DATA_STORAGE_CONTRACT.md` §1).
 */
object FinPilotOAuthConstants {
  const val DRIVE_APPDATA_SCOPE: String = "https://www.googleapis.com/auth/drive.appdata"
  const val DRIVE_ABOUT_USER_URL: String =
    "https://www.googleapis.com/drive/v3/about?fields=user(emailAddress,displayName,permissionId,me)"
}

/**
 * Runtime configuration for Google Sign-In (Credential Manager) and Drive identity verification.
 *
 * No OAuth client ID is hardcoded; an unconfigured [serverClientId] causes Sign-In to fail cleanly
 * with an explicit validation error until configured in Google Cloud Console (`P01-004` §5).
 */
data class GoogleAuthConfig(
  val serverClientId: String,
  val filterByAuthorizedAccountsFirst: Boolean = true,
  val driveAboutEndpointUrl: String = FinPilotOAuthConstants.DRIVE_ABOUT_USER_URL,
  val clockSkewSeconds: Long = 60L,
) {
  init {
    require(clockSkewSeconds >= 0L) { "clockSkewSeconds must be non-negative, was $clockSkewSeconds." }
    require(driveAboutEndpointUrl.isNotBlank()) { "driveAboutEndpointUrl must not be blank." }
  }
}
