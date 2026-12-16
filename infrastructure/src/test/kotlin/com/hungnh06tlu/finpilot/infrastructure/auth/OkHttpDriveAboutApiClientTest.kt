package com.hungnh06tlu.finpilot.infrastructure.auth

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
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
  fun fetchesAndParsesDriveAboutUserAndMapsHttpStatuses() = runTest {
    var observedAuthHeader: String? = null
    var statusToReturn = 200
    var bodyToReturn =
      """
      {
        "user": {
          "displayName": "Owner FinPilot",
          "emailAddress": "owner@gmail.com",
          "permissionId": "perm-999888",
          "me": true
        }
      }
      """.trimIndent()

    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/drive/v3/about") { exchange ->
      observedAuthHeader = exchange.requestHeaders.getFirst("Authorization")
      val bytes = bodyToReturn.toByteArray(Charsets.UTF_8)
      exchange.sendResponseHeaders(statusToReturn, bytes.size.toLong())
      exchange.responseBody.use { it.write(bytes) }
    }
    server.start()

    try {
      val endpoint = "http://127.0.0.1:${server.address.port}/drive/v3/about?fields=user(emailAddress,displayName,permissionId,me)"
      val client = OkHttpDriveAboutApiClient(endpointUrl = endpoint)

      val ok = client.fetchAboutUser("secret-access-token-123")
      assertEquals("Bearer secret-access-token-123", observedAuthHeader)
      assertTrue(ok is DriveAboutLookupResult.Success)
      val user = (ok as DriveAboutLookupResult.Success).user
      assertEquals("owner@gmail.com", user.emailAddress)
      assertEquals("Owner FinPilot", user.displayName)
      assertEquals("perm-999888", user.permissionId)
      assertTrue(user.isMe)

      statusToReturn = 401
      bodyToReturn = """{"error":{"code":401,"message":"Invalid Credentials"}}"""
      val unauthorized = client.fetchAboutUser("expired-token")
      assertTrue(unauthorized is DriveAboutLookupResult.UnauthorizedOrRevoked)
      assertEquals(401, (unauthorized as DriveAboutLookupResult.UnauthorizedOrRevoked).httpCode)

      statusToReturn = 503
      bodyToReturn = """{"error":{"code":503,"message":"Unavailable"}}"""
      val transient = client.fetchAboutUser("valid-token")
      assertTrue(transient is DriveAboutLookupResult.NetworkOrTransientError)
    } finally {
      server.stop(0)
    }
  }
}
