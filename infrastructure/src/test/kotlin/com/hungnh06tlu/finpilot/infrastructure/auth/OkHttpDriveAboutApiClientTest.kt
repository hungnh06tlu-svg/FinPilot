package com.hungnh06tlu.finpilot.infrastructure.auth

import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OkHttpDriveAboutApiClientTest {

  @Test
  fun fetchesAndParsesDriveAboutUserOverHttpsAndMapsHttpAndRedirectStatuses() = runTest {
    val observedAuthHeader = AtomicReference<String?>(null)
    val observedUrl = AtomicReference<String?>(null)
    val statusToReturn = AtomicInteger(200)
    val locationHeader = AtomicReference<String?>(null)
    val bodyToReturn =
      AtomicReference(
        """
        {
          "user": {
            "displayName": "Owner FinPilot",
            "emailAddress": "owner@gmail.com",
            "permissionId": "perm-999888",
            "me": true
          }
        }
        """.trimIndent(),
      )

    val mockClient =
      TestGoogleRsaKeyFixtures.mockOkHttpClient { req ->
        observedAuthHeader.set(req.header("Authorization"))
        observedUrl.set(req.url.toString())
        val headers =
          locationHeader.get()?.let { mapOf("Location" to it) } ?: emptyMap()
        TestGoogleRsaKeyFixtures.jsonResponse(
          request = req,
          code = statusToReturn.get(),
          body = bodyToReturn.get(),
          headers = headers,
        )
      }

    val client = OkHttpDriveAboutApiClient(okHttpClient = mockClient)

    val ok = client.fetchAboutUser("secret-access-token-123")
    assertEquals("Bearer secret-access-token-123", observedAuthHeader.get())
    assertEquals(FinPilotOAuthConstants.DRIVE_ABOUT_USER_URL, observedUrl.get())
    assertTrue(ok is DriveAboutLookupResult.Success)
    val user = (ok as DriveAboutLookupResult.Success).user
    assertEquals("owner@gmail.com", user.emailAddress)
    assertEquals("Owner FinPilot", user.displayName)
    assertEquals("perm-999888", user.permissionId)
    assertTrue(user.isMe)

    statusToReturn.set(401)
    bodyToReturn.set("""{"error":{"code":401,"message":"Invalid Credentials"}}""")
    val unauthorized = client.fetchAboutUser("expired-token")
    assertTrue(unauthorized is DriveAboutLookupResult.UnauthorizedOrRevoked)
    assertEquals(401, (unauthorized as DriveAboutLookupResult.UnauthorizedOrRevoked).httpCode)

    statusToReturn.set(503)
    bodyToReturn.set("""{"error":{"code":503,"message":"Unavailable"}}""")
    val transient = client.fetchAboutUser("valid-token")
    assertTrue(transient is DriveAboutLookupResult.NetworkOrTransientError)

    // Disallowed redirect MUST fail closed without following to untrusted host
    statusToReturn.set(302)
    locationHeader.set("https://evil.example.com/steal-token")
    bodyToReturn.set("")
    val redirect = client.fetchAboutUser("valid-token")
    assertTrue(redirect is DriveAboutLookupResult.Failure)
  }

  @Test
  fun rejectsHttpMalformedUnexpectedHostAndPathEndpointsInConfigAndDriveClient() {
    val invalidDriveEndpoints =
      listOf(
        "",
        "not-a-valid-url",
        "http://www.googleapis.com/drive/v3/about?fields=user(emailAddress)",
        "http://127.0.0.1:8080/drive/v3/about",
        "https://evil.example.com/drive/v3/about",
        "https://www.googleapis.com:8443/drive/v3/about",
        "https://user:pass@www.googleapis.com/drive/v3/about",
        "https://www.googleapis.com/drive/v3/files",
      )

    for (endpoint in invalidDriveEndpoints) {
      var configThrew = false
      try {
        GoogleAuthConfig(serverClientId = "client-id", driveAboutEndpointUrl = endpoint)
      } catch (_: IllegalArgumentException) {
        configThrew = true
      }
      assertTrue("GoogleAuthConfig must reject invalid driveAboutEndpointUrl: $endpoint", configThrew)

      var clientThrew = false
      try {
        OkHttpDriveAboutApiClient(endpointUrl = endpoint)
      } catch (_: IllegalArgumentException) {
        clientThrew = true
      }
      assertTrue("OkHttpDriveAboutApiClient must reject invalid endpointUrl: $endpoint", clientThrew)
    }

    var skewRejected = false
    try {
      GoogleAuthConfig(serverClientId = "client-id", clockSkewSeconds = 600L)
    } catch (_: IllegalArgumentException) {
      skewRejected = true
    }
    assertTrue("Excessive clockSkewSeconds must be rejected", skewRejected)
  }
}
