package com.hungnh06tlu.finpilot.infrastructure.auth

import android.util.Base64
import com.nimbusds.jose.JOSEObjectType
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSHeader
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.KeyOperation
import com.nimbusds.jose.jwk.KeyUse
import com.nimbusds.jose.jwk.RSAKey
import com.nimbusds.jwt.JWTClaimsSet
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.Date
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GoogleIdTokenValidatorTest {

  private val fixedNowSeconds = 1_765_900_000L
  private val primaryKey = TestGoogleRsaKeyFixtures.generateRsaKey("kid-primary")
  private val secondaryKey = TestGoogleRsaKeyFixtures.generateRsaKey("kid-secondary")
  private val wrongKey = TestGoogleRsaKeyFixtures.generateRsaKey("kid-primary")
  private val defaultClientId = "web-client-123.apps.googleusercontent.com"

  @Test
  fun validRs256TokenWithMatchingJwksKidAndValidClaimsSucceeds() = runTest {
    val validator = createValidatorWithStaticJwks(primaryKey.publicJwk(), secondaryKey.publicJwk())

    val token1 =
      TestGoogleRsaKeyFixtures.signRs256Jwt(
        signingKey = primaryKey,
        claims =
          TestGoogleRsaKeyFixtures.googleClaims(
            nowSeconds = fixedNowSeconds,
            issuer = "https://accounts.google.com",
            audience = defaultClientId,
            notBeforeSeconds = fixedNowSeconds - 10L,
            nonce = "nonce-abc",
          ),
      )

    val validated1 =
      validator.validate(
        rawIdToken = token1,
        expectedAudience = defaultClientId,
        expectedNonce = "nonce-abc",
      )

    assertEquals("sub-user-001", validated1.subject)
    assertEquals("Alice.FinPilot@gmail.com", validated1.email)
    assertTrue(validated1.emailVerified)
    assertEquals("Alice Nguyen", validated1.displayName)
    assertEquals("nonce-abc", validated1.nonce)
    assertEquals("https://accounts.google.com", validated1.issuer)
    assertEquals(defaultClientId, validated1.audience)

    // Verify secondary kid selection and bare "accounts.google.com" issuer plus unverified email flag.
    val token2 =
      TestGoogleRsaKeyFixtures.signRs256Jwt(
        signingKey = secondaryKey,
        claims =
          TestGoogleRsaKeyFixtures.googleClaims(
            nowSeconds = fixedNowSeconds,
            issuer = "accounts.google.com",
            subject = "sub-secondary",
            audience = defaultClientId,
            nonce = null,
            email = "unverified@example.com",
            emailVerified = false,
            name = null,
          ),
      )
    val validated2 = validator.validate(rawIdToken = token2, expectedAudience = defaultClientId)
    assertEquals("sub-secondary", validated2.subject)
    assertEquals("unverified@example.com", validated2.email)
    assertFalse(validated2.emailVerified)
    assertNull(validated2.displayName)
  }

  @Test
  fun validMultiAudienceTokenRequiresMatchingAzp() = runTest {
    val validator = createValidatorWithStaticJwks(primaryKey.publicJwk())
    val matchingAzpClaims =
      JWTClaimsSet.Builder()
        .issuer("https://accounts.google.com")
        .subject("sub-multi")
        .audience(listOf(defaultClientId, "other-client-id"))
        .issueTime(Date((fixedNowSeconds - 10L) * 1000L))
        .expirationTime(Date((fixedNowSeconds + 600L) * 1000L))
        .claim("azp", defaultClientId)
        .claim("email", "alice@gmail.com")
        .claim("email_verified", true)
        .build()

    val validToken = TestGoogleRsaKeyFixtures.signRs256Jwt(primaryKey, matchingAzpClaims)
    assertEquals("sub-multi", validator.validate(validToken, expectedAudience = defaultClientId).subject)

    val wrongAzpClaims =
      JWTClaimsSet.Builder(matchingAzpClaims).claim("azp", "other-client-id").build()
    val badAzpToken = TestGoogleRsaKeyFixtures.signRs256Jwt(primaryKey, wrongAzpClaims)
    assertFailsValidation { validator.validate(badAzpToken, expectedAudience = defaultClientId) }
  }

  @Test
  fun rejectsTamperedPayloadTamperedHeaderWrongKeyAndCorruptedOrFakeSignatures() = runTest {
    val validator = createValidatorWithStaticJwks(primaryKey.publicJwk())
    val validJwt =
      TestGoogleRsaKeyFixtures.signRs256Jwt(
        signingKey = primaryKey,
        claims = TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = fixedNowSeconds),
      )
    val parts = validJwt.split('.')
    assertEquals(3, parts.size)

    // 1. Modified payload with original signature
    val tamperedPayload =
      JSONObject(decodeB64(parts[1]))
        .put("sub", "attacker-sub")
        .put("email", "victim@gmail.com")
        .toString()
    val modifiedPayloadJwt = "${parts[0]}.${encodeB64(tamperedPayload)}.${parts[2]}"
    assertFailsValidation { validator.validate(modifiedPayloadJwt, expectedAudience = defaultClientId) }

    // 2. Modified header with original signature
    val tamperedHeader =
      JSONObject(decodeB64(parts[0]))
        .put("typ", "at+jwt")
        .toString()
    val modifiedHeaderJwt = "${encodeB64(tamperedHeader)}.${parts[1]}.${parts[2]}"
    assertFailsValidation { validator.validate(modifiedHeaderJwt, expectedAudience = defaultClientId) }

    // 3. Invalid signature (flipped character)
    val sigChars = parts[2].toCharArray()
    sigChars[0] = if (sigChars[0] == 'A') 'B' else 'A'
    val badSigJwt = "${parts[0]}.${parts[1]}.${String(sigChars)}"
    assertFailsValidation { validator.validate(badSigJwt, expectedAudience = defaultClientId) }

    // 4. Random / garbage signature bytes (regression proof for FIND-SEC-002)
    val randomSigJwt = "${parts[0]}.${parts[1]}.${encodeB64("sig-bytes")}"
    assertFailsValidation { validator.validate(randomSigJwt, expectedAudience = defaultClientId) }

    // 5. Truncated signature
    val truncatedSigJwt = "${parts[0]}.${parts[1]}.${parts[2].take(16)}"
    assertFailsValidation { validator.validate(truncatedSigJwt, expectedAudience = defaultClientId) }

    // 6. Signed with wrong RSA key claiming the same kid
    val wrongKeyJwt =
      TestGoogleRsaKeyFixtures.signRs256Jwt(
        signingKey = wrongKey,
        claims = TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = fixedNowSeconds),
      )
    assertFailsValidation { validator.validate(wrongKeyJwt, expectedAudience = defaultClientId) }

    // 7. Malformed JWTs must fail without leaking raw token string
    val malformedTokens = listOf("", "   ", "secret.not-a-valid-jwt", "a.b", "a.b.c.d", "!!!.@@@.###")
    for (bad in malformedTokens) {
      val ex = assertFailsValidation { validator.validate(bad, expectedAudience = defaultClientId) }
      if (bad.isNotBlank()) {
        assertFalse(ex.message.orEmpty().contains(bad))
      }
    }
  }

  @Test
  fun rejectsAlgNoneHs256UnsupportedAlgorithmsAndInlineHeaderKeys() = runTest {
    val validator = createValidatorWithStaticJwks(primaryKey.publicJwk())
    val claims = TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = fixedNowSeconds)

    // 1. PlainJWT (alg=none)
    val plainJwt = TestGoogleRsaKeyFixtures.buildUnsignedPlainJwt(claims)
    assertFailsValidation { validator.validate(plainJwt, expectedAudience = defaultClientId) }

    // 2. Manual alg="none" with 3 segments
    val validJwt = TestGoogleRsaKeyFixtures.signRs256Jwt(primaryKey, claims)
    val validParts = validJwt.split('.')
    val algNoneHeader = encodeB64("""{"alg":"none","kid":"kid-primary","typ":"JWT"}""")
    assertFailsValidation {
      validator.validate("$algNoneHeader.${validParts[1]}.${validParts[2]}", expectedAudience = defaultClientId)
    }

    // 3. HS256 algorithm confusion using public RSA key material as HMAC secret
    val publicKeyBytes = primaryKey.publicJwk().toRSAPublicKey().encoded
    val hs256Secret =
      if (publicKeyBytes.size >= 32) publicKeyBytes else ByteArray(32) { it.toByte() }
    val hs256Jwt = TestGoogleRsaKeyFixtures.signHs256Jwt(hs256Secret, primaryKey.kid, claims)
    assertFailsValidation { validator.validate(hs256Jwt, expectedAudience = defaultClientId) }

    // 4. Unsupported algorithms in header (ES256, PS256, RS512)
    for (alg in listOf("ES256", "PS256", "RS512", "RS384")) {
      val spoofedHeader = encodeB64("""{"alg":"$alg","kid":"kid-primary","typ":"JWT"}""")
      assertFailsValidation {
        validator.validate("$spoofedHeader.${validParts[1]}.${validParts[2]}", expectedAudience = defaultClientId)
      }
    }

    // 5. Inline JWK / JKU / unsupported crit injection attempts
    val attackerKey = TestGoogleRsaKeyFixtures.generateRsaKey("kid-primary")
    val inlineJwkJwt =
      TestGoogleRsaKeyFixtures.signRs256Jwt(attackerKey, claims) {
        jwk(attackerKey.publicJwk())
      }
    assertFailsValidation { validator.validate(inlineJwkJwt, expectedAudience = defaultClientId) }

    val inlineJkuJwt =
      TestGoogleRsaKeyFixtures.signRs256Jwt(primaryKey, claims) {
        jwkURL(java.net.URI("https://evil.example.com/certs"))
      }
    assertFailsValidation { validator.validate(inlineJkuJwt, expectedAudience = defaultClientId) }

    val critHeaderJwt =
      TestGoogleRsaKeyFixtures.signRs256Jwt(primaryKey, claims) {
        criticalParams(setOf("exp-unsupported"))
      }
    assertFailsValidation { validator.validate(critHeaderJwt, expectedAudience = defaultClientId) }
  }

  @Test
  fun enforcesKidAndHandlesKeyRotationCachingConditionalRevalidationAndRateLimits() = runTest {
    val nowMillis = AtomicLong(fixedNowSeconds * 1000L)
    val jwksBodyRef = AtomicReference(TestGoogleRsaKeyFixtures.jwksJson(primaryKey.publicJwk()))
    val statusRef = AtomicInteger(200)
    val cacheControlRef = AtomicReference("public, max-age=60")
    val etagRef = AtomicReference("\"etag-v1\"")
    val observedIfNoneMatch = mutableListOf<String?>()
    val httpCalls = AtomicInteger(0)

    val mockClient =
      TestGoogleRsaKeyFixtures.mockOkHttpClient(httpCalls) { req ->
        if (httpCalls.get() == 1) {
          Thread.sleep(30)
        }
        observedIfNoneMatch.add(req.header("If-None-Match"))
        val code = statusRef.get()
        if (code == 304) {
          Response.Builder()
            .request(req)
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .code(304)
            .message("Not Modified")
            .header("Cache-Control", cacheControlRef.get())
            .header("ETag", etagRef.get())
            .body(ByteArray(0).toResponseBody(null))
            .build()
        } else {
          TestGoogleRsaKeyFixtures.jsonResponse(
            request = req,
            code = code,
            body = jwksBodyRef.get(),
            headers =
              mapOf(
                "Cache-Control" to cacheControlRef.get(),
                "ETag" to etagRef.get(),
              ),
          )
        }
      }

    val jwksProvider =
      OkHttpGoogleJwksProvider(
        okHttpClient = mockClient,
        nowEpochMillis = { nowMillis.get() },
      )
    val validator =
      GoogleIdTokenValidator(
        jwksProvider = jwksProvider,
        nowEpochSeconds = { nowMillis.get() / 1000L },
      )

    // 1. Missing kid rejected without even calling JWKS
    val missingKidClaims = TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = nowMillis.get() / 1000L)
    val missingKidHeader =
      JWSHeader.Builder(JWSAlgorithm.RS256).type(JOSEObjectType.JWT).build()
    val missingKidSigned = com.nimbusds.jwt.SignedJWT(missingKidHeader, missingKidClaims)
    missingKidSigned.sign(com.nimbusds.jose.crypto.RSASSASigner(primaryKey.rsaKey.toPrivateKey()))
    assertFailsValidation { validator.validate(missingKidSigned.serialize(), defaultClientId) }
    assertEquals(0, httpCalls.get())

    // 2. Concurrent requests while cache is cold coalesce into ONE HTTP fetch
    val tokenPrimary =
      TestGoogleRsaKeyFixtures.signRs256Jwt(
        primaryKey,
        TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = nowMillis.get() / 1000L),
      )
    runBlocking {
      val results =
        (1..5).map {
          async(Dispatchers.Default) {
            validator.validate(tokenPrimary, expectedAudience = defaultClientId, expectedNonce = "nonce-abc")
          }
        }.awaitAll()
      assertEquals(5, results.size)
    }
    assertEquals(1, httpCalls.get())

    // 3. Cached key hits without extra network calls before max-age expiry
    validator.validate(tokenPrimary, expectedAudience = defaultClientId, expectedNonce = "nonce-abc")
    assertEquals(1, httpCalls.get())

    // 4. Key rotation: server introduces kid-rotated; unknown kid triggers JWKS refresh and succeeds
    val rotatedKey = TestGoogleRsaKeyFixtures.generateRsaKey("kid-rotated")
    jwksBodyRef.set(TestGoogleRsaKeyFixtures.jwksJson(primaryKey.publicJwk(), rotatedKey.publicJwk()))
    etagRef.set("\"etag-v2\"")
    val rotatedToken =
      TestGoogleRsaKeyFixtures.signRs256Jwt(
        rotatedKey,
        TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = nowMillis.get() / 1000L),
      )
    assertEquals(
      "sub-user-001",
      validator.validate(rotatedToken, expectedAudience = defaultClientId, expectedNonce = "nonce-abc").subject,
    )
    assertEquals(2, httpCalls.get())

    // 5. Unknown kid absent from JWKS fails closed and negative-caches to prevent immediate duplicate fetches
    val ghostKey = TestGoogleRsaKeyFixtures.generateRsaKey("kid-does-not-exist")
    val ghostToken =
      TestGoogleRsaKeyFixtures.signRs256Jwt(
        ghostKey,
        TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = nowMillis.get() / 1000L),
      )
    assertFailsValidation { validator.validate(ghostToken, defaultClientId, expectedNonce = "nonce-abc") }
    assertEquals(3, httpCalls.get())
    assertFailsValidation { validator.validate(ghostToken, defaultClientId, expectedNonce = "nonce-abc") }
    assertEquals(3, httpCalls.get()) // Negative cache prevented redundant network hit

    // 6. Conditional revalidation (304 Not Modified) after max-age expiry reuses cached keys
    nowMillis.addAndGet(65_000L)
    statusRef.set(304)
    val freshTokenAfterExpiry =
      TestGoogleRsaKeyFixtures.signRs256Jwt(
        rotatedKey,
        TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = nowMillis.get() / 1000L),
      )
    assertEquals(
      "sub-user-001",
      validator.validate(freshTokenAfterExpiry, defaultClientId, expectedNonce = "nonce-abc").subject,
    )
    assertEquals(4, httpCalls.get())
    assertEquals("\"etag-v2\"", observedIfNoneMatch.last())

    // 7. Expired cache + HTTP 500 failure MUST fail closed (never reuse stale expired key)
    nowMillis.addAndGet(65_000L)
    statusRef.set(500)
    jwksBodyRef.set("""{"error":"server_error"}""")
    val tokenDuringOutage =
      TestGoogleRsaKeyFixtures.signRs256Jwt(
        rotatedKey,
        TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = nowMillis.get() / 1000L),
      )
    assertFailsValidation { validator.validate(tokenDuringOutage, defaultClientId, expectedNonce = "nonce-abc") }
  }

  @Test
  fun respectsExpiresHeaderAndNoStoreDirective() = runTest {
    val nowMillis = AtomicLong(fixedNowSeconds * 1000L)
    val calls = AtomicInteger(0)
    val expiresHeader = "Thu, 18 Dec 2025 00:00:00 GMT"
    val dateHeader = "Wed, 17 Dec 2025 23:55:00 GMT" // 300s TTL

    val expiresClient =
      TestGoogleRsaKeyFixtures.mockOkHttpClient(calls) { req ->
        TestGoogleRsaKeyFixtures.jsonResponse(
          request = req,
          code = 200,
          body = TestGoogleRsaKeyFixtures.jwksJson(primaryKey.publicJwk()),
          headers = mapOf("Date" to dateHeader, "Expires" to expiresHeader),
        )
      }
    val expiresValidator =
      GoogleIdTokenValidator(
        jwksProvider = OkHttpGoogleJwksProvider(okHttpClient = expiresClient, nowEpochMillis = { nowMillis.get() }),
        nowEpochSeconds = { nowMillis.get() / 1000L },
      )
    val token =
      TestGoogleRsaKeyFixtures.signRs256Jwt(
        primaryKey,
        TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = nowMillis.get() / 1000L),
      )
    expiresValidator.validate(token, defaultClientId, expectedNonce = "nonce-abc")
    nowMillis.addAndGet(100_000L) // Still within 300s Expires window
    expiresValidator.validate(token, defaultClientId, expectedNonce = "nonce-abc")
    assertEquals(1, calls.get())

    // Cache-Control: no-store must never cache across calls
    val noStoreCalls = AtomicInteger(0)
    val noStoreClient =
      TestGoogleRsaKeyFixtures.mockOkHttpClient(noStoreCalls) { req ->
        TestGoogleRsaKeyFixtures.jsonResponse(
          request = req,
          code = 200,
          body = TestGoogleRsaKeyFixtures.jwksJson(primaryKey.publicJwk()),
          headers = mapOf("Cache-Control" to "no-store"),
        )
      }
    val noStoreValidator =
      GoogleIdTokenValidator(
        jwksProvider = OkHttpGoogleJwksProvider(okHttpClient = noStoreClient, nowEpochMillis = { fixedNowSeconds * 1000L }),
        nowEpochSeconds = { fixedNowSeconds },
      )
    val tokenFixed =
      TestGoogleRsaKeyFixtures.signRs256Jwt(
        primaryKey,
        TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = fixedNowSeconds),
      )
    noStoreValidator.validate(tokenFixed, defaultClientId, expectedNonce = "nonce-abc")
    noStoreValidator.validate(tokenFixed, defaultClientId, expectedNonce = "nonce-abc")
    assertEquals(2, noStoreCalls.get())
  }

  @Test
  fun failsClosedOnMalformedJwksDuplicateKidsUnsuitableKeysNetworkErrorsTimeoutsAndRedirects() = runTest {
    val claims = TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = fixedNowSeconds)
    val token = TestGoogleRsaKeyFixtures.signRs256Jwt(primaryKey, claims)

    // 1. Malformed JWKS JSON
    assertFailsValidation {
      validatorWithRawJwksBody("{not-valid-jwks").validate(token, defaultClientId, expectedNonce = "nonce-abc")
    }

    // 2. Empty keys array
    assertFailsValidation {
      validatorWithRawJwksBody("""{"keys":[]}""").validate(token, defaultClientId, expectedNonce = "nonce-abc")
    }

    // 3. Duplicate / ambiguous kid entries in JWKS
    val dupKeySameKid = TestGoogleRsaKeyFixtures.generateRsaKey("kid-primary")
    val dupJson =
      """{"keys":[${primaryKey.publicJwk().toJSONString()},${dupKeySameKid.publicJwk().toJSONString()}]}"""
    assertFailsValidation {
      validatorWithRawJwksBody(dupJson).validate(token, defaultClientId, expectedNonce = "nonce-abc")
    }

    // 4. Unsuitable key parameters (use=enc, alg=PS256, key_ops=encrypt, weak 1024-bit RSA)
    val encKey =
      RSAKey.Builder(primaryKey.publicJwk())
        .keyUse(KeyUse.ENCRYPTION)
        .keyID("kid-primary")
        .build()
    assertFailsValidation {
      validatorWithRawJwksBody(TestGoogleRsaKeyFixtures.jwksJson(encKey))
        .validate(token, defaultClientId, expectedNonce = "nonce-abc")
    }

    val wrongAlgJwk =
      RSAKey.Builder(primaryKey.publicJwk())
        .algorithm(JWSAlgorithm.PS256)
        .keyID("kid-primary")
        .build()
    assertFailsValidation {
      validatorWithRawJwksBody(TestGoogleRsaKeyFixtures.jwksJson(wrongAlgJwk))
        .validate(token, defaultClientId, expectedNonce = "nonce-abc")
    }

    val encryptOnlyOps =
      RSAKey.Builder(primaryKey.publicJwk())
        .keyUse(null)
        .keyOperations(setOf(KeyOperation.ENCRYPT))
        .keyID("kid-primary")
        .build()
    assertFailsValidation {
      validatorWithRawJwksBody(TestGoogleRsaKeyFixtures.jwksJson(encryptOnlyOps))
        .validate(token, defaultClientId, expectedNonce = "nonce-abc")
    }

    val weakKey = TestGoogleRsaKeyFixtures.generateRsaKey("kid-weak", keySizeBits = 1024)
    val weakToken = TestGoogleRsaKeyFixtures.signRs256JwtWithWeakKeyForTest(weakKey, claims)
    assertFailsValidation {
      validatorWithRawJwksBody(TestGoogleRsaKeyFixtures.jwksJson(weakKey.publicJwk()))
        .validate(weakToken, defaultClientId, expectedNonce = "nonce-abc")
    }

    // 5. Network error (IOException) and SocketTimeoutException
    val ioErrorClient =
      TestGoogleRsaKeyFixtures.mockOkHttpClient { throw IOException("Network unreachable") }
    assertFailsValidation {
      GoogleIdTokenValidator(
        jwksProvider = OkHttpGoogleJwksProvider(okHttpClient = ioErrorClient),
        nowEpochSeconds = { fixedNowSeconds },
      ).validate(token, defaultClientId, expectedNonce = "nonce-abc")
    }

    val timeoutClient =
      TestGoogleRsaKeyFixtures.mockOkHttpClient { throw SocketTimeoutException("JWKS read timed out") }
    assertFailsValidation {
      GoogleIdTokenValidator(
        jwksProvider = OkHttpGoogleJwksProvider(okHttpClient = timeoutClient),
        nowEpochSeconds = { fixedNowSeconds },
      ).validate(token, defaultClientId, expectedNonce = "nonce-abc")
    }

    // 6. Disallowed 302 redirect to untrusted host
    val redirectClient =
      TestGoogleRsaKeyFixtures.mockOkHttpClient { req ->
        TestGoogleRsaKeyFixtures.jsonResponse(
          request = req,
          code = 302,
          body = "",
          headers = mapOf("Location" to "https://evil.example.com/certs"),
        )
      }
    assertFailsValidation {
      GoogleIdTokenValidator(
        jwksProvider = OkHttpGoogleJwksProvider(okHttpClient = redirectClient),
        nowEpochSeconds = { fixedNowSeconds },
      ).validate(token, defaultClientId, expectedNonce = "nonce-abc")
    }

    // 7. Endpoint pinning on OkHttpGoogleJwksProvider constructor
    val invalidJwksUrls =
      listOf(
        "http://www.googleapis.com/oauth2/v3/certs",
        "https://evil.example.com/oauth2/v3/certs",
        "https://www.googleapis.com/oauth2/v3/certs?redirect=evil",
        "not-a-url",
      )
    for (badUrl in invalidJwksUrls) {
      var threw = false
      try {
        OkHttpGoogleJwksProvider(jwksEndpointUrl = badUrl)
      } catch (_: IllegalArgumentException) {
        threw = true
      }
      assertTrue("Expected JWKS endpoint rejection for $badUrl", threw)
    }
  }

  @Test
  fun rejectsInvalidClaimsAfterSignatureVerification() = runTest {
    val validator = createValidatorWithStaticJwks(primaryKey.publicJwk())

    val invalidClaimTokens =
      listOf(
        // Wrong issuer
        TestGoogleRsaKeyFixtures.signRs256Jwt(
          primaryKey,
          TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = fixedNowSeconds, issuer = "https://evil.example.com"),
        ),
        // Wrong audience
        TestGoogleRsaKeyFixtures.signRs256Jwt(
          primaryKey,
          TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = fixedNowSeconds, audience = "wrong-client-id"),
        ),
        // Missing audience
        TestGoogleRsaKeyFixtures.signRs256Jwt(
          primaryKey,
          TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = fixedNowSeconds, audience = null),
        ),
        // Expired beyond clock skew
        TestGoogleRsaKeyFixtures.signRs256Jwt(
          primaryKey,
          TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = fixedNowSeconds, expiresAtSeconds = fixedNowSeconds - 120L),
        ),
        // Missing exp
        TestGoogleRsaKeyFixtures.signRs256Jwt(
          primaryKey,
          TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = fixedNowSeconds, expiresAtSeconds = null),
        ),
        // Missing iat
        TestGoogleRsaKeyFixtures.signRs256Jwt(
          primaryKey,
          TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = fixedNowSeconds, issuedAtSeconds = null),
        ),
        // Future iat outside permitted skew
        TestGoogleRsaKeyFixtures.signRs256Jwt(
          primaryKey,
          TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = fixedNowSeconds, issuedAtSeconds = fixedNowSeconds + 120L),
        ),
        // Future nbf outside permitted skew
        TestGoogleRsaKeyFixtures.signRs256Jwt(
          primaryKey,
          TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = fixedNowSeconds, notBeforeSeconds = fixedNowSeconds + 120L),
        ),
        // Missing sub
        TestGoogleRsaKeyFixtures.signRs256Jwt(
          primaryKey,
          JWTClaimsSet.Builder(TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = fixedNowSeconds))
            .subject(null)
            .build(),
        ),
        // Empty sub
        TestGoogleRsaKeyFixtures.signRs256Jwt(
          primaryKey,
          TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = fixedNowSeconds, subject = "   "),
        ),
        // Wrong nonce
        TestGoogleRsaKeyFixtures.signRs256Jwt(
          primaryKey,
          TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = fixedNowSeconds, nonce = "wrong-nonce"),
        ),
        // Missing nonce when expectedNonce is required
        TestGoogleRsaKeyFixtures.signRs256Jwt(
          primaryKey,
          TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = fixedNowSeconds, nonce = null),
        ),
        // Malformed email
        TestGoogleRsaKeyFixtures.signRs256Jwt(
          primaryKey,
          TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = fixedNowSeconds, email = "not-an-email"),
        ),
        // email_verified=true without email
        TestGoogleRsaKeyFixtures.signRs256Jwt(
          primaryKey,
          TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = fixedNowSeconds, email = null, emailVerified = true),
        ),
      )

    for (invalidToken in invalidClaimTokens) {
      assertFailsValidation {
        validator.validate(invalidToken, expectedAudience = defaultClientId, expectedNonce = "nonce-abc")
      }
    }

    // Blank expectedAudience must also be rejected
    val validToken =
      TestGoogleRsaKeyFixtures.signRs256Jwt(
        primaryKey,
        TestGoogleRsaKeyFixtures.googleClaims(nowSeconds = fixedNowSeconds),
      )
    assertFailsValidation { validator.validate(validToken, expectedAudience = "  ") }
  }

  private fun createValidatorWithStaticJwks(vararg keys: RSAKey): GoogleIdTokenValidator =
    validatorWithRawJwksBody(TestGoogleRsaKeyFixtures.jwksJson(*keys))

  private fun validatorWithRawJwksBody(rawBody: String): GoogleIdTokenValidator {
    val client =
      TestGoogleRsaKeyFixtures.mockOkHttpClient { req ->
        TestGoogleRsaKeyFixtures.jsonResponse(
          request = req,
          code = 200,
          body = rawBody,
          headers = mapOf("Cache-Control" to "public, max-age=3600"),
        )
      }
    return GoogleIdTokenValidator(
      jwksProvider = OkHttpGoogleJwksProvider(okHttpClient = client, nowEpochMillis = { fixedNowSeconds * 1000L }),
      nowEpochSeconds = { fixedNowSeconds },
    )
  }

  private suspend fun assertFailsValidation(block: suspend () -> Unit): InvalidGoogleIdTokenException {
    try {
      block()
    } catch (ex: InvalidGoogleIdTokenException) {
      return ex
    }
    throw AssertionError("Expected InvalidGoogleIdTokenException to be thrown.")
  }

  private fun encodeB64(text: String): String =
    Base64.encodeToString(text.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

  private fun decodeB64(segment: String): String =
    String(Base64.decode(segment, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)
}
