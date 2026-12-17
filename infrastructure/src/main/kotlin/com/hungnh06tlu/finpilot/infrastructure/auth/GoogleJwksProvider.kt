package com.hungnh06tlu.finpilot.infrastructure.auth

import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.KeyOperation
import com.nimbusds.jose.jwk.KeyType
import com.nimbusds.jose.jwk.KeyUse
import com.nimbusds.jose.jwk.RSAKey
import java.io.IOException
import java.math.BigInteger
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

sealed interface JwksKeyResolution {
  data class Found(val rsaKey: RSAKey) : JwksKeyResolution

  data class Failed(val reason: String, val cause: Throwable? = null) : JwksKeyResolution
}

interface GoogleJwksProvider {
  suspend fun resolvePublicRsaKey(kid: String): JwksKeyResolution
}

/**
 * Retrieves, caches, and rotates Google's RS256 public JWK set from
 * `https://www.googleapis.com/oauth2/v3/certs`.
 *
 * Security & resilience invariants:
 * - Endpoint strictly pinned to HTTPS `www.googleapis.com/oauth2/v3/certs`.
 * - Disables HTTP/SSL redirects so key retrieval cannot be redirected to an untrusted host.
 * - Single-flight coalescing prevents duplicate concurrent JWKS network refreshes.
 * - Respects `Cache-Control` (`no-store`, `no-cache`, `max-age`, `Age`), `Expires`, `ETag`, and
 *   `Last-Modified` conditional revalidation (`304 Not Modified`).
 * - Refreshes on unknown `kid` rotation with sliding-window flood bounds and negative-kid memoization.
 * - Rejects duplicate/ambiguous `kid` entries and unsuitable RSA keys (must be RSA >= 2048-bit,
 *   signature-capable, and not pinned to a non-RS256 algorithm).
 * - Strictly fails closed when JWKS retrieval/parsing fails or cache is expired; never falls back to stale keys.
 */
class OkHttpGoogleJwksProvider(
  okHttpClient: OkHttpClient = defaultHttpClient(),
  jwksEndpointUrl: String = FinPilotOAuthConstants.GOOGLE_JWKS_URL,
  private val nowEpochMillis: () -> Long = { System.currentTimeMillis() },
  private val maxUnknownKidRefreshesPerWindow: Int = DEFAULT_MAX_UNKNOWN_KID_REFRESHES,
  private val unknownKidWindowMillis: Long = DEFAULT_UNKNOWN_KID_WINDOW_MILLIS,
  private val negativeUnknownKidTtlMillis: Long = DEFAULT_NEGATIVE_KID_TTL_MILLIS,
) : GoogleJwksProvider {

  private val validatedJwksUrl = FinPilotOAuthConstants.validateGoogleJwksEndpointUrl(jwksEndpointUrl)
  private val hardenedClient: OkHttpClient =
    okHttpClient
      .newBuilder()
      .followRedirects(false)
      .followSslRedirects(false)
      .connectTimeout(okHttpClient.connectTimeoutMillis.toLong().coerceIn(1L, MAX_TIMEOUT_MILLIS), TimeUnit.MILLISECONDS)
      .readTimeout(okHttpClient.readTimeoutMillis.toLong().coerceIn(1L, MAX_TIMEOUT_MILLIS), TimeUnit.MILLISECONDS)
      .callTimeout(
        if (okHttpClient.callTimeoutMillis > 0) {
          okHttpClient.callTimeoutMillis.toLong().coerceIn(1L, MAX_CALL_TIMEOUT_MILLIS)
        } else {
          DEFAULT_CALL_TIMEOUT_MILLIS
        },
        TimeUnit.MILLISECONDS,
      )
      .build()

  private val stateMutex = Mutex()
  private var cachedSnapshot: CachedJwksSnapshot? = null
  private var inFlightFetch: Deferred<FetchOutcome>? = null
  private val unknownKidRefreshTimestamps = ArrayDeque<Long>()
  private val negativeUnknownKids = LinkedHashMap<String, Long>()

  override suspend fun resolvePublicRsaKey(kid: String): JwksKeyResolution {
    val trimmedKid = kid.trim()
    if (trimmedKid.isBlank()) {
      return JwksKeyResolution.Failed("Google ID token header is missing a valid 'kid'.")
    }

    while (true) {
      val now = nowEpochMillis()
      var leaderDeferred: CompletableDeferred<FetchOutcome>? = null
      var waitForDeferred: Deferred<FetchOutcome>? = null
      var conditionalSnapshot: CachedJwksSnapshot? = null

      val immediateResult: JwksKeyResolution? =
        stateMutex.withLock {
          val activeInFlight = inFlightFetch
          if (activeInFlight != null && activeInFlight.isActive) {
            waitForDeferred = activeInFlight
            return@withLock null
          }

          val snapshot = cachedSnapshot

          if (snapshot != null && now < snapshot.expiresAtEpochMillis) {
            if (trimmedKid in snapshot.ambiguousKids) {
              return@withLock JwksKeyResolution.Failed(
                "Google JWKS contains duplicate/ambiguous keys for 'kid'.",
              )
            }
            snapshot.keysByKid[trimmedKid]?.let { foundKey ->
              return@withLock JwksKeyResolution.Found(foundKey)
            }
            val negativeUntil = negativeUnknownKids[trimmedKid]
            if (negativeUntil != null && now < negativeUntil) {
              return@withLock JwksKeyResolution.Failed(
                "Google ID token 'kid' is not present in current Google JWKS.",
              )
            }
            if (!tryAcquireUnknownKidRefreshQuotaLocked(now)) {
              return@withLock JwksKeyResolution.Failed(
                "Google JWKS unknown-'kid' refresh rate limit exceeded; failing closed.",
              )
            }
            conditionalSnapshot = snapshot
          } else {
            // Cache is absent or expired: never reuse stale keys.
            conditionalSnapshot = snapshot
          }

          val created = CompletableDeferred<FetchOutcome>()
          inFlightFetch = created
          leaderDeferred = created
          null
        }

      if (immediateResult != null) {
        return immediateResult
      }

      val deferredToAwait = waitForDeferred
      if (deferredToAwait != null) {
        val outcome = deferredToAwait.await()
        when (outcome) {
          is FetchOutcome.Failed -> return JwksKeyResolution.Failed(outcome.reason, outcome.cause)
          is FetchOutcome.Ready -> {
            outcome.transientKeys?.let { transient ->
              return selectKeyFromParsed(transient, trimmedKid)
            }
            // Otherwise loop once to evaluate the newly updated cache under stateMutex.
            continue
          }
        }
      }

      val leader = requireNotNull(leaderDeferred)
      val fetchOutcome =
        try {
          executeJwksFetch(conditionalSnapshot)
        } catch (ex: Throwable) {
          withContext(NonCancellable) {
            stateMutex.withLock {
              if (inFlightFetch === leader) {
                inFlightFetch = null
              }
            }
          }
          leader.completeExceptionally(ex)
          throw ex
        }
      stateMutex.withLock {
        if (inFlightFetch === leader) {
          inFlightFetch = null
        }
      }
      leader.complete(fetchOutcome)

      return when (fetchOutcome) {
        is FetchOutcome.Failed -> JwksKeyResolution.Failed(fetchOutcome.reason, fetchOutcome.cause)
        is FetchOutcome.Ready -> {
          val resolved =
            if (fetchOutcome.transientKeys != null) {
              selectKeyFromParsed(fetchOutcome.transientKeys, trimmedKid)
            } else {
              stateMutex.withLock {
                val snapshot = cachedSnapshot
                if (snapshot == null) {
                  JwksKeyResolution.Failed("Google JWKS cache unavailable after refresh.")
                } else {
                  selectKeyFromSnapshot(snapshot, trimmedKid, nowEpochMillis())
                }
              }
            }
          if (resolved is JwksKeyResolution.Failed && fetchOutcome.transientKeys == null) {
            stateMutex.withLock {
              val currentSnapshot = cachedSnapshot
              if (currentSnapshot != null &&
                trimmedKid !in currentSnapshot.keysByKid &&
                trimmedKid !in currentSnapshot.ambiguousKids
              ) {
                rememberNegativeKidLocked(trimmedKid, nowEpochMillis())
              }
            }
          }
          resolved
        }
      }
    }
  }

  private fun selectKeyFromSnapshot(
    snapshot: CachedJwksSnapshot,
    kid: String,
    nowMillis: Long,
  ): JwksKeyResolution {
    if (nowMillis >= snapshot.expiresAtEpochMillis && snapshot.expiresAtEpochMillis > snapshot.fetchedAtEpochMillis) {
      return JwksKeyResolution.Failed("Google JWKS cache expired before verification could complete.")
    }
    if (kid in snapshot.ambiguousKids) {
      return JwksKeyResolution.Failed("Google JWKS contains duplicate/ambiguous keys for 'kid'.")
    }
    val key =
      snapshot.keysByKid[kid]
        ?: return JwksKeyResolution.Failed("Google ID token 'kid' does not match any active Google JWK.")
    return JwksKeyResolution.Found(key)
  }

  private fun selectKeyFromParsed(parsed: ParsedJwks, kid: String): JwksKeyResolution {
    if (kid in parsed.ambiguousKids) {
      return JwksKeyResolution.Failed("Google JWKS contains duplicate/ambiguous keys for 'kid'.")
    }
    val key =
      parsed.keysByKid[kid]
        ?: return JwksKeyResolution.Failed("Google ID token 'kid' does not match any active Google JWK.")
    return JwksKeyResolution.Found(key)
  }

  private suspend fun executeJwksFetch(priorSnapshot: CachedJwksSnapshot?): FetchOutcome {
    val requestBuilder =
      Request.Builder()
        .url(validatedJwksUrl)
        .get()
        .header("Accept", "application/json")

    if (priorSnapshot != null) {
      priorSnapshot.eTag?.let { requestBuilder.header("If-None-Match", it) }
      priorSnapshot.lastModified?.let { requestBuilder.header("If-Modified-Since", it) }
    }

    val networkResult = awaitOkHttpCall(requestBuilder.build())
    val now = nowEpochMillis()

    return when (networkResult) {
      is HttpFetchResult.NetworkError -> {
        stateMutex.withLock {
          if (priorSnapshot != null && now >= priorSnapshot.expiresAtEpochMillis) {
            cachedSnapshot = null
          }
        }
        FetchOutcome.Failed("Failed to retrieve Google JWKS.", networkResult.cause)
      }

      is HttpFetchResult.HttpResponse -> {
        if (networkResult.isRedirect || networkResult.code in 300..399 && networkResult.code != 304) {
          stateMutex.withLock { cachedSnapshot = null }
          return FetchOutcome.Failed(
            "Google JWKS endpoint returned disallowed redirect (HTTP ${networkResult.code}).",
          )
        }
        if (!networkResult.finalHost.equals(FinPilotOAuthConstants.GOOGLE_API_HOST, ignoreCase = true) ||
          !networkResult.finalScheme.equals("https", ignoreCase = true) ||
          networkResult.finalPath != FinPilotOAuthConstants.GOOGLE_JWKS_PATH
        ) {
          stateMutex.withLock { cachedSnapshot = null }
          return FetchOutcome.Failed("Google JWKS response originated from an unexpected endpoint.")
        }

        when (networkResult.code) {
          304 -> {
            if (priorSnapshot == null) {
              stateMutex.withLock { cachedSnapshot = null }
              return FetchOutcome.Failed("Google JWKS returned HTTP 304 without a cached key set.")
            }
            val directive = parseCacheDirective(networkResult.headers, now)
            if (!directive.cacheable) {
              stateMutex.withLock { cachedSnapshot = null }
              return FetchOutcome.Failed("Google JWKS cache invalidated by response headers.")
            }
            val refreshedSnapshot =
              priorSnapshot.copy(
                expiresAtEpochMillis = directive.expiresAtEpochMillis,
                eTag = networkResult.headers["ETag"]?.trim()?.ifBlank { null } ?: priorSnapshot.eTag,
                lastModified =
                  networkResult.headers["Last-Modified"]?.trim()?.ifBlank { null }
                    ?: priorSnapshot.lastModified,
                fetchedAtEpochMillis = now,
              )
            stateMutex.withLock {
              cachedSnapshot = refreshedSnapshot
            }
            FetchOutcome.Ready(transientKeys = null)
          }

          200 -> {
            val parsed =
              try {
                parseAndValidateJwks(networkResult.body)
              } catch (ex: InvalidGoogleIdTokenException) {
                stateMutex.withLock {
                  if (priorSnapshot != null && now >= priorSnapshot.expiresAtEpochMillis) {
                    cachedSnapshot = null
                  }
                }
                return FetchOutcome.Failed(ex.message ?: "Google JWKS payload is invalid.", ex)
              }

            val directive = parseCacheDirective(networkResult.headers, now)
            if (!directive.cacheable) {
              stateMutex.withLock { cachedSnapshot = null }
              return FetchOutcome.Ready(transientKeys = parsed)
            }

            val newSnapshot =
              CachedJwksSnapshot(
                keysByKid = parsed.keysByKid,
                ambiguousKids = parsed.ambiguousKids,
                expiresAtEpochMillis = directive.expiresAtEpochMillis,
                eTag = networkResult.headers["ETag"]?.trim()?.ifBlank { null },
                lastModified = networkResult.headers["Last-Modified"]?.trim()?.ifBlank { null },
                fetchedAtEpochMillis = now,
              )
            stateMutex.withLock {
              cachedSnapshot = newSnapshot
              // Clear negative cache entries for keys that appeared after rotation.
              parsed.keysByKid.keys.forEach { negativeUnknownKids.remove(it) }
            }
            FetchOutcome.Ready(transientKeys = null)
          }

          else -> {
            stateMutex.withLock {
              if (priorSnapshot != null && now >= priorSnapshot.expiresAtEpochMillis) {
                cachedSnapshot = null
              }
            }
            FetchOutcome.Failed("Google JWKS endpoint returned HTTP ${networkResult.code}.")
          }
        }
      }
    }
  }

  private suspend fun awaitOkHttpCall(request: Request): HttpFetchResult =
    suspendCancellableCoroutine { continuation ->
      val call = hardenedClient.newCall(request)
      continuation.invokeOnCancellation { call.cancel() }

      call.enqueue(
        object : Callback {
          override fun onFailure(call: Call, e: IOException) {
            if (continuation.isActive) {
              continuation.resume(HttpFetchResult.NetworkError(e))
            }
          }

          override fun onResponse(call: Call, response: Response) {
            response.use { res ->
              val bodyBytes =
                try {
                  val source = res.body?.source()
                  if (source == null) {
                    ByteArray(0)
                  } else {
                    source.request(MAX_JWKS_BODY_BYTES + 1L)
                    val buffer = source.buffer
                    if (buffer.size > MAX_JWKS_BODY_BYTES) {
                      if (continuation.isActive) {
                        continuation.resume(
                          HttpFetchResult.NetworkError(IOException("JWKS response exceeds size limit.")),
                        )
                      }
                      return
                    }
                    buffer.readByteArray()
                  }
                } catch (ex: IOException) {
                  if (continuation.isActive) {
                    continuation.resume(HttpFetchResult.NetworkError(ex))
                  }
                  return
                }
              val result =
                HttpFetchResult.HttpResponse(
                  code = res.code,
                  isRedirect = res.isRedirect,
                  headers = res.headers,
                  body = String(bodyBytes, Charsets.UTF_8),
                  finalScheme = res.request.url.scheme,
                  finalHost = res.request.url.host,
                  finalPath = res.request.url.encodedPath,
                )
              if (continuation.isActive) {
                continuation.resume(result)
              }
            }
          }
        },
      )
    }

  private fun parseAndValidateJwks(rawJson: String): ParsedJwks {
    if (rawJson.isBlank()) {
      throw InvalidGoogleIdTokenException("Google JWKS response body is empty.")
    }
    val jwkSet =
      try {
        JWKSet.parse(rawJson)
      } catch (ex: Exception) {
        throw InvalidGoogleIdTokenException("Google JWKS response is malformed JSON/JWKSet.", ex)
      }

    if (jwkSet.keys.isEmpty()) {
      throw InvalidGoogleIdTokenException("Google JWKS response contains no keys.")
    }

    val seenKids = HashSet<String>()
    val ambiguousKids = HashSet<String>()
    val validKeys = LinkedHashMap<String, RSAKey>()

    for (jwk in jwkSet.keys) {
      val kid = jwk.keyID?.trim()
      if (kid.isNullOrBlank()) {
        continue
      }
      if (!seenKids.add(kid)) {
        ambiguousKids.add(kid)
        validKeys.remove(kid)
        continue
      }
      if (jwk.keyType != KeyType.RSA || jwk !is RSAKey) {
        continue
      }
      if (!isSuitableRs256VerificationKey(jwk)) {
        continue
      }
      validKeys[kid] = jwk
    }

    if (validKeys.isEmpty() && ambiguousKids.isEmpty()) {
      throw InvalidGoogleIdTokenException("Google JWKS contains no valid RS256 verification keys.")
    }
    return ParsedJwks(keysByKid = validKeys, ambiguousKids = ambiguousKids)
  }

  private fun isSuitableRs256VerificationKey(rsaKey: RSAKey): Boolean {
    if (rsaKey.keyUse != null && rsaKey.keyUse != KeyUse.SIGNATURE) {
      return false
    }
    if (rsaKey.algorithm != null && rsaKey.algorithm != JWSAlgorithm.RS256) {
      return false
    }
    val ops = rsaKey.keyOperations
    if (!ops.isNullOrEmpty() && KeyOperation.VERIFY !in ops) {
      return false
    }
    val publicKey =
      try {
        rsaKey.toRSAPublicKey()
      } catch (_: Exception) {
        return false
      }
    return publicKey.modulus.bitLength() >= MIN_RSA_KEY_BITS &&
      publicKey.publicExponent > BigInteger.ONE
  }

  private fun parseCacheDirective(headers: Headers, nowMillis: Long): CacheDirective {
    val cacheControl = CacheControl.parse(headers)
    if (cacheControl.noStore) {
      return CacheDirective(cacheable = false, expiresAtEpochMillis = nowMillis)
    }
    if (cacheControl.noCache || cacheControl.maxAgeSeconds == 0) {
      return CacheDirective(cacheable = true, expiresAtEpochMillis = nowMillis)
    }
    if (cacheControl.maxAgeSeconds > 0) {
      val ageSeconds = headers["Age"]?.trim()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
      val effectiveSeconds = (cacheControl.maxAgeSeconds.toLong() - ageSeconds).coerceAtLeast(0L)
      val boundedMillis = (effectiveSeconds * 1000L).coerceAtMost(MAX_CACHE_TTL_MILLIS)
      return CacheDirective(cacheable = true, expiresAtEpochMillis = nowMillis + boundedMillis)
    }
    val expiresHeader = headers["Expires"]?.let(::parseHttpDateMillis)
    if (expiresHeader != null) {
      val dateHeader = headers["Date"]?.let(::parseHttpDateMillis)
      val ttlMillis =
        if (dateHeader != null) {
          (expiresHeader - dateHeader).coerceIn(0L, MAX_CACHE_TTL_MILLIS)
        } else {
          (expiresHeader - nowMillis).coerceIn(0L, MAX_CACHE_TTL_MILLIS)
        }
      return CacheDirective(cacheable = true, expiresAtEpochMillis = nowMillis + ttlMillis)
    }
    // Without explicit cache headers, require fresh fetch/conditional revalidation on next lookup.
    return CacheDirective(cacheable = true, expiresAtEpochMillis = nowMillis)
  }

  private fun parseHttpDateMillis(raw: String): Long? {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return null
    for (pattern in HTTP_DATE_PATTERNS) {
      val formatter =
        SimpleDateFormat(pattern, Locale.US).apply {
          isLenient = false
          timeZone = TimeZone.getTimeZone("GMT")
        }
      try {
        val date: Date? = formatter.parse(trimmed)
        if (date != null) return date.time
      } catch (_: ParseException) {
        // Try next standard HTTP date format.
      }
    }
    return null
  }

  private fun tryAcquireUnknownKidRefreshQuotaLocked(nowMillis: Long): Boolean {
    while (unknownKidRefreshTimestamps.isNotEmpty() &&
      nowMillis - unknownKidRefreshTimestamps.first() >= unknownKidWindowMillis
    ) {
      unknownKidRefreshTimestamps.removeFirst()
    }
    if (unknownKidRefreshTimestamps.size >= maxUnknownKidRefreshesPerWindow) {
      return false
    }
    unknownKidRefreshTimestamps.addLast(nowMillis)
    return true
  }

  private fun rememberNegativeKidLocked(kid: String, nowMillis: Long) {
    if (negativeUnknownKidTtlMillis <= 0L) return
    val iterator = negativeUnknownKids.entries.iterator()
    while (iterator.hasNext()) {
      if (iterator.next().value <= nowMillis) {
        iterator.remove()
      }
    }
    while (negativeUnknownKids.size >= MAX_NEGATIVE_CACHE_ENTRIES) {
      val eldestKey = negativeUnknownKids.keys.firstOrNull() ?: break
      negativeUnknownKids.remove(eldestKey)
    }
    negativeUnknownKids[kid] = nowMillis + negativeUnknownKidTtlMillis
  }

  private data class ParsedJwks(
    val keysByKid: Map<String, RSAKey>,
    val ambiguousKids: Set<String>,
  )

  private data class CachedJwksSnapshot(
    val keysByKid: Map<String, RSAKey>,
    val ambiguousKids: Set<String>,
    val expiresAtEpochMillis: Long,
    val eTag: String?,
    val lastModified: String?,
    val fetchedAtEpochMillis: Long,
  )

  private data class CacheDirective(
    val cacheable: Boolean,
    val expiresAtEpochMillis: Long,
  )

  private sealed interface FetchOutcome {
    data class Ready(val transientKeys: ParsedJwks?) : FetchOutcome

    data class Failed(val reason: String, val cause: Throwable? = null) : FetchOutcome
  }

  private sealed interface HttpFetchResult {
    data class HttpResponse(
      val code: Int,
      val isRedirect: Boolean,
      val headers: Headers,
      val body: String,
      val finalScheme: String,
      val finalHost: String,
      val finalPath: String,
    ) : HttpFetchResult

    data class NetworkError(val cause: IOException) : HttpFetchResult
  }

  companion object {
    private const val MIN_RSA_KEY_BITS = 2048
    private const val MAX_JWKS_BODY_BYTES = 1_048_576L
    private const val MAX_CACHE_TTL_MILLIS = 86_400_000L
    private const val MAX_TIMEOUT_MILLIS = 15_000L
    private const val MAX_CALL_TIMEOUT_MILLIS = 30_000L
    private const val DEFAULT_CALL_TIMEOUT_MILLIS = 15_000L
    private const val DEFAULT_MAX_UNKNOWN_KID_REFRESHES = 5
    private const val DEFAULT_UNKNOWN_KID_WINDOW_MILLIS = 60_000L
    private const val DEFAULT_NEGATIVE_KID_TTL_MILLIS = 30_000L
    private const val MAX_NEGATIVE_CACHE_ENTRIES = 128

    private val HTTP_DATE_PATTERNS =
      listOf(
        "EEE, dd MMM yyyy HH:mm:ss zzz",
        "EEEE, dd-MMM-yy HH:mm:ss zzz",
        "EEE MMM d HH:mm:ss yyyy",
      )

    fun defaultHttpClient(): OkHttpClient =
      OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
  }
}
