package com.hungnh06tlu.finpilot.infrastructure.auth

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject

/**
 * Calls Google Drive v3 `about.get` (`fields=user(emailAddress,displayName,permissionId,me)`)
 * using the granted OAuth2 access token to identify the Drive-authorized Google account without
 * performing any file/AppDataFolder CRUD (`P01-004` vs `P01-005`).
 *
 * Security invariants:
 * - Enforces HTTPS against `www.googleapis.com/drive/v3/about`.
 * - Disables redirects so bearer tokens are never forwarded to unexpected hosts.
 * - NEVER logs the `Authorization` header or access token.
 */
class OkHttpDriveAboutApiClient(
  okHttpClient: OkHttpClient = defaultHttpClient(),
  endpointUrl: String = FinPilotOAuthConstants.DRIVE_ABOUT_USER_URL,
) : DriveAboutApiClient {

  private val validatedEndpointUrl = FinPilotOAuthConstants.validateDriveAboutEndpointUrl(endpointUrl)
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

  override suspend fun fetchAboutUser(accessToken: String): DriveAboutLookupResult {
    if (accessToken.isBlank()) {
      return DriveAboutLookupResult.UnauthorizedOrRevoked(
        httpCode = 401,
        message = "Drive access token is blank.",
      )
    }

    val request =
      Request.Builder()
        .url(validatedEndpointUrl)
        .get()
        .header("Authorization", "Bearer $accessToken")
        .header("Accept", "application/json")
        .build()

    return suspendCancellableCoroutine { continuation ->
      val call = hardenedClient.newCall(request)
      continuation.invokeOnCancellation { call.cancel() }

      call.enqueue(
        object : Callback {
          override fun onFailure(call: Call, e: IOException) {
            if (continuation.isActive) {
              continuation.resume(
                DriveAboutLookupResult.NetworkOrTransientError(
                  e.message ?: "Network failure while verifying Drive account identity.",
                ),
              )
            }
          }

          override fun onResponse(call: Call, response: Response) {
            response.use { res ->
              val outcome =
                if (res.isRedirect || res.code in 300..399) {
                  DriveAboutLookupResult.Failure(
                    "Google Drive about.get returned disallowed redirect (HTTP ${res.code}).",
                  )
                } else {
                  mapHttpResponse(res.code, res.body?.string().orEmpty())
                }
              if (continuation.isActive) {
                continuation.resume(outcome)
              }
            }
          }
        },
      )
    }
  }

  internal fun mapHttpResponse(code: Int, rawBody: String): DriveAboutLookupResult {
    return when {
      code in 200..299 -> parseAboutBody(rawBody)
      code == 401 || code == 403 ->
        DriveAboutLookupResult.UnauthorizedOrRevoked(
          httpCode = code,
          message = "Drive access token was rejected or lacks drive.appdata permission (HTTP $code).",
        )
      code == 429 || code in 500..599 ->
        DriveAboutLookupResult.NetworkOrTransientError(
          "Google Drive service temporarily unavailable (HTTP $code).",
        )
      else ->
        DriveAboutLookupResult.Failure("Unexpected HTTP $code from Drive about.get.")
    }
  }

  private fun parseAboutBody(rawBody: String): DriveAboutLookupResult {
    if (rawBody.isBlank()) {
      return DriveAboutLookupResult.Failure("Drive about.get returned an empty body.")
    }
    return try {
      val root = JSONObject(rawBody)
      val userObj =
        root.optJSONObject("user")
          ?: return DriveAboutLookupResult.Failure("Drive about.get response did not include 'user'.")
      val email = userObj.optString("emailAddress", "").trim().ifBlank { null }
      val displayName = userObj.optString("displayName", "").trim().ifBlank { null }
      val permissionId = userObj.optString("permissionId", "").trim().ifBlank { null }
      val isMe = userObj.optBoolean("me", true)
      DriveAboutLookupResult.Success(
        DriveAboutUser(
          emailAddress = email,
          displayName = displayName,
          permissionId = permissionId,
          isMe = isMe,
        ),
      )
    } catch (ex: Exception) {
      DriveAboutLookupResult.Failure("Failed to parse Drive about.get JSON response.")
    }
  }

  companion object {
    private const val MAX_TIMEOUT_MILLIS = 15_000L
    private const val MAX_CALL_TIMEOUT_MILLIS = 30_000L
    private const val DEFAULT_CALL_TIMEOUT_MILLIS = 15_000L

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
