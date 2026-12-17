package com.hungnh06tlu.finpilot.infrastructure.drive

import com.hungnh06tlu.finpilot.application.contract.AppError
import com.hungnh06tlu.finpilot.application.contract.AppResult
import com.hungnh06tlu.finpilot.application.contract.AuthFailureReason
import com.hungnh06tlu.finpilot.application.contract.ConflictReason
import com.hungnh06tlu.finpilot.application.contract.ResourceKind
import com.hungnh06tlu.finpilot.application.contract.SpaceRef
import com.hungnh06tlu.finpilot.application.port.AuthGateway
import com.hungnh06tlu.finpilot.application.port.ManifestRepository
import com.hungnh06tlu.finpilot.application.port.ManifestSpaceEntry
import com.hungnh06tlu.finpilot.application.port.PortSpaceGuard
import com.hungnh06tlu.finpilot.application.port.SpaceManifestSnapshot
import com.hungnh06tlu.finpilot.application.port.SpaceManifestWrite
import com.hungnh06tlu.finpilot.domain.isolation.SpaceIsolationException
import com.hungnh06tlu.finpilot.domain.isolation.SpaceIsolationGuard
import com.hungnh06tlu.finpilot.domain.model.SpaceId
import com.hungnh06tlu.finpilot.infrastructure.auth.DriveAccessTokenProvider
import com.hungnh06tlu.finpilot.infrastructure.auth.GoogleAuthGateway

/**
 * Infrastructure implementation of [ManifestRepository] backed by Google Drive API v3 `appDataFolder`
 * (`manifest.json` / `finpilot.manifest.v1`, `P01-005`).
 */
class DriveManifestRepository(
  authGateway: AuthGateway,
  accessTokenProvider: DriveAccessTokenProvider,
  private val driveClient: DriveAppDataClient = OkHttpDriveAppDataClient(),
) : ManifestRepository {

  constructor(
    googleAuthGateway: GoogleAuthGateway,
    driveClient: DriveAppDataClient = OkHttpDriveAppDataClient(),
  ) : this(
    authGateway = googleAuthGateway,
    accessTokenProvider = googleAuthGateway,
    driveClient = driveClient,
  )

  private val sessionGate = DriveAuthorizedSessionGate(authGateway, accessTokenProvider)

  override suspend fun loadGlobalManifest(): AppResult<SpaceManifestSnapshot?> {
    val authCtx =
      when (val auth = sessionGate.authorizeDriveOperation()) {
        is AppResult.Success -> auth.data
        is AppResult.Failure -> return auth
      }

    return when (val loaded = loadExistingManifestInternal(authCtx)) {
      is AppResult.Success -> AppResult.Success(loaded.data?.decoded?.snapshot)
      is AppResult.Failure -> loaded
    }
  }

  override suspend fun saveGlobalManifest(
    manifest: SpaceManifestWrite,
  ): AppResult<SpaceManifestSnapshot> {
    val authCtx =
      when (val auth = sessionGate.authorizeDriveOperation()) {
        is AppResult.Success -> auth.data
        is AppResult.Failure -> return auth
      }

    if (manifest.ownerAccountId != authCtx.ownerAccountId) {
      return AppResult.Failure(
        AppError.AuthorizationError(
          reason = AuthFailureReason.ACCOUNT_MISMATCH,
          message = "SpaceManifestWrite.ownerAccountId does not match the authenticated Google account.",
        ),
      )
    }

    if (manifest.schemaVersion > AppDataJsonCodec.SUPPORTED_MAX_SCHEMA_VERSION) {
      return AppResult.Failure(
        AppError.ConflictError(
          spaceRef = null,
          reason = ConflictReason.SCHEMA_VERSION_TOO_NEW,
          message = "Unsupported manifest schemaVersion=${manifest.schemaVersion}.",
        ),
      )
    }

    val existing =
      when (val loaded = loadExistingManifestInternal(authCtx)) {
        is AppResult.Success -> loaded.data
        is AppResult.Failure -> return loaded
      }

    if (existing == null) {
      if (manifest.expectedManifestRevision != null && manifest.expectedManifestRevision != 0L) {
        return AppResult.Failure(
          AppError.ConflictError(
            spaceRef = null,
            reason = ConflictReason.REMOTE_REVISION_MISMATCH,
            message = "Expected manifest revision ${manifest.expectedManifestRevision}, but manifest.json does not exist.",
          ),
        )
      }
      val encoded =
        when (val res = AppDataJsonCodec.encodeManifest(manifest)) {
          is AppResult.Success -> res.data
          is AppResult.Failure -> return res
        }
      return createManifestFile(encoded, manifest, authCtx.accessToken)
    }

    val remote = existing.decoded
    if (manifest.expectedManifestRevision == null ||
      manifest.expectedManifestRevision != remote.snapshot.manifestRevision
    ) {
      return AppResult.Failure(
        AppError.ConflictError(
          spaceRef = null,
          reason = ConflictReason.REMOTE_REVISION_MISMATCH,
          message =
            "Expected manifest revision ${manifest.expectedManifestRevision}, but remote revision is ${remote.snapshot.manifestRevision}.",
        ),
      )
    }
    if (manifest.nextManifestRevision <= remote.snapshot.manifestRevision) {
      return AppResult.Failure(
        AppError.ConflictError(
          spaceRef = null,
          reason = ConflictReason.INVALID_STATE_TRANSITION,
          message =
            "nextManifestRevision (${manifest.nextManifestRevision}) must be greater than current revision (${remote.snapshot.manifestRevision}).",
        ),
      )
    }

    val encoded =
      when (
        val res =
          AppDataJsonCodec.encodeManifest(
            write = manifest,
            existingTopExtras = remote.rawTopLevelExtras,
            existingSpaceExtras = remote.rawPerSpaceExtras,
            existingDriveFileIds = remote.rawPerSpaceDriveFileIds,
          )
      ) {
        is AppResult.Success -> res.data
        is AppResult.Failure -> return res
      }

    return updateManifestFile(existing.metadata, encoded, manifest, authCtx.accessToken)
  }

  override suspend fun getSpaceEntry(spaceId: SpaceId): AppResult<ManifestSpaceEntry?> {
    val validSpaceId =
      try {
        SpaceIsolationGuard.requirePresentSpaceId(spaceId, "ManifestRepository.getSpaceEntry")
      } catch (ex: SpaceIsolationException) {
        return AppResult.Failure(AppError.ValidationError(field = "spaceId", message = ex.message ?: "Invalid spaceId."))
      }

    val snapshot =
      when (val res = loadGlobalManifest()) {
        is AppResult.Success -> res.data ?: return AppResult.Success(null)
        is AppResult.Failure -> return res
      }

    val match = snapshot.spaces.firstOrNull { it.spaceId == validSpaceId } ?: return AppResult.Success(null)
    val guard = PortSpaceGuard.verifySpaceOwnership(validSpaceId, match, "ManifestSpaceEntry")
    if (guard is AppResult.Failure) return guard
    return AppResult.Success(match)
  }

  override suspend fun upsertSpaceEntry(
    spaceId: SpaceId,
    entry: ManifestSpaceEntry,
    expectedManifestRevision: Long?,
  ): AppResult<SpaceManifestSnapshot> {
    val guard = PortSpaceGuard.verifySpaceOwnership(spaceId, entry, "ManifestSpaceEntry")
    if (guard is AppResult.Failure) return guard

    val authCtx =
      when (val auth = sessionGate.authorizeDriveOperation()) {
        is AppResult.Success -> auth.data
        is AppResult.Failure -> return auth
      }

    val existing =
      when (val loaded = loadExistingManifestInternal(authCtx, spaceRef = SpaceRef(spaceId.value))) {
        is AppResult.Success -> loaded.data
        is AppResult.Failure -> return loaded
      }

    if (existing == null) {
      if (expectedManifestRevision != null && expectedManifestRevision != 0L) {
        return AppResult.Failure(
          AppError.ConflictError(
            spaceRef = SpaceRef(spaceId.value),
            reason = ConflictReason.REMOTE_REVISION_MISMATCH,
            message = "Expected manifest revision $expectedManifestRevision, but manifest.json does not exist.",
          ),
        )
      }
      val write =
        SpaceManifestWrite(
          schemaVersion = AppDataJsonCodec.CURRENT_SCHEMA_VERSION,
          nextManifestRevision = 1L,
          expectedManifestRevision = null,
          ownerAccountId = authCtx.ownerAccountId,
          activeSpaceId = spaceId,
          spaces = listOf(entry),
          updatedAtEpochMillis = entry.updatedAtEpochMillis,
        )
      val encoded =
        when (val res = AppDataJsonCodec.encodeManifest(write)) {
          is AppResult.Success -> res.data
          is AppResult.Failure -> return res
        }
      return createManifestFile(encoded, write, authCtx.accessToken)
    }

    val remote = existing.decoded
    if (expectedManifestRevision != null && expectedManifestRevision != remote.snapshot.manifestRevision) {
      return AppResult.Failure(
        AppError.ConflictError(
          spaceRef = SpaceRef(spaceId.value),
          reason = ConflictReason.REMOTE_REVISION_MISMATCH,
          message =
            "Expected manifest revision $expectedManifestRevision, but remote revision is ${remote.snapshot.manifestRevision}.",
        ),
      )
    }

    val replaced = remote.snapshot.spaces.any { it.spaceId == spaceId }
    val updatedSpaces =
      if (replaced) {
        remote.snapshot.spaces.map { if (it.spaceId == spaceId) entry else it }
      } else {
        remote.snapshot.spaces + entry
      }

    val write =
      SpaceManifestWrite(
        schemaVersion = remote.snapshot.schemaVersion,
        nextManifestRevision = remote.snapshot.manifestRevision + 1L,
        expectedManifestRevision = remote.snapshot.manifestRevision,
        ownerAccountId = remote.snapshot.ownerAccountId,
        activeSpaceId = remote.snapshot.activeSpaceId ?: spaceId,
        spaces = updatedSpaces,
        updatedAtEpochMillis = maxOf(entry.updatedAtEpochMillis, remote.snapshot.updatedAtEpochMillis),
      )

    val encoded =
      when (
        val res =
          AppDataJsonCodec.encodeManifest(
            write = write,
            existingTopExtras = remote.rawTopLevelExtras,
            existingSpaceExtras = remote.rawPerSpaceExtras,
            existingDriveFileIds = remote.rawPerSpaceDriveFileIds,
          )
      ) {
        is AppResult.Success -> res.data
        is AppResult.Failure -> return res
      }

    return updateManifestFile(existing.metadata, encoded, write, authCtx.accessToken)
  }

  override suspend fun removeSpaceEntry(
    spaceId: SpaceId,
    expectedManifestRevision: Long?,
  ): AppResult<SpaceManifestSnapshot> {
    val validSpaceId =
      try {
        SpaceIsolationGuard.requirePresentSpaceId(spaceId, "ManifestRepository.removeSpaceEntry")
      } catch (ex: SpaceIsolationException) {
        return AppResult.Failure(AppError.ValidationError(field = "spaceId", message = ex.message ?: "Invalid spaceId."))
      }

    val authCtx =
      when (val auth = sessionGate.authorizeDriveOperation()) {
        is AppResult.Success -> auth.data
        is AppResult.Failure -> return auth
      }

    val existing =
      when (val loaded = loadExistingManifestInternal(authCtx, spaceRef = SpaceRef(validSpaceId.value))) {
        is AppResult.Success -> loaded.data
        is AppResult.Failure -> return loaded
      }
        ?: return AppResult.Failure(
          AppError.NotFoundError(
            resourceType = ResourceKind.SPACE,
            resourceId = validSpaceId.value,
            message = "Global manifest not initialized in AppDataFolder.",
          ),
        )

    val remote = existing.decoded
    if (expectedManifestRevision != null && expectedManifestRevision != remote.snapshot.manifestRevision) {
      return AppResult.Failure(
        AppError.ConflictError(
          spaceRef = SpaceRef(validSpaceId.value),
          reason = ConflictReason.REMOTE_REVISION_MISMATCH,
          message =
            "Expected manifest revision $expectedManifestRevision, but remote revision is ${remote.snapshot.manifestRevision}.",
        ),
      )
    }

    if (remote.snapshot.spaces.none { it.spaceId == validSpaceId }) {
      return AppResult.Failure(
        AppError.NotFoundError(
          resourceType = ResourceKind.SPACE,
          resourceId = validSpaceId.value,
          message = "Space '${validSpaceId.value}' was not found in global manifest.",
        ),
      )
    }

    val remainingSpaces = remote.snapshot.spaces.filterNot { it.spaceId == validSpaceId }
    val nextActive =
      if (remote.snapshot.activeSpaceId == validSpaceId) {
        null
      } else {
        remote.snapshot.activeSpaceId
      }

    val write =
      SpaceManifestWrite(
        schemaVersion = remote.snapshot.schemaVersion,
        nextManifestRevision = remote.snapshot.manifestRevision + 1L,
        expectedManifestRevision = remote.snapshot.manifestRevision,
        ownerAccountId = remote.snapshot.ownerAccountId,
        activeSpaceId = nextActive,
        spaces = remainingSpaces,
        updatedAtEpochMillis = remote.snapshot.updatedAtEpochMillis + 1L,
      )

    val encoded =
      when (
        val res =
          AppDataJsonCodec.encodeManifest(
            write = write,
            existingTopExtras = remote.rawTopLevelExtras,
            existingSpaceExtras = remote.rawPerSpaceExtras.filterKeys { it != validSpaceId },
            existingDriveFileIds = remote.rawPerSpaceDriveFileIds.filterKeys { it != validSpaceId },
          )
      ) {
        is AppResult.Success -> res.data
        is AppResult.Failure -> return res
      }

    return updateManifestFile(existing.metadata, encoded, write, authCtx.accessToken)
  }

  override suspend fun setActiveSpace(
    spaceId: SpaceId,
    expectedManifestRevision: Long?,
  ): AppResult<SpaceManifestSnapshot> {
    val validSpaceId =
      try {
        SpaceIsolationGuard.requirePresentSpaceId(spaceId, "ManifestRepository.setActiveSpace")
      } catch (ex: SpaceIsolationException) {
        return AppResult.Failure(AppError.ValidationError(field = "spaceId", message = ex.message ?: "Invalid spaceId."))
      }

    val authCtx =
      when (val auth = sessionGate.authorizeDriveOperation()) {
        is AppResult.Success -> auth.data
        is AppResult.Failure -> return auth
      }

    val existing =
      when (val loaded = loadExistingManifestInternal(authCtx, spaceRef = SpaceRef(validSpaceId.value))) {
        is AppResult.Success -> loaded.data
        is AppResult.Failure -> return loaded
      }
        ?: return AppResult.Failure(
          AppError.NotFoundError(
            resourceType = ResourceKind.SPACE,
            resourceId = validSpaceId.value,
            message = "Global manifest not initialized in AppDataFolder.",
          ),
        )

    val remote = existing.decoded
    if (expectedManifestRevision != null && expectedManifestRevision != remote.snapshot.manifestRevision) {
      return AppResult.Failure(
        AppError.ConflictError(
          spaceRef = SpaceRef(validSpaceId.value),
          reason = ConflictReason.REMOTE_REVISION_MISMATCH,
          message =
            "Expected manifest revision $expectedManifestRevision, but remote revision is ${remote.snapshot.manifestRevision}.",
        ),
      )
    }

    if (remote.snapshot.spaces.none { it.spaceId == validSpaceId }) {
      return AppResult.Failure(
        AppError.NotFoundError(
          resourceType = ResourceKind.SPACE,
          resourceId = validSpaceId.value,
          message = "Cannot set active space: '${validSpaceId.value}' does not exist in global manifest.",
        ),
      )
    }

    val write =
      SpaceManifestWrite(
        schemaVersion = remote.snapshot.schemaVersion,
        nextManifestRevision = remote.snapshot.manifestRevision + 1L,
        expectedManifestRevision = remote.snapshot.manifestRevision,
        ownerAccountId = remote.snapshot.ownerAccountId,
        activeSpaceId = validSpaceId,
        spaces = remote.snapshot.spaces,
        updatedAtEpochMillis = remote.snapshot.updatedAtEpochMillis + 1L,
      )

    val encoded =
      when (
        val res =
          AppDataJsonCodec.encodeManifest(
            write = write,
            existingTopExtras = remote.rawTopLevelExtras,
            existingSpaceExtras = remote.rawPerSpaceExtras,
            existingDriveFileIds = remote.rawPerSpaceDriveFileIds,
          )
      ) {
        is AppResult.Success -> res.data
        is AppResult.Failure -> return res
      }

    return updateManifestFile(existing.metadata, encoded, write, authCtx.accessToken)
  }

  private data class LoadedManifestFile(
    val metadata: DriveAppDataFileMetadata,
    val decoded: AppDataJsonCodec.DecodedManifestDocument,
  )

  private suspend fun loadExistingManifestInternal(
    authCtx: AuthorizedDriveContext,
    spaceRef: SpaceRef? = null,
  ): AppResult<LoadedManifestFile?> {
    val listOutcome = driveClient.listFiles(AppDataJsonCodec.MANIFEST_FILE_NAME, authCtx.accessToken)
    val files =
      when (listOutcome) {
        is DriveApiOutcome.Success -> listOutcome.data
        else ->
          return AppResult.Failure(
            DriveErrorMapper.mapApiFailure(
              outcome = listOutcome,
              resourceKind = ResourceKind.SPACE,
              resourceId = AppDataJsonCodec.MANIFEST_FILE_NAME,
              spaceRef = spaceRef,
            ),
          )
      }

    if (files.isEmpty()) {
      return AppResult.Success(null)
    }
    if (files.size > 1) {
      return AppResult.Failure(
        AppError.ConflictError(
          spaceRef = spaceRef,
          reason = ConflictReason.INVALID_STATE_TRANSITION,
          message =
            "Ambiguous AppDataFolder state: ${files.size} duplicate '${AppDataJsonCodec.MANIFEST_FILE_NAME}' files detected.",
        ),
      )
    }

    val meta = files[0]
    val contentOutcome =
      driveClient.downloadFileContent(
        fileId = meta.id,
        accessToken = authCtx.accessToken,
        maxBytes = DriveAppDataConstants.MAX_MANIFEST_JSON_BYTES,
      )
    val rawContent =
      when (contentOutcome) {
        is DriveApiOutcome.Success -> contentOutcome.data
        else ->
          return AppResult.Failure(
            DriveErrorMapper.mapApiFailure(
              outcome = contentOutcome,
              resourceKind = ResourceKind.SPACE,
              resourceId = AppDataJsonCodec.MANIFEST_FILE_NAME,
              spaceRef = spaceRef,
            ),
          )
      }

    val decoded =
      when (val parsed = AppDataJsonCodec.decodeManifest(rawContent, expectedOwnerAccountId = authCtx.ownerAccountId)) {
        is AppResult.Success -> parsed.data
        is AppResult.Failure -> return parsed
      }

    return AppResult.Success(LoadedManifestFile(metadata = meta, decoded = decoded))
  }

  private suspend fun createManifestFile(
    encodedJson: String,
    write: SpaceManifestWrite,
    accessToken: String,
  ): AppResult<SpaceManifestSnapshot> {
    val props =
      mapOf(
        "finpilotFormat" to AppDataJsonCodec.MANIFEST_FORMAT,
        "finpilotRevision" to write.nextManifestRevision.toString(),
        "finpilotSchemaVersion" to write.schemaVersion.toString(),
      )
    return when (
      val createOutcome =
        driveClient.createJsonFile(
          fileName = AppDataJsonCodec.MANIFEST_FILE_NAME,
          jsonContent = encodedJson,
          parents = listOf(DriveAppDataConstants.APP_DATA_FOLDER),
          appProperties = props,
          accessToken = accessToken,
        )
    ) {
      is DriveApiOutcome.Success -> AppResult.Success(write.toSnapshot())
      else ->
        AppResult.Failure(
          DriveErrorMapper.mapApiFailure(
            outcome = createOutcome,
            resourceKind = ResourceKind.SPACE,
            resourceId = AppDataJsonCodec.MANIFEST_FILE_NAME,
          ),
        )
    }
  }

  private suspend fun updateManifestFile(
    existingMeta: DriveAppDataFileMetadata,
    encodedJson: String,
    write: SpaceManifestWrite,
    accessToken: String,
  ): AppResult<SpaceManifestSnapshot> {
    val props =
      mapOf(
        "finpilotFormat" to AppDataJsonCodec.MANIFEST_FORMAT,
        "finpilotRevision" to write.nextManifestRevision.toString(),
        "finpilotSchemaVersion" to write.schemaVersion.toString(),
      )
    return when (
      val updateOutcome =
        driveClient.updateJsonFile(
          fileId = existingMeta.id,
          fileName = AppDataJsonCodec.MANIFEST_FILE_NAME,
          jsonContent = encodedJson,
          ifMatchVersionOrEtag = existingMeta.version?.toString(),
          appProperties = props,
          accessToken = accessToken,
        )
    ) {
      is DriveApiOutcome.Success -> AppResult.Success(write.toSnapshot())
      else ->
        AppResult.Failure(
          DriveErrorMapper.mapApiFailure(
            outcome = updateOutcome,
            resourceKind = ResourceKind.SPACE,
            resourceId = AppDataJsonCodec.MANIFEST_FILE_NAME,
          ),
        )
    }
  }

  private fun SpaceManifestWrite.toSnapshot(): SpaceManifestSnapshot =
    SpaceManifestSnapshot(
      schemaVersion = schemaVersion,
      manifestRevision = nextManifestRevision,
      ownerAccountId = ownerAccountId,
      activeSpaceId = activeSpaceId,
      spaces = spaces,
      updatedAtEpochMillis = updatedAtEpochMillis,
    )
}
