package com.hungnh06tlu.finpilot.infrastructure.auth

import android.util.Base64
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GoogleIdTokenValidatorTest {

  private val fixedNowSeconds = 1_765_900_000L
  private val validator = GoogleIdTokenValidator(nowEpochSeconds = { fixedNowSeconds })

  @Test
  fun validatesWellFormedGoogleIdTokenAndExtractsClaims() {
    val token =
      buildFakeJwt(
        header = JSONObject().put("alg", "RS256").put("typ", "JWT"),
        payload =
          JSONObject()
            .put("iss", "https://accounts.google.com")
            .put("sub", "sub-user-001")
            .put("aud", "web-client-123.apps.googleusercontent.com")
            .put("exp", fixedNowSeconds + 3600L)
            .put("nonce", "nonce-abc")
            .put("email", "Alice.FinPilot@gmail.com")
            .put("email_verified", true)
            .put("name", "Alice Nguyen"),
      )

    val validated =
      validator.validate(
        rawIdToken = token,
        expectedAudience = "web-client-123.apps.googleusercontent.com",
        expectedNonce = "nonce-abc",
      )

    assertEquals("sub-user-001", validated.subject)
    assertEquals("Alice.FinPilot@gmail.com", validated.email)
    assertTrue(validated.emailVerified)
    assertEquals("Alice Nguyen", validated.displayName)
    assertEquals("nonce-abc", validated.nonce)
  }

  @Test
  fun rejectsMalformedExpiredWrongAudienceWrongNonceAndAlgNoneTokensWithoutLeakingToken() {
    val malformed = assertThrows(InvalidGoogleIdTokenException::class.java) {
      validator.validate("secret.not-a-valid-jwt", expectedAudience = "aud-1")
    }
    assertFalse(malformed.message.orEmpty().contains("secret.not-a-valid-jwt"))

    val algNone =
      buildFakeJwt(
        header = JSONObject().put("alg", "none"),
        payload =
          JSONObject()
            .put("iss", "https://accounts.google.com")
            .put("sub", "sub-1")
            .put("aud", "aud-1")
            .put("exp", fixedNowSeconds + 600L),
      )
    assertThrows(InvalidGoogleIdTokenException::class.java) {
      validator.validate(algNone, expectedAudience = "aud-1")
    }

    val expired =
      buildFakeJwt(
        header = JSONObject().put("alg", "RS256"),
        payload =
          JSONObject()
            .put("iss", "accounts.google.com")
            .put("sub", "sub-1")
            .put("aud", "aud-1")
            .put("exp", fixedNowSeconds - 120L),
      )
    assertThrows(InvalidGoogleIdTokenException::class.java) {
      validator.validate(expired, expectedAudience = "aud-1")
    }

    val wrongAudience =
      buildFakeJwt(
        header = JSONObject().put("alg", "RS256"),
        payload =
          JSONObject()
            .put("iss", "https://accounts.google.com")
            .put("sub", "sub-1")
            .put("aud", "wrong-aud")
            .put("exp", fixedNowSeconds + 600L),
      )
    assertThrows(InvalidGoogleIdTokenException::class.java) {
      validator.validate(wrongAudience, expectedAudience = "expected-aud")
    }

    val wrongNonce =
      buildFakeJwt(
        header = JSONObject().put("alg", "RS256"),
        payload =
          JSONObject()
            .put("iss", "https://accounts.google.com")
            .put("sub", "sub-1")
            .put("aud", "expected-aud")
            .put("exp", fixedNowSeconds + 600L)
            .put("nonce", "wrong-nonce"),
      )
    assertThrows(InvalidGoogleIdTokenException::class.java) {
      validator.validate(wrongNonce, expectedAudience = "expected-aud", expectedNonce = "expected-nonce")
    }
  }

  @Test
  fun preservesUnverifiedEmailFlagAndHandlesMissingOptionalClaims() {
    val token =
      buildFakeJwt(
        header = JSONObject().put("alg", "RS256"),
        payload =
          JSONObject()
            .put("iss", "accounts.google.com")
            .put("sub", "sub-no-email")
            .put("aud", "aud-1")
            .put("exp", fixedNowSeconds + 600L)
            .put("email", "unverified@example.com")
            .put("email_verified", false),
      )

    val validated = validator.validate(token, expectedAudience = "aud-1")
    assertEquals("sub-no-email", validated.subject)
    assertEquals("unverified@example.com", validated.email)
    assertFalse(validated.emailVerified)
    assertNull(validated.displayName)
  }

  companion object {
    fun buildFakeJwt(header: JSONObject, payload: JSONObject, signature: String = "sig-bytes"): String {
      fun encode(raw: ByteArray): String =
        Base64.encodeToString(raw, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

      return listOf(
        encode(header.toString().toByteArray(Charsets.UTF_8)),
        encode(payload.toString().toByteArray(Charsets.UTF_8)),
        encode(signature.toByteArray(Charsets.UTF_8)),
      ).joinToString(".")
    }
  }
}
