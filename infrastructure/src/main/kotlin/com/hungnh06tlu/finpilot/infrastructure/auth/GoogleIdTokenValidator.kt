package com.hungnh06tlu.finpilot.infrastructure.auth

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject

data class ValidatedGoogleIdToken(
  val subject: String,
  val email: String?,
  val emailVerified: Boolean,
  val displayName: String?,
  val issuer: String,
  val audience: String,
  val expiresAtEpochSeconds: Long,
  val nonce: String?,
)

/**
 * Validation failure for a Google ID token JWT.
 *
 * Security rule: error messages MUST NEVER include raw JWT segments or secret token contents.
 */
class InvalidGoogleIdTokenException(message: String, cause: Throwable? = null) :
  IllegalArgumentException(message, cause)

/**
 * Validates Google ID token JWT structure and OpenID Connect claims (`sub`, `iss`, `aud`, `exp`,
 * `nonce`, `email`, `email_verified`, `name`) on-device.
 *
 * Limitations:
 * - Validates JWT format, non-`none` signature algorithm header, issuer, audience, expiration,
 *   and nonce binding.
 * - Full cryptographic JWK RS256 signature verification against Google's public certs is not
 *   performed locally in offline/zero-backend mode and relies on Android Credential Manager /
 *   Google Play Services issuing the token unless an online JWKS verifier is added later.
 */
class GoogleIdTokenValidator(
  private val nowEpochSeconds: () -> Long = { System.currentTimeMillis() / 1000L },
) {

  fun validate(
    rawIdToken: String,
    expectedAudience: String?,
    expectedNonce: String? = null,
    clockSkewSeconds: Long = 60L,
  ): ValidatedGoogleIdToken {
    if (rawIdToken.isBlank()) {
      throw InvalidGoogleIdTokenException("Google ID token is blank.")
    }
    val segments = rawIdToken.split('.')
    if (segments.size != 3 || segments.any { it.isBlank() }) {
      throw InvalidGoogleIdTokenException("Google ID token does not have a valid 3-part JWT structure.")
    }

    val headerJson = decodeJsonSegment(segments[0], "header")
    val alg = headerJson.optString("alg", "").trim()
    if (alg.isBlank() || alg.equals("none", ignoreCase = true)) {
      throw InvalidGoogleIdTokenException("Google ID token header uses an unsupported signature algorithm.")
    }

    val payloadJson = decodeJsonSegment(segments[1], "payload")

    val issuer = payloadJson.optString("iss", "").trim()
    if (issuer !in ALLOWED_ISSUERS) {
      throw InvalidGoogleIdTokenException("Google ID token issuer is invalid.")
    }

    val subject = payloadJson.optString("sub", "").trim()
    if (subject.isBlank()) {
      throw InvalidGoogleIdTokenException("Google ID token is missing required 'sub' claim.")
    }

    val audience = extractPrimaryAudience(payloadJson)
    if (audience.isBlank()) {
      throw InvalidGoogleIdTokenException("Google ID token is missing required 'aud' claim.")
    }
    if (!expectedAudience.isNullOrBlank() && audience != expectedAudience.trim()) {
      throw InvalidGoogleIdTokenException("Google ID token audience does not match configured client ID.")
    }

    if (!payloadJson.has("exp")) {
      throw InvalidGoogleIdTokenException("Google ID token is missing required 'exp' claim.")
    }
    val expSeconds = payloadJson.optLong("exp", -1L)
    if (expSeconds <= 0L) {
      throw InvalidGoogleIdTokenException("Google ID token 'exp' claim is invalid.")
    }
    val currentTimeSeconds = nowEpochSeconds()
    if (expSeconds + clockSkewSeconds <= currentTimeSeconds) {
      throw InvalidGoogleIdTokenException("Google ID token is expired.")
    }

    val tokenNonce = payloadJson.optString("nonce", "").trim().ifBlank { null }
    if (expectedNonce != null && tokenNonce != expectedNonce) {
      throw InvalidGoogleIdTokenException("Google ID token nonce mismatch.")
    }

    val rawEmail = payloadJson.optString("email", "").trim().ifBlank { null }
    val emailVerified = parseBooleanClaim(payloadJson, "email_verified")
    val displayName = payloadJson.optString("name", "").trim().ifBlank { null }

    return ValidatedGoogleIdToken(
      subject = subject,
      email = rawEmail,
      emailVerified = emailVerified,
      displayName = displayName,
      issuer = issuer,
      audience = audience,
      expiresAtEpochSeconds = expSeconds,
      nonce = tokenNonce,
    )
  }

  private fun decodeJsonSegment(segment: String, label: String): JSONObject {
    val decodedBytes =
      try {
        Base64.decode(segment, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
      } catch (ex: IllegalArgumentException) {
        throw InvalidGoogleIdTokenException("Google ID token $label is not valid Base64URL.", ex)
      }
    return try {
      JSONObject(String(decodedBytes, Charsets.UTF_8))
    } catch (ex: Exception) {
      throw InvalidGoogleIdTokenException("Google ID token $label is not valid JSON.", ex)
    }
  }

  private fun extractPrimaryAudience(payloadJson: JSONObject): String {
    val audValue = payloadJson.opt("aud") ?: return ""
    return when (audValue) {
      is String -> audValue.trim()
      is JSONArray -> if (audValue.length() > 0) audValue.optString(0, "").trim() else ""
      else -> ""
    }
  }

  private fun parseBooleanClaim(payloadJson: JSONObject, key: String): Boolean {
    if (!payloadJson.has(key)) return false
    val raw = payloadJson.opt(key) ?: return false
    return when (raw) {
      is Boolean -> raw
      is String -> raw.equals("true", ignoreCase = true)
      else -> false
    }
  }

  companion object {
    private val ALLOWED_ISSUERS = setOf("https://accounts.google.com", "accounts.google.com")
  }
}
