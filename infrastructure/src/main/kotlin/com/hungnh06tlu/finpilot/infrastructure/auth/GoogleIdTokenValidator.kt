package com.hungnh06tlu.finpilot.infrastructure.auth

import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.crypto.RSASSAVerifier
import com.nimbusds.jose.jwk.KeyOperation
import com.nimbusds.jose.jwk.KeyUse
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.SignedJWT
import java.text.ParseException
import java.util.Date

data class ValidatedGoogleIdToken(
  val subject: String,
  val email: String?,
  val emailVerified: Boolean,
  val displayName: String?,
  val issuer: String,
  val audience: String,
  val issuedAtEpochSeconds: Long,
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
 * Cryptographically verifies Google ID tokens (RS256 over JWKS from
 * `https://www.googleapis.com/oauth2/v3/certs`) and strictly validates OpenID Connect claims
 * only AFTER signature verification succeeds.
 *
 * Security invariants:
 * - Parses strictly 3-segment JWS (`SignedJWT.parse`), rejecting malformed/plain/encrypted tokens.
 * - Pins `alg == RS256`; rejects `none`, `HS256`, and all non-RS256 algorithms.
 * - Rejects embedded header `jwk`, `jku`, `x5u`, and non-empty `crit` headers.
 * - Requires non-blank `kid` and verifies RS256 signature against Google's JWKS before trusting any claim.
 * - Validates `iss`, `aud` (+ `azp` for multi-audience), `exp`, `iat`, optional `nbf`, `sub`,
 *   `nonce`, and `email` / `email_verified`.
 */
class GoogleIdTokenValidator(
  private val jwksProvider: GoogleJwksProvider = OkHttpGoogleJwksProvider(),
  private val nowEpochSeconds: () -> Long = { System.currentTimeMillis() / 1000L },
) {

  suspend fun validate(
    rawIdToken: String,
    expectedAudience: String?,
    expectedNonce: String? = null,
    clockSkewSeconds: Long = 60L,
  ): ValidatedGoogleIdToken {
    if (clockSkewSeconds !in 0L..FinPilotOAuthConstants.MAX_CLOCK_SKEW_SECONDS) {
      throw InvalidGoogleIdTokenException("Configured clock skew allowance is out of range.")
    }
    val requiredAudience = expectedAudience?.trim()
    if (requiredAudience.isNullOrBlank()) {
      throw InvalidGoogleIdTokenException("Expected Google OAuth client ID audience is missing.")
    }
    if (rawIdToken.isBlank()) {
      throw InvalidGoogleIdTokenException("Google ID token is blank.")
    }
    val segments = rawIdToken.split('.')
    if (segments.size != 3 || segments.any { it.isBlank() }) {
      throw InvalidGoogleIdTokenException("Google ID token does not have a valid 3-part JWT structure.")
    }

    val signedJwt =
      try {
        SignedJWT.parse(rawIdToken)
      } catch (ex: ParseException) {
        throw InvalidGoogleIdTokenException("Google ID token could not be parsed as a signed JWT.", ex)
      }

    val header = signedJwt.header
    if (header.algorithm != JWSAlgorithm.RS256) {
      throw InvalidGoogleIdTokenException("Google ID token header must use RS256 signature algorithm.")
    }
    if (!header.criticalParams.isNullOrEmpty()) {
      throw InvalidGoogleIdTokenException("Google ID token header contains unsupported critical parameters.")
    }
    if (header.getJWK() != null || header.getJWKURL() != null || header.getX509CertURL() != null) {
      throw InvalidGoogleIdTokenException("Google ID token header contains disallowed inline key reference.")
    }
    val kid = header.keyID?.trim()
    if (kid.isNullOrBlank()) {
      throw InvalidGoogleIdTokenException("Google ID token header is missing required 'kid'.")
    }

    val rsaKey =
      when (val resolution = jwksProvider.resolvePublicRsaKey(kid)) {
        is JwksKeyResolution.Found -> resolution.rsaKey
        is JwksKeyResolution.Failed ->
          throw InvalidGoogleIdTokenException(resolution.reason, resolution.cause)
      }

    if ((rsaKey.keyUse != null && rsaKey.keyUse != KeyUse.SIGNATURE) ||
      (rsaKey.algorithm != null && rsaKey.algorithm != JWSAlgorithm.RS256) ||
      (!rsaKey.keyOperations.isNullOrEmpty() && KeyOperation.VERIFY !in rsaKey.keyOperations)
    ) {
      throw InvalidGoogleIdTokenException("Selected Google JWK is not valid for RS256 signature verification.")
    }

    val signatureValid =
      try {
        val verifier = RSASSAVerifier(rsaKey)
        signedJwt.verify(verifier)
      } catch (ex: Exception) {
        throw InvalidGoogleIdTokenException("Google ID token RS256 signature verification failed.", ex)
      }
    if (!signatureValid) {
      throw InvalidGoogleIdTokenException("Google ID token RS256 signature is invalid.")
    }

    // Claims are accessed and trusted ONLY after cryptographic RS256 signature verification succeeds.
    val claims: JWTClaimsSet =
      try {
        signedJwt.jwtClaimsSet
      } catch (ex: Exception) {
        throw InvalidGoogleIdTokenException("Google ID token payload is not a valid JWT claims set.", ex)
      }

    val issuer = claims.issuer?.trim().orEmpty()
    if (issuer !in ALLOWED_ISSUERS) {
      throw InvalidGoogleIdTokenException("Google ID token issuer is invalid.")
    }

    val subject = claims.subject?.trim().orEmpty()
    if (subject.isBlank()) {
      throw InvalidGoogleIdTokenException("Google ID token is missing required 'sub' claim.")
    }

    val audiences = claims.audience.orEmpty().map { it.trim() }.filter { it.isNotBlank() }
    if (audiences.isEmpty()) {
      throw InvalidGoogleIdTokenException("Google ID token is missing required 'aud' claim.")
    }
    if (requiredAudience !in audiences) {
      throw InvalidGoogleIdTokenException("Google ID token audience does not match configured client ID.")
    }
    if (audiences.size > 1) {
      val azp = readOptionalStringClaim(claims, "azp")
      if (azp != requiredAudience) {
        throw InvalidGoogleIdTokenException("Google ID token multi-audience 'azp' does not match configured client ID.")
      }
    }

    val currentTimeSeconds = nowEpochSeconds()

    val expDate: Date =
      claims.expirationTime
        ?: throw InvalidGoogleIdTokenException("Google ID token is missing required 'exp' claim.")
    val expSeconds = expDate.time / 1000L
    if (expSeconds <= 0L) {
      throw InvalidGoogleIdTokenException("Google ID token 'exp' claim is invalid.")
    }
    if (expSeconds + clockSkewSeconds <= currentTimeSeconds) {
      throw InvalidGoogleIdTokenException("Google ID token is expired.")
    }

    val iatDate: Date =
      claims.issueTime
        ?: throw InvalidGoogleIdTokenException("Google ID token is missing required 'iat' claim.")
    val iatSeconds = iatDate.time / 1000L
    if (iatSeconds <= 0L) {
      throw InvalidGoogleIdTokenException("Google ID token 'iat' claim is invalid.")
    }
    if (iatSeconds - clockSkewSeconds > currentTimeSeconds) {
      throw InvalidGoogleIdTokenException("Google ID token 'iat' claim is in the future.")
    }
    if (iatSeconds > expSeconds) {
      throw InvalidGoogleIdTokenException("Google ID token 'iat' claim exceeds expiration time.")
    }

    val nbfDate = claims.notBeforeTime
    if (nbfDate != null) {
      val nbfSeconds = nbfDate.time / 1000L
      if (nbfSeconds <= 0L) {
        throw InvalidGoogleIdTokenException("Google ID token 'nbf' claim is invalid.")
      }
      if (nbfSeconds - clockSkewSeconds > currentTimeSeconds) {
        throw InvalidGoogleIdTokenException("Google ID token is not valid yet ('nbf').")
      }
      if (nbfSeconds > expSeconds) {
        throw InvalidGoogleIdTokenException("Google ID token 'nbf' claim exceeds expiration time.")
      }
    }

    val tokenNonce = readOptionalStringClaim(claims, "nonce")
    if (expectedNonce != null) {
      if (expectedNonce.isBlank() || tokenNonce != expectedNonce.trim()) {
        throw InvalidGoogleIdTokenException("Google ID token nonce mismatch.")
      }
    }

    val rawEmail = readOptionalStringClaim(claims, "email")
    if (rawEmail != null && !isValidEmailFormat(rawEmail)) {
      throw InvalidGoogleIdTokenException("Google ID token 'email' claim format is invalid.")
    }

    val emailVerified = parseEmailVerifiedClaim(claims)
    if (emailVerified && rawEmail == null) {
      throw InvalidGoogleIdTokenException("Google ID token reports verified email without an email claim.")
    }

    val displayName = readOptionalStringClaim(claims, "name")

    return ValidatedGoogleIdToken(
      subject = subject,
      email = rawEmail,
      emailVerified = emailVerified,
      displayName = displayName,
      issuer = issuer,
      audience = requiredAudience,
      issuedAtEpochSeconds = iatSeconds,
      expiresAtEpochSeconds = expSeconds,
      nonce = tokenNonce,
    )
  }

  private fun readOptionalStringClaim(claims: JWTClaimsSet, key: String): String? {
    val raw = claims.getClaim(key) ?: return null
    if (raw !is String) {
      throw InvalidGoogleIdTokenException("Google ID token '$key' claim must be a string.")
    }
    return raw.trim().ifBlank { null }
  }

  private fun parseEmailVerifiedClaim(claims: JWTClaimsSet): Boolean {
    val raw = claims.getClaim("email_verified") ?: return false
    return when (raw) {
      is Boolean -> raw
      is String ->
        when {
          raw.equals("true", ignoreCase = true) -> true
          raw.equals("false", ignoreCase = true) -> false
          else ->
            throw InvalidGoogleIdTokenException("Google ID token 'email_verified' claim is invalid.")
        }
      else ->
        throw InvalidGoogleIdTokenException("Google ID token 'email_verified' claim has invalid type.")
    }
  }

  private fun isValidEmailFormat(email: String): Boolean {
    if (email.length > 320 || email.any { it.isWhitespace() || it.isISOControl() }) {
      return false
    }
    val atIndex = email.indexOf('@')
    if (atIndex <= 0 || atIndex != email.lastIndexOf('@') || atIndex == email.lastIndex) {
      return false
    }
    val domain = email.substring(atIndex + 1)
    return domain.contains('.') && !domain.startsWith('.') && !domain.endsWith('.')
  }

  companion object {
    private val ALLOWED_ISSUERS = setOf("https://accounts.google.com", "accounts.google.com")
  }
}
