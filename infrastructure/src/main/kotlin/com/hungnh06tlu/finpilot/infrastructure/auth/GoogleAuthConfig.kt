package com.hungnh06tlu.finpilot.infrastructure.auth

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Canonical OAuth and verification endpoint constants for FinPilot (`ADR-004`, `DATA_STORAGE_CONTRACT.md` §1).
 */
object FinPilotOAuthConstants {
  const val DRIVE_APPDATA_SCOPE: String = "https://www.googleapis.com/auth/drive.appdata"
  const val DRIVE_ABOUT_USER_URL: String =
    "https://www.googleapis.com/drive/v3/about?fields=user(emailAddress,displayName,permissionId,me)"
  const val GOOGLE_JWKS_URL: String = "https://www.googleapis.com/oauth2/v3/certs"
  const val GOOGLE_API_HOST: String = "www.googleapis.com"
  const val DRIVE_ABOUT_PATH: String = "/drive/v3/about"
  const val GOOGLE_JWKS_PATH: String = "/oauth2/v3/certs"
  const val MAX_CLOCK_SKEW_SECONDS: Long = 300L

  fun validateDriveAboutEndpointUrl(rawUrl: String): HttpUrl =
    validateGoogleHttpsEndpoint(
      rawUrl = rawUrl,
      label = "driveAboutEndpointUrl",
      requiredPath = DRIVE_ABOUT_PATH,
    )

  fun validateGoogleJwksEndpointUrl(rawUrl: String): HttpUrl {
    val parsed =
      validateGoogleHttpsEndpoint(
        rawUrl = rawUrl,
        label = "jwksEndpointUrl",
        requiredPath = GOOGLE_JWKS_PATH,
      )
    require(parsed.encodedQuery == null && parsed.fragment == null) {
      "jwksEndpointUrl must not include unexpected query or fragment parameters."
    }
    return parsed
  }

  private fun validateGoogleHttpsEndpoint(
    rawUrl: String,
    label: String,
    requiredPath: String,
  ): HttpUrl {
    val trimmed = rawUrl.trim()
    require(trimmed.isNotBlank()) { "$label must not be blank." }
    val parsed =
      trimmed.toHttpUrlOrNull()
        ?: throw IllegalArgumentException("$label is not a valid HTTP/HTTPS URL.")
    require(parsed.scheme.equals("https", ignoreCase = true)) {
      "$label must use HTTPS."
    }
    require(parsed.host.equals(GOOGLE_API_HOST, ignoreCase = true)) {
      "$label host must be $GOOGLE_API_HOST."
    }
    require(parsed.port == 443) {
      "$label must use standard HTTPS port 443."
    }
    require(parsed.username.isEmpty() && parsed.password.isEmpty()) {
      "$label must not embed userinfo credentials."
    }
    require(parsed.encodedPath == requiredPath) {
      "$label path must be $requiredPath."
    }
    return parsed
  }
}

/**
 * Runtime configuration for Google Sign-In (Credential Manager), ID token JWKS verification,
 * and Drive identity verification.
 *
 * No OAuth client ID is hardcoded; an unconfigured [serverClientId] causes Sign-In to fail cleanly
 * with an explicit validation error until configured in Google Cloud Console (`P01-004` §5).
 */
data class GoogleAuthConfig(
  val serverClientId: String,
  val filterByAuthorizedAccountsFirst: Boolean = true,
  val driveAboutEndpointUrl: String = FinPilotOAuthConstants.DRIVE_ABOUT_USER_URL,
  val jwksEndpointUrl: String = FinPilotOAuthConstants.GOOGLE_JWKS_URL,
  val clockSkewSeconds: Long = 60L,
) {
  init {
    require(clockSkewSeconds in 0L..FinPilotOAuthConstants.MAX_CLOCK_SKEW_SECONDS) {
      "clockSkewSeconds must be between 0 and ${FinPilotOAuthConstants.MAX_CLOCK_SKEW_SECONDS}, was $clockSkewSeconds."
    }
    FinPilotOAuthConstants.validateDriveAboutEndpointUrl(driveAboutEndpointUrl)
    FinPilotOAuthConstants.validateGoogleJwksEndpointUrl(jwksEndpointUrl)
  }
}
