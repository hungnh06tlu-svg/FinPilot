package com.hungnh06tlu.finpilot.infrastructure.drive

import com.hungnh06tlu.finpilot.application.contract.AppError
import com.hungnh06tlu.finpilot.application.contract.AuthFailureReason
import com.hungnh06tlu.finpilot.application.contract.AvailabilityReason
import com.hungnh06tlu.finpilot.application.contract.ConflictReason
import com.hungnh06tlu.finpilot.application.contract.ResourceKind
import com.hungnh06tlu.finpilot.application.contract.SpaceRef
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OkHttpDriveAppDataClientTest {

  @Test
  fun listCreateGetDownloadUpdateDeleteStrictlyTargetAppDataFolderAndNeverLogTokens() = runTest {
    val logs = mutableListOf<String>()
    val secretToken = "ya29.super-secret-drive-token"
    val requests = mutableListOf<RecordedHttpCall>()

    val mockClient =
      FakeDriveTestFixtures.mockOkHttpClient { req ->
        val rawBody = FakeDriveTestFixtures.readRequestBodyUtf8(req)
        requests.add(
          RecordedHttpCall(
            method = req.method,
            url = req.url.toString(),
            spaces = req.url.queryParameter("spaces"),
            q = req.url.queryParameter("q"),
            uploadType = req.url.queryParameter("uploadType"),
            authHeader = req.header("Authorization"),
            ifMatch = req.header("If-Match"),
            body = rawBody,
          ),
        )
        when {
          req.method == "GET" && req.url.encodedPath == "/drive/v3/files" && req.url.queryParameter("alt") == null ->
            FakeDriveTestFixtures.jsonResponse(
              req,
              200,
              """{"files":[{"id":"file-1","name":"manifest.json","parents":["appDataFolder"],"version":3,"headRevisionId":"h3","md5Checksum":"abc","modifiedTime":"2026-12-16T10:00:00.000Z","mimeType":"application/json","appProperties":{"finpilotFormat":"finpilot.manifest.v1"}}]}""",
            )
          req.method == "GET" && req.url.encodedPath == "/drive/v3/files/file-1" && req.url.queryParameter("alt") == "media" ->
            FakeDriveTestFixtures.jsonResponse(req, 200, """{"schemaVersion":1}""")
          req.method == "GET" && req.url.encodedPath == "/drive/v3/files/file-1" ->
            FakeDriveTestFixtures.jsonResponse(
              req,
              200,
              """{"id":"file-1","name":"manifest.json","parents":["appDataFolder"],"version":3,"headRevisionId":"h3","md5Checksum":"abc","modifiedTime":"2026-12-16T10:00:00.000Z"}""",
            )
          req.method == "POST" && req.url.encodedPath == "/upload/drive/v3/files" ->
            FakeDriveTestFixtures.jsonResponse(
              req,
              200,
              """{"id":"file-2","name":"space_sp1.json","parents":["appDataFolder"],"version":1,"headRevisionId":"h1"}""",
            )
          req.method == "PATCH" && req.url.encodedPath == "/upload/drive/v3/files/file-2" ->
            FakeDriveTestFixtures.jsonResponse(
              req,
              200,
              """{"id":"file-2","name":"space_sp1.json","parents":["appDataFolder"],"version":2,"headRevisionId":"h2"}""",
            )
          req.method == "DELETE" && req.url.encodedPath == "/drive/v3/files/file-2" ->
            FakeDriveTestFixtures.jsonResponse(req, 204, "")
          else -> FakeDriveTestFixtures.jsonResponse(req, 404, """{"error":{"code":404,"message":"Not Found"}}""")
        }
      }

    val client =
      OkHttpDriveAppDataClient(
        okHttpClient = mockClient,
        logger = { event -> logs.add(event) },
      )

    val listRes = client.listFiles("manifest.json", secretToken)
    assertTrue(listRes is DriveApiOutcome.Success)
    assertEquals(1, (listRes as DriveApiOutcome.Success).data.size)
    assertEquals("appDataFolder", requests[0].spaces)
    assertTrue(requests[0].q!!.contains("'appDataFolder' in parents"))
    assertTrue(requests[0].q!!.contains("name = 'manifest.json'"))
    assertEquals("Bearer $secretToken", requests[0].authHeader)

    val metaRes = client.getFileMetadata("file-1", secretToken)
    assertTrue(metaRes is DriveApiOutcome.Success)
    assertEquals(3L, (metaRes as DriveApiOutcome.Success).data.version)

    val downloadRes = client.downloadFileContent("file-1", secretToken)
    assertTrue(downloadRes is DriveApiOutcome.Success)
    assertEquals("""{"schemaVersion":1}""", (downloadRes as DriveApiOutcome.Success).data)

    val createRes =
      client.createJsonFile(
        fileName = "space_sp1.json",
        jsonContent = """{"spaceId":"sp1"}""",
        parents = listOf(DriveAppDataConstants.APP_DATA_FOLDER),
        appProperties = mapOf("finpilotSpaceId" to "sp1"),
        accessToken = secretToken,
      )
    assertTrue(createRes is DriveApiOutcome.Success)
    val createCall = requests[3]
    assertEquals("POST", createCall.method)
    assertEquals("multipart", createCall.uploadType)
    assertTrue(createCall.body.contains(""""parents":["appDataFolder"]"""))
    assertFalse(createCall.body.contains(secretToken))

    val updateRes =
      client.updateJsonFile(
        fileId = "file-2",
        fileName = "space_sp1.json",
        jsonContent = """{"spaceId":"sp1","rev":2}""",
        ifMatchVersionOrEtag = "1",
        accessToken = secretToken,
      )
    assertTrue(updateRes is DriveApiOutcome.Success)
    assertEquals("1", requests[4].ifMatch)

    val deleteRes = client.deleteFile("file-2", secretToken)
    assertTrue(deleteRes is DriveApiOutcome.Success)

    assertTrue(logs.isNotEmpty())
    assertTrue(logs.none { it.contains(secretToken) || it.contains("Bearer") })
  }

  @Test
  fun rejectsAnyNonAppDataFolderParentAndInvalidEndpointsOrRedirects() = runTest {
    var networkCalled = false
    val mockClient =
      FakeDriveTestFixtures.mockOkHttpClient { req ->
        networkCalled = true
        FakeDriveTestFixtures.jsonResponse(req, 302, "", headers = mapOf("Location" to "https://evil.example.com"))
      }

    val client = OkHttpDriveAppDataClient(okHttpClient = mockClient)

    for (badParents in listOf(emptyList(), listOf("root"), listOf("MyDrive"), listOf("appDataFolder", "root"))) {
      val res =
        client.createJsonFile(
          fileName = "manifest.json",
          jsonContent = "{}",
          parents = badParents,
          accessToken = "tok",
        )
      assertTrue("Expected ProtocolError for parents=$badParents", res is DriveApiOutcome.ProtocolError)
    }
    assertFalse("No HTTP request may execute for forbidden parent lists", networkCalled)

    val redirectRes = client.listFiles("manifest.json", "tok")
    assertTrue(redirectRes is DriveApiOutcome.ProtocolError)

    for (badEndpoint in listOf(
      "http://www.googleapis.com/drive/v3/files",
      "https://evil.example.com/drive/v3/files",
      "https://www.googleapis.com:8443/drive/v3/files",
      "https://user:pass@www.googleapis.com/drive/v3/files",
      "https://www.googleapis.com/drive/v3/about",
      "https://www.googleapis.com/drive/v3/files?spaces=drive",
    )) {
      var threw = false
      try {
        OkHttpDriveAppDataClient(filesBaseUrl = badEndpoint)
      } catch (_: IllegalArgumentException) {
        threw = true
      }
      assertTrue("Expected invalid endpoint rejection for $badEndpoint", threw)
    }
  }

  @Test
  fun mapsHttpErrorCodesTimeoutsNetworkFailuresAndMalformedResponsesAccurately() = runTest {
    var nextCode = 401
    var nextBody = """{"error":{"code":401,"message":"Invalid Credentials"}}"""
    var nextException: IOException? = null

    val mockClient =
      FakeDriveTestFixtures.mockOkHttpClient { req ->
        nextException?.let { throw it }
        FakeDriveTestFixtures.jsonResponse(req, nextCode, nextBody)
      }
    val client = OkHttpDriveAppDataClient(okHttpClient = mockClient)
    val spaceRef = SpaceRef("space_a")

    // 401
    val err401 = DriveErrorMapper.mapApiFailure(client.listFiles("manifest.json", "tok"), ResourceKind.SPACE, "space_a", spaceRef)
    assertEquals(AuthFailureReason.SESSION_EXPIRED, (err401 as AppError.AuthorizationError).reason)

    // 403 permission denied
    nextCode = 403
    nextBody = """{"error":{"errors":[{"reason":"insufficientPermissions"}],"message":"Insufficient Permission"}}"""
    val err403Auth = DriveErrorMapper.mapApiFailure(client.listFiles("manifest.json", "tok"), ResourceKind.SPACE, "space_a", spaceRef)
    assertEquals(AuthFailureReason.DRIVE_SCOPE_MISSING, (err403Auth as AppError.AuthorizationError).reason)

    // 403 rateLimitExceeded
    nextBody = """{"error":{"errors":[{"reason":"userRateLimitExceeded"}],"message":"Rate Limit Exceeded"}}"""
    val err403Rate = DriveErrorMapper.mapApiFailure(client.listFiles("manifest.json", "tok"), ResourceKind.SPACE, "space_a", spaceRef)
    assertEquals(AvailabilityReason.RATE_LIMITED, (err403Rate as AppError.UnavailableError).reason)

    // 403 storageQuotaExceeded
    nextBody = """{"error":{"errors":[{"reason":"storageQuotaExceeded"}],"message":"Quota Exceeded"}}"""
    val err403Quota = DriveErrorMapper.mapApiFailure(client.listFiles("manifest.json", "tok"), ResourceKind.SPACE, "space_a", spaceRef)
    assertEquals(ConflictReason.QUOTA_EXCEEDED, (err403Quota as AppError.ConflictError).reason)

    // 404
    nextCode = 404
    nextBody = """{"error":{"code":404,"message":"File not found"}}"""
    val err404 = DriveErrorMapper.mapApiFailure(client.downloadFileContent("file-1", "tok"), ResourceKind.SPACE, "space_a", spaceRef)
    assertTrue(err404 is AppError.NotFoundError)

    // 409 & 412
    for (conflictCode in listOf(409, 412)) {
      nextCode = conflictCode
      nextBody = """{"error":{"code":$conflictCode,"message":"Conflict"}}"""
      val errConflict = DriveErrorMapper.mapApiFailure(client.updateJsonFile("file-1", "space_a.json", "{}", accessToken = "tok"), ResourceKind.SPACE, "space_a", spaceRef)
      assertEquals(ConflictReason.REMOTE_REVISION_MISMATCH, (errConflict as AppError.ConflictError).reason)
    }

    // 429
    nextCode = 429
    nextBody = """{"error":{"code":429,"message":"Too Many Requests"}}"""
    val err429 = DriveErrorMapper.mapApiFailure(client.listFiles("manifest.json", "tok"), ResourceKind.SPACE, "space_a", spaceRef)
    assertEquals(AvailabilityReason.RATE_LIMITED, (err429 as AppError.UnavailableError).reason)

    // 5xx
    nextCode = 503
    nextBody = """{"error":{"code":503,"message":"Backend Error"}}"""
    val err503 = DriveErrorMapper.mapApiFailure(client.listFiles("manifest.json", "tok"), ResourceKind.SPACE, "space_a", spaceRef)
    assertEquals(AvailabilityReason.SERVICE_TEMPORARILY_UNAVAILABLE, (err503 as AppError.UnavailableError).reason)

    // Malformed list JSON response
    nextCode = 200
    nextBody = "{not valid json"
    val errMalformed = DriveErrorMapper.mapApiFailure(client.listFiles("manifest.json", "tok"), ResourceKind.SPACE, "space_a", spaceRef)
    assertEquals("DRIVE_PROTOCOL_ERROR", (errMalformed as AppError.UnexpectedError).code)

    // Timeout
    nextException = SocketTimeoutException("read timed out")
    val errTimeout = DriveErrorMapper.mapApiFailure(client.listFiles("manifest.json", "tok"), ResourceKind.SPACE, "space_a", spaceRef)
    assertEquals(AvailabilityReason.NETWORK_UNAVAILABLE, (errTimeout as AppError.UnavailableError).reason)

    // Generic IOException
    nextException = IOException("network unreachable")
    val errNet = DriveErrorMapper.mapApiFailure(client.listFiles("manifest.json", "tok"), ResourceKind.SPACE, "space_a", spaceRef)
    assertEquals(AvailabilityReason.NETWORK_UNAVAILABLE, (errNet as AppError.UnavailableError).reason)
  }

  private data class RecordedHttpCall(
    val method: String,
    val url: String,
    val spaces: String?,
    val q: String?,
    val uploadType: String?,
    val authHeader: String?,
    val ifMatch: String?,
    val body: String,
  )
}
