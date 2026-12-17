package com.hungnh06tlu.finpilot.infrastructure.drive

import com.hungnh06tlu.finpilot.application.contract.AppError
import com.hungnh06tlu.finpilot.application.contract.AppResult
import com.hungnh06tlu.finpilot.application.contract.ConflictReason
import com.hungnh06tlu.finpilot.application.contract.ResourceKind
import com.hungnh06tlu.finpilot.application.contract.SpaceRef
import com.hungnh06tlu.finpilot.application.port.AuthGateway
import com.hungnh06tlu.finpilot.application.port.PortSpaceGuard
import com.hungnh06tlu.finpilot.application.port.SpaceDeletePrecondition
import com.hungnh06tlu.finpilot.application.port.SpaceDocumentSnapshot
import com.hungnh06tlu.finpilot.application.port.SpaceDocumentWrite
import com.hungnh06tlu.finpilot.application.port.SpaceRemoteMetadata
import com.hungnh06tlu.finpilot.application.port.SpaceRepository
import com.hungnh06tlu.finpilot.domain.isolation.SpaceIsolationException
import com.hungnh06tlu.finpilot.domain.isolation.SpaceIsolationGuard
import com.hungnh06tlu.finpilot.domain.model.SpaceId
import com.hungnh06tlu.finpilot.infrastructure.auth.DriveAccessTokenProvider
import com.hungnh06tlu.finpilot.infrastructure.auth.GoogleAuthGateway

/**
 * Infrastructure implementation of [SpaceRepository] backed by Google Drive API v3 `appDataFolder`
 * (`space_<spaceId>.json` / `finpilot.space.v1`, `P01-005`).
 */
class DriveSpaceRepository(
  authGateway: AuthGateway,
  accessTokenProvider: DriveAccessTokenProvider,
  private val driveClient: DriveAppDataClient = OkHttpDriveAppDataClient(),
) : SpaceRepository {

  constructor(
    googleAuthGateway: GoogleAuthGateway,
    driveClient: DriveAppDataClient = OkHttpDriveAppDataClient(),
  ) : this(
    authGateway = googleAuthGateway,
    accessTokenProvider = googleAuthGateway,
    driveClient = driveClient,
  )

  private val sessionGate = DriveAuthorizedSessionGate(authGateway, accessTokenProvider)

  override suspend fun loadSpace(spaceId: SpaceId): AppResult<SpaceDocumentSnapshot?> {
    val validSpaceId =
      try {
        SpaceIsolationGuard.requirePresentSpaceId(spaceId, "SpaceRepository.loadSpace")
      } catch (ex: SpaceIsolationException) {
        return AppResult.Failure(AppError.ValidationError(field = "spaceId", message = ex.message ?: "Invalid spaceId."))
      }

    val authCtx =
      when (val auth = sessionGate.authorizeDriveOperation()) {
        is AppResult.Success -> auth.data
        is AppResult.Failure -> return auth
      }

    val meta =
      when (val lookup = findSingleSpaceFileMetadata(validSpaceId, authCtx.accessToken)) {
        is AppResult.Success -> lookup.data ?: return AppResult.Success(null)
        is AppResult.Failure -> return lookup
      }

    return downloadAndDecodeSpace(validSpaceId, meta, authCtx.accessToken)
  }

  override suspend fun exists(spaceId: SpaceId): AppResult<Boolean> {
    val validSpaceId =
      try {
        SpaceIsolationGuard.requirePresentSpaceId(spaceId, "SpaceRepository.exists")
      } catch (ex: SpaceIsolationException) {
        return AppResult.Failure(AppError.ValidationError(field = "spaceId", message = ex.message ?: "Invalid spaceId."))
      }

    val authCtx =
      when (val auth = sessionGate.authorizeDriveOperation()) {
        is AppResult.Success -> auth.data
        is AppResult.Failure -> return auth
      }

    return when (val lookup = findSingleSpaceFileMetadata(validSpaceId, authCtx.accessToken)) {
      is AppResult.Success -> AppResult.Success(lookup.data != null)
      is AppResult.Failure -> lookup
    }
  }

  override suspend fun fetchRemoteMetadata(spaceId: SpaceId): AppResult<SpaceRemoteMetadata?> {
    val validSpaceId =
      try {
        SpaceIsolationGuard.requirePresentSpaceId(spaceId, "SpaceRepository.fetchRemoteMetadata")
      } catch (ex: SpaceIsolationException) {
        return AppResult.Failure(AppError.ValidationError(field = "spaceId", message = ex.message ?: "Invalid spaceId."))
      }

    val authCtx =
      when (val auth = sessionGate.authorizeDriveOperation()) {
        is AppResult.Success -> auth.data
        is AppResult.Failure -> return auth
      }

    val meta =
      when (val lookup = findSingleSpaceFileMetadata(validSpaceId, authCtx.accessToken)) {
        is AppResult.Success -> lookup.data ?: return AppResult.Success(null)
        is AppResult.Failure -> return lookup
      }

    return AppResult.Success(meta.toSpaceRemoteMetadata(validSpaceId))
  }

  override suspend fun saveSpace(
    spaceId: SpaceId,
    document: SpaceDocumentWrite,
  ): AppResult<SpaceDocumentSnapshot> {
    val ownership = PortSpaceGuard.verifySpaceOwnership(spaceId, document, "SpaceDocumentWrite")
    if (ownership is AppResult.Failure) return ownership

    val authCtx =
      when (val auth = sessionGate.authorizeDriveOperation()) {
        is AppResult.Success -> auth.data
        is AppResult.Failure -> return auth
      }

    val encoded =
      when (val res = AppDataJsonCodec.encodeSpaceDocument(spaceId, document)) {
        is AppResult.Success -> res.data
        is AppResult.Failure -> return res
      }

    val existingMeta =
      when (val lookup = findSingleSpaceFileMetadata(spaceId, authCtx.accessToken)) {
        is AppResult.Success -> lookup.data
        is AppResult.Failure -> return lookup
      }

    val props =
      mapOf(
        "finpilotFormat" to AppDataJsonCodec.SPACE_FORMAT,
        "finpilotSpaceId" to spaceId.value,
        "finpilotRevision" to document.nextRevision.toString(),
        "finpilotSchemaVersion" to document.schemaVersion.toString(),
      )

    if (existingMeta == null) {
      if ((document.expectedRevision != null && document.expectedRevision != 0L) ||
        !document.expectedRemoteVersion.isNullOrBlank()
      ) {
        return AppResult.Failure(
          AppError.ConflictError(
            spaceRef = SpaceRef(spaceId.value),
            reason = ConflictReason.REMOTE_REVISION_MISMATCH,
            message =
              "Expected existing Space '${spaceId.value}' (rev=${document.expectedRevision}), but remote file does not exist.",
          ),
        )
      }

      return when (
        val created =
          driveClient.createJsonFile(
            fileName = AppDataJsonCodec.spaceFileName(spaceId),
            jsonContent = encoded.fullFileJson,
            parents = listOf(DriveAppDataConstants.APP_DATA_FOLDER),
            appProperties = props,
            accessToken = authCtx.accessToken,
          )
      ) {
        is DriveApiOutcome.Success ->
          AppResult.Success(
            SpaceDocumentSnapshot(
              spaceId = spaceId,
              schemaVersion = document.schemaVersion,
              revision = document.nextRevision,
              lastClientOperationId = document.clientOperationId,
              payloadSha256 = encoded.contentSha256,
              serializedPayload = encoded.canonicalContentJson,
              updatedAtEpochMillis = document.updatedAtEpochMillis,
              remoteMetadata = created.data.toSpaceRemoteMetadata(spaceId, fallbackRevision = document.nextRevision),
            ),
          )
        else ->
          AppResult.Failure(
            DriveErrorMapper.mapApiFailure(
              outcome = created,
              resourceKind = ResourceKind.SPACE,
              resourceId = spaceId.value,
              spaceRef = SpaceRef(spaceId.value),
            ),
          )
      }
    }

    val remoteDoc =
      when (val decoded = downloadAndDecodeSpace(spaceId, existingMeta, authCtx.accessToken)) {
        is AppResult.Success -> decoded.data
        is AppResult.Failure -> return decoded
      }

    if (document.expectedRevision == null || document.expectedRevision != remoteDoc.revision) {
      return AppResult.Failure(
        AppError.ConflictError(
          spaceRef = SpaceRef(spaceId.value),
          reason = ConflictReason.REMOTE_REVISION_MISMATCH,
          message =
            "Expected revision ${document.expectedRevision} for Space '${spaceId.value}', but remote revision is ${remoteDoc.revision}.",
        ),
      )
    }

    val expectedRemoteVer = document.expectedRemoteVersion?.trim()?.ifBlank { null }
    if (expectedRemoteVer != null) {
      val actualRemoteVer = remoteDoc.remoteMetadata?.remoteVersion
      if (actualRemoteVer != expectedRemoteVer) {
        return AppResult.Failure(
          AppError.ConflictError(
            spaceRef = SpaceRef(spaceId.value),
            reason = ConflictReason.REMOTE_REVISION_MISMATCH,
            message =
              "Expected remote version '$expectedRemoteVer' for Space '${spaceId.value}', but remote version is '$actualRemoteVer'.",
          ),
        )
      }
    }

    if (document.nextRevision <= remoteDoc.revision) {
      return AppResult.Failure(
        AppError.ConflictError(
          spaceRef = SpaceRef(spaceId.value),
          reason = ConflictReason.INVALID_STATE_TRANSITION,
          message =
            "nextRevision (${document.nextRevision}) must be greater than current revision (${remoteDoc.revision}).",
        ),
      )
    }

    return when (
      val updated =
        driveClient.updateJsonFile(
          fileId = existingMeta.id,
          fileName = AppDataJsonCodec.spaceFileName(spaceId),
          jsonContent = encoded.fullFileJson,
          ifMatchVersionOrEtag = expectedRemoteVer ?: existingMeta.version?.toString(),
          appProperties = props,
          accessToken = authCtx.accessToken,
        )
    ) {
      is DriveApiOutcome.Success ->
        AppResult.Success(
          SpaceDocumentSnapshot(
            spaceId = spaceId,
            schemaVersion = document.schemaVersion,
            revision = document.nextRevision,
            lastClientOperationId = document.clientOperationId,
            payloadSha256 = encoded.contentSha256,
            serializedPayload = encoded.canonicalContentJson,
            updatedAtEpochMillis = document.updatedAtEpochMillis,
            remoteMetadata = updated.data.toSpaceRemoteMetadata(spaceId, fallbackRevision = document.nextRevision),
          ),
        )
      else ->
        AppResult.Failure(
          DriveErrorMapper.mapApiFailure(
            outcome = updated,
            resourceKind = ResourceKind.SPACE,
            resourceId = spaceId.value,
            spaceRef = SpaceRef(spaceId.value),
          ),
        )
    }
  }

  override suspend fun deleteSpaceData(
    spaceId: SpaceId,
    precondition: SpaceDeletePrecondition,
  ): AppResult<Unit> {
    val ownership = PortSpaceGuard.verifySpaceOwnership(spaceId, precondition, "SpaceDeletePrecondition")
    if (ownership is AppResult.Failure) return ownership

    if (precondition.expectedRevision == null && precondition.expectedRemoteVersion.isNullOrBlank()) {
      return AppResult.Failure(
        AppError.ValidationError(
          field = "precondition",
          message = "deleteSpaceData requires at least expectedRevision or expectedRemoteVersion.",
        ),
      )
    }

    val authCtx =
      when (val auth = sessionGate.authorizeDriveOperation()) {
        is AppResult.Success -> auth.data
        is AppResult.Failure -> return auth
      }

    val existingMeta =
      when (val lookup = findSingleSpaceFileMetadata(spaceId, authCtx.accessToken)) {
        is AppResult.Success ->
          lookup.data
            ?: return AppResult.Failure(
              AppError.NotFoundError(
                resourceType = ResourceKind.SPACE,
                resourceId = spaceId.value,
                message = "Space file '${AppDataJsonCodec.spaceFileName(spaceId)}' was not found in AppDataFolder.",
              ),
            )
        is AppResult.Failure -> return lookup
      }

    val remoteDoc =
      when (val decoded = downloadAndDecodeSpace(spaceId, existingMeta, authCtx.accessToken)) {
        is AppResult.Success -> decoded.data
        is AppResult.Failure -> return decoded
      }

    if (precondition.expectedRevision != null && precondition.expectedRevision != remoteDoc.revision) {
      return AppResult.Failure(
        AppError.ConflictError(
          spaceRef = SpaceRef(spaceId.value),
          reason = ConflictReason.REMOTE_REVISION_MISMATCH,
          message =
            "Delete precondition failed: expected revision ${precondition.expectedRevision}, actual revision ${remoteDoc.revision}.",
        ),
      )
    }

    val expectedVer = precondition.expectedRemoteVersion?.trim()?.ifBlank { null }
    if (expectedVer != null) {
      val actualVer = remoteDoc.remoteMetadata?.remoteVersion
      if (expectedVer != actualVer) {
        return AppResult.Failure(
          AppError.ConflictError(
            spaceRef = SpaceRef(spaceId.value),
            reason = ConflictReason.REMOTE_REVISION_MISMATCH,
            message =
              "Delete precondition failed: expected remote version '$expectedVer', actual '$actualVer'.",
          ),
        )
      }
    }

    return when (val deleted = driveClient.deleteFile(existingMeta.id, authCtx.accessToken)) {
      is DriveApiOutcome.Success -> AppResult.Success(Unit)
      else ->
        AppResult.Failure(
          DriveErrorMapper.mapApiFailure(
            outcome = deleted,
            resourceKind = ResourceKind.SPACE,
            resourceId = spaceId.value,
            spaceRef = SpaceRef(spaceId.value),
          ),
        )
    }
  }

  private suspend fun findSingleSpaceFileMetadata(
    spaceId: SpaceId,
    accessToken: String,
  ): AppResult<DriveAppDataFileMetadata?> {
    val fileName = AppDataJsonCodec.spaceFileName(spaceId)
    val listOutcome = driveClient.listFiles(fileName, accessToken)
    val files =
      when (listOutcome) {
        is DriveApiOutcome.Success -> listOutcome.data
        else ->
          return AppResult.Failure(
            DriveErrorMapper.mapApiFailure(
              outcome = listOutcome,
              resourceKind = ResourceKind.SPACE,
              resourceId = spaceId.value,
              spaceRef = SpaceRef(spaceId.value),
            ),
          )
      }

    if (files.isEmpty()) {
      return AppResult.Success(null)
    }
    if (files.size > 1) {
      return AppResult.Failure(
        AppError.ConflictError(
          spaceRef = SpaceRef(spaceId.value),
          reason = ConflictReason.INVALID_STATE_TRANSITION,
          message = "Ambiguous AppDataFolder state: ${files.size} duplicate '$fileName' files detected.",
        ),
      )
    }

    val meta = files[0]
    val propSpaceId = meta.appProperties["finpilotSpaceId"]?.trim()?.ifBlank { null }
    if (propSpaceId != null && propSpaceId != spaceId.value) {
      return AppResult.Failure(
        AppError.CrossSpaceViolation(
          expectedSpace = SpaceRef(spaceId.value),
          actualSpace =
            try {
              SpaceRef(propSpaceId)
            } catch (_: IllegalArgumentException) {
              null
            },
          message = "Drive file metadata finpilotSpaceId='$propSpaceId' does not match '${spaceId.value}'.",
        ),
      )
    }
    return AppResult.Success(meta)
  }

  private suspend fun downloadAndDecodeSpace(
    spaceId: SpaceId,
    meta: DriveAppDataFileMetadata,
    accessToken: String,
  ): AppResult<SpaceDocumentSnapshot> {
    val contentOutcome =
      driveClient.downloadFileContent(
        fileId = meta.id,
        accessToken = accessToken,
        maxBytes = DriveAppDataConstants.MAX_SPACE_JSON_BYTES,
      )
    val rawContent =
      when (contentOutcome) {
        is DriveApiOutcome.Success -> contentOutcome.data
        else ->
          return AppResult.Failure(
            DriveErrorMapper.mapApiFailure(
              outcome = contentOutcome,
              resourceKind = ResourceKind.SPACE,
              resourceId = spaceId.value,
              spaceRef = SpaceRef(spaceId.value),
            ),
          )
      }

    return AppDataJsonCodec.decodeSpaceDocument(
      expectedSpaceId = spaceId,
      rawJson = rawContent,
      driveMeta = meta,
    )
  }

  private fun DriveAppDataFileMetadata.toSpaceRemoteMetadata(
    spaceId: SpaceId,
    fallbackRevision: Long? = null,
  ): SpaceRemoteMetadata =
    SpaceRemoteMetadata(
      spaceId = spaceId,
      remoteRevision = appProperties["finpilotRevision"]?.toLongOrNull() ?: fallbackRevision,
      remoteVersion = version?.toString() ?: headRevisionId,
      modifiedAtEpochMillis = modifiedTimeEpochMillis,
      md5Checksum = md5Checksum,
    )
}
