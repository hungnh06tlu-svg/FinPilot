package com.hungnh06tlu.finpilot.infrastructure.drive

import com.hungnh06tlu.finpilot.application.contract.AppError
import com.hungnh06tlu.finpilot.application.contract.AppResult
import com.hungnh06tlu.finpilot.application.contract.AuthFailureReason
import com.hungnh06tlu.finpilot.application.port.AccountMatchStatus
import com.hungnh06tlu.finpilot.application.port.AuthGateway
import com.hungnh06tlu.finpilot.application.port.AuthSessionSnapshot
import com.hungnh06tlu.finpilot.application.port.AuthenticatedAccount
import com.hungnh06tlu.finpilot.application.port.DriveScopeStatus
import com.hungnh06tlu.finpilot.infrastructure.auth.DriveAccessTokenProvider
import java.util.UUID
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer

internal object FakeDriveTestFixtures {

  fun matchedSnapshot(
    accountId: String = "sub-owner-001",
    email: String = "owner@gmail.com",
    permissionId: String = "perm-001",
  ): AuthSessionSnapshot =
    AuthSessionSnapshot(
      signedInAccount = AuthenticatedAccount(accountId = accountId, email = email, displayName = "Owner"),
      driveScopeStatus = DriveScopeStatus.GRANTED,
      driveAccountId = permissionId,
      accountMatchStatus = AccountMatchStatus.MATCHED,
      driveAccountEmail = email,
    )

  fun mockOkHttpClient(handler: (Request) -> Response): OkHttpClient =
    OkHttpClient.Builder()
      .addInterceptor { chain -> handler(chain.request()) }
      .build()

  fun jsonResponse(
    request: Request,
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
    for ((k, v) in headers) {
      builder.header(k, v)
    }
    return builder.build()
  }

  fun readRequestBodyUtf8(request: Request): String {
    val body = request.body ?: return ""
    val buffer = Buffer()
    body.writeTo(buffer)
    return buffer.readUtf8()
  }
}

internal class FakeAuthSessionAndTokenProvider(
  var snapshot: AuthSessionSnapshot = FakeDriveTestFixtures.matchedSnapshot(),
  var accessToken: String? = "fake-valid-drive-token-xyz",
) : AuthGateway, DriveAccessTokenProvider {

  override suspend fun getCurrentSession(): AppResult<AuthSessionSnapshot> =
    AppResult.Success(snapshot)

  override suspend fun verifyAccountMatch(): AppResult<AuthSessionSnapshot> =
    AppResult.Success(snapshot)

  override suspend fun requestSignIn(): AppResult<AuthSessionSnapshot> =
    AppResult.Success(snapshot)

  override suspend fun requestDriveAppDataScope(): AppResult<AuthSessionSnapshot> =
    AppResult.Success(snapshot)

  override suspend fun signOut(): AppResult<Unit> =
    AppResult.Success(Unit)

  override suspend fun requireAuthorizedAccessToken(): AppResult<String> {
    if (snapshot.signedInAccount == null) {
      return AppResult.Failure(
        AppError.AuthorizationError(AuthFailureReason.NOT_SIGNED_IN, "Not signed in."),
      )
    }
    if (snapshot.driveScopeStatus != DriveScopeStatus.GRANTED || !snapshot.isReadyForDriveIo) {
      return AppResult.Failure(
        AppError.AuthorizationError(AuthFailureReason.ACCOUNT_MISMATCH, "Not authorized."),
      )
    }
    val tok = accessToken
    if (tok.isNullOrBlank()) {
      return AppResult.Failure(
        AppError.AuthorizationError(AuthFailureReason.SESSION_EXPIRED, "Token unavailable."),
      )
    }
    return AppResult.Success(tok)
  }
}

internal class InMemoryFakeDriveAppDataClient : DriveAppDataClient {
  data class StoredFile(
    var metadata: DriveAppDataFileMetadata,
    var content: String,
  )

  val filesById = LinkedHashMap<String, StoredFile>()
  val duplicateIdsByName = LinkedHashMap<String, MutableList<StoredFile>>()
  var totalCalls: Int = 0
  var listCalls: Int = 0
  var createCalls: Int = 0
  var updateCalls: Int = 0
  var deleteCalls: Int = 0
  var downloadCalls: Int = 0
  var forcedOutcomeOnNextList: DriveApiOutcome<List<DriveAppDataFileMetadata>>? = null
  var forcedOutcomeOnNextDownload: DriveApiOutcome<String>? = null
  var forcedOutcomeOnNextCreate: DriveApiOutcome<DriveAppDataFileMetadata>? = null
  var forcedOutcomeOnNextUpdate: DriveApiOutcome<DriveAppDataFileMetadata>? = null
  var forcedOutcomeOnNextDelete: DriveApiOutcome<Unit>? = null
  var lastCreatedParents: List<String>? = null
  var lastUpdatedIfMatch: String? = null
  private var nextSeq = 1
  private var versionSeq = 10L

  fun putRawFile(
    id: String = "drive-file-${nextSeq++}",
    name: String,
    content: String,
    parents: List<String> = listOf(DriveAppDataConstants.APP_DATA_FOLDER),
    version: Long = versionSeq++,
    appProperties: Map<String, String> = emptyMap(),
  ): StoredFile {
    val meta =
      DriveAppDataFileMetadata(
        id = id,
        name = name,
        parents = parents,
        version = version,
        headRevisionId = "rev-$version",
        md5Checksum = "md5-$id",
        modifiedTimeIso = "2026-12-16T00:00:00.000Z",
        modifiedTimeEpochMillis = 1_765_843_200_000L,
        mimeType = "application/json",
        appProperties = appProperties,
      )
    val stored = StoredFile(meta, content)
    filesById[id] = stored
    return stored
  }

  override suspend fun listFiles(
    exactFileName: String,
    accessToken: String,
  ): DriveApiOutcome<List<DriveAppDataFileMetadata>> {
    totalCalls += 1
    listCalls += 1
    forcedOutcomeOnNextList?.let {
      forcedOutcomeOnNextList = null
      return it
    }
    val matches = filesById.values.filter { it.metadata.name == exactFileName }.map { it.metadata }
    return DriveApiOutcome.Success(matches)
  }

  override suspend fun getFileMetadata(
    fileId: String,
    accessToken: String,
  ): DriveApiOutcome<DriveAppDataFileMetadata> {
    totalCalls += 1
    val stored = filesById[fileId] ?: return DriveApiOutcome.HttpError(404, "notFound", "Not found")
    return DriveApiOutcome.Success(stored.metadata)
  }

  override suspend fun downloadFileContent(
    fileId: String,
    accessToken: String,
    maxBytes: Long,
  ): DriveApiOutcome<String> {
    totalCalls += 1
    downloadCalls += 1
    forcedOutcomeOnNextDownload?.let {
      forcedOutcomeOnNextDownload = null
      return it
    }
    val stored = filesById[fileId] ?: return DriveApiOutcome.HttpError(404, "notFound", "Not found")
    return DriveApiOutcome.Success(stored.content)
  }

  override suspend fun createJsonFile(
    fileName: String,
    jsonContent: String,
    parents: List<String>,
    appProperties: Map<String, String>,
    accessToken: String,
  ): DriveApiOutcome<DriveAppDataFileMetadata> {
    totalCalls += 1
    createCalls += 1
    lastCreatedParents = parents
    DriveAppDataConstants.validateAppDataParentOnly(parents)
    forcedOutcomeOnNextCreate?.let {
      forcedOutcomeOnNextCreate = null
      return it
    }
    val id = "drive-${UUID.randomUUID().toString().take(8)}-${nextSeq++}"
    val stored = putRawFile(id = id, name = fileName, content = jsonContent, parents = parents, appProperties = appProperties)
    return DriveApiOutcome.Success(stored.metadata)
  }

  override suspend fun updateJsonFile(
    fileId: String,
    fileName: String,
    jsonContent: String,
    ifMatchVersionOrEtag: String?,
    appProperties: Map<String, String>,
    accessToken: String,
  ): DriveApiOutcome<DriveAppDataFileMetadata> {
    totalCalls += 1
    updateCalls += 1
    lastUpdatedIfMatch = ifMatchVersionOrEtag
    forcedOutcomeOnNextUpdate?.let {
      forcedOutcomeOnNextUpdate = null
      return it
    }
    val existing = filesById[fileId] ?: return DriveApiOutcome.HttpError(404, "notFound", "Not found")
    val nextVer = (existing.metadata.version ?: 0L) + 1L
    val updatedMeta =
      existing.metadata.copy(
        name = fileName,
        version = nextVer,
        headRevisionId = "rev-$nextVer",
        appProperties = appProperties,
      )
    existing.metadata = updatedMeta
    existing.content = jsonContent
    return DriveApiOutcome.Success(updatedMeta)
  }

  override suspend fun deleteFile(
    fileId: String,
    accessToken: String,
  ): DriveApiOutcome<Unit> {
    totalCalls += 1
    deleteCalls += 1
    forcedOutcomeOnNextDelete?.let {
      forcedOutcomeOnNextDelete = null
      return it
    }
    if (filesById.remove(fileId) == null) {
      return DriveApiOutcome.HttpError(404, "notFound", "Not found")
    }
    return DriveApiOutcome.Success(Unit)
  }
}
