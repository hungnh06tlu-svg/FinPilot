package com.hungnh06tlu.finpilot.infrastructure.auth

import com.nimbusds.jose.JOSEObjectType
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSHeader
import com.nimbusds.jose.PlainHeader
import com.nimbusds.jose.crypto.MACSigner
import com.nimbusds.jose.crypto.RSASSASigner
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.KeyUse
import com.nimbusds.jose.jwk.RSAKey
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.PlainJWT
import com.nimbusds.jwt.SignedJWT
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateKey
import java.security.interfaces.RSAPublicKey
import java.util.Date
import java.util.concurrent.atomic.AtomicInteger
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/**
 * Test-only ephemeral RSA-2048 key and signed-JWT helpers for proving cryptographic verification.
 */
internal object TestGoogleRsaKeyFixtures {

  data class TestRsaKey(
    val kid: String,
    val rsaKey: RSAKey,
  ) {
    fun publicJwk(): RSAKey = rsaKey.toPublicJWK()
  }

  fun generateRsaKey(kid: String, keySizeBits: Int = 2048): TestRsaKey {
    val generator = KeyPairGenerator.getInstance("RSA")
    generator.initialize(keySizeBits)
    val pair = generator.generateKeyPair()
    val rsaKey =
      RSAKey.Builder(pair.public as RSAPublicKey)
        .privateKey(pair.private as RSAPrivateKey)
        .keyID(kid)
        .keyUse(KeyUse.SIGNATURE)
        .algorithm(JWSAlgorithm.RS256)
        .build()
    return TestRsaKey(kid = kid, rsaKey = rsaKey)
  }

  fun jwksJson(vararg keys: RSAKey): String = JWKSet(keys.toList()).toString()

  fun signRs256Jwt(
    signingKey: TestRsaKey,
    claims: JWTClaimsSet,
    headerKid: String? = signingKey.kid,
    extraHeaderMutator: (JWSHeader.Builder.() -> Unit)? = null,
  ): String {
    val headerBuilder =
      JWSHeader.Builder(JWSAlgorithm.RS256)
        .type(JOSEObjectType.JWT)
    if (headerKid != null) {
      headerBuilder.keyID(headerKid)
    }
    extraHeaderMutator?.invoke(headerBuilder)
    val signedJwt = SignedJWT(headerBuilder.build(), claims)
    signedJwt.sign(RSASSASigner(signingKey.rsaKey.toPrivateKey()))
    return signedJwt.serialize()
  }

  fun signRs256JwtWithWeakKeyForTest(
    signingKey: TestRsaKey,
    claims: JWTClaimsSet,
  ): String {
    val header =
      JWSHeader.Builder(JWSAlgorithm.RS256)
        .type(JOSEObjectType.JWT)
        .keyID(signingKey.kid)
        .build()
    val headerB64 = header.toBase64URL().toString()
    val payloadB64 = com.nimbusds.jose.util.Base64URL.encode(claims.toString()).toString()
    val signingInput = "$headerB64.$payloadB64".toByteArray(Charsets.US_ASCII)
    val signature = java.security.Signature.getInstance("SHA256withRSA")
    signature.initSign(signingKey.rsaKey.toPrivateKey())
    signature.update(signingInput)
    val sigB64 = com.nimbusds.jose.util.Base64URL.encode(signature.sign()).toString()
    return "$headerB64.$payloadB64.$sigB64"
  }

  fun signHs256Jwt(
    secretBytes: ByteArray,
    kid: String,
    claims: JWTClaimsSet,
  ): String {
    val header =
      JWSHeader.Builder(JWSAlgorithm.HS256)
        .type(JOSEObjectType.JWT)
        .keyID(kid)
        .build()
    val signedJwt = SignedJWT(header, claims)
    signedJwt.sign(MACSigner(secretBytes))
    return signedJwt.serialize()
  }

  fun buildUnsignedPlainJwt(claims: JWTClaimsSet): String =
    PlainJWT(PlainHeader.Builder().type(JOSEObjectType.JWT).build(), claims).serialize()

  fun googleClaims(
    nowSeconds: Long,
    issuer: String = "https://accounts.google.com",
    subject: String = "sub-user-001",
    audience: String? = "web-client-123.apps.googleusercontent.com",
    issuedAtSeconds: Long? = nowSeconds - 30L,
    expiresAtSeconds: Long? = nowSeconds + 3600L,
    notBeforeSeconds: Long? = null,
    nonce: String? = "nonce-abc",
    email: String? = "Alice.FinPilot@gmail.com",
    emailVerified: Any? = true,
    name: String? = "Alice Nguyen",
    azp: String? = null,
  ): JWTClaimsSet {
    val builder = JWTClaimsSet.Builder()
    builder.issuer(issuer)
    builder.subject(subject)
    if (audience != null) {
      builder.audience(audience)
    }
    if (issuedAtSeconds != null) {
      builder.issueTime(Date(issuedAtSeconds * 1000L))
    }
    if (expiresAtSeconds != null) {
      builder.expirationTime(Date(expiresAtSeconds * 1000L))
    }
    if (notBeforeSeconds != null) {
      builder.notBeforeTime(Date(notBeforeSeconds * 1000L))
    }
    if (nonce != null) {
      builder.claim("nonce", nonce)
    }
    if (email != null) {
      builder.claim("email", email)
    }
    if (emailVerified != null) {
      builder.claim("email_verified", emailVerified)
    }
    if (name != null) {
      builder.claim("name", name)
    }
    if (azp != null) {
      builder.claim("azp", azp)
    }
    return builder.build()
  }

  fun mockOkHttpClient(
    callCounter: AtomicInteger = AtomicInteger(0),
    handler: (okhttp3.Request) -> Response,
  ): OkHttpClient =
    OkHttpClient.Builder()
      .addInterceptor(
        Interceptor { chain ->
          callCounter.incrementAndGet()
          handler(chain.request())
        },
      )
      .build()

  fun jsonResponse(
    request: okhttp3.Request,
    code: Int,
    body: String,
    headers: Map<String, String> = emptyMap(),
  ): Response {
    val builder =
      Response.Builder()
        .request(request)
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("HTTP $code")
        .body(body.toResponseBody("application/json; charset=utf-8".toMediaType()))
    headers.forEach { (k, v) -> builder.header(k, v) }
    return builder.build()
  }
}
